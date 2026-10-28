package com.juko.app.core.network.dto

import com.juko.app.core.config.AppConfig
import com.juko.app.feature.inbox.presentation.ChatMessage
import com.juko.app.feature.inbox.presentation.ConversationItem
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Lenient deserializer that reads numbers, numeric strings, or nested objects with "id" into an Int.
 */
object LenientIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: Int) {
        encoder.encodeInt(value)
    }

    override fun deserialize(decoder: Decoder): Int {
        return if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            when (element) {
                is JsonPrimitive -> element.intOrNull ?: element.content.toIntOrNull() ?: 0
                is JsonObject -> (element["id"] as? JsonPrimitive)?.intOrNull ?: (element["id"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
                else -> 0
            }
        } else {
            decoder.decodeInt()
        }
    }
}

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

/**
 * User information in inbox message item (GET /v1/messaging/inbox/)
 */
@Serializable
data class InboxUserDto(
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "",
    @SerialName("profile_image") val profileImage: String? = null
)

/**
 * Ride information in inbox message item (GET /v1/messaging/inbox/)
 */
@Serializable
data class InboxRideDto(
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("id") val id: Int = 0,
    @SerialName("source") val source: String = "",
    @SerialName("destination") val destination: String = "",
    @SerialName("start_time") val startTime: String? = null
)

/**
 * Single inbox conversation item output (GET /v1/messaging/inbox/)
 */
@Serializable
data class InboxOutputDto(
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("id") val id: Int = 0,
    @SerialName("text") val text: String = "",
    @SerialName("date_created") val dateCreated: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("user") val user: InboxUserDto? = null,
    @SerialName("sender") val sender: InboxUserDto? = null,
    @SerialName("receiver") val receiver: InboxUserDto? = null,
    @SerialName("ride") val ride: InboxRideDto? = null
)

/**
 * Response envelope for GET /v1/messaging/inbox/
 */
@Serializable
data class InboxResponseDto(
    @SerialName("data") val data: List<InboxOutputDto>? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

/**
 * Convert ISO 8601 timestamp to relative time string (e.g. "2m ago", "1h ago")
 */
fun formatIsoTimeAgo(isoString: String?): String {
    if (isoString.isNullOrBlank()) return "Just now"
    return try {
        val instant = Instant.parse(isoString)
        val now = Clock.System.now()
        val diffSeconds = (now - instant).inWholeSeconds
        when {
            diffSeconds < 0 -> "Just now"
            diffSeconds < 60 -> "Just now"
            diffSeconds < 3600 -> "${(diffSeconds / 60).coerceAtLeast(1)}m ago"
            diffSeconds < 86400 -> "${diffSeconds / 3600}h ago"
            diffSeconds < 604800 -> "${diffSeconds / 86400}d ago"
            else -> "${diffSeconds / 604800}w ago"
        }
    } catch (_: Exception) {
        "Recent"
    }
}

/**
 * Convert InboxOutputDto to domain ConversationItem
 */
fun InboxOutputDto.toConversationItem(myUserId: Int? = null): ConversationItem {
    // FIX 1: Correct partner resolution
    val resolvedUser = when {
        user != null -> user
        myUserId != null && myUserId > 0 && sender?.id == myUserId -> receiver
        myUserId != null && myUserId > 0 && receiver?.id == myUserId -> sender
        else -> sender ?: receiver
    }

    val src = ride?.source?.takeIf { it.isNotBlank() } ?: "Source"
    val dest = ride?.destination?.takeIf { it.isNotBlank() } ?: "Destination"
    val routeStr = "$src → $dest"
    val userName = resolvedUser?.name?.takeIf { it.isNotBlank() }
        ?: if ((resolvedUser?.id ?: 0) > 0) "User #${resolvedUser?.id}" else "Chat Partner"
    val timeAgoStr = formatIsoTimeAgo(dateCreated)
    val rawAvatar = resolvedUser?.profileImage?.takeIf { it.isNotBlank() }
    val resolvedAvatar = when {
        rawAvatar.isNullOrBlank() -> null
        rawAvatar.startsWith("http://") || rawAvatar.startsWith("https://") -> rawAvatar
        else -> "${AppConfig.baseUrl.trimEnd('/')}/${rawAvatar.trimStart('/')}"
    }

    val safeRideId = ride?.id ?: 0
    val safeUserId = resolvedUser?.id ?: 0
    val convId = if (safeRideId > 0 && safeUserId > 0) "chat_${safeRideId}_${safeUserId}" else id.toString()

    return ConversationItem(
        id = convId,
        participantName = userName,
        avatarUrl = resolvedAvatar,
        route = routeStr,
        lastMessage = text,
        timeAgo = timeAgoStr,
        isUnread = !isRead,
        isOnline = false,
        rideId = safeRideId,
        userId = safeUserId
    )
}

/**
 * Request payload for POST /v1/messaging/messages/
 */
@Serializable
data class CreateMessageInputDto(
    @SerialName("receiver") val receiver: Int,
    @SerialName("ride") val ride: Int,
    @SerialName("text") val text: String
)

/**
 * Output data model for CreateMessageResponse (POST /v1/messaging/messages/)
 */
@Serializable
data class CreateMessageOutputDto(
    @SerialName("id") val id: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("ride") val ride: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("sender") val sender: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("receiver") val receiver: Int = 0,
    @SerialName("text") val text: String = "",
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("date_created") val dateCreated: String? = null
)

/**
 * Response envelope for POST /v1/messaging/messages/
 */
@Serializable
data class CreateMessageResponseDto(
    @SerialName("data") val data: CreateMessageOutputDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

/**
 * Convert CreateMessageOutputDto to domain ChatMessage
 */
fun CreateMessageOutputDto.toChatMessage(isFromMe: Boolean = true): ChatMessage {
    val timeDisplay = formatIsoDisplayTime(dateCreated).ifBlank { "Just now" }
    return ChatMessage(
        id = id.toString(),
        text = text,
        timestamp = timeDisplay,
        isFromMe = isFromMe
    )
}

/**
 * Output data model for ChatHistoryResponse (GET /v1/messaging/rides/{ride_id}/chat/{user_id}/)
 */
@Serializable
data class ChatHistoryOutputDto(
    @SerialName("id") val id: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("ride") val ride: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("sender") val sender: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    @SerialName("receiver") val receiver: Int = 0,
    @SerialName("text") val text: String = "",
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("date_created") val dateCreated: String? = null
)

/**
 * Response envelope for GET /v1/messaging/rides/{ride_id}/chat/{user_id}/
 */
@Serializable
data class ChatHistoryResponseDto(
    @SerialName("data") val data: List<ChatHistoryOutputDto>? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

/**
 * Convert ChatHistoryOutputDto to domain ChatMessage
 */
fun ChatHistoryOutputDto.toChatMessage(currentUserId: Int? = null, otherUserId: Int? = null): ChatMessage {
    val isFromMe = when {
        otherUserId != null && otherUserId > 0 -> sender != otherUserId
        currentUserId != null && currentUserId > 0 -> sender == currentUserId
        else -> false
    }
    val timeDisplay = formatIsoDisplayTime(dateCreated).ifBlank { "Just now" }
    return ChatMessage(
        id = id.toString(),
        text = text,
        timestamp = timeDisplay,
        isFromMe = isFromMe
    )
}

