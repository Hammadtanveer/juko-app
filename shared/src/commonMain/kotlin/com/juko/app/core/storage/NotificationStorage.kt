package com.juko.app.core.storage

import com.juko.app.core.model.StoredNotification

expect class NotificationStorage() {
    fun saveNotifications(items: List<StoredNotification>)
    fun loadNotifications(): List<StoredNotification>
    fun clearNotifications()
}
