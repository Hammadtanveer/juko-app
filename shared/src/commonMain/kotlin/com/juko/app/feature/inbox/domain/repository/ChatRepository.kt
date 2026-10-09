package com.juko.app.feature.inbox.domain.repository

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
}
