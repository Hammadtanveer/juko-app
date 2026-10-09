package com.juko.app.feature.inbox.domain.repository

import com.juko.app.feature.inbox.presentation.ChatMessage
import com.juko.app.feature.inbox.presentation.ConversationItem

/**
 * Domain repository for chat messaging and inbox conversations.
 */
interface ChatRepository {
    /**
     * Fetch the inbox conversation list (latest message per ride and chat partner).
     * GET /v1/messaging/inbox/
     */
    suspend fun getInbox(page: Int = 1, pageSize: Int = 20): Result<List<ConversationItem>>

    /**
     * Send a chat message to a user for a specific ride.
     * POST /v1/messaging/messages/
     */
    suspend fun sendMessage(
        rideId: Int,
        receiverId: Int,
        text: String
    ): Result<ChatMessage>

    /**
     * Fetch paginated chat history between the logged-in user and another user for a specific ride.
     * GET /v1/messaging/rides/{ride_id}/chat/{user_id}/
     */
    suspend fun getChatHistory(
        rideId: Int,
        otherUserId: Int,
        page: Int = 1,
        pageSize: Int = 50
    ): Result<List<ChatMessage>>

    /**
     * Mark every message received in a thread as read.
     * POST /v1/messaging/rides/{ride_id}/chat/{user_id}/read/
     */
    suspend fun markChatThreadRead(
        rideId: Int,
        otherUserId: Int
    ): Boolean
}
