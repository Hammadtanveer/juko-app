package com.juko.app.core.storage

import android.content.Context
import com.juko.app.core.model.StoredNotification
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val notificationJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

actual class NotificationStorage actual constructor() {

    private fun getPrefs() = AndroidPlatformContext.context?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    actual fun saveNotifications(items: List<StoredNotification>) {
        try {
            val prefs = getPrefs() ?: return
            prefs.edit().putString(KEY_NOTIFICATIONS, notificationJson.encodeToString(items)).apply()
        } catch (_: Exception) {}
    }

    actual fun loadNotifications(): List<StoredNotification> {
        val raw = getPrefs()?.getString(KEY_NOTIFICATIONS, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            notificationJson.decodeFromString<List<StoredNotification>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    actual fun clearNotifications() {
        try {
            getPrefs()?.edit()?.remove(KEY_NOTIFICATIONS)?.apply()
        } catch (_: Exception) {}
    }

    companion object {
        private const val PREFS_NAME = "juko_notifications_prefs"
        private const val KEY_NOTIFICATIONS = "stored_notifications"
    }
}
