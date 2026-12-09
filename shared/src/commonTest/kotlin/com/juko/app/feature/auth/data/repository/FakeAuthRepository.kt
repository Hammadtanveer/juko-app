package com.juko.app.feature.auth.data.repository

import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.OtpPurpose
import com.juko.app.feature.auth.domain.model.User
import com.juko.app.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.delay

class FakeAuthRepository(
    private val tokenManager: TokenManager
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<User> {
        delay(1_000)
        
        if (email == "error@juko.app") {
            return Result.failure(Exception("Invalid credentials"))
        }

        val user = User(
            id = "usr_login_001",
            name = "Juko Driver",
            email = email,
            phone = "+919876543210",
            avatarUrl = "https://i.pravatar.cc/300?u=usr_login_001",
            rating = 4.8f,
            totalRides = 156,
            isVerified = true
        )

        tokenManager.saveAccessToken("fake_access_token")
        tokenManager.saveRefreshToken("fake_refresh_token")

        return Result.success(user)
    }

    override suspend fun signup(
        name: String,
        email: String,
        phone: String,
        password: String,
        confirmPassword: String,
        profileImage: com.juko.app.core.util.ProfileImageData?
    ): Result<User> {
        delay(1_000)

        val user = User(
            id = "usr_signup_001",
            name = name,
            email = email,
            phone = phone,
            avatarUrl = null,
            rating = 0f,
            totalRides = 0,
            isVerified = false
        )

        tokenManager.saveAccessToken("fake_access_token")
        tokenManager.saveRefreshToken("fake_refresh_token")

        return Result.success(user)
    }

    override suspend fun verifyOtp(
        email: String,
        otp: String,
        purpose: Int,
        type: Int
    ): Result<User> {
        delay(1_000)

        if (otp == "0000" || otp == "000000") {
            return Result.failure(Exception("Invalid OTP"))
        }

        val isPasswordReset = purpose == OtpPurpose.FORGOT_PASSWORD || purpose == OtpPurpose.PASSWORD_RESET
        val user = User(
            id = "usr_verified_001",
            name = "Juko User",
            email = email,
            phone = "+919876543210",
            avatarUrl = null,
            rating = 4.5f,
            totalRides = 10,
            isVerified = true,
            resetToken = if (isPasswordReset) "fake_reset_token" else null
        )

        if (!isPasswordReset) {
            tokenManager.saveAccessToken("verified_fake_access_token")
        }

        return Result.success(user)
    }

    override suspend fun resendOtp(
        email: String,
        purpose: Int,
        type: Int
    ): Result<Unit> {
        delay(1_000)
        return if (email.contains("@")) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Invalid email address"))
        }
    }

    override suspend fun forgotPassword(email: String): Result<Unit> {
        delay(1_000)
        return if (email.contains("@")) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("User not found"))
        }
    }

    override suspend fun resetPassword(
        email: String,
        resetToken: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        delay(1_000)
        return if (resetToken.isNotBlank() && newPassword.isNotBlank() && newPassword == confirmPassword) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Passwords do not match or are invalid"))
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        delay(1_000)
        return if (currentPassword.isNotBlank() && newPassword.length >= 8 && newPassword == confirmPassword) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Passwords do not match or are invalid"))
        }
    }

    override suspend fun logout(): Result<Unit> {
        delay(500)
        tokenManager.clear()
        return Result.success(Unit)
    }
}
