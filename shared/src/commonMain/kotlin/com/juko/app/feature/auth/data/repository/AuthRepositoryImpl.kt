package com.juko.app.feature.auth.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.ForgotPasswordRequestDto
import com.juko.app.core.network.dto.LoginRequestDto
import com.juko.app.core.network.dto.OtpPurpose
import com.juko.app.core.network.dto.ChangePasswordRequestDto
import com.juko.app.core.network.dto.ResetPasswordRequestDto
import com.juko.app.core.network.dto.SignupRequestDto
import com.juko.app.core.network.dto.VerifyOtpRequestDto
import com.juko.app.feature.auth.domain.model.User
import com.juko.app.feature.auth.domain.repository.AuthRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import com.juko.app.core.util.ProfileImageData
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import com.juko.app.core.network.dto.LoginResponseDto
import com.juko.app.core.network.dto.OtpResponseDto
import com.juko.app.core.network.dto.RegistrationApiResponseDto
import com.juko.app.core.network.dto.ResendOtpRequestDto
import com.juko.app.core.network.dto.TokenRefreshRequestDto
import com.juko.app.core.util.JukoLogger
import com.juko.app.core.util.toUserFriendlyMessage
import kotlinx.coroutines.CancellationException

class AuthRepositoryImpl(
    private val httpClient: HttpClient,
    private val tokenManager: TokenManager,
    private val appConfig: AppConfig = AppConfig,
    private val deviceTokenProvider: suspend () -> String? = { appConfig.deviceTokenProvider() }
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<User> {
        return try {
            // Clean slate: ensure any stale/expired tokens from previous sessions are wiped before logging in
            tokenManager.clear()
            AuthStateManager.clearSessionAsync()

            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/login/")
            JukoLogger.d("AuthAPI", "Body: [CREDENTIALS_REDACTED]")

            val deviceId = deviceTokenProvider()?.takeIf { it.isNotBlank() } ?: FALLBACK_DEVICE_TOKEN

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/login/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(LoginRequestDto(email = email.trim(), password = password, deviceId = deviceId, fcmToken = deviceId))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess()) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val loginResponse = try {
                    json.decodeFromString<LoginResponseDto>(responseText)
                } catch (e: Exception) {
                    JukoLogger.d("AuthAPI", "Login parse warning: ${e.message}")
                    null
                }

                val userData = loginResponse?.data?.user
                val tokens = loginResponse?.data?.tokens
                val accessToken = tokens?.accessToken ?: loginResponse?.accessToken
                val refreshToken = tokens?.refreshToken ?: loginResponse?.refreshToken

                val isEmailVerified = userData?.isEmailVerified ?: false

                val user = User(
                    id = userData?.uuid ?: userData?.id?.toString() ?: "usr_authenticated",
                    name = userData?.name ?: email.substringBefore("@").replaceFirstChar { it.uppercase() },
                    email = userData?.email ?: email,
                    phone = userData?.phoneNumber ?: "",
                    avatarUrl = userData?.profileImage,
                    isVerified = isEmailVerified
                )

                // Only establish active authenticated session if backend confirms email is verified
                if (isEmailVerified) {
                    if (accessToken != null) {
                        tokenManager.saveAccessToken(accessToken)
                    }
                    if (refreshToken != null) {
                        tokenManager.saveRefreshToken(refreshToken)
                    }
                    val resolvedAvatar = user.avatarUrl?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }
                    AuthStateManager.setLoggedIn(true, name = user.name, email = user.email, avatar = resolvedAvatar)
                    com.juko.app.feature.profile.domain.DriverProfileManager.fullName = user.name
                    com.juko.app.feature.profile.domain.DriverProfileManager.email = user.email
                    com.juko.app.feature.profile.domain.DriverProfileManager.phoneNumber = user.phone.removePrefix("+91")
                    com.juko.app.feature.profile.domain.DriverProfileManager.profileImage = resolvedAvatar
                }

                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Login exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("We couldn't connect. Please check your internet connection and try again.")))
        }
    }

    override suspend fun signup(
        name: String,
        email: String,
        phone: String,
        password: String,
        confirmPassword: String,
        profileImage: ProfileImageData?
    ): Result<User> {
        return try {
            val formattedPhone = if (phone.startsWith("+")) phone else "+91$phone"
            val deviceToken = deviceTokenProvider()?.takeIf { it.isNotBlank() } ?: FALLBACK_DEVICE_TOKEN

            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/register/")
            JukoLogger.d("AuthAPI", "Body: [REGISTRATION_PII_REDACTED], hasImage=${profileImage != null}")

            val response = if (profileImage != null && profileImage.bytes.isNotEmpty()) {
                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/users/register/",
                    formData = formData {
                        append("name", name.trim())
                        append("email", email.trim())
                        append("phone_number", formattedPhone)
                        append("password", password)
                        append("confirm_password", confirmPassword)
                        append("device_id", deviceToken)
                        append("fcm_token", deviceToken)
                        append(
                            key = "profile_image",
                            value = profileImage.bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, profileImage.mimeType)
                                append(HttpHeaders.ContentDisposition, "filename=\"${profileImage.fileName}\"")
                            }
                        )
                    }
                ) {
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                }
            } else {
                val requestDto = SignupRequestDto(
                    name = name.trim(),
                    email = email.trim(),
                    phoneNumber = formattedPhone,
                    password = password,
                    confirmPassword = confirmPassword,
                    profileImage = null,
                    deviceId = deviceToken,
                    fcmToken = deviceToken
                )
                httpClient.post("${appConfig.baseUrl}/v1/users/register/") {
                    contentType(ContentType.Application.Json)
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    setBody(requestDto)
                }
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess() || statusCode == 201) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val regResponse = try {
                    json.decodeFromString<RegistrationApiResponseDto>(responseText)
                } catch (e: Exception) {
                    JukoLogger.d("AuthAPI", "Parse warning: ${e.message}")
                    null
                }
                val userData = regResponse?.data
                val user = User(
                    id = userData?.uuid ?: userData?.id?.toString() ?: "usr_registered",
                    name = userData?.name ?: name,
                    email = userData?.email ?: email,
                    phone = userData?.phoneNumber ?: formattedPhone,
                    avatarUrl = userData?.profileImage,
                    isVerified = userData?.isEmailVerified ?: false
                )
                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Signup exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("We couldn't connect. Please check your internet connection and try again.")))
        }
    }

    override suspend fun verifyOtp(
        email: String,
        otp: String,
        purpose: Int,
        type: Int
    ): Result<User> {
        return try {
            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/otp/verify/")
            JukoLogger.d("AuthAPI", "Body: [OTP_VERIFY_PAYLOAD_REDACTED], purpose=$purpose, type=$type")

            val requestDto = VerifyOtpRequestDto(
                email = email.trim(),
                otp = otp.trim(),
                purpose = purpose,
                type = type
            )

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/otp/verify/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(requestDto)
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess()) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val otpResponse = try {
                    json.decodeFromString<OtpResponseDto>(responseText)
                } catch (e: Exception) {
                    JukoLogger.d("AuthAPI", "OTP parse warning: ${e.message}")
                    null
                }

                val userData = otpResponse?.data?.user
                val accessToken = otpResponse?.accessToken ?: otpResponse?.data?.tokens?.accessToken
                val refreshToken = otpResponse?.refreshToken ?: otpResponse?.data?.tokens?.refreshToken
                val resetToken = otpResponse?.resetToken?.takeIf { it.isNotBlank() }
                val isPasswordResetFlow = purpose == OtpPurpose.FORGOT_PASSWORD || purpose == OtpPurpose.PASSWORD_RESET

                if (!isPasswordResetFlow) {
                    if (!accessToken.isNullOrBlank()) {
                        tokenManager.saveAccessToken(accessToken)
                    }
                    if (!refreshToken.isNullOrBlank()) {
                        tokenManager.saveRefreshToken(refreshToken)
                    }
                }

                val user = User(
                    id = userData?.uuid ?: userData?.id?.toString() ?: "usr_verified",
                    name = userData?.name ?: email.substringBefore("@").replaceFirstChar { it.uppercase() },
                    email = userData?.email ?: email,
                    phone = userData?.phoneNumber ?: "",
                    avatarUrl = userData?.profileImage,
                    isVerified = true,
                    resetToken = resetToken
                )

                if (!isPasswordResetFlow) {
                    val resolvedAvatar = user.avatarUrl?.takeIf { it.isNotBlank() }?.let { img ->
                        if (img.startsWith("http://") || img.startsWith("https://")) img
                        else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                    }
                    AuthStateManager.setLoggedIn(true, name = user.name, email = user.email, avatar = resolvedAvatar)
                    com.juko.app.feature.profile.domain.DriverProfileManager.fullName = user.name
                    com.juko.app.feature.profile.domain.DriverProfileManager.email = user.email
                    com.juko.app.feature.profile.domain.DriverProfileManager.phoneNumber = user.phone.removePrefix("+91")
                    com.juko.app.feature.profile.domain.DriverProfileManager.profileImage = resolvedAvatar
                }

                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Verify OTP exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("The code you entered is incorrect or has expired. Please try again.")))
        }
    }

    override suspend fun resendOtp(
        email: String,
        purpose: Int,
        type: Int
    ): Result<Unit> {
        return try {
            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/otp/resend/")
            JukoLogger.d("AuthAPI", "Body: [OTP_RESEND_PAYLOAD_REDACTED], purpose=$purpose, type=$type")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/otp/resend/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(ResendOtpRequestDto(email = email.trim(), purpose = purpose, type = type))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess()) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Resend OTP exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("We couldn't resend the verification code. Please try again.")))
        }
    }

    override suspend fun forgotPassword(email: String): Result<Unit> {
        return try {
            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/forgot-password/")
            JukoLogger.d("AuthAPI", "Body: [CREDENTIALS_REDACTED]")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/forgot-password/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(ForgotPasswordRequestDto(email = email.trim()))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess() || statusCode == 204) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Forgot password exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("We couldn't send the reset code. Please try again.")))
        }
    }

    override suspend fun resetPassword(
        email: String,
        resetToken: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        return try {
            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/reset-password/")
            JukoLogger.d("AuthAPI", "Body: [CREDENTIALS_REDACTED]")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/reset-password/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(ResetPasswordRequestDto(
                    email = email.trim(),
                    resetToken = resetToken.trim(),
                    newPassword = newPassword,
                    confirmPassword = confirmPassword
                ))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess() || statusCode == 204) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Reset password exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("We couldn't reset your password. Please try again.")))
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> {
        return try {
            JukoLogger.d("AuthAPI", "--> POST ${appConfig.baseUrl}/v1/users/change-password/")
            JukoLogger.d("AuthAPI", "Body: [CREDENTIALS_REDACTED]")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/change-password/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(
                    ChangePasswordRequestDto(
                        currentPassword = currentPassword,
                        newPassword = newPassword,
                        confirmPassword = confirmPassword
                    )
                )
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            JukoLogger.response("AuthAPI", statusCode, responseText)

            if (response.status.isSuccess() || statusCode == 204) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            JukoLogger.e("AuthAPI", "Change password exception", e)
            Result.failure(Exception(e.toUserFriendlyMessage("We couldn't update your password. Please try again.")))
        }
    }

    override suspend fun logout(): Result<Unit> {
        val refreshToken = tokenManager.getRefreshToken()?.takeIf { it.isNotBlank() }
        if (refreshToken != null) {
            try {
                httpClient.post("${appConfig.baseUrl}/v1/users/logout/") {
                    contentType(ContentType.Application.Json)
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    setBody(TokenRefreshRequestDto(refreshToken = refreshToken))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                JukoLogger.w("AuthAPI", "Server logout failed (continuing local clear): ${e.message}")
            }
        }
        tokenManager.clear()
        AuthStateManager.clearSessionAsync()
        return Result.success(Unit)
    }

    private fun parseErrorMessage(status: HttpStatusCode, bodyText: String): String {
        return try {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val element = json.parseToJsonElement(bodyText)
            if (element is JsonObject) {
                // 1. Check "errors" field (can be string or map of lists/strings)
                val errors = element["errors"]
                if (errors is JsonPrimitive && errors.isString) {
                    return humanizeErrorLine(null, errors.content)
                } else if (errors is JsonObject) {
                    val messages = formatFieldErrors(errors)
                    if (messages.isNotEmpty()) return messages.joinToString("\n")
                }
                // 2. Check "message" field
                val message = element["message"]
                if (message is JsonPrimitive && message.isString && message.content.isNotBlank()) {
                    return humanizeErrorLine(null, message.content)
                }
                // 3. Check "detail" field
                val detail = element["detail"]
                if (detail is JsonPrimitive && detail.isString && detail.content.isNotBlank()) {
                    return humanizeErrorLine(null, detail.content)
                }
                // 4. Check root-level DRF field error entries (e.g. {"email": ["..."]})
                val ignoredKeys = setOf("status", "status_code", "success", "code", "data", "meta")
                val rootErrors = element.entries
                    .filter { (key, value) -> key !in ignoredKeys && (value is JsonArray || (value is JsonPrimitive && value.isString)) }
                    .associate { it.key to it.value }
                if (rootErrors.isNotEmpty()) {
                    val messages = formatFieldErrors(JsonObject(rootErrors))
                    if (messages.isNotEmpty()) return messages.joinToString("\n")
                }
            }
            "Something went wrong. Please try again."
        } catch (_: Exception) {
            "Something went wrong. Please try again."
        }
    }

    private fun formatFieldErrors(errors: JsonObject): List<String> {
        return errors.entries.mapNotNull { (field, value) ->
            val rawText = when (value) {
                is JsonArray -> value.joinToString(" ") { (it as? JsonPrimitive)?.content ?: it.toString() }
                is JsonPrimitive -> value.content
                else -> value.toString()
            }.trim()
            if (rawText.isBlank()) null else humanizeErrorLine(field, rawText)
        }.distinct()
    }

    private fun humanizeErrorLine(field: String?, rawText: String): String {
        val text = rawText.trim()
        val lowerField = field?.lowercase()
        val lowerText = text.lowercase()

        // Duplicate account errors (common DRF phrasing)
        if (lowerText.contains("already exists") || lowerText.contains("already registered") || lowerText.contains("already in use")) {
            return when {
                lowerField == "email" || lowerText.contains("email") ->
                    "This email is already registered. Please log in instead."
                lowerField == "phone_number" || lowerField == "phone" || lowerText.contains("phone") || lowerText.contains("mobile") ->
                    "This phone number is already registered."
                else -> text.replaceFirstChar { it.uppercase() }
            }
        }

        // Remove raw "non_field_errors" / "detail" wrappers and keep clean sentence
        if (lowerField == null || lowerField == "non_field_errors" || lowerField == "detail" || lowerField == "error") {
            return text.replaceFirstChar { it.uppercase() }
        }

        // If the backend sentence already mentions the field name, don't prepend it
        val friendlyLabel = when (lowerField) {
            "email" -> "Email"
            "phone_number", "phone" -> "Phone number"
            "password" -> "Password"
            "confirm_password" -> "Confirm password"
            "name", "full_name" -> "Full name"
            "profile_image" -> "Profile photo"
            else -> lowerField.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
        val cleanText = text.replaceFirstChar { it.uppercase() }
        return if (lowerText.contains(friendlyLabel.lowercase()) ||
            (lowerField == "phone_number" && lowerText.contains("phone")) ||
            (lowerField == "profile_image" && lowerText.contains("image"))
        ) {
            cleanText
        } else {
            "$friendlyLabel: $cleanText"
        }
    }

    companion object {
        const val FALLBACK_DEVICE_TOKEN = "android-device-unavailable"
    }
}
