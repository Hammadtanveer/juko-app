package com.juko.app.feature.auth

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.InMemoryTokenManager
import com.juko.app.core.network.createJson
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.auth.data.repository.AuthRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LoginDeviceTokenTest {
    private val json = createJson()
    private val success = """{"data":{"user":{"id":1,"name":"User","email":"user@example.com","is_email_verified":true},"tokens":{"access_token":"access","refresh_token":"refresh"}}}"""

    @Test
    fun loginSendsTheCurrentFcmTokenAsDeviceIdWithoutChangingCredentials() = runTest {
        val requests = mutableListOf<String>()
        val client = HttpClient(MockEngine { request ->
            assertEquals("/v1/users/login/", request.url.encodedPath)
            assertEquals("ride_sharing", request.headers["Product"])
            requests += (request.body as TextContent).text
            respond(success, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(json) } }
        var token = "fcm_first"
        val repository = AuthRepositoryImpl(client, InMemoryTokenManager(), deviceTokenProvider = { token })
        try {
            assertTrue(repository.login(" user@example.com ", "password").isSuccess)
            token = "fcm_rotated"
            assertTrue(repository.login("user@example.com", "password").isSuccess)
            val first = json.parseToJsonElement(requests[0]).jsonObject
            val second = json.parseToJsonElement(requests[1]).jsonObject
            assertEquals("user@example.com", first["email"]?.jsonPrimitive?.content)
            assertEquals("password", first["password"]?.jsonPrimitive?.content)
            assertEquals("fcm_first", first["device_id"]?.jsonPrimitive?.content)
            assertEquals("fcm_first", first["fcm_token"]?.jsonPrimitive?.content)
            assertEquals("fcm_rotated", second["device_id"]?.jsonPrimitive?.content)
            assertEquals("fcm_rotated", second["fcm_token"]?.jsonPrimitive?.content)
        } finally {
            AuthStateManager.clearSessionAsync()
            client.close()
        }
    }

    @Test
    fun missingOrBlankFcmTokenSendsFallbackDeviceIdAndFcmToken() = runTest {
        val bodies = mutableListOf<String>()
        val client = HttpClient(MockEngine { request ->
            bodies += (request.body as TextContent).text
            respond(success, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(json) } }
        var token: String? = null
        val repository = AuthRepositoryImpl(client, InMemoryTokenManager(), deviceTokenProvider = { token })
        try {
            assertTrue(repository.login("user@example.com", "password").isSuccess)
            token = "   "
            assertTrue(repository.login("user@example.com", "password").isSuccess)
            bodies.forEach { body ->
                val obj = json.parseToJsonElement(body).jsonObject
                assertEquals(AuthRepositoryImpl.FALLBACK_DEVICE_TOKEN, obj["device_id"]?.jsonPrimitive?.content)
                assertEquals(AuthRepositoryImpl.FALLBACK_DEVICE_TOKEN, obj["fcm_token"]?.jsonPrimitive?.content)
            }
        } finally {
            AuthStateManager.clearSessionAsync()
            client.close()
        }
    }

    @Test
    fun defaultRepositoryReadsThePlatformTokenProvider() = runTest {
        var body = ""
        val previousProvider = AppConfig.deviceTokenProvider
        val client = HttpClient(MockEngine { request ->
            body = (request.body as TextContent).text
            respond(success, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(json) } }
        try {
            AppConfig.deviceTokenProvider = { "platform_fcm" }
            assertTrue(AuthRepositoryImpl(client, InMemoryTokenManager()).login("user@example.com", "password").isSuccess)
            val obj = json.parseToJsonElement(body).jsonObject
            assertEquals("platform_fcm", obj["device_id"]?.jsonPrimitive?.content)
            assertEquals("platform_fcm", obj["fcm_token"]?.jsonPrimitive?.content)
        } finally {
            AppConfig.deviceTokenProvider = previousProvider
            AuthStateManager.clearSessionAsync()
            client.close()
        }
    }

    @Test
    fun signupSendsFcmTokenAndDeviceId() = runTest {
        var capturedBody = ""
        val signupSuccess = """{"data":{"id":10,"name":"New User","email":"new@example.com","phone_number":"+919876543210","is_email_verified":false}}"""
        val client = HttpClient(MockEngine { request ->
            assertEquals("/v1/users/register/", request.url.encodedPath)
            capturedBody = (request.body as TextContent).text
            respond(signupSuccess, HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(json) } }
        val repository = AuthRepositoryImpl(client, InMemoryTokenManager(), deviceTokenProvider = { "signup_fcm_123" })
        try {
            assertTrue(repository.signup("New User", "new@example.com", "9876543210", "Pass@123", "Pass@123").isSuccess)
            val obj = json.parseToJsonElement(capturedBody).jsonObject
            assertEquals("signup_fcm_123", obj["device_id"]?.jsonPrimitive?.content)
            assertEquals("signup_fcm_123", obj["fcm_token"]?.jsonPrimitive?.content)
        } finally {
            AuthStateManager.clearSessionAsync()
            client.close()
        }
    }

    @Test
    fun signupWithMissingOrBlankFcmTokenSendsFallbackInJsonAndMultipart() = runTest {
        val capturedPayloads = mutableListOf<String>()
        val signupSuccess = """{"data":{"id":10,"name":"New User","email":"new@example.com","phone_number":"+919876543210","is_email_verified":false}}"""
        val client = HttpClient(MockEngine { request ->
            assertEquals("/v1/users/register/", request.url.encodedPath)
            capturedPayloads += request.body.toByteArray().decodeToString()
            respond(signupSuccess, HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(json) } }
        var token: String? = null
        val repository = AuthRepositoryImpl(client, InMemoryTokenManager(), deviceTokenProvider = { token })
        try {
            // 1. JSON signup with null token
            assertTrue(repository.signup("New User", "new@example.com", "9876543210", "Pass@123", "Pass@123").isSuccess)
            val jsonObj = json.parseToJsonElement(capturedPayloads[0]).jsonObject
            assertEquals(AuthRepositoryImpl.FALLBACK_DEVICE_TOKEN, jsonObj["device_id"]?.jsonPrimitive?.content)
            assertEquals(AuthRepositoryImpl.FALLBACK_DEVICE_TOKEN, jsonObj["fcm_token"]?.jsonPrimitive?.content)

            // 2. Multipart signup with blank token
            token = "   "
            val image = ProfileImageData(byteArrayOf(1, 2, 3), "avatar.jpg", "image/jpeg")
            assertTrue(repository.signup("New User", "new@example.com", "9876543210", "Pass@123", "Pass@123", image).isSuccess)
            val multipartPayload = capturedPayloads[1]
            assertTrue(
                multipartPayload.contains("name=device_id") || multipartPayload.contains("name=\"device_id\""),
                "Expected device_id part in multipart payload: $multipartPayload"
            )
            assertTrue(
                multipartPayload.contains("name=fcm_token") || multipartPayload.contains("name=\"fcm_token\""),
                "Expected fcm_token part in multipart payload: $multipartPayload"
            )
            assertTrue(
                multipartPayload.contains(AuthRepositoryImpl.FALLBACK_DEVICE_TOKEN),
                "Expected fallback token in multipart payload: $multipartPayload"
            )
        } finally {
            AuthStateManager.clearSessionAsync()
            client.close()
        }
    }
}
