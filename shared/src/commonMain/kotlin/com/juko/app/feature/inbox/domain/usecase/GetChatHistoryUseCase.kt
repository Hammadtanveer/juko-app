package com.juko.app.feature.inbox.domain.usecase

import com.juko.app.feature.inbox.domain.repository.ChatRepository
import com.juko.app.feature.inbox.presentation.ChatMessage

/**
 * UseCase to fetch paginated chat history for a specific ride and partner user.
 */
class GetChatHistoryUseCase(
    private val chatRepository: ChatRepository
) {
    suspend operator fun invoke(
        rideId: Int,
        otherUserId: Int,
        page: Int = 1,
        pageSize: Int = 50
    ): Result<List<ChatMessage>> {
        return chatRepository.getChatHistory(rideId, otherUserId, page, pageSize)
    }
}
