package com.juko.app.feature.inbox.domain.usecase

import com.juko.app.feature.inbox.domain.repository.ChatRepository

/**
 * UseCase to mark every message received in a chat thread as read.
 */
class MarkChatThreadReadUseCase(
    private val chatRepository: ChatRepository
) {
    suspend operator fun invoke(
        rideId: Int,
        otherUserId: Int
    ): Boolean {
        return chatRepository.markChatThreadRead(rideId, otherUserId)
    }
}
