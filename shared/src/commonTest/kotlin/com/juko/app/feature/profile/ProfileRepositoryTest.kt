package com.juko.app.feature.profile

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.InMemoryTokenManager
import com.juko.app.core.network.createJson
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.profile.data.repository.ProfileRepositoryImpl
import com.juko.app.feature.profile.domain.DriverProfileManager
import com.juko.app.feature.profile.presentation.VehicleItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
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

class ProfileRepositoryTest {

    private lateinit var tokenManager: InMemoryTokenManager
    private val json = createJson()

    @BeforeTest
    fun setup() {
        tokenManager = InMemoryTokenManager()
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
    }

    @Test
    fun getProfileSuccessSyncsDriverProfileManager() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")
        tokenManager.saveRefreshToken("test_refresh_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/retrieve/", request.url.encodedPath)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])

            respond(
                content = """
                    {
                      "data": {
                        "id": 101,
                        "name": "Jane Doe",
                        "email": "jane@example.com",
                        "phone_number": "+919876543210",
                        "is_active": true,
                        "profile_image": "https://example.com/avatar.jpg",
                        "date_created": "2026-09-21T09:49:27.440Z",
                        "driver_detail": {
                          "id": 55,
                          "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                          "driving_license_number": "DL-12345-67890",
                          "driving_license_front_image": "https://example.com/front.jpg",
                          "driving_license_back_image": "https://example.com/back.jpg",
                          "is_verified": true,
                          "avg_rating": "4.9",
                          "total_completed_rides": 42,
                          "driver": 101
                        },
                        "driver_vehicles": [
                          {
                            "id": 12,
                            "uuid": "veh-uuid-123",
                            "plate_number": "MH12AB1234",
                            "seats_capacity": 4,
                            "name": "Honda City",
                            "has_roof_rack": false,
                            "driver": 101
                          }
                        ]
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.getProfile()

        assertTrue(result.isSuccess)
        val profile = result.getOrNull()
        assertNotNull(profile)
        assertEquals(101, profile.id)
        assertEquals("Jane Doe", profile.name)
        assertEquals("jane@example.com", profile.email)
        assertEquals("+919876543210", profile.phoneNumber)
        assertEquals("4.9", profile.driverDetail?.avgRating)
        assertEquals(42, profile.driverDetail?.totalCompletedRides)
        assertEquals(1, profile.driverVehicles.size)
        assertEquals("MH12AB1234", profile.driverVehicles.first().plateNumber)

        // Verify DriverProfileManager sync
        assertTrue(DriverProfileManager.isDriver)
        assertTrue(DriverProfileManager.isVerified)
        assertEquals("Jane Doe", DriverProfileManager.fullName)
        assertEquals("jane@example.com", DriverProfileManager.email)
        assertEquals("9876543210", DriverProfileManager.phoneNumber)
        assertEquals("https://example.com/front.jpg", DriverProfileManager.frontLicenceUri)
        assertEquals("https://example.com/back.jpg", DriverProfileManager.backLicenceUri)
        assertEquals(1, DriverProfileManager.vehicles.size)
        assertEquals("MH12AB1234", DriverProfileManager.vehicles.first().plateNumber)
    }

    @Test
    fun getProfileUnauthorizedReturnsFailure() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """{"errors": "Authentication credentials were not provided."}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.getProfile()

        assertTrue(result.isFailure)
        assertEquals("Authentication credentials were not provided.", result.exceptionOrNull()?.message)
    }

    @Test
    fun getProfileWithNullDriverDetailsSucceeds() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "data": {
                        "id": 202,
                        "name": "Passenger User",
                        "email": "passenger@example.com",
                        "phone_number": null,
                        "is_active": true,
                        "profile_image": null,
                        "date_created": "2026-09-20T10:00:00Z",
                        "driver_detail": null,
                        "driver_vehicles": []
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.getProfile()

        assertTrue(result.isSuccess)
        val profile = result.getOrNull()
        assertNotNull(profile)
        assertEquals("Passenger User", profile.name)
        assertEquals(null, profile.driverDetail)
        assertTrue(profile.driverVehicles.isEmpty())

        // Verify DriverProfileManager sync for passenger
        assertFalse(DriverProfileManager.isDriver)
        assertFalse(DriverProfileManager.isVerified)
        assertEquals(null, DriverProfileManager.frontLicenceUri)
        assertEquals(null, DriverProfileManager.backLicenceUri)
        assertTrue(DriverProfileManager.vehicles.isEmpty())
    }

    @Test
    fun updateProfileJsonSuccessUpdatesDriverProfileManagerAndState() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/update/", request.url.encodedPath)
            assertEquals("PUT", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])

            respond(
                content = """
                    {
                      "data": {
                        "id": 101,
                        "last_login": "2026-09-22T06:42:22.588Z",
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "name": "Jane Updated",
                        "email": "jane@example.com",
                        "phone_number": "+919988776655",
                        "dob": "1995-05-15",
                        "gender": 1,
                        "profile_image": null,
                        "is_email_verified": true,
                        "is_phone_number_verified": true,
                        "is_active": true
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.updateProfile(
            name = "Jane Updated",
            phoneNumber = "+919988776655",
            dob = "1995-05-15",
            gender = 1,
            profileImage = null
        )

        assertTrue(result.isSuccess)
        val updated = result.getOrNull()
        assertNotNull(updated)
        assertEquals("Jane Updated", updated.name)
        assertEquals("+919988776655", updated.phoneNumber)

        // Verify DriverProfileManager sync
        assertEquals("Jane Updated", DriverProfileManager.fullName)
        assertEquals("9988776655", DriverProfileManager.phoneNumber)
        assertTrue(DriverProfileManager.isPhoneVerified)
    }

    @Test
    fun updateProfileMultipartImageSuccessUpdatesDriverProfileManagerAndState() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/users/update/", request.url.encodedPath)
            assertEquals("PUT", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            val isMultipart = request.body.contentType?.match(ContentType.MultiPart.FormData) == true ||
                request.headers[HttpHeaders.ContentType]?.contains("multipart/form-data") == true
            assertTrue(isMultipart)

            respond(
                content = """
                    {
                      "data": {
                        "id": 101,
                        "last_login": "2026-09-22T06:42:22.588Z",
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "name": "Jane With Image",
                        "email": "jane@example.com",
                        "phone_number": "+919988776655",
                        "dob": "1995-05-15",
                        "gender": 1,
                        "profile_image": "https://example.com/uploaded_avatar.jpg",
                        "is_email_verified": true,
                        "is_phone_number_verified": true,
                        "is_active": true
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.updateProfile(
            name = "Jane With Image",
            phoneNumber = "+919988776655",
            dob = "1995-05-15",
            gender = 1,
            profileImage = com.juko.app.core.util.ProfileImageData(
                bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()),
                mimeType = "image/jpeg",
                fileName = "profile.jpg"
            )
        )

        assertTrue(result.isSuccess)
        val updated = result.getOrNull()
        assertNotNull(updated)
        assertEquals("Jane With Image", updated.name)
        assertEquals("https://example.com/uploaded_avatar.jpg", updated.profileImage)

        // Verify DriverProfileManager sync
        assertEquals("Jane With Image", DriverProfileManager.fullName)
        assertEquals("https://example.com/uploaded_avatar.jpg", DriverProfileManager.profileImage)
    }

    @Test
    fun updateProfileValidationErrorReturnsFailure() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "errors": {
                        "phone_number": ["Enter a valid phone number."]
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.updateProfile(
            name = "Invalid Phone User",
            phoneNumber = "123"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("phone_number: Enter a valid phone number.") == true)
    }

    @Test
    fun deleteAccountSuccessClearsStateAndTokens() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")
        DriverProfileManager.fullName = "Active User"
        DriverProfileManager.email = "active@example.com"

        val mockEngine = MockEngine { request ->
            assertEquals(HttpMethod.Delete, request.method)
            assertEquals("/v1/users/delete/", request.url.encodedPath)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])

            respond(
                content = "",
                status = HttpStatusCode.NoContent
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.deleteAccount()

        assertTrue(result.isSuccess)
        assertEquals("", DriverProfileManager.fullName)
        assertEquals("", DriverProfileManager.email)
        assertEquals(null, tokenManager.getAccessToken())
    }

    @Test
    fun deleteAccountUnauthorizedReturnsFailure() = runTest {
        tokenManager.saveAccessToken("expired_token")

        val mockEngine = MockEngine {
            respond(
                content = """{"detail": "Authentication credentials were not provided."}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.deleteAccount()

        assertTrue(result.isFailure)
        assertEquals("Authentication credentials were not provided.", result.exceptionOrNull()?.message)
    }

    @Test
    fun createDriverDetailsMultipartSuccessSyncsDriverProfileManager() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/drivers/driver-details/create/", request.url.encodedPath)
            assertEquals("POST", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])
            val isMultipart = request.body.contentType?.match(ContentType.MultiPart.FormData) == true ||
                request.headers[HttpHeaders.ContentType]?.contains("multipart/form-data") == true
            assertTrue(isMultipart)

            respond(
                content = """
                    {
                      "data": {
                        "id": 1,
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "driving_license_number": "DL-99887766",
                        "driving_license_front_image": "https://example.com/front.jpg",
                        "driving_license_back_image": "https://example.com/back.jpg",
                        "is_verified": true,
                        "avg_rating": "5.0",
                        "total_completed_rides": 10,
                        "driver": 101
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.createDriverDetails(
            drivingLicenseNumber = "DL-99887766",
            frontImage = com.juko.app.core.util.ProfileImageData(
                bytes = byteArrayOf(1, 2, 3),
                mimeType = "image/jpeg",
                fileName = "front.jpg"
            ),
            backImage = com.juko.app.core.util.ProfileImageData(
                bytes = byteArrayOf(4, 5, 6),
                mimeType = "image/jpeg",
                fileName = "back.jpg"
            )
        )

        assertTrue(result.isSuccess)
        val data = result.getOrNull()
        assertNotNull(data)
        assertEquals("DL-99887766", data.drivingLicenseNumber)

        // Verify DriverProfileManager sync
        assertTrue(DriverProfileManager.isDriver)
        assertEquals("DL-99887766", DriverProfileManager.drivingLicenseNumber)
        assertEquals("https://example.com/front.jpg", DriverProfileManager.frontLicenceUri)
        assertEquals("https://example.com/back.jpg", DriverProfileManager.backLicenceUri)
        assertTrue(DriverProfileManager.isVerified)
        assertEquals("5.0", DriverProfileManager.avgRating)
        assertEquals(10, DriverProfileManager.totalCompletedRides)
    }

    @Test
    fun createDriverDetailsJsonSuccess() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/drivers/driver-details/create/", request.url.encodedPath)
            assertEquals("POST", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])
            assertEquals("application/json", request.body.contentType?.toString()?.substringBefore(";"))

            respond(
                content = """
                    {
                      "data": {
                        "id": 2,
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa7",
                        "driving_license_number": "DL-11223344",
                        "driving_license_front_image": "https://example.com/front_uri.jpg",
                        "driving_license_back_image": "https://example.com/back_uri.jpg",
                        "is_verified": false,
                        "avg_rating": "5.0",
                        "total_completed_rides": 0,
                        "driver": 101
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.createDriverDetails(
            drivingLicenseNumber = "DL-11223344",
            frontImage = null,
            backImage = null,
            frontImageUri = "https://example.com/front_uri.jpg",
            backImageUri = "https://example.com/back_uri.jpg"
        )

        assertTrue(result.isSuccess)
        val data = result.getOrNull()
        assertNotNull(data)
        assertEquals("DL-11223344", data.drivingLicenseNumber)
        assertFalse(DriverProfileManager.isVerified)
    }

    @Test
    fun createDriverDetailsErrorReturnsFailure() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "errors": {
                        "driving_license_number": ["This field may not be blank."]
                      },
                      "data": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.createDriverDetails(
            drivingLicenseNumber = "",
            frontImage = null,
            backImage = null
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("driving_license_number: This field may not be blank.") == true)
    }

    @Test
    fun updateDriverDetailsMultipartSuccessSyncsDriverProfileManager() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/drivers/driver-details/update/42/", request.url.encodedPath)
            assertEquals("PUT", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])
            val isMultipart = request.body.contentType?.match(ContentType.MultiPart.FormData) == true ||
                request.headers[HttpHeaders.ContentType]?.contains("multipart/form-data") == true
            assertTrue(isMultipart)

            respond(
                content = """
                    {
                      "data": {
                        "id": 42,
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "driving_license_number": "DL-UPDATED-99",
                        "driving_license_front_image": "https://example.com/updated_front.jpg",
                        "driving_license_back_image": "https://example.com/updated_back.jpg",
                        "is_verified": true,
                        "avg_rating": "4.8",
                        "total_completed_rides": 15,
                        "driver": 101
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.updateDriverDetails(
            id = 42,
            drivingLicenseNumber = "DL-UPDATED-99",
            frontImage = com.juko.app.core.util.ProfileImageData(
                bytes = byteArrayOf(1, 2, 3),
                mimeType = "image/jpeg",
                fileName = "front.jpg"
            ),
            backImage = com.juko.app.core.util.ProfileImageData(
                bytes = byteArrayOf(4, 5, 6),
                mimeType = "image/jpeg",
                fileName = "back.jpg"
            )
        )

        assertTrue(result.isSuccess)
        val data = result.getOrNull()
        assertNotNull(data)
        assertEquals(42, data.id)
        assertEquals("DL-UPDATED-99", data.drivingLicenseNumber)

        // Verify DriverProfileManager sync
        assertTrue(DriverProfileManager.isDriver)
        assertEquals(42, DriverProfileManager.driverDetailId)
        assertEquals("DL-UPDATED-99", DriverProfileManager.drivingLicenseNumber)
        assertEquals("https://example.com/updated_front.jpg", DriverProfileManager.frontLicenceUri)
        assertEquals("https://example.com/updated_back.jpg", DriverProfileManager.backLicenceUri)
        assertTrue(DriverProfileManager.isVerified)
        assertEquals("4.8", DriverProfileManager.avgRating)
        assertEquals(15, DriverProfileManager.totalCompletedRides)
    }

    @Test
    fun updateDriverDetailsJsonSuccess() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/drivers/driver-details/update/42/", request.url.encodedPath)
            assertEquals("PUT", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])
            assertEquals("application/json", request.body.contentType?.toString()?.substringBefore(";"))

            respond(
                content = """
                    {
                      "data": {
                        "id": 42,
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "driving_license_number": "DL-UPDATED-88",
                        "driving_license_front_image": "https://example.com/front.jpg",
                        "driving_license_back_image": "https://example.com/back.jpg",
                        "is_verified": true,
                        "avg_rating": "4.8",
                        "total_completed_rides": 15,
                        "driver": 101
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.updateDriverDetails(
            id = 42,
            drivingLicenseNumber = "DL-UPDATED-88",
            frontImage = null,
            backImage = null,
            frontImageUri = "https://example.com/front.jpg",
            backImageUri = "https://example.com/back.jpg"
        )

        assertTrue(result.isSuccess)
        val data = result.getOrNull()
        assertNotNull(data)
        assertEquals("DL-UPDATED-88", data.drivingLicenseNumber)
        assertEquals(42, DriverProfileManager.driverDetailId)
    }

    @Test
    fun updateDriverDetailsErrorReturnsFailure() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "errors": {
                        "driving_license_number": ["Ensure this field has no more than 50 characters."]
                      },
                      "data": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.updateDriverDetails(
            id = 42,
            drivingLicenseNumber = "VERY_LONG_STRING_EXCEEDING_FIFTY_CHARACTERS_LIMIT_FOR_TESTING_12345",
            frontImage = null,
            backImage = null
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("driving_license_number: Ensure this field has no more than 50 characters.") == true)
    }

    @Test
    fun createDriverVehicleSuccessSyncsVehiclesList() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")
        DriverProfileManager.vehicles = emptyList()

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/drivers/vehicle-details/create/", request.url.encodedPath)
            assertEquals("POST", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])
            assertEquals("application/json", request.body.contentType?.toString()?.substringBefore(";"))

            respond(
                content = """
                    {
                      "data": {
                        "id": 99,
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "plate_number": "KA01AB1234",
                        "seats_capacity": 4,
                        "name": "Toyota Innova",
                        "has_roof_rack": false,
                        "driver": 101
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.createDriverVehicle(
            plateNumber = "KA01AB1234",
            seatsCapacity = 4,
            name = "Toyota Innova",
            hasRoofRack = false,
            images = emptyList()
        )

        assertTrue(result.isSuccess)
        val vehicle = result.getOrNull()
        assertNotNull(vehicle)
        assertEquals("KA01AB1234", vehicle.plateNumber)
        assertEquals(4, vehicle.seatsCapacity)
        assertEquals("Toyota Innova", vehicle.name)

        // Verify sync with DriverProfileManager.vehicles
        assertEquals(1, DriverProfileManager.vehicles.size)
        assertEquals("KA01AB1234", DriverProfileManager.vehicles.first().plateNumber)
        assertEquals(4, DriverProfileManager.vehicles.first().seatingCapacity)
    }

    @Test
    fun createDriverVehicleValidationErrorReturnsFailure() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")

        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "errors": {
                        "seats_capacity": ["4 or 7 are the only valid choices."]
                      },
                      "data": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val result = repository.createDriverVehicle(
            plateNumber = "KA01AB1234",
            seatsCapacity = 5,
            name = "Toyota Innova",
            hasRoofRack = false
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("seats_capacity: 4 or 7 are the only valid choices.") == true)
    }

    @Test
    fun createDriverVehicleMultipartSuccessSyncsVehiclesList() = runTest {
        tokenManager.saveAccessToken("test_bearer_token")
        DriverProfileManager.vehicles = emptyList()

        val mockEngine = MockEngine { request ->
            assertEquals("/v1/drivers/vehicle-details/create/", request.url.encodedPath)
            assertEquals("POST", request.method.value)
            assertEquals("ride_sharing", request.headers["Product"])
            assertEquals("ride_sharing", request.headers["X-Product"])
            assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
            assertEquals("Bearer test_bearer_token", request.headers["Authorization"])
            val isMultipart = request.body.contentType?.match(ContentType.MultiPart.FormData) == true ||
                request.headers[HttpHeaders.ContentType]?.contains("multipart/form-data") == true
            assertTrue(isMultipart)

            respond(
                content = """
                    {
                      "data": {
                        "id": 99,
                        "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                        "plate_number": "KA01AB1234",
                        "seats_capacity": 4,
                        "name": "Toyota Innova",
                        "has_roof_rack": true,
                        "driver": 101
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(json) }
        }

        val repository = ProfileRepositoryImpl(client, tokenManager, AppConfig)
        val dummyImage = ProfileImageData(
            bytes = byteArrayOf(1, 2, 3),
            fileName = "car.jpg",
            mimeType = "image/jpeg"
        )
        val result = repository.createDriverVehicle(
            plateNumber = "KA01AB1234",
            seatsCapacity = 4,
            name = "Toyota Innova",
            hasRoofRack = true,
            imageFiles = listOf(dummyImage)
        )

        assertTrue(result.isSuccess)
        val vehicle = result.getOrNull()
        assertNotNull(vehicle)
        assertEquals("KA01AB1234", vehicle.plateNumber)
        assertEquals(4, vehicle.seatsCapacity)
        assertEquals("Toyota Innova", vehicle.name)

        // Verify sync with DriverProfileManager.vehicles
        assertEquals(1, DriverProfileManager.vehicles.size)
        assertEquals("KA01AB1234", DriverProfileManager.vehicles.first().plateNumber)
    }

    @Test
    fun driverProfileManagerRequiresBothFrontAndBackLicencePhotos() {
        DriverProfileManager.reset()
        DriverProfileManager.fullName = "Test Driver"
        DriverProfileManager.phoneNumber = "9876543210"
        DriverProfileManager.vehicles = listOf(
            VehicleItem(id = "1", model = "Corolla", plateNumber = "DL-01-AB-1234", seatingCapacity = 4)
        )

        // Neither licence photo present
        DriverProfileManager.frontLicenceUri = null
        DriverProfileManager.backLicenceUri = null
        var missing = DriverProfileManager.getMissingRequirements()
        assertTrue(missing.contains("Driving Licence Front Photo"))
        assertTrue(missing.contains("Driving Licence Back Photo"))
        assertFalse(DriverProfileManager.isProfileCompleteForPublishing())

        // Only front licence photo present
        DriverProfileManager.frontLicenceUri = "https://example.com/front.jpg"
        DriverProfileManager.backLicenceUri = null
        missing = DriverProfileManager.getMissingRequirements()
        assertFalse(missing.contains("Driving Licence Front Photo"))
        assertTrue(missing.contains("Driving Licence Back Photo"))
        assertFalse(DriverProfileManager.isProfileCompleteForPublishing())

        // Only back licence photo present
        DriverProfileManager.frontLicenceUri = null
        DriverProfileManager.backLicenceUri = "https://example.com/back.jpg"
        missing = DriverProfileManager.getMissingRequirements()
        assertTrue(missing.contains("Driving Licence Front Photo"))
        assertFalse(missing.contains("Driving Licence Back Photo"))
        assertFalse(DriverProfileManager.isProfileCompleteForPublishing())

        // Both front and back licence photos present
        DriverProfileManager.frontLicenceUri = "https://example.com/front.jpg"
        DriverProfileManager.backLicenceUri = "https://example.com/back.jpg"
        missing = DriverProfileManager.getMissingRequirements()
        assertTrue(missing.isEmpty())
        assertTrue(DriverProfileManager.isProfileCompleteForPublishing())
    }
}
