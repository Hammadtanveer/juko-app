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
        val routeInfo: String = "",
        val isReadOnly: Boolean = false,
        val rideEndTime: String = ""
    ) : NotificationRoute

    data class Booking(
        val bookingId: String,
        val rideId: String = "",
        val title: String = "",
        val body: String = "",
        val isAmbiguousRole: Boolean = false
    ) : NotificationRoute

    data class PublishedRide(
        val rideId: String,
        val title: String = "",
        val body: String = "",
        val isDriverTarget: Boolean = false
    ) : NotificationRoute

    data class SharedRide(val rideId: String) : NotificationRoute

    data object Notifications : NotificationRoute
}

/**
 * Coordinates push-notification deep links from platform entry points to Voyager navigation.
 * Holds pending destinations across auth checks so logged-out users land on the target after login.
 */
object NotificationRouter {

    private val _pendingRoute = MutableStateFlow<NotificationRoute?>(null)
    val pendingRoute: StateFlow<NotificationRoute?> = _pendingRoute.asStateFlow()

    private val _isRoutingPaused = MutableStateFlow(false)
    val isRoutingPaused: StateFlow<Boolean> = _isRoutingPaused.asStateFlow()

    private val _refreshTick = MutableStateFlow(0L)
    val refreshTick: StateFlow<Long> = _refreshTick.asStateFlow()

    private val _bookingRefreshTick = MutableStateFlow(0L)
    val bookingRefreshTick: StateFlow<Long> = _bookingRefreshTick.asStateFlow()

    fun setRoutingPaused(paused: Boolean) {
        _isRoutingPaused.value = paused
    }

    /** Signals an already-open ride or booking detail screen to re-fetch live data. */
    fun requestScreenRefresh(): Long {
        val next = _refreshTick.value + 1L
        _refreshTick.value = next
        return next
    }

    /** Signals passenger booking lists to re-fetch after a booking-impacting push (e.g. RIDE_CANCELLED). */
    fun requestBookingRefresh(): Long {
        val next = _bookingRefreshTick.value + 1L
        _bookingRefreshTick.value = next
        return next
    }

    fun onPushReceived(data: Map<String, String>) {
        if (shouldRefreshBookings(data)) {
            requestBookingRefresh()
            requestScreenRefresh()
        }
    }

    /** Resolves notification display title/body with ride-cancellation fallbacks when FCM data omits text. */
    fun resolveDisplayContent(
        data: Map<String, String>,
        explicitTitle: String? = null,
        explicitBody: String? = null
    ): Pair<String, String> {
        val type = firstNonBlank(data, "type", "notification_type", "notificationType")?.lowercase()
        val isRideCancelled = type in PASSENGER_RIDE_CANCELLED_TYPES
        val title = explicitTitle?.trim()?.takeIf { it.isNotBlank() }
            ?: firstNonBlank(data, "juko_notif_title", "title")
            ?: if (isRideCancelled) "Ride Cancelled" else "Juko"
        val body = explicitBody?.trim()?.takeIf { it.isNotBlank() }
            ?: firstNonBlank(data, "juko_notif_body", "body", "message")
            ?: if (isRideCancelled) "Your booked ride has been cancelled by the driver." else ""
        return title to body
    }

    fun normalizeRideId(raw: String): String =
        raw.trim().removePrefix("hist_ride_").removePrefix("ride_")

    fun normalizeBookingId(raw: String): String =
        raw.trim().removePrefix("booking_").removePrefix("bk_")

    fun handlePayload(data: Map<String, String>) {
        onPushReceived(data)
        val resolved = resolveRoute(data) ?: return
        _pendingRoute.value = resolved
    }

    /** Parses an incoming deep link URI (e.g. `juko://ride/305` or `https://juko.app/ride/305`) and queues its route. */
    fun handleUri(uriString: String?): Boolean {
        val resolved = resolveUri(uriString) ?: return false
        _pendingRoute.value = resolved
        return true
    }

    /** Builds a shareable deep link URL for a public ride listing. */
    fun buildShareRideUrl(rideId: String): String {
        val normalized = normalizeRideId(rideId)
        return "juko://ride/$normalized"
    }

