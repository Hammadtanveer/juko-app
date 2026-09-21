package com.juko.app.core.network.dto

import com.juko.app.feature.auth.domain.model.User
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class LoginRequestDto(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String
)

@Serializable
data class SignupRequestDto(
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("phone_number") val phoneNumber: String,
    @SerialName("password") val password: String,
    @SerialName("confirm_password") val confirmPassword: String,
    @SerialName("profile_image") val profileImage: String? = null
)

@Serializable
data class RegistrationApiResponseDto(
    @SerialName("data") val data: RegisteredUserDataDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class RegisteredUserDataDto(
    @SerialName("id") val id: Long? = null,
    @SerialName("last_login") val lastLogin: String? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("email") val email: String? = null,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("dob") val dob: String? = null,
    @SerialName("gender") val gender: Int? = null,
    @SerialName("profile_image") val profileImage: String? = null,
    @SerialName("is_email_verified") val isEmailVerified: Boolean = false,
    @SerialName("is_phone_number_verified") val isPhoneNumberVerified: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = false
)

@Serializable
data class LoginResponseDto(
    @SerialName("data") val data: LoginDataDto? = null,
    @SerialName("errors") val errors: JsonElement? = null,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("user") val flatUser: UserDto? = null
)

@Serializable
data class LoginDataDto(
    @SerialName("user") val user: LoginUserDataDto? = null,
    @SerialName("tokens") val tokens: AuthTokensDto? = null
)

@Serializable
data class AuthTokensDto(
    @SerialName("access_token") val accessTokenLegacy: String? = null,
    @SerialName("access") val access: String? = null,
    @SerialName("refresh_token") val refreshTokenLegacy: String? = null,
    @SerialName("refresh") val refresh: String? = null
) {
    val accessToken: String? get() = access ?: accessTokenLegacy
    val refreshToken: String? get() = refresh ?: refreshTokenLegacy
}

@Serializable
data class LoginUserDataDto(
    @SerialName("id") val id: Long? = null,
    @SerialName("uuid") val uuid: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("email") val email: String? = null,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("dob") val dob: String? = null,
    @SerialName("gender") val gender: Int? = null,
    @SerialName("profile_image") val profileImage: String? = null,
    @SerialName("is_email_verified") val isEmailVerified: Boolean = false,
    @SerialName("is_phone_number_verified") val isPhoneNumberVerified: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = false
)

@Serializable
data class SendOtpRequestDto(
    @SerialName("email") val email: String? = null,
    @SerialName("phone") val phone: String? = null
)

object OtpPurpose {
    const val LOGIN = 1
    const val REGISTER = 2
    const val EMAIL_VERIFICATION = 3
    const val PASSWORD_RESET = 4
    const val FORGOT_PASSWORD = 5
}

object OtpType {
    const val EMAIL = 1
    const val PHONE = 2
    const val WHATSAPP = 3
}

@Serializable
data class ResendOtpRequestDto(
    @SerialName("email") val email: String,
    @SerialName("purpose") val purpose: Int = OtpPurpose.REGISTER,
    @SerialName("type") val type: Int = OtpType.EMAIL
)

@Serializable
data class VerifyOtpRequestDto(
    @SerialName("email") val email: String,
    @SerialName("otp") val otp: String,
    @SerialName("purpose") val purpose: Int = OtpPurpose.REGISTER,
    @SerialName("type") val type: Int = OtpType.EMAIL
)

@Serializable
data class OtpResponseDto(
    @SerialName("data") val data: OtpResponseDataDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class OtpResponseDataDto(
    @SerialName("user") val user: LoginUserDataDto? = null,
    @SerialName("tokens") val tokens: AuthTokensDto? = null,
    @SerialName("message") val message: String? = null
)

@Serializable
data class ForgotPasswordRequestDto(
    @SerialName("email") val email: String
)

@Serializable
data class ResetPasswordRequestDto(
    @SerialName("email") val email: String,
    @SerialName("new_password") val newPassword: String,
    @SerialName("confirm_password") val confirmPassword: String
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
