package com.juko.app.core.navigation

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationRouterTest {

    @AfterTest
    fun cleanup() {
        NotificationRouter.clearPending()
    }

    @Test
    fun launcherIntentWithoutNotificationExtrasReturnsNull() {
        assertNull(NotificationRouter.resolveRoute(emptyMap()))
        assertNull(NotificationRouter.resolveRoute(mapOf("profile_refresh" to "false")))
    }

    @Test
    fun chatNotificationParsesSnakeAndCamelCaseAndResolvesOtherUser() {
        val route = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "chat",
                "ride_id" to "101",
                "sender_id" to "25",
                "receiver_id" to "14",
                "sender_name" to "Rahul"
            )
        )
        assertTrue(route is NotificationRoute.Chat)
        assertEquals(101, route.rideId)
        assertEquals("Rahul", route.participantName)
        assertEquals(25, NotificationRouter.resolveChatOtherUserId(route, currentUserId = 14))
        assertEquals(14, NotificationRouter.resolveChatOtherUserId(route, currentUserId = 25))

        val camelRoute = NotificationRouter.resolveRoute(
            mapOf(
                "notificationType" to "new_message",
                "rideId" to "202",
                "senderId" to "99"
            )
        )
        assertTrue(camelRoute is NotificationRoute.Chat)
        assertEquals(202, camelRoute.rideId)
        assertEquals(99, NotificationRouter.resolveChatOtherUserId(camelRoute, currentUserId = null))
    }

    @Test
    fun bookingRequestRoutesDriverToPublishedRideDetail() {
        val route = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking_request",
                "ride_id" to "305",
                "booking_id" to "77"
            )
        )
        assertEquals(NotificationRoute.PublishedRide(rideId = "305"), route)
    }

    @Test
    fun bookingRequestVariantsAndMissingRideIdRouteToDriverPublishTab() {
        val variantRoute = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking",
                "booking_id" to "77",
                "title" to "New Booking Request",
                "body" to "A customer has requested to book a seat on your ride."
            )
        )
        assertEquals(
            NotificationRoute.PublishedRide(
                rideId = "",
                title = "New Booking Request",
                body = "A customer has requested to book a seat on your ride."
            ),
            variantRoute
        )

        val requestTypeRoute = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking_requested",
                "ride_id" to "404"
            )
        )
        assertEquals(NotificationRoute.PublishedRide(rideId = "404"), requestTypeRoute)
    }

    @Test
    fun bookingAcceptedRoutesPassengerToBookedRideDetail() {
        val route = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking_accepted",
                "bookingId" to "88",
                "rideId" to "305"
            )
        )
        assertEquals(NotificationRoute.Booking(bookingId = "88", rideId = "305"), route)
    }

    @Test
    fun genericPushFallsBackToNotificationsScreen() {
        val route = NotificationRouter.resolveRoute(
            mapOf("juko_notification" to "true", "title" to "Promo")
        )
        assertEquals(NotificationRoute.Notifications, route)
    }

    @Test
    fun consumeOnlyClearsMatchingPendingRoute() {
        val first = NotificationRoute.PublishedRide("10")
        val second = NotificationRoute.Booking("20")
        NotificationRouter.handlePayload(mapOf("type" to "ride", "ride_id" to "10"))
        assertEquals(first, NotificationRouter.pendingRoute.value)

        NotificationRouter.handlePayload(mapOf("type" to "booking", "booking_id" to "20"))
        assertEquals(second, NotificationRouter.pendingRoute.value)

        NotificationRouter.consume(first)
        assertEquals(second, NotificationRouter.pendingRoute.value)

        NotificationRouter.consume(second)
        assertNull(NotificationRouter.pendingRoute.value)
    }
}