    fun consume(route: NotificationRoute) {
        if (_pendingRoute.value == route) {
            _pendingRoute.value = null
        }
    }

    /** Redirects a broken or self-targeted pending route to the Notifications inbox. */
    fun fallbackToNotifications(route: NotificationRoute) {
        if (_pendingRoute.value == route) {
            _pendingRoute.value = NotificationRoute.Notifications
        }
    }

    fun clearPending() {
        _pendingRoute.value = null
        _isRoutingPaused.value = false
    }

    /** Picks the peer user ID for chat, returning 0 if only the signed-in user's ID exists. */
    fun resolveChatOtherUserId(route: NotificationRoute.Chat, currentUserId: Int?): Int {
        if (currentUserId == null) {
            return if (route.senderId > 0) route.senderId else route.receiverId
        }
        return when {
            route.senderId > 0 && route.senderId != currentUserId -> route.senderId
            route.receiverId > 0 && route.receiverId != currentUserId -> route.receiverId
            else -> 0
        }
    }

    internal fun resolveUri(uriString: String?): NotificationRoute? {
        val raw = uriString?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val withoutFragment = raw.substringBefore("#")
        val queryStart = withoutFragment.indexOf('?')
        val basePart = if (queryStart >= 0) withoutFragment.substring(0, queryStart) else withoutFragment
        val queryPart = if (queryStart >= 0) withoutFragment.substring(queryStart + 1) else ""

        val schemeSep = basePart.indexOf("://")
        if (schemeSep <= 0) return null
        val scheme = basePart.substring(0, schemeSep).lowercase()
        val afterScheme = basePart.substring(schemeSep + 3)
        val firstSlash = afterScheme.indexOf('/')
        val host = (if (firstSlash >= 0) afterScheme.substring(0, firstSlash) else afterScheme).lowercase()
        val rawPath = if (firstSlash >= 0) afterScheme.substring(firstSlash + 1) else ""
        val pathSegments = rawPath.split('/').filter { it.isNotBlank() }

        val queryParams = buildMap {
            if (queryPart.isNotBlank()) {
                queryPart.split('&').forEach { pair ->
                    val eq = pair.indexOf('=')
                    if (eq > 0) {
                        val k = pair.substring(0, eq).trim()
                        val v = pair.substring(eq + 1).trim()
                        if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                    }
                }
            }
        }

        val (targetKind, pathId) = when (scheme) {
            "juko" -> host to pathSegments.firstOrNull()
            "http", "https" -> {
                if (host !in SUPPORTED_WEB_HOSTS || pathSegments.isEmpty()) return null
                pathSegments.first().lowercase() to pathSegments.getOrNull(1)
            }
            else -> return null
        }

        return when (targetKind) {
            "ride", "rides" -> {
                val rideId = normalizePositiveId(
                    pathId ?: firstNonBlank(queryParams, "id", "ride_id", "rideId"),
                    "hist_ride_",
                    "ride_"
                ) ?: return null
                NotificationRoute.SharedRide(rideId = rideId)
            }
            "booking", "bookings" -> {
                val bookingId = normalizePositiveId(
                    pathId ?: firstNonBlank(queryParams, "id", "booking_id", "bookingId"),
                    "booking_",
                    "bk_"
                ) ?: return null
                NotificationRoute.Booking(bookingId = bookingId, isAmbiguousRole = true)
            }
            "notifications" -> NotificationRoute.Notifications
            else -> null
        }
    }

