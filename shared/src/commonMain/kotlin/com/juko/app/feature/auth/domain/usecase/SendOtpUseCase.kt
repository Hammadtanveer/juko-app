package com.juko.app.feature.auth.domain.usecase

import com.juko.app.feature.auth.domain.repository.AuthRepository

/**
 * Trigger OTP for password recovery.
 */
class SendOtpUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(
        email: String,
        purpose: Int = 2,
        type: Int = 1
    ): Result<Unit> {
        return repository.resendOtp(email = email, purpose = purpose, type = type)
    }
}
