package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.TokenManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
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
                    header.equals("Proxy-Authorization", ignoreCase = true) ||
                    header.equals("X-Goog-Api-Key", ignoreCase = true) ||
                    header.contains("auth", ignoreCase = true) ||
                    header.contains("token", ignoreCase = true) ||
                    header.contains("key", ignoreCase = true) ||
                    header.contains("secret", ignoreCase = true) ||
                    header.contains("cookie", ignoreCase = true) ||
                    header.contains("credential", ignoreCase = true) ||
                    header.contains("session", ignoreCase = true) ||
                    header.contains("password", ignoreCase = true)
                }
            }
        }

        configureAuthPlugin(tokenManager, json)

        defaultRequest {
            contentType(ContentType.Application.Json)
            header("X-Product", "ride_sharing")
            header("Product", "ride_sharing")
        }
    }
}
