package com.juko.app.core.data

import com.juko.app.core.model.StoredNotification
import com.juko.app.core.storage.NotificationStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock

/**
 * Local in-app notification inbox backed by platform storage.
 * Records incoming FCM notifications, tracks unread count, and clears on logout.
 */
object NotificationHistoryManager {

    private const val MAX_STORED = 50
    private var storage: NotificationStorage? = null
    private var initialized = false

    private val _notifications = MutableStateFlow<List<StoredNotification>>(emptyList())
    val notifications: StateFlow<List<StoredNotification>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    init {
        AuthStateManager.registerOnLogoutListener {
            clearAll()
        }
    }

    private fun getOrCreateStorage(): NotificationStorage {
        return storage ?: NotificationStorage().also { storage = it }
    }

    fun loadInitial() {
        if (initialized) return
        initialized = true
        val loaded = getOrCreateStorage().loadNotifications()
        updateState(loaded, persist = false)
    }

    fun recordIncoming(
        id: String?,
        title: String,
        body: String,
        data: Map<String, String> = emptyMap(),
        timestampMillis: Long = Clock.System.now().toEpochMilliseconds(),
        markRead: Boolean = false
    ) {
        if (title.isBlank() && body.isBlank()) return
        loadInitial()

        val resolvedId = id?.takeIf { it.isNotBlank() }
            ?: "notif_${timestampMillis}_${title.hashCode()}"
        val type = (data["type"] ?: data["notification_type"] ?: data["notificationType"] ?: "").lowercase()

        val current = _notifications.value
        val existingIndex = current.indexOfFirst { it.id == resolvedId }
        val updated = if (existingIndex >= 0) {
            if (markRead && current[existingIndex].isUnread) {
                current.mapIndexed { index, item ->
                    if (index == existingIndex) item.copy(isUnread = false) else item
                }
            } else {
                return
            }
        } else {
            val newItem = StoredNotification(
                id = resolvedId,
                title = title.ifBlank { "Juko" },
                body = body,
                type = type,
                payload = data,
                timestampMillis = timestampMillis,
                isUnread = !markRead
            )
            (listOf(newItem) + current).take(MAX_STORED)
        }
        updateState(updated, persist = true)
    }

    fun markAsRead(id: String) {
        val current = _notifications.value
        if (current.none { it.id == id && it.isUnread }) return
        updateState(
            current.map { if (it.id == id) it.copy(isUnread = false) else it },
            persist = true
        )
    }

    fun markAllAsRead() {
        val current = _notifications.value
        if (current.none { it.isUnread }) return
        updateState(
            current.map { if (it.isUnread) it.copy(isUnread = false) else it },
            persist = true
        )
    }

    fun clearAll() {
        initialized = false
        updateState(emptyList(), persist = false)
        getOrCreateStorage().clearNotifications()
    }

    private fun updateState(items: List<StoredNotification>, persist: Boolean) {
        _notifications.value = items
        _unreadCount.value = items.count { it.isUnread }
        if (persist) {
            getOrCreateStorage().saveNotifications(items)
        }
    }
}
