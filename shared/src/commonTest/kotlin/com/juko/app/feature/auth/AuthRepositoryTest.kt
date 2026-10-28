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
            assertEquals("/v1/users/login/", request.url.encodedPath)
            respond(
                content = """
                    {
                        "data": {
                            "user": {
                                "id": 999,
                                "uuid": "usr_999",
                                "name": "Alex User",
                                "email": "alex@juko.app",
                                "phone_number": "+919876543210",
                                "profile_image": null,
                                "is_email_verified": true,
                                "is_active": true
                            },
                            "tokens": {
                                "access": "mock_jwt_access_123",
                                "refresh": "mock_jwt_refresh_456"
                            }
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
                content = """{"errors": "Invalid email or password", "data": null}""",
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
    fun signupSuccessReturnsUser() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/register/", request.url.encodedPath)
            respond(
                content = """
                    {
                        "data": {
                            "id": 100,
                            "uuid": "usr_signup_1",
                            "name": "New Driver",
                            "email": "driver@juko.app",
                            "phone_number": "+919123456780",
                            "is_email_verified": false
                        },
                        "tokens": null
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
        val user = result.getOrNull()
        assertNotNull(user)
        assertEquals("usr_signup_1", user.id)
        assertEquals("New Driver", user.name)
        assertEquals("driver@juko.app", user.email)
        assertFalse(AuthStateManager.isLoggedIn.value)
    }

    @Test
    fun verifyOtpSuccessUpdatesState() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/otp/verify/", request.url.encodedPath)
            respond(
                content = """
                    {
                        "data": {
                            "user": {
                                "id": 78,
                                "uuid": "usr_verified",
                                "name": "Verified User",
                                "email": "verified@juko.app",
                                "is_email_verified": true
                            },
                            "tokens": {
                                "access": "verified_token_789",
                                "refresh": "verified_refresh_000"
                            }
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
        val result = repository.verifyOtp("verified@juko.app", "1234", purpose = 2, type = 1)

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

    @Test
    fun forgotPasswordSuccessReturnsSuccessOn204() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/forgot-password/", request.url.encodedPath)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            respond(
                content = "",
                status = HttpStatusCode.NoContent,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.forgotPassword("user@example.com")

        assertTrue(result.isSuccess)
    }

    @Test
    fun forgotPasswordFailureReturnsDescriptiveError() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """{"errors": {"email": ["User with this email does not exist."]}, "data": null}""",
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.forgotPassword("nonexistent@juko.app")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("User with this email does not exist") == true)
    }

    @Test
    fun resetPasswordSuccessReturnsSuccessOn204() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/reset-password/", request.url.encodedPath)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            respond(
                content = "",
                status = HttpStatusCode.NoContent,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.resetPassword("user@example.com", "NewPassword123!", "NewPassword123!")

        assertTrue(result.isSuccess)
    }

    @Test
    fun resetPasswordFailureReturnsDescriptiveError() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """{"errors": "Passwords do not match.", "data": null}""",
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.resetPassword("user@example.com", "Pass1", "Pass2")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Passwords do not match") == true)
    }

    @Test
    fun changePasswordSuccessReturnsSuccessOn200() = runTest {
        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/change-password/", request.url.encodedPath)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            respond(
                content = """{"data": "Password changed successfully.", "errors": null}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.changePassword("CurrentPass123!", "NewSecret123!", "NewSecret123!")

        assertTrue(result.isSuccess)
    }

    @Test
    fun changePasswordFailureReturnsDescriptiveError() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """{"errors": "Invalid current password.", "data": null}""",
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = AuthRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.changePassword("WrongPass123!", "NewSecret123!", "NewSecret123!")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Invalid current password") == true)
    }
}

