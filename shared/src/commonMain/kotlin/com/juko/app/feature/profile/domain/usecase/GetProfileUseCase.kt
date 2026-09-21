package com.juko.app.feature.profile.domain.usecase

import com.juko.app.core.network.dto.UserProfileDto
import com.juko.app.feature.profile.domain.repository.ProfileRepository

class GetProfileUseCase(
    private val repository: ProfileRepository
) {
    suspend operator fun invoke(): Result<UserProfileDto> {
        return repository.getProfile()
    }
}
