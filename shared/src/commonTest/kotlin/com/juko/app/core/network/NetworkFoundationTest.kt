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
        assertEquals("https://w8z21f7d-8000.inc1.devtunnels.ms", AppConfig.baseUrl)

        AppConfig.environment = AppEnvironment.PROD
        assertEquals("https://api.juko.app", AppConfig.baseUrl)

        AppConfig.customBaseUrl = "http://10.0.2.2:8080"
        assertEquals("http://10.0.2.2:8080", AppConfig.baseUrl)

        // Reset
        AppConfig.customBaseUrl = null
        AppConfig.environment = AppEnvironment.DEV
    }
}
