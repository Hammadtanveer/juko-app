package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.TokenManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import com.juko.app.core.util.JukoLogger
import kotlinx.coroutines.CancellationException

actual fun createPlatformHttpClient(
    json: Json,
    tokenManager: TokenManager?
): HttpClient {
    return HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(10, TimeUnit.SECONDS)
                readTimeout(20, TimeUnit.SECONDS)
                writeTimeout(20, TimeUnit.SECONDS)
                retryOnConnectionFailure(true)
                connectionPool(okhttp3.ConnectionPool(5, 5, TimeUnit.MINUTES))
            }
        }

        install(ContentNegotiation) {
            json(json)
        }

        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }

        if (AppConfig.isDebug && AppConfig.environment != AppEnvironment.PROD) {
            install(Logging) {
                logger = object : Logger {
                    override fun log(message: String) {
                        JukoLogger.d("HTTP", message)
                    }
                }
                level = LogLevel.INFO
                sanitizeHeader { header ->
                    header.equals(HttpHeaders.Authorization, ignoreCase = true) ||
                    header.equals(HttpHeaders.Cookie, ignoreCase = true) ||
                    header.equals(HttpHeaders.SetCookie, ignoreCase = true) ||
                    header.equals("X-Goog-Api-Key", ignoreCase = true) ||
                    header.contains("api-key", ignoreCase = true) ||
                    header.contains("apikey", ignoreCase = true)
                }
            }
        }

        if (tokenManager != null) {
            install(Auth) {
                bearer {
                    loadTokens {
                        val access = tokenManager.getAccessToken()
                        if (!access.isNullOrBlank()) {
                            BearerTokens(access, tokenManager.getRefreshToken() ?: "")
                        } else {
                            null
                        }
                    }
                    refreshTokens {
                        val currentRefreshToken = oldTokens?.refreshToken?.takeIf { it.isNotBlank() }
                            ?: tokenManager.getRefreshToken()?.takeIf { it.isNotBlank() }

                        if (currentRefreshToken.isNullOrBlank()) {
                            JukoLogger.d("AuthAPI", "No refresh token available. Clearing session.")
                            tokenManager.clear()
                            com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                            return@refreshTokens null
                        }

                        try {
                            JukoLogger.d("AuthAPI", "--> Attempting token refresh via /v1/users/token/refresh/")
                            val refreshResponse = client.post("${AppConfig.baseUrl}/v1/users/token/refresh/") {
                                contentType(ContentType.Application.Json)
                                header("Product", "ride_sharing")
                                header("X-Product", "ride_sharing")
                                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                                setBody(com.juko.app.core.network.dto.TokenRefreshRequestDto(refreshToken = currentRefreshToken))
                            }

                            val statusCode = refreshResponse.status.value
                            val responseText = refreshResponse.bodyAsText()
                            JukoLogger.response("AuthAPI", statusCode, responseText)

                            if (refreshResponse.status.isSuccess()) {
                                val refreshData = try {
                                    json.decodeFromString<com.juko.app.core.network.dto.TokenRefreshResponseDto>(responseText)
                                } catch (e: Exception) {
                                    JukoLogger.w("AuthAPI", "Token refresh response deserialization warning: ${e.message}")
                                    null
                                }
                                val tokenData = refreshData?.data
                                if (tokenData != null && tokenData.accessToken.isNotBlank()) {
                                    val newAccess = tokenData.accessToken
                                    val newRefresh = tokenData.refreshToken.ifBlank { currentRefreshToken }

                                    tokenManager.saveAccessToken(newAccess)
                                    tokenManager.saveRefreshToken(newRefresh)
                                    JukoLogger.d("AuthAPI", "Token refresh successful; updated local tokens.")
                                    return@refreshTokens BearerTokens(newAccess, newRefresh)
                                }
                            }
                            val errorMsg = try {
                                val errDto = json.decodeFromString<com.juko.app.core.network.dto.TokenRefreshResponseDto>(responseText)
                                com.juko.app.core.network.dto.formatErrorElement(errDto.errors)
                            } catch (_: Throwable) {
                                null
                            }
                            val disposition = classifyTokenRefreshResponse(statusCode, responseText)
                            if (disposition == TokenRefreshFailureDisposition.DEFINITIVE_REJECTION) {
                                JukoLogger.d("AuthAPI", "Token refresh rejected with status $statusCode (error=${errorMsg ?: "none"}). Clearing session.")
                                tokenManager.clear()
                                com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                            } else {
                                JukoLogger.w("AuthAPI", "Token refresh transient failure with status $statusCode (error=${errorMsg ?: "none"}). Retaining session credentials.")
                            }
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            val disposition = classifyTokenRefreshThrowable(e)
                            if (disposition == TokenRefreshFailureDisposition.DEFINITIVE_REJECTION) {
                                JukoLogger.e("AuthAPI", "Token refresh definitive rejection exception", e)
                                tokenManager.clear()
                                com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                            } else {
                                JukoLogger.w("AuthAPI", "Token refresh transient network/timeout exception (${e.message}). Retaining session credentials.")
                            }
                            null
                        }
                    }
                    sendWithoutRequest { request ->
                        val backendHost = try {
                            Url(AppConfig.baseUrl).host
                        } catch (_: Throwable) {
                            ""
                        }
                        val isBackendRequest = request.url.host.equals(backendHost, ignoreCase = true)
                        val path = request.url.encodedPath
                        isBackendRequest &&
                        !path.contains("/users/login") &&
                        !path.contains("/users/register") &&
                        !path.contains("/users/otp") &&
                        !path.contains("/users/forgot-password") &&
                        !path.contains("/users/reset-password") &&
                        !path.contains("/auth/") &&
                        !path.contains("/token/refresh")
                    }
                }
            }
        }

        defaultRequest {
            contentType(ContentType.Application.Json)
            header("X-Product", "ride_sharing")
            header("Product", "ride_sharing")
        }
    }
}
