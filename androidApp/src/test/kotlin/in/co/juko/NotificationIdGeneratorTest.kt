package `in`.co.juko

import `in`.co.juko.notifications.JukoFirebaseMessagingService
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationIdGeneratorTest {
    @Test
    fun consecutiveNotificationIdsAreUnique() {
        val ids = (1..20).map { JukoFirebaseMessagingService.nextNotificationId() }.toSet()
        assertEquals(20, ids.size)
    }
}
