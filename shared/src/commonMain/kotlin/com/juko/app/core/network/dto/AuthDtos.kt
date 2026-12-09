package com.juko.app.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class LoginRequestDto(
    @SerialName("email") val email: String,
    @SerialName("password") val password: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("fcm_token") val fcmToken: String? = null
)

@Serializable
data class SignupRequestDto(
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("phone_number") val phoneNumber: String,
    @SerialName("password") val password: String,
    @SerialName("confirm_password") val confirmPassword: String,
    @SerialName("profile_image") val profileImage: String? = null,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("fcm_token") val fcmToken: String? = null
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
    @SerialName("refresh_token") val refreshToken: String? = null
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
    @SerialName("errors") val errors: JsonElement? = null,
    @SerialName("access_token") val accessTokenLegacy: String? = null,
    @SerialName("refresh_token") val refreshTokenLegacy: String? = null,
    @SerialName("access") val accessLegacy: String? = null,
    @SerialName("refresh") val refreshLegacy: String? = null,
    @SerialName("reset_token") val resetTokenLegacy: String? = null
) {
    val accessToken: String? get() = data?.accessToken ?: accessLegacy ?: accessTokenLegacy
    val refreshToken: String? get() = data?.refreshToken ?: refreshLegacy ?: refreshTokenLegacy
    val resetToken: String? get() = data?.resetToken?.takeIf { it.isNotBlank() } ?: resetTokenLegacy?.takeIf { it.isNotBlank() }
}

@Serializable
data class OtpResponseDataDto(
    @SerialName("user") val user: LoginUserDataDto? = null,
    @SerialName("tokens") val tokens: AuthTokensDto? = null,
    @SerialName("message") val message: String? = null,
    @SerialName("access_token") val accessTokenLegacy: String? = null,
    @SerialName("refresh_token") val refreshTokenLegacy: String? = null,
    @SerialName("access") val accessLegacy: String? = null,
    @SerialName("refresh") val refreshLegacy: String? = null,
    @SerialName("reset_token") val resetToken: String? = null
) {
    val accessToken: String? get() = tokens?.accessToken ?: accessLegacy ?: accessTokenLegacy
    val refreshToken: String? get() = tokens?.refreshToken ?: refreshLegacy ?: refreshTokenLegacy
}

@Serializable
data class ForgotPasswordRequestDto(
    @SerialName("email") val email: String
)

@Serializable
data class ResetPasswordRequestDto(
    @SerialName("email") val email: String,
    @SerialName("reset_token") val resetToken: String,
    @SerialName("new_password") val newPassword: String,
    @SerialName("confirm_password") val confirmPassword: String
)

@Serializable
data class ChangePasswordRequestDto(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String,
    @SerialName("confirm_password") val confirmPassword: String
)

@Serializable
data class ChangePasswordResponseDto(
    @SerialName("data") val data: JsonElement? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class TokenRefreshRequestDto(
    @SerialName("refresh_token") val refreshToken: String
)

@Serializable
data class TokenRefreshResponseDto(
    @SerialName("data") val data: TokenRefreshDataDto? = null,
    @SerialName("errors") val errors: JsonElement? = null
)

@Serializable
data class TokenRefreshDataDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String
)


/**
 * Formats a raw JSON error element into a readable String message.
 * Safely handles String primitives, JSON error objects (with 'detail', 'message', or field maps), and JSON arrays.
 */
fun formatErrorElement(errors: JsonElement?): String? {
    if (errors == null) return null
    return when (errors) {
        is kotlinx.serialization.json.JsonPrimitive -> errors.content
        is kotlinx.serialization.json.JsonObject -> {
            val detail = errors["detail"] ?: errors["message"] ?: errors["error"]
            if (detail is kotlinx.serialization.json.JsonPrimitive && detail.isString) {
                detail.content
            } else if (detail != null) {
                detail.toString()
            } else {
                val entries = errors.entries.map { (key, value) ->
                    val valueStr = when (value) {
                        is kotlinx.serialization.json.JsonPrimitive -> value.content
                        is kotlinx.serialization.json.JsonArray -> value.joinToString(", ") { (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: it.toString() }
                        else -> value.toString()
                    }
                    "$key: $valueStr"
                }
                if (entries.isNotEmpty()) entries.joinToString("\n") else errors.toString()
            }
        }
        is kotlinx.serialization.json.JsonArray -> {
            errors.joinToString(", ") { (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: it.toString() }
        }
    }
}
