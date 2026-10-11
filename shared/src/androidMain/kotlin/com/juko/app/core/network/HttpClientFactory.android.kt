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
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.ContentType
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import com.juko.app.core.util.JukoLogger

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

        if (AppConfig.environment != AppEnvironment.PROD) {
            install(Logging) {
                logger = object : Logger {
                    override fun log(message: String) {
                        JukoLogger.d("HTTP", message)
                    }
                }
                level = LogLevel.INFO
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
                        // Backend does not provide a token refresh endpoint.
                        // On 401 Unauthorized, invalidate local tokens and session.
                        tokenManager.clear()
                        com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                        null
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
