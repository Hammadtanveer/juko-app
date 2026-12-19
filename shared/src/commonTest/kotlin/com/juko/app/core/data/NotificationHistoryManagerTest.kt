package com.juko.app.core.data

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationHistoryManagerTest {

    @AfterTest
    fun cleanup() {
        NotificationHistoryManager.clearAll()
    }

    @Test
    fun recordsDeduplicatesAndTracksUnreadCount() {
        NotificationHistoryManager.recordIncoming(
            id = "msg_1",
            title = "Booking Confirmed",
            body = "Your seat is booked",
            data = mapOf("type" to "booking_accepted", "booking_id" to "55"),
            timestampMillis = 1_000L
        )
        assertEquals(1, NotificationHistoryManager.notifications.value.size)
        assertEquals(1, NotificationHistoryManager.unreadCount.value)

        // Duplicate ID does not duplicate entry
        NotificationHistoryManager.recordIncoming(
            id = "msg_1",
            title = "Booking Confirmed",
            body = "Your seat is booked",
            timestampMillis = 2_000L
        )
        assertEquals(1, NotificationHistoryManager.notifications.value.size)

        // Tapping same notification marks it read without duplicating
        NotificationHistoryManager.recordIncoming(
            id = "msg_1",
            title = "Booking Confirmed",
            body = "Your seat is booked",
            markRead = true
        )
        assertEquals(1, NotificationHistoryManager.notifications.value.size)
        assertEquals(0, NotificationHistoryManager.unreadCount.value)
    }

    @Test
    fun markAllAsReadClearsUnreadCountAndCapsListAt50() {
        repeat(55) { idx ->
            NotificationHistoryManager.recordIncoming(
                id = "id_$idx",
                title = "Alert $idx",
                body = "Body $idx",
                timestampMillis = idx.toLong()
            )
        }
        assertEquals(50, NotificationHistoryManager.notifications.value.size)
        assertEquals(50, NotificationHistoryManager.unreadCount.value)
        assertEquals("id_54", NotificationHistoryManager.notifications.value.first().id)

        NotificationHistoryManager.markAllAsRead()
        assertEquals(0, NotificationHistoryManager.unreadCount.value)
    }

    @Test
    fun preservesTitleAndBodyInPayloadAndMergesMissingFieldsOnDuplicateId() {
        NotificationHistoryManager.recordIncoming(
            id = "req_1",
            title = "New Booking Request",
            body = "A passenger requested 1 seat",
            data = mapOf("type" to "booking", "ride_id" to "305", "booking_id" to "77"),
            timestampMillis = 1_000L
        )
        val stored = NotificationHistoryManager.notifications.value.single()
        assertEquals("New Booking Request", stored.payload["title"])
        assertEquals("New Booking Request", stored.payload["juko_notif_title"])
        assertEquals("A passenger requested 1 seat", stored.payload["body"])
        assertEquals("A passenger requested 1 seat", stored.payload["juko_notif_body"])

        // Simulated background tap without title/body keeps richer stored metadata and marks read
        NotificationHistoryManager.recordIncoming(
            id = "req_1",
            title = "Juko",
            body = "",
            data = mapOf("type" to "booking", "ride_id" to "305"),
            markRead = true
        )
        val afterTap = NotificationHistoryManager.notifications.value.single()
        assertEquals("New Booking Request", afterTap.title)
        assertEquals("A passenger requested 1 seat", afterTap.body)
        assertEquals("New Booking Request", afterTap.payload["juko_notif_title"])
        assertEquals("77", afterTap.payload["booking_id"])
        assertEquals(false, afterTap.isUnread)

        // Reverse order: initial stripped record gets enriched when full details arrive
        NotificationHistoryManager.recordIncoming(
            id = "req_2",
            title = "Juko",
            body = "",
            data = mapOf("type" to "booking", "ride_id" to "400"),
            timestampMillis = 2_000L
        )
        NotificationHistoryManager.recordIncoming(
            id = "req_2",
            title = "Booking Request",
            body = "Rahul requested 2 seats",
            data = mapOf("booking_id" to "88")
        )
        val upgraded = NotificationHistoryManager.notifications.value.first { it.id == "req_2" }
        assertEquals("Booking Request", upgraded.title)
        assertEquals("Rahul requested 2 seats", upgraded.body)
        assertEquals("Booking Request", upgraded.payload["juko_notif_title"])
        assertEquals("88", upgraded.payload["booking_id"])
    }
}
