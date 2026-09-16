package com.juko.app.feature.auth

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.InMemoryTokenManager
import com.juko.app.core.network.createJson
import com.juko.app.feature.auth.data.repository.AuthRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AuthRepositoryTest {

    private lateinit var tokenManager: InMemoryTokenManager
    private val json = createJson()

    @BeforeTest
    fun setup() {
        tokenManager = InMemoryTokenManager()
        AuthStateManager.logout()
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
    }

    @Test
    fun loginSuccessSavesTokensAndUpdatesAuthState() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/auth/login", request.url.encodedPath)
            respond(
                content = """
                    {
                        "access_token": "mock_jwt_access_123",
                        "refresh_token": "mock_jwt_refresh_456",
                        "user": {
                            "id": "usr_999",
                            "name": "Alex User",
                            "email": "alex@juko.app",
                            "phone": "+919876543210",
                            "avatar_url": null,
                            "rating": 4.9,
                            "total_rides": 12,
                            "is_verified": true
                        }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.login("alex@juko.app", "SecurePass123")

        assertTrue(result.isSuccess)
        val user = result.getOrNull()
        assertNotNull(user)
        assertEquals("usr_999", user.id)
        assertEquals("Alex User", user.name)
        assertEquals("alex@juko.app", user.email)

        // Verify tokens stored
        assertEquals("mock_jwt_access_123", tokenManager.getAccessToken())
        assertEquals("mock_jwt_refresh_456", tokenManager.getRefreshToken())

        // Verify AuthStateManager
        assertTrue(AuthStateManager.isLoggedIn.value)
        assertEquals("Alex User", AuthStateManager.currentUserName.value)
    }

    @Test
    fun loginFailureReturnsDescriptiveError() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """{"message": "Invalid email or password"}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.login("bad@juko.app", "wrong")

        assertTrue(result.isFailure)
        assertEquals("Invalid email or password", result.exceptionOrNull()?.message)
        assertFalse(AuthStateManager.isLoggedIn.value)
    }

    @Test
    fun signupSuccessPersistsSession() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/auth/signup", request.url.encodedPath)
            respond(
                content = """
                    {
                        "token": "signup_token_abc",
                        "refresh_token": "signup_refresh_xyz",
                        "user": {
                            "id": "usr_signup_1",
                            "name": "New Driver",
                            "email": "driver@juko.app",
                            "phone": "+919123456780",
                            "is_verified": false
                        }
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.signup("New Driver", "driver@juko.app", "+919123456780", "Pass1234")

        assertTrue(result.isSuccess)
        assertEquals("signup_token_abc", tokenManager.getAccessToken())
        assertTrue(AuthStateManager.isLoggedIn.value)
    }

    @Test
    fun verifyOtpSuccessUpdatesState() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/auth/otp/verify", request.url.encodedPath)
            respond(
                content = """
                    {
                        "access_token": "verified_token_789",
                        "user": {
                            "id": "usr_verified",
                            "name": "Verified User",
                            "email": "verified@juko.app",
                            "is_verified": true
                        }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.verifyOtp("usr_verified", "1234")

        assertTrue(result.isSuccess)
        assertEquals("verified_token_789", tokenManager.getAccessToken())
        assertTrue(AuthStateManager.isLoggedIn.value)
    }

    @Test
    fun logoutClearsTokenManagerAndAuthState() = runTest {
        tokenManager.saveAccessToken("active_token")
        tokenManager.saveRefreshToken("active_refresh")
        AuthStateManager.setLoggedIn(true, name = "Active", email = "active@juko.app")

        val mockEngine = MockEngine {
            respond(
                content = """{"message": "Logged out"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.logout()

        assertTrue(result.isSuccess)
        assertEquals(null, tokenManager.getAccessToken())
        assertEquals(null, tokenManager.getRefreshToken())
        assertFalse(AuthStateManager.isLoggedIn.value)
        assertEquals(null, AuthStateManager.currentUserName.value)
    }
}
