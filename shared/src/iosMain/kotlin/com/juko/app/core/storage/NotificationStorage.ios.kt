package com.juko.app.core.storage

import com.juko.app.core.model.StoredNotification
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.NSUserDefaults

private val notificationJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

actual class NotificationStorage actual constructor() {

    actual fun saveNotifications(items: List<StoredNotification>) {
        try {
            NSUserDefaults.standardUserDefaults.setObject(
                notificationJson.encodeToString(items),
                forKey = KEY_NOTIFICATIONS
            )
        } catch (_: Exception) {}
    }

    actual fun loadNotifications(): List<StoredNotification> {
        val raw = NSUserDefaults.standardUserDefaults.stringForKey(KEY_NOTIFICATIONS) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            notificationJson.decodeFromString<List<StoredNotification>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    actual fun clearNotifications() {
        try {
            NSUserDefaults.standardUserDefaults.removeObjectForKey(KEY_NOTIFICATIONS)
        } catch (_: Exception) {}
    }

    companion object {
        private const val KEY_NOTIFICATIONS = "juko_stored_notifications"
    }
}
