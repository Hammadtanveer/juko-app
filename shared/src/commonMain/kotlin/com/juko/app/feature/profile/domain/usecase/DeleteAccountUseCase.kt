package com.juko.app.feature.profile.domain.usecase

import com.juko.app.feature.profile.domain.repository.ProfileRepository

class DeleteAccountUseCase(
    private val repository: ProfileRepository
) {
    suspend operator fun invoke(): Result<Unit> {
        return repository.deleteAccount()
    }
}
