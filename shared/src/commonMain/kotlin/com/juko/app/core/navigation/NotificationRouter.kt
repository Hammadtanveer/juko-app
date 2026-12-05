package com.juko.app.core.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Target screen derived from a tapped push notification payload. */
sealed interface NotificationRoute {
    data class Chat(
        val rideId: Int,
        val senderId: Int,
        val receiverId: Int,
        val participantName: String = "Chat",
        val routeInfo: String = ""
    ) : NotificationRoute

    data class Booking(
        val bookingId: String,
        val rideId: String = "",
        val title: String = "",
        val body: String = ""
    ) : NotificationRoute

    data class PublishedRide(
        val rideId: String,
        val title: String = "",
        val body: String = ""
    ) : NotificationRoute

    data object Notifications : NotificationRoute
}

/**
 * Coordinates push-notification deep links from platform entry points to Voyager navigation.
 * Holds pending destinations across auth checks so logged-out users land on the target after login.
 */
object NotificationRouter {

    private val _pendingRoute = MutableStateFlow<NotificationRoute?>(null)
    val pendingRoute: StateFlow<NotificationRoute?> = _pendingRoute.asStateFlow()

    fun handlePayload(data: Map<String, String>) {
        val resolved = resolveRoute(data) ?: return
        _pendingRoute.value = resolved
    }

    fun consume(route: NotificationRoute) {
        if (_pendingRoute.value == route) {
            _pendingRoute.value = null
        }
    }

    fun clearPending() {
        _pendingRoute.value = null
    }

    /** Picks the peer user ID for chat, avoiding matching the signed-in user's own ID. */
    fun resolveChatOtherUserId(route: NotificationRoute.Chat, currentUserId: Int?): Int {
        return when {
            route.senderId > 0 && route.senderId != currentUserId -> route.senderId
            route.receiverId > 0 && route.receiverId != currentUserId -> route.receiverId
            route.senderId > 0 -> route.senderId
            else -> route.receiverId
        }
    }

    internal fun resolveRoute(data: Map<String, String>): NotificationRoute? {
        if (data.isEmpty()) return null

        val type = firstNonBlank(data, "type", "notification_type", "notificationType")?.lowercase()
        val rideIdStr = firstNonBlank(data, "ride_id", "rideId")
        val bookingId = firstNonBlank(data, "booking_id", "bookingId")
        val referenceId = firstNonBlank(data, "reference_id", "referenceId")
        val senderId = firstNonBlank(data, "sender_id", "senderId", "other_user_id", "otherUserId", "participant_id", "participantId")?.toIntOrNull() ?: 0
        val receiverId = firstNonBlank(data, "receiver_id", "receiverId")?.toIntOrNull() ?: 0
        val participantName = firstNonBlank(data, "sender_name", "senderName", "participant_name", "participantName", "title") ?: "Chat"
        val routeInfo = firstNonBlank(data, "route_info", "routeInfo") ?: ""
        val notifTitle = firstNonBlank(data, "juko_notif_title", "title") ?: ""
        val notifBody = firstNonBlank(data, "juko_notif_body", "body", "message") ?: ""

        val isNotificationIntent = type != null ||
            rideIdStr != null ||
            bookingId != null ||
            referenceId != null ||
            data.containsKey("juko_notification") ||
            data.containsKey("google.message_id")

        if (!isNotificationIntent) return null

        val effectiveRideIdStr = rideIdStr ?: referenceId?.removePrefix("ride_")
        val rideIdInt = effectiveRideIdStr?.toIntOrNull() ?: 0

        if (type in CHAT_TYPES || (type == null && rideIdInt > 0 && (senderId > 0 || receiverId > 0))) {
            return if (rideIdInt > 0 && (senderId > 0 || receiverId > 0)) {
                NotificationRoute.Chat(
                    rideId = rideIdInt,
                    senderId = senderId,
                    receiverId = receiverId,
                    participantName = participantName,
                    routeInfo = routeInfo
                )
            } else {
                NotificationRoute.Notifications
            }
        }

        val isDriverRequest = type in DRIVER_RIDE_TYPES ||
            (type != null && ("request" in type || type == "new_booking")) ||
            "booking request" in notifTitle.lowercase() ||
            "requested to book" in notifBody.lowercase()

        if (isDriverRequest) {
            return NotificationRoute.PublishedRide(
                rideId = effectiveRideIdStr.orEmpty(),
                title = notifTitle,
                body = notifBody
            )
        }

        if (type != null && "booking" in type) {
            val targetBooking = bookingId ?: referenceId?.takeIf { !it.startsWith("ride_") } ?: ""
            return if (targetBooking.isNotBlank() || !effectiveRideIdStr.isNullOrBlank()) {
                NotificationRoute.Booking(
                    bookingId = targetBooking,
                    rideId = effectiveRideIdStr.orEmpty(),
                    title = notifTitle,
                    body = notifBody
                )
            } else {
                NotificationRoute.Notifications
            }
        }

        if (type != null && "ride" in type) {
            return when {
                !bookingId.isNullOrBlank() -> NotificationRoute.Booking(bookingId = bookingId, rideId = effectiveRideIdStr.orEmpty(), title = notifTitle, body = notifBody)
                !effectiveRideIdStr.isNullOrBlank() -> NotificationRoute.PublishedRide(rideId = effectiveRideIdStr, title = notifTitle, body = notifBody)
                else -> NotificationRoute.Notifications
            }
        }

        return when {
            !bookingId.isNullOrBlank() -> NotificationRoute.Booking(bookingId = bookingId, rideId = effectiveRideIdStr.orEmpty(), title = notifTitle, body = notifBody)
            !effectiveRideIdStr.isNullOrBlank() -> NotificationRoute.PublishedRide(rideId = effectiveRideIdStr, title = notifTitle, body = notifBody)
            else -> NotificationRoute.Notifications
        }
    }

    private fun firstNonBlank(data: Map<String, String>, vararg keys: String): String? {
        for (key in keys) {
            val value = data[key]?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    private val CHAT_TYPES = setOf("chat", "chat_message", "new_message", "message")
    private val DRIVER_RIDE_TYPES = setOf("booking_request", "new_booking_request", "passenger_cancelled")
}
