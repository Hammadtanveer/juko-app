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
}
