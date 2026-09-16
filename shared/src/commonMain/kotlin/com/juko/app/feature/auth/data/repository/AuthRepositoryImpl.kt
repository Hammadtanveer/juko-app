package com.juko.app.feature.auth.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.AuthResponseDto
import com.juko.app.core.network.dto.LoginRequestDto
import com.juko.app.core.network.dto.ResetPasswordRequestDto
import com.juko.app.core.network.dto.SendOtpRequestDto
import com.juko.app.core.network.dto.SignupRequestDto
import com.juko.app.core.network.dto.VerifyOtpRequestDto
import com.juko.app.core.network.dto.toDomain
import com.juko.app.feature.auth.domain.model.User
import com.juko.app.feature.auth.domain.repository.AuthRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess

class AuthRepositoryImpl(
    private val httpClient: HttpClient,
    private val tokenManager: TokenManager,
    private val appConfig: AppConfig = AppConfig
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<User> {
        return try {
            val response = httpClient.post("${appConfig.baseUrl}/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(LoginRequestDto(email = email, password = password))
            }

            if (response.status.isSuccess()) {
                val authResponse = response.body<AuthResponseDto>()
                val userDto = authResponse.user
                val token = authResponse.effectiveToken

                if (token != null) {
                    tokenManager.saveAccessToken(token)
                }
                authResponse.refreshToken?.let {
                    tokenManager.saveRefreshToken(it)
                }

                val user = userDto?.toDomain() ?: User(
                    id = "usr_authenticated",
                    name = email.substringBefore("@").replaceFirstChar { it.uppercase() },
                    email = email,
                    phone = "",
                    isVerified = true
                )

                AuthStateManager.setLoggedIn(true, name = user.name, email = user.email)
                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, response.bodyAsText())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to connect to authentication server"))
        }
    }

    override suspend fun signup(
        name: String,
        email: String,
        phone: String,
        password: String
    ): Result<User> {
        return try {
            val response = httpClient.post("${appConfig.baseUrl}/auth/signup") {
                contentType(ContentType.Application.Json)
                setBody(SignupRequestDto(name = name, email = email, phone = phone, password = password))
            }

            if (response.status.isSuccess()) {
                val authResponse = response.body<AuthResponseDto>()
                val userDto = authResponse.user
                val token = authResponse.effectiveToken

                if (token != null) {
                    tokenManager.saveAccessToken(token)
                }
                authResponse.refreshToken?.let {
                    tokenManager.saveRefreshToken(it)
                }

                val user = userDto?.toDomain() ?: User(
                    id = "usr_registered",
                    name = name,
                    email = email,
                    phone = phone,
                    isVerified = false
                )

                AuthStateManager.setLoggedIn(true, name = user.name, email = user.email)
                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, response.bodyAsText())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to connect to signup server"))
        }
    }

    override suspend fun verifyOtp(userId: String, otp: String): Result<User> {
        return try {
            val response = httpClient.post("${appConfig.baseUrl}/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(VerifyOtpRequestDto(userId = userId, otp = otp))
            }

            if (response.status.isSuccess()) {
                val authResponse = response.body<AuthResponseDto>()
                val userDto = authResponse.user
                val token = authResponse.effectiveToken

                if (token != null) {
                    tokenManager.saveAccessToken(token)
                }
                authResponse.refreshToken?.let {
                    tokenManager.saveRefreshToken(it)
                }

                val user = userDto?.toDomain() ?: User(
                    id = userId,
                    name = AuthStateManager.currentUserName.value ?: "Juko User",
                    email = AuthStateManager.currentUserEmail.value ?: "",
                    phone = "",
                    isVerified = true
                )

                AuthStateManager.setLoggedIn(true, name = user.name, email = user.email)
                Result.success(user)
            } else {
                val errorMsg = parseErrorMessage(response.status, response.bodyAsText())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to verify OTP"))
        }
    }

    override suspend fun forgotPassword(email: String): Result<Unit> {
        return try {
            val response = httpClient.post("${appConfig.baseUrl}/auth/otp/send") {
                contentType(ContentType.Application.Json)
                setBody(SendOtpRequestDto(email = email))
            }

            if (response.status.isSuccess()) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, response.bodyAsText())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to send OTP"))
        }
    }

    override suspend fun resetPassword(email: String, otp: String, newPassword: String): Result<Unit> {
        return try {
            val response = httpClient.post("${appConfig.baseUrl}/auth/password/reset") {
                contentType(ContentType.Application.Json)
                setBody(ResetPasswordRequestDto(email = email, otp = otp, newPassword = newPassword))
            }

            if (response.status.isSuccess()) {
                Result.success(Unit)
            } else {
                val errorMsg = parseErrorMessage(response.status, response.bodyAsText())
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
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
            if (bodyText.contains("\"message\"")) {
                val match = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(bodyText)
                match?.groupValues?.get(1) ?: "Request failed with status ${status.value}"
            } else {
                "Request failed with status ${status.value}"
            }
        } catch (_: Exception) {
            "Request failed with status ${status.value}"
        }
    }
}