    internal fun resolveRoute(data: Map<String, String>): NotificationRoute? {
        if (data.isEmpty()) return null

        val type = firstNonBlank(data, "type", "notification_type", "notificationType")?.lowercase()
        val rideIdStr = firstNonBlank(data, "ride_id", "rideId")
        val bookingId = firstNonBlank(data, "booking_id", "bookingId")
        val referenceId = firstNonBlank(data, "reference_id", "referenceId")
        val senderId = normalizePositiveId(
            firstNonBlank(data, "sender_id", "senderId", "other_user_id", "otherUserId", "participant_id", "participantId"),
            "user_",
            "u_"
        )?.toIntOrNull() ?: 0
        val receiverId = normalizePositiveId(
            firstNonBlank(data, "receiver_id", "receiverId"),
            "user_",
            "u_"
        )?.toIntOrNull() ?: 0
        val participantName = firstNonBlank(data, "sender_name", "senderName", "participant_name", "participantName", "title") ?: "Chat"
        val routeInfo = firstNonBlank(data, "route_info", "routeInfo") ?: ""
        val rideEndTime = firstNonBlank(data, "ride_end_time", "rideEndTime", "end_time", "endTime") ?: ""
        val isReadOnlyHint = firstNonBlank(data, "is_read_only", "isReadOnly", "read_only", "readOnly")
            ?.lowercase() in setOf("true", "1", "yes")
        val notifTitle = firstNonBlank(data, "juko_notif_title", "title") ?: ""
        val notifBody = firstNonBlank(data, "juko_notif_body", "body", "message") ?: ""

        val isNotificationIntent = type != null ||
            rideIdStr != null ||
            bookingId != null ||
            referenceId != null ||
            data.containsKey("juko_notification") ||
            data.containsKey("google.message_id")

        if (!isNotificationIntent) return null

        val effectiveRideIdStr = normalizePositiveId(rideIdStr ?: referenceId, "hist_ride_", "ride_")
        val rideIdInt = effectiveRideIdStr?.toIntOrNull() ?: 0

        if (type in CHAT_TYPES || (type != null && "chat" in type) || (type == null && rideIdInt > 0 && (senderId > 0 || receiverId > 0))) {
            val isReadOnly = isReadOnlyHint ||
                (rideEndTime.isNotBlank() && com.juko.app.core.network.dto.isRideChatArchived(rideEndTime))
            return if (rideIdInt > 0 && (senderId > 0 || receiverId > 0)) {
                NotificationRoute.Chat(
                    rideId = rideIdInt,
                    senderId = senderId,
                    receiverId = receiverId,
                    participantName = participantName,
                    routeInfo = routeInfo,
                    isReadOnly = isReadOnly,
                    rideEndTime = rideEndTime
                )
            } else {
                NotificationRoute.Notifications
            }
        }

        val normalizedBookingId = normalizePositiveId(bookingId, "booking_", "bk_")
        val roleHint = firstNonBlank(data, "role", "user_role", "userRole", "target_role", "targetRole", "recipient_role", "recipientRole")?.lowercase()
        val isDriverFlagRaw = firstNonBlank(data, "is_driver", "isDriver")?.lowercase()
        val explicitDriverRole = roleHint == "driver" || isDriverFlagRaw in setOf("true", "1", "yes")
        val explicitPassengerRole = roleHint in setOf("passenger", "customer", "rider") ||
            isDriverFlagRaw in setOf("false", "0", "no")

        val titleLower = notifTitle.lowercase()
        val bodyLower = notifBody.lowercase()
        val isDriverRequest = explicitDriverRole ||
            type in DRIVER_RIDE_TYPES ||
            (type != null && ("request" in type || type == "new_booking" || "driver" in type || "passenger_cancel" in type)) ||
            "booking request" in titleLower ||
            "requested to book" in bodyLower ||
            "booked a seat on your" in bodyLower ||
            "cancelled their booking" in bodyLower

        if (isDriverRequest) {
            return if (!effectiveRideIdStr.isNullOrBlank() || notifTitle.isNotBlank() || notifBody.isNotBlank()) {
                NotificationRoute.PublishedRide(
                    rideId = effectiveRideIdStr.orEmpty(),
                    title = notifTitle,
                    body = notifBody,
                    isDriverTarget = true
                )
            } else {
                NotificationRoute.Notifications
            }
        }

        if (type != null && "booking" in type) {
            val targetBooking = normalizedBookingId
                ?: normalizePositiveId(referenceId?.takeIf { !it.startsWith("ride_") }, "booking_", "bk_")
                ?: ""
            val isExplicitPassengerType = explicitPassengerRole ||
                type in PASSENGER_BOOKING_TYPES ||
                ("accept" in type || "confirm" in type || "reject" in type || "declin" in type)
            return if (targetBooking.isNotBlank() || !effectiveRideIdStr.isNullOrBlank()) {
                NotificationRoute.Booking(
                    bookingId = targetBooking,
                    rideId = effectiveRideIdStr.orEmpty(),
                    title = notifTitle,
                    body = notifBody,
                    isAmbiguousRole = !isExplicitPassengerType
                )
            } else {
                NotificationRoute.Notifications
            }
        }

        if (type in PASSENGER_RIDE_CANCELLED_TYPES && !explicitDriverRole) {
            return if (!normalizedBookingId.isNullOrBlank() || !effectiveRideIdStr.isNullOrBlank()) {
                NotificationRoute.Booking(
                    bookingId = normalizedBookingId.orEmpty(),
                    rideId = effectiveRideIdStr.orEmpty(),
                    title = notifTitle,
                    body = notifBody,
                    isAmbiguousRole = false
                )
            } else {
                NotificationRoute.Notifications
            }
        }

        if (type != null && "ride" in type) {
            return when {
                !normalizedBookingId.isNullOrBlank() && !explicitDriverRole -> NotificationRoute.Booking(
                    bookingId = normalizedBookingId,
                    rideId = effectiveRideIdStr.orEmpty(),
                    title = notifTitle,
                    body = notifBody,
                    isAmbiguousRole = !explicitPassengerRole
                )
                !effectiveRideIdStr.isNullOrBlank() -> NotificationRoute.PublishedRide(
                    rideId = effectiveRideIdStr,
                    title = notifTitle,
                    body = notifBody,
                    isDriverTarget = explicitDriverRole
                )
                else -> NotificationRoute.Notifications
            }
        }

        return when {
            !normalizedBookingId.isNullOrBlank() && !explicitDriverRole -> NotificationRoute.Booking(
                bookingId = normalizedBookingId,
                rideId = effectiveRideIdStr.orEmpty(),
                title = notifTitle,
                body = notifBody,
                isAmbiguousRole = !explicitPassengerRole
            )
            !effectiveRideIdStr.isNullOrBlank() -> NotificationRoute.PublishedRide(
                rideId = effectiveRideIdStr,
                title = notifTitle,
                body = notifBody,
                isDriverTarget = explicitDriverRole
            )
            else -> NotificationRoute.Notifications
        }
    }

