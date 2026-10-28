package com.juko.app.feature.auth.domain.usecase

import com.juko.app.feature.auth.domain.repository.AuthRepository

class ChangePasswordUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        return repository.changePassword(
            currentPassword = currentPassword,
            newPassword = newPassword,
            confirmPassword = confirmPassword
        )
    }
}
