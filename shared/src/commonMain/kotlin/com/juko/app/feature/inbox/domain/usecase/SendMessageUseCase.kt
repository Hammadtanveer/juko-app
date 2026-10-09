package com.juko.app.feature.inbox.domain.usecase

import com.juko.app.feature.inbox.domain.repository.ChatRepository
import com.juko.app.feature.inbox.presentation.ChatMessage

/**
 * UseCase to send a chat message for a ride.
 */
class SendMessageUseCase(
    private val chatRepository: ChatRepository
) {
    suspend operator fun invoke(
        rideId: Int,
        receiverId: Int,
        text: String
    ): Result<ChatMessage> {
        return chatRepository.sendMessage(rideId, receiverId, text)
    }
}
