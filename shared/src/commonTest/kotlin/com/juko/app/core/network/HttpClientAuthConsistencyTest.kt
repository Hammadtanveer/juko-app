package com.juko.app.core.network

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.InMemoryTokenManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.data.repository.BookingRepositoryImpl
import com.juko.app.core.data.repository.RideRepositoryImpl
import com.juko.app.feature.inbox.data.repository.ChatRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class HttpClientAuthConsistencyTest {

    private val json = createJson()

    @BeforeTest
    fun setup() {
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
    }

    @Test
    fun authenticatedRequestsReceiveCurrentAccessTokenAutomatically() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("active_token_123")
            saveRefreshToken("refresh_token_abc")
        }
        var authorizationHeaderSent: String? = null

        val client = HttpClient(MockEngine { request ->
            authorizationHeaderSent = request.headers[HttpHeaders.Authorization]
            respond(
                content = """{"data": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val rideRepo = RideRepositoryImpl(client, AppConfig, tokenManager)
        val rides = rideRepo.getPublishedRides()

        assertEquals(0, rides.size)
        assertEquals("Bearer active_token_123", authorizationHeaderSent)
    }

    @Test
    fun loggingOutAndLoggingInWithNewUserSendsNewUserToken() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("user_1_token")
            saveRefreshToken("user_1_refresh")
        }
        val sentAuthHeaders = mutableListOf<String?>()

        val client = HttpClient(MockEngine { request ->
            sentAuthHeaders.add(request.headers[HttpHeaders.Authorization])
            respond(
                content = """{"data": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val rideRepo = RideRepositoryImpl(client, AppConfig, tokenManager)
        rideRepo.getPublishedRides()
        assertEquals("Bearer user_1_token", sentAuthHeaders.last())

        // User 1 logs out
        tokenManager.clear()

        // User 2 logs in
        tokenManager.saveAccessToken("user_2_token")
        tokenManager.saveRefreshToken("user_2_refresh")

        rideRepo.getPublishedRides()
        assertEquals("Bearer user_2_token", sentAuthHeaders.last())
    }

    @Test
    fun tokenIsRefreshedAndNewTokenUsedOnSubsequentRequests() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("expired_token_1")
            saveRefreshToken("valid_refresh_token")
        }
        var protectedCallCount = 0
        var refreshCallCount = 0
        val observedAuthHeaders = mutableListOf<String?>()

        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/rides/list/" -> {
                    protectedCallCount++
                    val auth = request.headers[HttpHeaders.Authorization]
                    observedAuthHeaders.add(auth)
                    if (auth == "Bearer expired_token_1") {
                        respond(
                            content = """{"detail": "Authentication credentials were not provided."}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"data": []}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
                "/v1/users/token/refresh/" -> {
                    refreshCallCount++
                    respond(
                        content = """
                            {
                                "data": {
                                    "access_token": "refreshed_token_2",
                                    "refresh_token": "valid_refresh_token"
                                }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val rideRepo = RideRepositoryImpl(client, AppConfig, tokenManager)

        // First call triggers 401 -> refresh -> retry with refreshed_token_2
        val ridesFirst = rideRepo.getPublishedRides()
        assertEquals(0, ridesFirst.size)
        assertEquals(1, refreshCallCount)
        assertEquals("refreshed_token_2", tokenManager.getAccessToken())
        assertEquals(2, protectedCallCount) // Initial 401 + 1 retry

        // Second call directly uses refreshed_token_2 without refreshing again
        val ridesSecond = rideRepo.getPublishedRides()
        assertEquals(0, ridesSecond.size)
        assertEquals(1, refreshCallCount) // No second refresh
        assertEquals(3, protectedCallCount)
        assertEquals("Bearer refreshed_token_2", observedAuthHeaders.last())
    }

    @Test
    fun failedRefreshEndsInControlledAuthFailureWithoutInfiniteLoop() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("expired_token_1")
            saveRefreshToken("invalid_refresh_token")
        }
        var refreshCallCount = 0
        var protectedCallCount = 0

        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/messaging/inbox/" -> {
                    protectedCallCount++
                    respond(
                        content = """{"code": "token_not_valid", "detail": "Token is invalid or expired"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                "/v1/users/token/refresh/" -> {
                    refreshCallCount++
                    respond(
                        content = """{"code": "token_not_valid", "detail": "Token is blacklisted"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val chatRepo = ChatRepositoryImpl(client, AppConfig, tokenManager)
        val result = chatRepo.getInbox()

        // Should cleanly return failure
        assertTrue(result.isFailure)
        // Refresh called at most once (no loop)
        assertEquals(1, refreshCallCount)
        // Tokens cleared on definitive rejection
        assertNull(tokenManager.getAccessToken())
        assertNull(tokenManager.getRefreshToken())
    }

    @Test
    fun unauthenticatedEndpointsDoNotReceiveAuthorizationHeaders() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("secret_access_token")
            saveRefreshToken("secret_refresh")
        }
        val sentAuthHeaders = mutableMapOf<String, String?>()

        val client = HttpClient(MockEngine { request ->
            sentAuthHeaders[request.url.encodedPath] = request.headers[HttpHeaders.Authorization]
            respond(
                content = """{"status": "ok"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        // 1. Login endpoint (unauthenticated)
        client.post("${AppConfig.baseUrl}/v1/users/login/")
        assertNull(sentAuthHeaders["/v1/users/login/"])

        // 2. Register endpoint (unauthenticated)
        client.post("${AppConfig.baseUrl}/v1/users/register/")
        assertNull(sentAuthHeaders["/v1/users/register/"])

        // 3. OTP verification endpoint (unauthenticated)
        client.post("${AppConfig.baseUrl}/v1/users/otp/verify/")
        assertNull(sentAuthHeaders["/v1/users/otp/verify/"])

        // 4. Forgot password endpoint (unauthenticated)
        client.post("${AppConfig.baseUrl}/v1/users/forgot-password/")
        assertNull(sentAuthHeaders["/v1/users/forgot-password/"])

        // 5. External URL (e.g. Google Places) must not receive backend auth token
        client.get("https://places.googleapis.com/v1/places:autocomplete")
        assertNull(sentAuthHeaders["/v1/places:autocomplete"])
    }

    @Test
    fun repositoryRequestsDoNotOverrideCentralizedAuthPluginWithStaleTokens() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("token_version_1")
            saveRefreshToken("valid_refresh")
        }
        val recordedAuthHeaders = mutableListOf<String?>()

        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/rides/bookings/customer/list/" -> {
                    val auth = request.headers[HttpHeaders.Authorization]
                    recordedAuthHeaders.add(auth)
                    if (auth == "Bearer token_version_1") {
                        respond(
                            content = """{"detail": "token_expired"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"data": []}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
                "/v1/users/token/refresh/" -> {
                    respond(
                        content = """
                            {
                                "data": {
                                    "access_token": "token_version_2",
                                    "refresh_token": "valid_refresh"
                                }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val bookingRepo = BookingRepositoryImpl(client, AppConfig, tokenManager)
        val bookings = bookingRepo.getCustomerBookings()

        assertEquals(0, bookings.size)
        // Verify that retry sent token_version_2, NOT token_version_1 again
        assertEquals("Bearer token_version_1", recordedAuthHeaders[0])
        assertEquals("Bearer token_version_2", recordedAuthHeaders[1])
        assertEquals("token_version_2", tokenManager.getAccessToken())
    }

    @Test
    fun tokenRefreshClientIsReusedAcrossMultipleRefreshCycles() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("initial_expired_token")
            saveRefreshToken("valid_refresh_token")
        }
        var refreshCallCount = 0
        var rejectRidesWith401 = true

        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/rides/list/" -> {
                    if (rejectRidesWith401) {
                        rejectRidesWith401 = false
                        respond(
                            content = """{"detail": "Token expired"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"data": []}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
                "/v1/users/token/refresh/" -> {
                    refreshCallCount++
                    respond(
                        content = """
                            {
                                "data": {
                                    "access_token": "new_access_token_$refreshCallCount",
                                    "refresh_token": "valid_refresh_token"
                                }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val rideRepo = RideRepositoryImpl(client, AppConfig, tokenManager)

        // 1st cycle triggers 401 -> refresh 1
        rideRepo.getPublishedRides()
        val firstRefreshClient = getCachedRefreshClient()
        assertTrue(firstRefreshClient != null, "A refresh client must be cached on initial token refresh")
        assertEquals(1, refreshCallCount)

        // 2nd cycle: force next request to encounter 401 -> refresh 2
        rejectRidesWith401 = true
        rideRepo.getPublishedRides()
        val secondRefreshClient = getCachedRefreshClient()
        assertEquals(2, refreshCallCount)

        // Verify the exact same HttpClient instance is reused, preventing memory allocation churn
        assertSame(firstRefreshClient, secondRefreshClient, "The refresh client must be reused across refresh cycles without re-allocation")
    }

    @Test
    fun concurrent401ResponsesTriggerSingleRefreshAndRetryBothWithNewToken() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("expired_token_1")
            saveRefreshToken("valid_refresh_token")
        }
        var refreshCallCount = 0
        val rideAuthHeaders = mutableListOf<String?>()
        val inboxAuthHeaders = mutableListOf<String?>()

        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/rides/list/" -> {
                    val auth = request.headers[HttpHeaders.Authorization]
                    rideAuthHeaders.add(auth)
                    if (auth == "Bearer expired_token_1") {
                        respond(
                            content = """{"detail": "Token expired"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"data": []}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
                "/v1/messaging/inbox/" -> {
                    val auth = request.headers[HttpHeaders.Authorization]
                    inboxAuthHeaders.add(auth)
                    if (auth == "Bearer expired_token_1") {
                        respond(
                            content = """{"detail": "Token expired"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"data": []}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
                "/v1/users/token/refresh/" -> {
                    refreshCallCount++
                    delay(50)
                    respond(
                        content = """
                            {
                                "data": {
                                    "access_token": "refreshed_token_2",
                                    "refresh_token": "valid_refresh_token"
                                }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val rideRepo = RideRepositoryImpl(client, AppConfig, tokenManager)
        val chatRepo = ChatRepositoryImpl(client, AppConfig, tokenManager)

        val (ridesResult, inboxResult) = awaitAll(
            async { runCatching { rideRepo.getPublishedRides() } },
            async { chatRepo.getInbox() }
        )

        assertTrue(ridesResult.isSuccess, "Concurrent ride request should succeed after token refresh")
        assertTrue(inboxResult.isSuccess, "Concurrent inbox request should succeed after token refresh")
        assertEquals(1, refreshCallCount, "Concurrent 401s must trigger only a single /v1/users/token/refresh/ call")
        assertEquals("refreshed_token_2", tokenManager.getAccessToken())
        assertEquals("Bearer refreshed_token_2", rideAuthHeaders.last())
        assertEquals("Bearer refreshed_token_2", inboxAuthHeaders.last())
    }

    @Test
    fun concurrent401ResponsesWithRejectedRefreshTriggerSingleRefreshAndClearSession() = runTest {
        val tokenManager = InMemoryTokenManager().apply {
            saveAccessToken("expired_token_1")
            saveRefreshToken("expired_refresh_token")
        }
        var refreshCallCount = 0

        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/rides/list/", "/v1/messaging/inbox/" -> respond(
                    content = """{"detail": "Token expired"}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/v1/users/token/refresh/" -> {
                    refreshCallCount++
                    delay(50)
                    respond(
                        content = """{"detail": "Refresh token expired"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> respond("", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
            configureAuthPlugin(tokenManager, json)
        }

        val rideRepo = RideRepositoryImpl(client, AppConfig, tokenManager)
        val chatRepo = ChatRepositoryImpl(client, AppConfig, tokenManager)

        val (ridesResponse, inboxResult) = awaitAll(
            async { client.get("${AppConfig.baseUrl}/v1/rides/list/") },
            async { chatRepo.getInbox() }
        )

        assertEquals(HttpStatusCode.Unauthorized, (ridesResponse as io.ktor.client.statement.HttpResponse).status)
        assertTrue((inboxResult as Result<*>).isFailure)
        assertEquals(1, refreshCallCount, "Concurrent 401s with definitive refresh rejection must trigger only a single refresh call")
        assertEquals(null, tokenManager.getAccessToken())
        assertEquals(null, tokenManager.getRefreshToken())
    }
}
