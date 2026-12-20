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
        val incomingTitleRaw = title.trim().takeIf { it.isNotBlank() && it != "Juko" }
            ?: data["juko_notif_title"]?.trim()?.takeIf { it.isNotBlank() && it != "Juko" }
            ?: data["title"]?.trim()?.takeIf { it.isNotBlank() && it != "Juko" }
        val resolvedBody = body.trim().ifBlank {
            data["juko_notif_body"]?.trim()
                ?: data["body"]?.trim()
                ?: data["message"]?.trim()
                ?: ""
        }
        if (title.isBlank() && incomingTitleRaw == null && resolvedBody.isBlank()) return
        loadInitial()

        val displayTitle = incomingTitleRaw ?: title.trim().ifBlank { "Juko" }
        val resolvedId = id?.takeIf { it.isNotBlank() }
            ?: "notif_${timestampMillis}_${displayTitle.hashCode()}"
        val type = (data["type"] ?: data["notification_type"] ?: data["notificationType"] ?: "").lowercase()

        val current = _notifications.value
        val existingIndex = current.indexOfFirst { it.id == resolvedId }
        val updated = if (existingIndex >= 0) {
            val existing = current[existingIndex]
            val mergedTitle = when {
                existing.title.isNotBlank() && existing.title != "Juko" -> existing.title
                incomingTitleRaw != null -> incomingTitleRaw
                existing.title.isNotBlank() -> existing.title
                else -> displayTitle
            }
            val mergedBody = existing.body.ifBlank { resolvedBody }
            val mergedType = existing.type.ifBlank { type }
            val mergedPayload = buildPayloadWithContent(
                base = existing.payload + data,
                title = mergedTitle.takeIf { it.isNotBlank() && it != "Juko" },
                body = mergedBody.takeIf { it.isNotBlank() }
            )
            val mergedUnread = if (markRead) false else existing.isUnread
            val mergedItem = existing.copy(
                title = mergedTitle,
                body = mergedBody,
                type = mergedType,
                payload = mergedPayload,
                isUnread = mergedUnread
            )
            if (mergedItem == existing) return
            current.mapIndexed { index, item ->
                if (index == existingIndex) mergedItem else item
            }
        } else {
            val enrichedPayload = buildPayloadWithContent(
                base = data,
                title = incomingTitleRaw,
                body = resolvedBody.takeIf { it.isNotBlank() }
            )
            val newItem = StoredNotification(
                id = resolvedId,
                title = displayTitle,
                body = resolvedBody,
                type = type,
                payload = enrichedPayload,
                timestampMillis = timestampMillis,
                isUnread = !markRead
            )
            (listOf(newItem) + current).take(MAX_STORED)
        }
        updateState(updated, persist = true)
    }

    private fun buildPayloadWithContent(
        base: Map<String, String>,
        title: String?,
        body: String?
    ): Map<String, String> = buildMap {
        putAll(base)
        if (!title.isNullOrBlank()) {
            putIfAbsent("title", title)
            put("juko_notif_title", title)
        }
        if (!body.isNullOrBlank()) {
            putIfAbsent("body", body)
            put("juko_notif_body", body)
        }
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
