package com.juko.app.feature.inbox.domain.usecase

import com.juko.app.feature.inbox.domain.repository.ChatRepository
import com.juko.app.feature.inbox.presentation.ConversationItem

/**
 * UseCase to fetch inbox conversations.
 */
class GetInboxUseCase(
    private val chatRepository: ChatRepository
) {
    suspend operator fun invoke(page: Int = 1, pageSize: Int = 20): Result<List<ConversationItem>> {
        return chatRepository.getInbox(page, pageSize)
    }
}
