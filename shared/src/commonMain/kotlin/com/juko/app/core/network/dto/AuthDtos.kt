package com.juko.app.core.network.dto

import com.juko.app.feature.auth.domain.model.User
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequestDto(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String
)

@Serializable
data class SignupRequestDto(
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("phone") val phone: String,
    @SerialName("password") val password: String
)

@Serializable
data class SendOtpRequestDto(
    @SerialName("email") val email: String? = null,
    @SerialName("phone") val phone: String? = null
)

@Serializable
data class VerifyOtpRequestDto(
    @SerialName("user_id") val userId: String? = null,
    @SerialName("phone") val phone: String? = null,
    @SerialName("otp") val otp: String
)

@Serializable
data class ResetPasswordRequestDto(
    @SerialName("email") val email: String,
    @SerialName("otp") val otp: String,
    @SerialName("new_password") val newPassword: String
)

@Serializable
data class RefreshTokenRequestDto(
    @SerialName("refresh_token") val refreshToken: String
)

@Serializable
data class MessageResponseDto(
    @SerialName("message") val message: String? = null,
    @SerialName("status") val status: String? = null
)

@Serializable
data class UserDto(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("phone") val phone: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("rating") val rating: Float = 0f,
    @SerialName("total_rides") val totalRides: Int = 0,
    @SerialName("is_verified") val isVerified: Boolean = false
)

@Serializable
data class AuthResponseDto(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("token") val token: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("user") val user: UserDto? = null,
    @SerialName("message") val message: String? = null
) {
    val effectiveToken: String?
        get() = accessToken ?: token
}

fun UserDto.toDomain(): User = User(
    id = id,
    name = name,
    email = email,
    phone = phone ?: "",
    avatarUrl = avatarUrl,
    rating = rating,
    totalRides = totalRides,
    isVerified = isVerified
)

fun User.toDto(): UserDto = UserDto(
    id = id,
    name = name,
    email = email,
    phone = phone,
    avatarUrl = avatarUrl,
    rating = rating,
    totalRides = totalRides,
    isVerified = isVerified
)