    private fun normalizePositiveId(raw: String?, vararg prefixes: String): String? {
        var value = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        for (prefix in prefixes) {
            if (value.startsWith(prefix)) {
                value = value.removePrefix(prefix)
            }
        }
        val num = value.toIntOrNull()
        return if (num != null && num <= 0) null else value.takeIf { it.isNotBlank() }
    }

    private fun firstNonBlank(data: Map<String, String>, vararg keys: String): String? {
        for (key in keys) {
            val value = data[key]?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    private fun shouldRefreshBookings(data: Map<String, String>): Boolean {
        val type = firstNonBlank(data, "type", "notification_type", "notificationType")?.lowercase() ?: return false
        return type in PASSENGER_RIDE_CANCELLED_TYPES ||
            type in PASSENGER_BOOKING_TYPES ||
            "booking" in type ||
            "cancel" in type
    }

    private val CHAT_TYPES = setOf("chat", "chat_message", "new_message", "message")
    private val DRIVER_RIDE_TYPES = setOf("booking_request", "new_booking_request", "booking_requested", "new_booking", "passenger_cancelled", "passenger_canceled")
    private val PASSENGER_BOOKING_TYPES = setOf("booking_accepted", "booking_confirmed", "booking_rejected", "booking_declined", "booking_approved", "ride_booked")
    private val PASSENGER_RIDE_CANCELLED_TYPES = setOf("ride_cancelled", "ride_canceled")
    private val SUPPORTED_WEB_HOSTS = setOf("juko.app", "www.juko.app", "juko.co.in", "www.juko.co.in")
}
