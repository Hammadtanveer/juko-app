package com.juko.app.core.network.dto

import com.juko.app.feature.inbox.presentation.ConversationItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ConversationDto(
    @SerialName("id") val id: String,
    @SerialName("participant_name") val participantName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("route") val route: String,
    @SerialName("last_message") val lastMessage: String,
    @SerialName("time_ago") val timeAgo: String,
    @SerialName("is_unread") val isUnread: Boolean = false,
    @SerialName("is_online") val isOnline: Boolean = false
)

@Serializable
data class ChatMessageDto(
    @SerialName("id") val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("text") val text: String,
    @SerialName("timestamp") val timestamp: Long,
    @SerialName("is_mine") val isMine: Boolean = false
)

@Serializable
data class NotificationDto(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    @SerialName("time_ago") val timeAgo: String,
    @SerialName("description") val description: String,
    @SerialName("icon_type") val iconType: String = "INFO", // "RIDE", "CHAT", "ALERT", "SUCCESS", "INFO"
    @SerialName("is_unread") val isUnread: Boolean = true,
    @SerialName("section") val section: String = "Today"
)

// Mappings: ConversationDto <-> ConversationItem
fun ConversationDto.toDomain(): ConversationItem = ConversationItem(
    id = id,
    participantName = participantName,
    avatarUrl = avatarUrl,
    route = route,
    lastMessage = lastMessage,
    timeAgo = timeAgo,
    isUnread = isUnread,
    isOnline = isOnline
)

fun ConversationItem.toDto(): ConversationDto = ConversationDto(
    id = id,
    participantName = participantName,
    avatarUrl = avatarUrl,
    route = route,
    lastMessage = lastMessage,
    timeAgo = timeAgo,
    isUnread = isUnread,
    isOnline = isOnline
)
