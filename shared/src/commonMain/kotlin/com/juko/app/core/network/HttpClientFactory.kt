package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.network.dto.TokenRefreshRequestDto
import com.juko.app.core.network.dto.TokenRefreshResponseDto
import com.juko.app.core.network.dto.formatErrorElement
import com.juko.app.core.util.JukoLogger
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json

/**
 * Creates the default kotlinx.serialization Json instance configured for flexible API parsing.
 */
fun createJson(): Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
    prettyPrint = false
    coerceInputValues = true
}

/**
 * Platform-specific HTTP client builder configured with platform engines
 * (OkHttp for Android, Darwin for iOS) and shared plugins (ContentNegotiation, Logging, Timeouts, Auth).
 */
expect fun createPlatformHttpClient(
    json: Json = createJson(),
    tokenManager: TokenManager? = null
): HttpClient

private val tokenRefreshMutex = Mutex()
private var cachedRefreshClient: Pair<io.ktor.client.engine.HttpClientEngine, HttpClient>? = null

internal fun getCachedRefreshClient(): HttpClient? = cachedRefreshClient?.second


private fun getOrCreateRefreshClient(engine: io.ktor.client.engine.HttpClientEngine, json: Json): HttpClient {
    val existing = cachedRefreshClient
    return if (existing != null && existing.first === engine) {
        existing.second
    } else {
        val newClient = HttpClient(engine) {
            install(ContentNegotiation) { json(json) }
        }
        cachedRefreshClient = Pair(engine, newClient)
        newClient
    }
}

/**
 * Configures centralized Ktor Bearer Authentication on an HttpClientConfig.
 * Attaches the access token to backend requests and handles automatic token refreshing.
 */
fun HttpClientConfig<*>.configureAuthPlugin(
    tokenManager: TokenManager?,
    json: Json = createJson()
) {
    if (tokenManager == null) return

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
                // If the 401 was returned by the token refresh endpoint itself, never attempt to refresh again!
                if (response.call.request.url.encodedPath.contains("/token/refresh")) {
                    JukoLogger.d("AuthAPI", "Refresh endpoint itself returned 401. Clearing session.")
                    tokenManager.clear()
                    AuthStateManager.clearSessionAsync()
                    return@refreshTokens null
                }

                val currentRefreshToken = oldTokens?.refreshToken?.takeIf { it.isNotBlank() }
                    ?: tokenManager.getRefreshToken()?.takeIf { it.isNotBlank() }

                if (currentRefreshToken.isNullOrBlank()) {
                    JukoLogger.d("AuthAPI", "No refresh token available. Clearing session.")
                    tokenManager.clear()
                    AuthStateManager.clearSessionAsync()
                    return@refreshTokens null
                }

                if (!tokenRefreshMutex.tryLock()) {
                    // Prevent recursive refresh loop (e.g. if the refresh endpoint returns 401)
                    // and prevent duplicate concurrent refresh storms.
                    val access = tokenManager.getAccessToken()
                    return@refreshTokens if (!access.isNullOrBlank()) {
                        BearerTokens(access, tokenManager.getRefreshToken() ?: "")
                    } else {
                        null
                    }
                }

                try {
                    JukoLogger.d("AuthAPI", "--> Attempting token refresh via /v1/users/token/refresh/")
                    val refreshClient = getOrCreateRefreshClient(client.engine, json)
                    val refreshResponse = refreshClient.post("${AppConfig.baseUrl}/v1/users/token/refresh/") {
                        contentType(ContentType.Application.Json)
                        header("Product", "ride_sharing")
                        header("X-Product", "ride_sharing")
                        header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                        setBody(TokenRefreshRequestDto(refreshToken = currentRefreshToken))
                    }

                    val statusCode = refreshResponse.status.value
                    val responseText = refreshResponse.bodyAsText()
                    JukoLogger.response("AuthAPI", statusCode, responseText)

                    if (refreshResponse.status.isSuccess()) {
                        val refreshData = try {
                            json.decodeFromString<TokenRefreshResponseDto>(responseText)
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
                        val errDto = json.decodeFromString<TokenRefreshResponseDto>(responseText)
                        formatErrorElement(errDto.errors)
                    } catch (_: Throwable) {
                        null
                    }
                    val disposition = classifyTokenRefreshResponse(statusCode, responseText)
                    if (disposition == TokenRefreshFailureDisposition.DEFINITIVE_REJECTION) {
                        JukoLogger.d("AuthAPI", "Token refresh rejected with status $statusCode (error=${errorMsg ?: "none"}). Clearing session.")
                        tokenManager.clear()
                        AuthStateManager.clearSessionAsync()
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
                        AuthStateManager.clearSessionAsync()
                    } else {
                        JukoLogger.w("AuthAPI", "Token refresh transient network/timeout exception (${e.message}). Retaining session credentials.")
                    }
                    null
                } finally {
                    tokenRefreshMutex.unlock()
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

/**
 * Result of classifying a token refresh failure.
 */
enum class TokenRefreshFailureDisposition {
    /**
     * Definitive credential rejection (HTTP 400, 401, 403 or explicit invalid/expired token error).
     * Must clear local credentials and trigger session logout.
     */
    DEFINITIVE_REJECTION,

    /**
     * Transient failure (HTTP 5xx, 408, 429, timeouts, network/connection/parse errors).
     * Must NOT clear credentials or log out; current request fails temporarily.
     */
    TRANSIENT_FAILURE
}

/**
 * Classifies a token refresh HTTP status code and response body to decide whether
 * the session should be invalidated or treated as a temporary failure.
 */
fun classifyTokenRefreshResponse(statusCode: Int, responseBody: String?): TokenRefreshFailureDisposition {
    return when (statusCode) {
        400, 401, 403 -> {
            TokenRefreshFailureDisposition.DEFINITIVE_REJECTION
        }
        else -> {
            // Check if response body explicitly indicates invalid/expired token even on edge status codes
            if (responseBody != null && (
                    responseBody.contains("token_not_valid", ignoreCase = true) ||
                    responseBody.contains("token is invalid or expired", ignoreCase = true) ||
                    responseBody.contains("token is blacklisted", ignoreCase = true)
                )) {
                TokenRefreshFailureDisposition.DEFINITIVE_REJECTION
            } else {
                TokenRefreshFailureDisposition.TRANSIENT_FAILURE
            }
        }
    }
}

/**
 * Classifies a throwable occurring during token refresh.
 */
fun classifyTokenRefreshThrowable(throwable: Throwable): TokenRefreshFailureDisposition {
    // CancellationException must be handled/rethrown by coroutines caller, not classified here
    return TokenRefreshFailureDisposition.TRANSIENT_FAILURE
}
