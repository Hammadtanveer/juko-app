package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.TokenManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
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
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

actual fun createPlatformHttpClient(
    json: Json,
    tokenManager: TokenManager?
): HttpClient {
    return HttpClient(Darwin) {
        engine {
            configureRequest {
                setAllowsCellularAccess(true)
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
                        println("[HTTP] $message")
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
                    sendWithoutRequest { request ->
                        val host = request.url.host
                        val isThirdParty = host.contains("googleapis.com") || host.contains("google.com")
                        val path = request.url.encodedPath
                        !isThirdParty &&
                        !path.contains("/auth/login") &&
                        !path.contains("/auth/signup") &&
                        !path.contains("/auth/otp") &&
                        !path.contains("/auth/password")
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
