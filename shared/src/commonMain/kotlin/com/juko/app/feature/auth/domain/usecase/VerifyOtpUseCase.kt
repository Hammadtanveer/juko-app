package com.juko.app.feature.auth.domain.usecase

import com.juko.app.feature.auth.domain.model.User
import com.juko.app.feature.auth.domain.repository.AuthRepository

/**
 * Verify OTP during signup or password recovery.
 */
class VerifyOtpUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(
        email: String,
        otp: String,
        purpose: Int = 2,
        type: Int = 1
    ): Result<User> {
        return repository.verifyOtp(email = email, otp = otp, purpose = purpose, type = type)
    }
}
