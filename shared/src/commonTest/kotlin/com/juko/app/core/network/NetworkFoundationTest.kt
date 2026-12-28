package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable
private data class TestDto(
    val id: String,
    val title: String,
    val count: Int = 0
)

class NetworkFoundationTest {

    @Test
    fun testJsonSerializationAndDeserializationWithUnknownKeys() {
        val json = createJson()

        // 1. Serialization
        val item = TestDto("item_1", "Test Title", 42)
        val encoded = json.encodeToString(item)
        assertTrue(encoded.contains("item_1"))
        assertTrue(encoded.contains("Test Title"))

        // 2. Deserialization with extra unknown keys ignored
        val jsonStringWithExtra = """{"id":"item_2","title":"Another Title","count":10,"unknown_field":"ignored_value"}"""
        val decoded = json.decodeFromString<TestDto>(jsonStringWithExtra)
        assertEquals("item_2", decoded.id)
        assertEquals("Another Title", decoded.title)
        assertEquals(10, decoded.count)
    }

    @Test
    fun testNetworkResultMapping() {
        val success: NetworkResult<Int> = NetworkResult.Success(100)
        val mapped = success.map { it * 2 }
        assertEquals(200, mapped.getOrNull())

        val error: NetworkResult<Int> = NetworkResult.Error.Http(404, "Not Found")
        var errorCaught = false
        error.onError {
            if (it is NetworkResult.Error.Http) {
                assertEquals(404, it.code)
                errorCaught = true
            }
        }
        assertTrue(errorCaught)
    }

    @Test
    fun testAppConfigEnvironmentSwitching() {
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
        assertEquals("https://dev.juko.co.in", AppConfig.baseUrl)

        AppConfig.environment = AppEnvironment.STAGING
        assertEquals("https://dev.juko.co.in", AppConfig.baseUrl)

        AppConfig.environment = AppEnvironment.PROD
        assertEquals("https://dev.juko.co.in", AppConfig.baseUrl)

        AppConfig.customBaseUrl = "http://10.0.2.2:8080"
        assertEquals("http://10.0.2.2:8080", AppConfig.baseUrl)

        // Reset
        AppConfig.customBaseUrl = null
        AppConfig.environment = AppEnvironment.DEV
    }

    @Test
    fun testCoordinateDecimalLimitMax7() {
        fun formatCoordinate(value: Double): String {
            val rounded = kotlin.math.round(value * 10_000_000.0) / 10_000_000.0
            val str = rounded.toString()
            val dotIndex = str.indexOf('.')
            return if (dotIndex != -1 && str.length > dotIndex + 8) {
                str.substring(0, dotIndex + 8)
            } else {
                str
            }
        }

        // Test the exact failing coordinate from log
        val formattedLong = formatCoordinate(77.10249019999999)
        val dotIdx = formattedLong.indexOf('.')
        val decimalsCount = if (dotIdx != -1) formattedLong.length - dotIdx - 1 else 0
        val totalDigits = formattedLong.filter { it.isDigit() }.length

        assertTrue(decimalsCount <= 7, "Decimals must be <= 7, got $decimalsCount")
        assertTrue(totalDigits <= 10, "Total digits must be <= 10, got $totalDigits")
        assertEquals("77.1024902", formattedLong)

        // Test random high-precision coordinate
        val formattedHigh = formatCoordinate(28.123456789012345)
        val dotIdx2 = formattedHigh.indexOf('.')
        val decimalsCount2 = if (dotIdx2 != -1) formattedHigh.length - dotIdx2 - 1 else 0
        val totalDigits2 = formattedHigh.filter { it.isDigit() }.length
        assertTrue(decimalsCount2 <= 7, "Decimals must be <= 7, got $decimalsCount2")
        assertTrue(totalDigits2 <= 10, "Total digits must be <= 10, got $totalDigits2")
    }

    @Test
    fun testClassifyTokenRefreshResponseDefinitiveRejection() {
        // 401 Unauthorized -> must logout
        val res401 = classifyTokenRefreshResponse(401, """{"detail":"Token is invalid or expired","code":"token_not_valid"}""")
        assertEquals(TokenRefreshFailureDisposition.DEFINITIVE_REJECTION, res401)

        // 400 Bad Request -> must logout
        val res400 = classifyTokenRefreshResponse(400, """{"errors":"Invalid refresh token"}""")
        assertEquals(TokenRefreshFailureDisposition.DEFINITIVE_REJECTION, res400)

        // 403 Forbidden -> must logout
        val res403 = classifyTokenRefreshResponse(403, """{"detail":"Account disabled"}""")
        assertEquals(TokenRefreshFailureDisposition.DEFINITIVE_REJECTION, res403)

        // Explicit token_not_valid on another status code
        val resCustom = classifyTokenRefreshResponse(422, """{"code":"token_not_valid"}""")
        assertEquals(TokenRefreshFailureDisposition.DEFINITIVE_REJECTION, resCustom)
    }

    @Test
    fun testClassifyTokenRefreshResponseTransientFailure() {
        // 500 Internal Server Error -> do NOT logout
        val res500 = classifyTokenRefreshResponse(500, """{"error":"Internal Server Error"}""")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, res500)

        // 502 Bad Gateway -> do NOT logout
        val res502 = classifyTokenRefreshResponse(502, "Bad Gateway")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, res502)

        // 503 Service Unavailable -> do NOT logout
        val res503 = classifyTokenRefreshResponse(503, "Service Unavailable")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, res503)

        // 429 Too Many Requests -> do NOT logout
        val res429 = classifyTokenRefreshResponse(429, """{"detail":"Rate limit exceeded"}""")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, res429)

        // 408 Request Timeout -> do NOT logout
        val res408 = classifyTokenRefreshResponse(408, "Request Timeout")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, res408)
    }

    @Test
    fun testClassifyTokenRefreshThrowableTransient() {
        val timeoutEx = Exception("Connection timed out")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, classifyTokenRefreshThrowable(timeoutEx))

        val parseEx = kotlinx.serialization.SerializationException("Unexpected JSON token")
        assertEquals(TokenRefreshFailureDisposition.TRANSIENT_FAILURE, classifyTokenRefreshThrowable(parseEx))
    }
}
