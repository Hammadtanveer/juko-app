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
        assertEquals(
            NotificationRoute.PublishedRide(rideId = "305", isDriverTarget = true),
            route
        )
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
                body = "A customer has requested to book a seat on your ride.",
                isDriverTarget = true
            ),
            variantRoute
        )

        val requestTypeRoute = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking_requested",
                "ride_id" to "404"
            )
        )
        assertEquals(
            NotificationRoute.PublishedRide(rideId = "404", isDriverTarget = true),
            requestTypeRoute
        )

        val explicitDriverRoleRoute = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking",
                "role" to "driver",
                "ride_id" to "505",
                "booking_id" to "99"
            )
        )
        assertEquals(
            NotificationRoute.PublishedRide(rideId = "505", isDriverTarget = true),
            explicitDriverRoleRoute
        )
    }

    @Test
    fun genericBookingWithoutKeywordsMarksRoleAmbiguousWhileAcceptedIsPassengerOnly() {
        val ambiguousBooking = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking",
                "booking_id" to "77",
                "ride_id" to "305"
            )
        )
        assertEquals(
            NotificationRoute.Booking(
                bookingId = "77",
                rideId = "305",
                isAmbiguousRole = true
            ),
            ambiguousBooking
        )

        val passengerRoute = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "booking_accepted",
                "bookingId" to "88",
                "rideId" to "305"
            )
        )
        assertEquals(
            NotificationRoute.Booking(
                bookingId = "88",
                rideId = "305",
                isAmbiguousRole = false
            ),
            passengerRoute
        )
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
        val second = NotificationRoute.Booking("20", isAmbiguousRole = true)
        NotificationRouter.handlePayload(mapOf("type" to "ride", "ride_id" to "10"))
        assertEquals(first, NotificationRouter.pendingRoute.value)

        NotificationRouter.handlePayload(mapOf("type" to "booking", "booking_id" to "20"))
        assertEquals(second, NotificationRouter.pendingRoute.value)

        NotificationRouter.consume(first)
        assertEquals(second, NotificationRouter.pendingRoute.value)

        NotificationRouter.consume(second)
        assertNull(NotificationRouter.pendingRoute.value)
    }

    @Test
    fun prefixedAndZeroIdsNormalizeSafely() {
        val prefixedRide = NotificationRouter.resolveRoute(mapOf("type" to "ride", "ride_id" to "ride_305"))
        assertEquals(NotificationRoute.PublishedRide(rideId = "305"), prefixedRide)

        val prefixedBooking = NotificationRouter.resolveRoute(mapOf("type" to "booking", "booking_id" to "bk_88"))
        assertEquals(NotificationRoute.Booking(bookingId = "88", isAmbiguousRole = true), prefixedBooking)

        val zeroIds = NotificationRouter.resolveRoute(mapOf("type" to "booking", "booking_id" to "0", "ride_id" to "ride_0"))
        assertEquals(NotificationRoute.Notifications, zeroIds)
    }

    @Test
    fun routingPausedStateTogglesAndClearsCleanly() {
        NotificationRouter.setRoutingPaused(true)
        assertTrue(NotificationRouter.isRoutingPaused.value)
        NotificationRouter.clearPending()
        assertTrue(!NotificationRouter.isRoutingPaused.value)
    }

    @Test
    fun screenRefreshTickIncrementsAndNormalizesPrefixedIds() {
        val firstTick = NotificationRouter.requestScreenRefresh()
        val secondTick = NotificationRouter.requestScreenRefresh()
        assertTrue(secondTick > firstTick)
        assertEquals("305", NotificationRouter.normalizeRideId("hist_ride_305"))
        assertEquals("88", NotificationRouter.normalizeBookingId("bk_88"))
    }

    @Test
    fun chatNotificationStripsPrefixesResolvesReadOnlyAndBlocksSelfChat() {
        val prefixedChat = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "chat_message",
                "ride_id" to "ride_101",
                "sender_id" to "user_25",
                "receiver_id" to "14",
                "is_read_only" to "true"
            )
        )
        assertTrue(prefixedChat is NotificationRoute.Chat)
        assertEquals(101, prefixedChat.rideId)
        assertEquals(25, prefixedChat.senderId)
        assertEquals(14, prefixedChat.receiverId)
        assertTrue(prefixedChat.isReadOnly)

        // When only currentUserId matches sender/receiver, peer resolves to 0 instead of self-chat
        val selfOnlyChat = NotificationRoute.Chat(rideId = 101, senderId = 14, receiverId = 0)
        assertEquals(0, NotificationRouter.resolveChatOtherUserId(selfOnlyChat, currentUserId = 14))

        // Broken chat route can cleanly redirect to Notifications
        NotificationRouter.handlePayload(
            mapOf("type" to "chat", "ride_id" to "101", "sender_id" to "14")
        )
        val pending = NotificationRouter.pendingRoute.value
        assertTrue(pending is NotificationRoute.Chat)
        NotificationRouter.fallbackToNotifications(pending)
        assertEquals(NotificationRoute.Notifications, NotificationRouter.pendingRoute.value)
    }

    @Test
    fun shareUrlsAndActionViewAppLinksResolveCleanly() {
        val shareUrl = NotificationRouter.buildShareRideUrl("ride_305")
        assertEquals("juko://ride/305", shareUrl)
        assertEquals(NotificationRoute.SharedRide("305"), NotificationRouter.resolveUri(shareUrl))
        assertEquals(NotificationRoute.SharedRide("305"), NotificationRouter.resolveUri("juko://ride?id=305"))
        assertEquals(NotificationRoute.SharedRide("305"), NotificationRouter.resolveUri("https://juko.app/ride/305"))
        assertEquals(NotificationRoute.SharedRide("305"), NotificationRouter.resolveUri("https://www.juko.co.in/ride/ride_305?ref=share"))
        assertEquals(
            NotificationRoute.Booking(bookingId = "88", isAmbiguousRole = true),
            NotificationRouter.resolveUri("juko://booking/bk_88")
        )
        assertEquals(NotificationRoute.Notifications, NotificationRouter.resolveUri("juko://notifications"))

        assertNull(NotificationRouter.resolveUri("https://evil.example.com/ride/305"))
        assertNull(NotificationRouter.resolveUri("juko://ride/0"))
        assertTrue(NotificationRouter.handleUri("https://juko.app/ride/305"))
        assertEquals(NotificationRoute.SharedRide("305"), NotificationRouter.pendingRoute.value)
    }

    @Test
    fun rideCancelledPushRoutesPassengerToBookingAndTriggersBookingRefresh() {
        val initialBookingTick = NotificationRouter.bookingRefreshTick.value
        val initialScreenTick = NotificationRouter.refreshTick.value

        val routeRideOnly = NotificationRouter.resolveRoute(
            mapOf(
                "type" to "RIDE_CANCELLED",
                "ride_id" to "ride_305",
                "title" to "Ride Cancelled",
                "body" to "Driver cancelled the ride"
            )
        )
        assertEquals(
            NotificationRoute.Booking(
                bookingId = "",
                rideId = "305",
                title = "Ride Cancelled",
                body = "Driver cancelled the ride",
                isAmbiguousRole = false
            ),
            routeRideOnly
        )

        val routeWithBooking = NotificationRouter.resolveRoute(
            mapOf(
                "notification_type" to "ride_cancelled",
                "ride_id" to "305",
                "booking_id" to "bk_77"
            )
        )
        assertEquals(
            NotificationRoute.Booking(
                bookingId = "77",
                rideId = "305",
                isAmbiguousRole = false
            ),
            routeWithBooking
        )

        assertEquals(
            NotificationRoute.Notifications,
            NotificationRouter.resolveRoute(mapOf("type" to "RIDE_CANCELLED"))
        )

        // Unrelated chat push does not increment bookingRefreshTick
        NotificationRouter.onPushReceived(mapOf("type" to "chat", "ride_id" to "305", "sender_id" to "12"))
        assertEquals(initialBookingTick, NotificationRouter.bookingRefreshTick.value)

        // Foreground RIDE_CANCELLED push increments bookingRefreshTick and refreshTick
        NotificationRouter.onPushReceived(mapOf("type" to "RIDE_CANCELLED", "ride_id" to "305"))
        assertEquals(initialBookingTick + 1, NotificationRouter.bookingRefreshTick.value)
        assertEquals(initialScreenTick + 1, NotificationRouter.refreshTick.value)

        // Tapping RIDE_CANCELLED payload also increments ticks and sets pending route
        NotificationRouter.handlePayload(mapOf("type" to "RIDE_CANCELLED", "ride_id" to "305"))
        assertEquals(initialBookingTick + 2, NotificationRouter.bookingRefreshTick.value)
        assertTrue(NotificationRouter.pendingRoute.value is NotificationRoute.Booking)

        // Fallback display copy is populated when FCM omits title/body (e.g. background tray tap)
        val (fallbackTitle, fallbackBody) = NotificationRouter.resolveDisplayContent(
            mapOf("type" to "RIDE_CANCELLED", "ride_id" to "305")
        )
        assertEquals("Ride Cancelled", fallbackTitle)
        assertEquals("Your booked ride has been cancelled by the driver.", fallbackBody)

        val (explicitTitle, explicitBody) = NotificationRouter.resolveDisplayContent(
            data = mapOf("type" to "RIDE_CANCELLED", "ride_id" to "305"),
            explicitTitle = "Trip Cancelled",
            explicitBody = "Driver had an emergency"
        )
        assertEquals("Trip Cancelled", explicitTitle)
        assertEquals("Driver had an emergency", explicitBody)
    }
}
