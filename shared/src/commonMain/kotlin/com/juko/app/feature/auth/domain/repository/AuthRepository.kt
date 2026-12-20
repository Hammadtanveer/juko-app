package com.juko.app.feature.auth.domain.repository

import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.auth.domain.model.User

interface AuthRepository {
    suspend fun login(email: String, password: String): Result<User>

    suspend fun signup(
        name: String,
        email: String,
        phone: String,
        password: String,
        confirmPassword: String = password,
        profileImage: ProfileImageData? = null
    ): Result<User>

    suspend fun verifyOtp(
        email: String,
        otp: String,
        purpose: Int = 2,
        type: Int = 1
    ): Result<User>

    suspend fun resendOtp(
        email: String,
        purpose: Int = 2,
        type: Int = 1
    ): Result<Unit>

    suspend fun forgotPassword(email: String): Result<Unit>

    suspend fun resetPassword(
        email: String,
        resetToken: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit>

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit>

    suspend fun logout(): Result<Unit>
}
