package com.juko.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class StoredNotification(
    val id: String,
    val title: String,
    val body: String,
    val type: String = "",
    val payload: Map<String, String> = emptyMap(),
    val timestampMillis: Long,
    val isUnread: Boolean = true
)
