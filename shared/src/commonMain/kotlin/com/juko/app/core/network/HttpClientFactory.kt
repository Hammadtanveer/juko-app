package com.juko.app.core.network

import com.juko.app.core.data.TokenManager
import io.ktor.client.HttpClient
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
