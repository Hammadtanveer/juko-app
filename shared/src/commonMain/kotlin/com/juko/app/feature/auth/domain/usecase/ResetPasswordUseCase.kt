package com.juko.app.feature.auth.domain.usecase

import com.juko.app.feature.auth.domain.repository.AuthRepository

/**
 * Reset password after successful OTP verification.
 */
class ResetPasswordUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(
        email: String,
        resetToken: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        return repository.resetPassword(
            email = email,
            resetToken = resetToken,
            newPassword = newPassword,
            confirmPassword = confirmPassword
        )
    }
}
