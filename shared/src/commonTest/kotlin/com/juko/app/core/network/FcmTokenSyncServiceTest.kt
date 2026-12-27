package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.TokenManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FcmTokenSyncServiceTest {

    private class FakeTokenManager(private var accessToken: String?) : TokenManager {
        override suspend fun saveAccessToken(token: String) { accessToken = token }
        override suspend fun getAccessToken(): String? = accessToken
        override suspend fun saveRefreshToken(token: String) {}
        override suspend fun getRefreshToken(): String? = null
        override suspend fun clear() { accessToken = null }
    }

    private fun buildClient(engine: MockEngine) = HttpClient(engine) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    @Test
    fun skipsRequestWhenUnauthenticated() = runTest {
        var called = false
        val engine = MockEngine {
            called = true
            respond("{}", HttpStatusCode.OK)
        }
        val service = FcmTokenSyncService(buildClient(engine), FakeTokenManager(null), AppConfig)

        val result = service.syncToken("fcm_abc")
        assertTrue(result.isSuccess)
        assertEquals(false, called)
    }

    @Test
    fun skipsRequestWhenTokenIsBlank() = runTest {
        var called = false
        val engine = MockEngine {
            called = true
            respond("{}", HttpStatusCode.OK)
        }
        val service = FcmTokenSyncService(buildClient(engine), FakeTokenManager("jwt_123"), AppConfig)

        val result = service.syncToken("   ")
        assertTrue(result.isSuccess)
        assertEquals(false, called)
    }

    @Test
    fun sendsPutWithHeadersAndPayloadWhenAuthenticated() = runTest {
        var capturedMethod: HttpMethod? = null
        var capturedPath: String? = null
        var capturedProduct: String? = null
        var capturedAuth: String? = null
        var capturedBody: String? = null

        val engine = MockEngine { req ->
            capturedMethod = req.method
            capturedPath = req.url.encodedPath
            capturedProduct = req.headers["Product"]
            capturedAuth = req.headers[HttpHeaders.Authorization]
            capturedBody = (req.body as? TextContent)?.text
            respond(
                content = """{"data":{"id":1,"device_id":"tok_xyz","token":"tok_xyz","date_created":"2026-12-26T00:00:00Z","date_updated":"2026-12-26T00:00:00Z"},"errors":null,"message":"ok"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }
        val service = FcmTokenSyncService(buildClient(engine), FakeTokenManager("jwt_123"), AppConfig)

        val result = service.syncToken("tok_xyz")
        assertTrue(result.isSuccess)
        assertEquals(HttpMethod.Put, capturedMethod)
        assertEquals("/v1/notifications/fcm-token/update/", capturedPath)
        assertEquals("ride_sharing", capturedProduct)
        assertEquals("Bearer jwt_123", capturedAuth)
        assertEquals("""{"device_id":"tok_xyz","fcm_token":"tok_xyz"}""", capturedBody)
    }

    @Test
    fun returnsFailureOnServerError() = runTest {
        val engine = MockEngine {
            respond("{}", HttpStatusCode.InternalServerError)
        }
        val service = FcmTokenSyncService(buildClient(engine), FakeTokenManager("jwt_123"), AppConfig)

        val result = service.syncToken("tok_xyz")
        assertTrue(result.isFailure)
        assertNull(result.getOrNull())
    }
}
