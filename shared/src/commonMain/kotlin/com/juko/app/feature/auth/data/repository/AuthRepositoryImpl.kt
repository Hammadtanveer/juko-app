package com.juko.app.feature.auth.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.ForgotPasswordRequestDto
import com.juko.app.core.network.dto.LoginRequestDto
import com.juko.app.core.network.dto.ResetPasswordRequestDto
import com.juko.app.core.network.dto.SendOtpRequestDto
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

class AuthRepositoryImpl(
    private val httpClient: HttpClient,
    private val tokenManager: TokenManager,
    private val appConfig: AppConfig = AppConfig
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<User> {
        return try {
            println("[AuthAPI] --> POST ${appConfig.baseUrl}/v1/users/login/")
            println("[AuthAPI] Body: email=$email")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/login/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(LoginRequestDto(email = email.trim(), password = password))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            println("[AuthAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess()) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val loginResponse = try {
                    json.decodeFromString<LoginResponseDto>(responseText)
                } catch (e: Exception) {
                    println("[AuthAPI] Login parse warning: ${e.message}")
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
        } catch (e: Exception) {
            println("[AuthAPI] Login exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to connect to authentication server"))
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

            println("[AuthAPI] --> POST ${appConfig.baseUrl}/v1/users/register/")
            println("[AuthAPI] Body: name=${name.trim()}, email=${email.trim()}, phone_number=$formattedPhone, hasImage=${profileImage != null}")

            val response = if (profileImage != null && profileImage.bytes.isNotEmpty()) {
                httpClient.submitFormWithBinaryData(
                    url = "${appConfig.baseUrl}/v1/users/register/",
                    formData = formData {
                        append("name", name.trim())
                        append("email", email.trim())
                        append("phone_number", formattedPhone)
                        append("password", password)
                        append("confirm_password", confirmPassword)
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
                    profileImage = null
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
            println("[AuthAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess() || statusCode == 201) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val regResponse = try {
                    json.decodeFromString<RegistrationApiResponseDto>(responseText)
                } catch (e: Exception) {
                    println("[AuthAPI] Parse warning: ${e.message}")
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
            println("[AuthAPI] Signup exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to connect to registration server"))
        }
    }

    override suspend fun verifyOtp(
        email: String,
        otp: String,
        purpose: Int,
        type: Int
    ): Result<User> {
        return try {
            println("[AuthAPI] --> POST ${appConfig.baseUrl}/v1/users/otp/verify/")
            println("[AuthAPI] Body: email=$email, otp=$otp, purpose=$purpose, type=$type")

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
            println("[AuthAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess()) {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val otpResponse = try {
                    json.decodeFromString<OtpResponseDto>(responseText)
                } catch (e: Exception) {
                    println("[AuthAPI] OTP parse warning: ${e.message}")
                    null
                }

                val userData = otpResponse?.data?.user
                val tokens = otpResponse?.data?.tokens
                val accessToken = tokens?.accessToken
                val refreshToken = tokens?.refreshToken

                if (accessToken != null) {
                    tokenManager.saveAccessToken(accessToken)
                }
                if (refreshToken != null) {
                    tokenManager.saveRefreshToken(refreshToken)
                }

                val user = User(
                    id = userData?.uuid ?: userData?.id?.toString() ?: "usr_verified",
                    name = userData?.name ?: email.substringBefore("@").replaceFirstChar { it.uppercase() },
                    email = userData?.email ?: email,
                    phone = userData?.phoneNumber ?: "",
                    avatarUrl = userData?.profileImage,
                    isVerified = true
                )

                val resolvedAvatar = user.avatarUrl?.takeIf { it.isNotBlank() }?.let { img ->
                    if (img.startsWith("http://") || img.startsWith("https://")) img
                    else "${appConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                }
                AuthStateManager.setLoggedIn(true, name = user.name, email = user.email, avatar = resolvedAvatar)
                com.juko.app.feature.profile.domain.DriverProfileManager.fullName = user.name
                com.juko.app.feature.profile.domain.DriverProfileManager.email = user.email
                com.juko.app.feature.profile.domain.DriverProfileManager.phoneNumber = user.phone.removePrefix("+91")
                com.juko.app.feature.profile.domain.DriverProfileManager.profileImage = resolvedAvatar

                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[AuthAPI] Verify OTP exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to verify OTP"))
        }
    }

    override suspend fun resendOtp(
        email: String,
        purpose: Int,
        type: Int
    ): Result<Unit> {
        return try {
            println("[AuthAPI] --> POST ${appConfig.baseUrl}/v1/users/otp/resend/")
            println("[AuthAPI] Body: email=$email, purpose=$purpose, type=$type")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/otp/resend/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(ResendOtpRequestDto(email = email.trim(), purpose = purpose, type = type))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            println("[AuthAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess()) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[AuthAPI] Resend OTP exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to resend OTP"))
        }
    }

    override suspend fun forgotPassword(email: String): Result<Unit> {
        return try {
            println("[AuthAPI] --> POST ${appConfig.baseUrl}/v1/users/forgot-password/")
            println("[AuthAPI] Body: email=$email")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/forgot-password/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(ForgotPasswordRequestDto(email = email.trim()))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            println("[AuthAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess() || statusCode == 204) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[AuthAPI] Forgot password exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to send reset OTP"))
        }
    }

    override suspend fun resetPassword(email: String, newPassword: String, confirmPassword: String): Result<Unit> {
        return try {
            println("[AuthAPI] --> POST ${appConfig.baseUrl}/v1/users/reset-password/")
            println("[AuthAPI] Body: email=$email")

            val response = httpClient.post("${appConfig.baseUrl}/v1/users/reset-password/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(ResetPasswordRequestDto(
                    email = email.trim(),
                    newPassword = newPassword,
                    confirmPassword = confirmPassword
                ))
            }

            val statusCode = response.status.value
            val responseText = response.bodyAsText()
            println("[AuthAPI] <-- HTTP $statusCode: $responseText")

            if (response.status.isSuccess() || statusCode == 204) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, responseText)
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            println("[AuthAPI] Reset password exception: ${e.message}")
            Result.failure(Exception(e.message ?: "Failed to reset password"))
        }
    }

    override suspend fun logout(): Result<Unit> {
        try {
            httpClient.post("${appConfig.baseUrl}/auth/logout")
        } catch (_: Exception) {
            // Local logout should still proceed even if offline or server error
        }
        tokenManager.clear()
        AuthStateManager.logout()
        return Result.success(Unit)
    }

    private fun parseErrorMessage(status: HttpStatusCode, bodyText: String): String {
        return try {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val element = json.parseToJsonElement(bodyText)
            if (element is JsonObject) {
                // 1. Check "errors" field (can be string or map of lists)
                val errors = element["errors"]
                if (errors is JsonPrimitive && errors.isString) {
                    return errors.content
                } else if (errors is JsonObject) {
                    val messages = errors.entries.map { (field, value) ->
                        val text = if (value is JsonArray) {
                            value.joinToString(", ") { (it as? JsonPrimitive)?.content ?: it.toString() }
                        } else {
                            (value as? JsonPrimitive)?.content ?: value.toString()
                        }
                        "$field: $text"
                    }
                    if (messages.isNotEmpty()) return messages.joinToString("\n")
                }
                // 2. Check "message" field
                val message = element["message"]
                if (message is JsonPrimitive && message.isString) {
                    return message.content
                }
                // 3. Check "detail" field
                val detail = element["detail"]
                if (detail is JsonPrimitive && detail.isString) {
                    return detail.content
                }
            }
            "Request failed with status ${status.value}"
        } catch (_: Exception) {
            "Request failed with status ${status.value}"
        }
    }
}