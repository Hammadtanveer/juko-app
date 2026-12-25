package com.juko.app.core.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.InMemoryTokenManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.data.repository.BookingRepositoryImpl
import com.juko.app.core.data.repository.RideRepositoryImpl
import com.juko.app.core.data.repository.SearchRepositoryImpl
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.network.createJson
import com.juko.app.core.network.configureAuthPlugin
import com.juko.app.feature.inbox.data.repository.ChatRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.network.dto.UpdateRideDetailInputDto
import com.juko.app.core.network.dto.UpdateRideStatusInputDto

class RepositoryIntegrationTest {

    private val json = createJson()

    @BeforeTest
    fun setup() {
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
    }

    private fun createMockHttpClient(
        tokenManager: TokenManager? = null,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData
    ): HttpClient {
        return HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) {
                json(json)
            }
            if (tokenManager != null) {
                configureAuthPlugin(tokenManager, json)
            }
        }
    }

    @Test
    fun searchRepositoryReturnsRemoteRidesWhenApiSucceeds() = runTest {
        val mockClient = createMockHttpClient { request ->
            assertEquals("/v1/rides/search/", request.url.encodedPath)
            assertEquals(HttpMethod.Post, request.method)
            respond(
                content = """
                    {
                      "data": [
                        {
                          "id": 101,
                          "driver": {
                            "id": 1,
                            "name": "Karan Sharma",
                            "email": "karan@example.com",
                            "phone_number": "+919876543210",
                            "profile_image": null
                          },
                          "vehicle": 1,
                          "source": "Delhi",
                          "destination": "Seohara",
                          "start_time": "2026-09-16T08:00:00Z",
                          "end_time": "2026-09-16T10:00:00Z",
                          "price_per_seat": "420",
                          "available_seats": 3,
                          "allow_full_vehicle": true,
                          "whole_car_price": "1600",
                          "source_point": "Delhi",
                          "destination_point": "Seohara",
                          "average_rating": "4.9",
                          "stops": []
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val repository = SearchRepositoryImpl(mockClient, AppConfig)
        val results = repository.searchRidesSync(
            origin = "Delhi",
            destination = "Seohara",
            originLat = 28.6139,
            originLng = 77.2090,
            destLat = 29.2131,
            destLng = 78.5833
        )

        assertEquals(1, results.size)
        assertEquals("101", results[0].id)
        assertEquals(420, results[0].price)
        assertEquals("Karan Sharma", results[0].driverName)
    }

    @Test
    fun searchRepositoryReturnsEmptyListWhenNetworkFails() = runTest {
        val failingClient = createMockHttpClient {
            respond(
                content = """{"error": "Internal Server Error"}""",
                status = HttpStatusCode.InternalServerError,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val repository = SearchRepositoryImpl(failingClient, AppConfig)
        val results = repository.searchRidesSync("", "")
        assertTrue(results.isEmpty(), "Must return empty list with zero dummy data when network fails")
    }

    @Test
    fun searchRepositoryReturnsEmptyListWhenServerReturnsEmptyData() = runTest {
        val emptyClient = createMockHttpClient {
            respond(
                content = """{"data": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val repository = SearchRepositoryImpl(emptyClient, AppConfig)
        val results = repository.searchRidesSync(
            origin = "Delhi",
            destination = "Seohara",
            originLat = 28.6139,
            originLng = 77.2090,
            destLat = 29.2131,
            destLng = 78.5833
        )
        assertTrue(results.isEmpty(), "Must return empty list with zero dummy data when backend has 0 matches")
    }

    @Test
    fun rideRepositoryPublishesRideAndSyncsWithLocalFlow() = runTest {
        var remotePostCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/create/") {
                remotePostCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
            }
            respond(
                content = """
                    {
                      "data": {
                        "id": 99,
                        "driver": 1,
                        "vehicle": 1,
                        "source": "Noida Sector 62",
                        "destination": "Chandigarh",
                        "start_time": "2026-10-02T08:00:00Z",
                        "end_time": "2026-10-02T10:00:00Z",
                        "price_per_seat": "550",
                        "available_seats": 3,
                        "allow_full_vehicle": false,
                        "whole_car_price": null,
                        "auto_accept_booking": false,
                        "seat_options": [],
                        "stops": [
                          {
                            "id": 1,
                            "location": "Panipat",
                            "sequence": 0,
                            "price_per_seat": 350
                          },
                          {
                            "id": 2,
                            "location": "Ambala",
                            "sequence": 1,
                            "price_per_seat": 450
                          }
                        ]
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val repository = RideRepositoryImpl(mockClient, AppConfig)
        val published = repository.publishRide(
            origin = "Noida Sector 62",
            destination = "Chandigarh",
            stops = listOf("Panipat", "Ambala"),
            totalSeats = 3,
            pricePerSeat = 550,
            originLocation = PlaceLocation("Noida Sector 62", latitude = 28.6280, longitude = 77.3649),
            destinationLocation = PlaceLocation("Chandigarh", latitude = 30.7333, longitude = 76.7794),
            pickupLocations = listOf(
                PlaceLocation("Panipat", latitude = 29.3909, longitude = 76.9635),
                PlaceLocation("Ambala", latitude = 30.3782, longitude = 76.7767)
            )
        )

        assertNotNull(published.id)
        assertEquals("99", published.id)
        assertEquals("Noida Sector 62", published.origin)
        assertEquals("Chandigarh", published.destination)
        assertEquals(3, published.totalSeats)
        assertEquals(550, published.pricePerSeat)

        // Must appear in reactive StateFlow
        val latestList = repository.publishedRides.first()
        assertTrue(latestList.any { it.id == published.id }, "Published ride must be in publishedRides flow")
        assertTrue(remotePostCalled, "Remote endpoint /v1/rides/create/ must be called")
    }

    @Test
    fun rideRepositoryRetrievesRideDetailById() = runTest {
        var remoteGetCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/105/retrieve/") {
                remoteGetCalled = true
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                respond(
                    content = """
                        {
                          "data": {
                            "id": 105,
                            "driver": 1,
                            "vehicle": 1,
                            "source": "Delhi",
                            "destination": "Dehradun",
                            "start_time": "2026-10-03T06:00:00Z",
                            "end_time": "2026-10-03T11:00:00Z",
                            "price_per_seat": "600",
                            "available_seats": 3,
                            "allow_full_vehicle": true,
                            "whole_car_price": "2400",
                            "auto_accept_booking": true,
                            "seat_options": [],
                            "stops": [
                              {
                                "id": 1,
                                "location": "Meerut",
                                "sequence": 0,
                                "price_per_seat": 250
                              }
                            ]
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val repository = RideRepositoryImpl(mockClient, AppConfig)
        val ride = repository.getRideById("105")

        assertNotNull(ride)
        assertEquals("105", ride.id)
        assertEquals("Delhi", ride.origin)
        assertEquals("Dehradun", ride.destination)
        assertEquals(3, ride.totalSeats)
        assertEquals(600, ride.pricePerSeat)
        assertTrue(remoteGetCalled, "Remote endpoint /v1/rides/105/retrieve/ must be called")
    }

    @Test
    fun rideRepositoryUpdatesRideDetail() = runTest {
        var remotePutCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/105/update/") {
                remotePutCalled = true
                assertEquals(HttpMethod.Put, request.method)
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                respond(
                    content = """
                        {
                          "data": {
                            "id": 105,
                            "driver": 1,
                            "vehicle": 1,
                            "source": "Delhi Central",
                            "destination": "Dehradun",
                            "start_time": "2026-10-03T07:00:00Z",
                            "end_time": "2026-10-03T12:00:00Z",
                            "price_per_seat": "650",
                            "available_seats": 2,
                            "allow_full_vehicle": true,
                            "whole_car_price": "2600",
                            "auto_accept_booking": true,
                            "seat_options": [],
                            "stops": []
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val fakePlaces = object : PlacesAutocompleteService by DefaultPlacesAutocompleteService() {
            override suspend fun resolveCoordinatesForPlace(query: String): Pair<Double, Double>? {
                return when (query) {
                    "Delhi Central" -> 28.6139 to 77.2090
                    "Dehradun" -> 30.3165 to 78.0322
                    else -> null
                }
            }
        }
        val repository = RideRepositoryImpl(mockClient, AppConfig, placesService = fakePlaces)
        val success = repository.updatePublishedRide(
            rideId = "105",
            origin = "Delhi Central",
            destination = "Dehradun",
            intermediateStops = emptyList(),
            totalSeats = 2,
            pricePerSeat = 650
        )

        assertTrue(success)
        assertTrue(remotePutCalled, "Remote endpoint /v1/rides/105/update/ must be called")
        val updatedRide = repository.publishedRides.first().find { it.id == "105" }
        assertNotNull(updatedRide)
        assertEquals("Delhi Central", updatedRide.origin)
        assertEquals(650, updatedRide.pricePerSeat)
    }

    @Test
    fun rideRepositoryCancelsRideUsingUpdateApi() = runTest {
        var remotePutCalled = false
        var sentStatus: Int? = null
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/105/update/") {
                remotePutCalled = true
                assertEquals(HttpMethod.Put, request.method)
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                val body = (request.body as? TextContent)?.text ?: ""
                val parsed = json.decodeFromString<UpdateRideStatusInputDto>(body)
                sentStatus = parsed.status
                respond(
                    content = """
                        {
                          "data": {
                            "id": 105,
                            "driver": 1,
                            "vehicle": 1,
                            "source": "Delhi",
                            "destination": "Dehradun",
                            "start_time": "2026-10-03T07:00:00Z",
                            "end_time": "2026-10-03T12:00:00Z",
                            "price_per_seat": "500",
                            "available_seats": 2,
                            "allow_full_vehicle": false,
                            "whole_car_price": null,
                            "auto_accept_booking": false,
                            "status": 5,
                            "seat_options": [],
                            "stops": []
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val repository = RideRepositoryImpl(mockClient, AppConfig)
        RideStateManager.addOrUpdatePublishedRide(
            PublishedRideModel(
                id = "105",
                origin = "Delhi",
                destination = "Dehradun",
                dateTime = "2026-10-03T07:00:00Z",
                departureTime = "07:00 AM",
                departureDate = "2026-10-03",
                pricePerSeat = 500,
                totalSeats = 2,
                status = "Active"
            )
        )

        val success = repository.cancelPublishedRide("105")

        assertTrue(success)
        assertTrue(remotePutCalled, "Remote endpoint /v1/rides/105/update/ must be called for cancellation")
        assertEquals(5, sentStatus, "Cancellation must send status = 5 per Swagger PUT /v1/rides/{id}/update/")
        val remainingRide = repository.publishedRides.first().find { it.id == "105" }
        assertNull(remainingRide, "Cancelled ride must be removed from active published rides")
        val historyRide = RideStateManager.rideHistory.value.find { it.origin == "Delhi" && it.destination == "Dehradun" }
        assertNotNull(historyRide, "Cancelled ride must be placed into ride history")
        assertEquals("Cancelled", historyRide.status)
    }

    @Test
    fun rideRepositoryListsPublishedRides() = runTest {
        var remoteGetListCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/list/") {
                remoteGetListCalled = true
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 201,
                              "driver": 1,
                              "vehicle": 1,
                              "source": "Delhi",
                              "destination": "Agra",
                              "start_time": "2026-10-04T08:00:00Z",
                              "end_time": "2026-10-04T12:00:00Z",
                              "price_per_seat": "450",
                              "available_seats": 3,
                              "total_offer_seats": 4,
                              "seats_booked": 1,
                              "allow_full_vehicle": false,
                              "whole_car_price": null,
                              "auto_accept_booking": true,
                              "seat_options": [],
                              "stops": []
                            }
                          ],
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val repository = RideRepositoryImpl(mockClient, AppConfig)
        val list = repository.getPublishedRides()

        assertTrue(remoteGetListCalled, "Remote endpoint /v1/rides/list/ must be called")
        assertEquals(1, list.size)
        assertEquals("201", list[0].id)
        assertEquals("Delhi", list[0].origin)
        assertEquals("Agra", list[0].destination)
        assertEquals(450, list[0].pricePerSeat)
        assertEquals(4, list[0].totalSeats)
        assertEquals(1, list[0].filledSeats)
        assertEquals(3, list[0].availableSeats)
    }

    @Test
    fun bookingRepositoryBooksRideAndDecrementsSeats() = runTest {
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/create/") {
                respond(
                    content = """
                        {
                          "data": {
                            "id": 105,
                            "source": "Gurugram Cyber Hub",
                            "destination": "Agra",
                            "start_time": "2026-10-02T08:00:00Z",
                            "end_time": "2026-10-02T10:00:00Z",
                            "price_per_seat": "400",
                            "available_seats": 4,
                            "stops": []
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                assertEquals("ride_sharing", request.headers["Product"])
                respond(
                    content = """
                        {
                          "data": {
                            "id": 501,
                            "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                            "ride": 105,
                            "customer": 1,
                            "seats_booked": 2,
                            "booking_type": 1,
                            "seat_type": 1,
                            "source": "Gurugram Cyber Hub",
                            "destination": "Agra",
                            "source_point": { "latitude": 28.4595, "longitude": 77.0266 },
                            "destination_point": { "latitude": 27.1767, "longitude": 78.0081 },
                            "total_amount": "800.00",
                            "booking_status": 1,
                            "reason": null,
                            "payment_mode": 1
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (request.url.encodedPath.startsWith("/v1/rides/customer/bookings/") && request.method == HttpMethod.Put) {
                assertEquals("ride_sharing", request.headers["Product"])
                respond(
                    content = """
                        {
                          "data": {
                            "id": 501,
                            "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                            "ride": 105,
                            "customer": 1,
                            "seats_booked": 2,
                            "booking_type": 1,
                            "seat_type": 1,
                            "source": "Gurugram Cyber Hub",
                            "destination": "Agra",
                            "total_amount": "800.00",
                            "booking_status": 4,
                            "reason": null,
                            "payment_mode": 1
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"status": "confirmed"}""",
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val rideRepo = RideRepositoryImpl(mockClient, AppConfig)
        val publishedRide = rideRepo.publishRide(
            origin = "Gurugram Cyber Hub",
            destination = "Agra",
            stops = emptyList(),
            totalSeats = 4,
            pricePerSeat = 400,
            originLocation = PlaceLocation("Gurugram Cyber Hub", latitude = 28.4950, longitude = 77.0895),
            destinationLocation = PlaceLocation("Agra", latitude = 27.1767, longitude = 78.0081)
        )

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val bookingResult = bookingRepo.bookRide(
            rideId = publishedRide.id,
            pickupStopIndex = 0,
            seats = 2,
            passengerName = "Aman Verma"
        )

        assertTrue(bookingResult.isSuccess)
        val booking = bookingResult.getOrThrow()
        assertEquals(2, booking.seatsBooked)
        assertEquals("Gurugram Cyber Hub", booking.boardingStop)

        // Customer bookings flow must contain this booking
        val customerBookings = bookingRepo.customerBookings.first()
        assertTrue(customerBookings.any { it.id == booking.id })

        // Driver published ride must reflect filled seats
        val updatedRide = rideRepo.getRideById(publishedRide.id)
        assertNotNull(updatedRide)
        assertEquals(2, updatedRide.filledSeats)

        // Cancel booking
        val cancelled = bookingRepo.cancelBooking(booking.id)
        assertTrue(cancelled)

        // Ride seats restored
        val postCancelRide = rideRepo.getRideById(publishedRide.id)
        assertNotNull(postCancelRide)
        assertEquals(0, postCancelRide.filledSeats)
    }

    @Test
    fun bookingRepositoryHandlesAcceptRejectAndReview() = runTest {
        var remotePutDriverCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath.startsWith("/v1/rides/driver/bookings/") && request.method == HttpMethod.Put) {
                remotePutDriverCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                respond(
                    content = """
                        {
                          "data": {
                            "id": 1,
                            "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                            "ride": 101,
                            "customer": 1,
                            "seats_booked": 1,
                            "booking_status": 2
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"status": "ok"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val accepted = bookingRepo.acceptRequest("1")
        assertTrue(accepted)
        assertTrue(remotePutDriverCalled, "Must call PUT /v1/rides/driver/bookings/1/update/")

        val rejected = bookingRepo.rejectRequest("1", reason = "Seat full")
        assertTrue(rejected)

        // Submit review without ratingToId fails safely
        val reviewInvalid = bookingRepo.submitReview("test_ride_123", 5, "Excellent trip!")
        assertTrue(!reviewInvalid)
    }

    @Test
    fun bookingRepositorySubmitsRatingToRemoteFeedbackEndpoint() = runTest {
        var remoteRatingCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/feedbacks/ratings/create/") {
                remoteRatingCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                val body = (request.body as? TextContent)?.text ?: ""
                assertTrue(body.contains("\"ride_id\":101"))
                assertTrue(body.contains("\"rating_to_id\":202"))
                assertTrue(body.contains("\"rating\":\"5.0\""))
                assertTrue(body.contains("\"comment\":\"Super ride!\""))
                respond(
                    content = """
                        {
                          "data": {
                            "id": 1,
                            "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                            "action_by": 2,
                            "rating": "5.0",
                            "comment": "Super ride!",
                            "ride": 101,
                            "rating_by": 303,
                            "rating_to": 202
                          },
                          "errors": null,
                          "message": "Rating created successfully"
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")

        val bookingRepo = BookingRepositoryImpl(
            httpClient = mockClient,
            appConfig = AppConfig,
            tokenManager = tokenManager
        )

        val success = bookingRepo.submitReview(
            rideId = "101",
            rating = 5,
            comment = "Super ride!",
            ratingToId = 202
        )
        assertTrue(success)
        assertTrue(remoteRatingCalled)
    }

    @Test
    fun bookingRepositoryRetrievesBookingByIdFromRemote() = runTest {
        var remoteRetrieveCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/bookings/501/retrieve/") {
                remoteRetrieveCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                respond(
                    content = """
                        {
                          "data": {
                            "id": 501,
                            "source_point": { "latitude": 28.6139, "longitude": 77.2090 },
                            "destination_point": { "latitude": 27.1767, "longitude": 78.0081 },
                            "ride": {
                              "id": 105,
                              "driver": {
                                "id": 2,
                                "name": "Rajesh Kumar",
                                "email": "rajesh@example.com",
                                "profile_image": null
                              },
                              "vehicle": {
                                "id": 3,
                                "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                "plate_number": "DL 01 AB 1234",
                                "seats_capacity": 4,
                                "name": "Honda City",
                                "has_roof_rack": true,
                                "driver": 2
                              },
                              "source": "Delhi",
                              "destination": "Agra",
                              "start_time": "2026-10-04T08:00:00Z",
                              "end_time": "2026-10-04T11:00:00Z",
                              "price_per_seat": "450",
                              "available_seats": 2,
                              "allow_full_vehicle": true,
                              "whole_car_price": "1800",
                              "auto_accept_booking": true
                            },
                            "uuid": "4fa85f64-5717-4562-b3fc-2c963f66af99",
                            "seats_booked": 2,
                            "booking_type": 1,
                            "seat_type": 1,
                            "source": "Delhi",
                            "destination": "Agra",
                            "total_amount": "900.00",
                            "booking_status": 2,
                            "reason": null,
                            "payment_mode": 1,
                            "customer": 10
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val retrieved = bookingRepo.getBookingById("501")

        assertTrue(remoteRetrieveCalled, "Must call /v1/rides/bookings/501/retrieve")
        assertNotNull(retrieved)
        assertEquals("501", retrieved.id)
        assertEquals("Delhi", retrieved.origin)
        assertEquals("Agra", retrieved.destination)
        assertEquals("Rajesh Kumar", retrieved.driverName)
        assertEquals("Honda City • DL 01 AB 1234", retrieved.vehicleName)
        assertEquals(2, retrieved.seatsBooked)
        assertEquals(900, retrieved.totalFare)
        assertEquals("Confirmed", retrieved.status)
        assertEquals("AF99", retrieved.boardingPin)
    }

    @Test
    fun bookingRepositoryFetchesCustomerBookingsFromRemoteList() = runTest {
        var remoteListCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/bookings/customer/list/") {
                remoteListCalled = true
                assertEquals(HttpMethod.Get, request.method)
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
                respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 401,
                              "source_point": { "latitude": 28.6139, "longitude": 77.2090 },
                              "destination_point": { "latitude": 27.1767, "longitude": 78.0081 },
                              "customer": {
                                "id": 10,
                                "name": "Hammad",
                                "email": "hammad@example.com",
                                "profile_image": null
                              },
                              "ride": {
                                "id": 99,
                                "driver": {
                                  "id": 5,
                                  "name": "Hammad Khan",
                                  "email": "hammad.driver@example.com",
                                  "profile_image": "https://example.com/hammad.png"
                                },
                                "vehicle": {
                                  "id": 2,
                                  "name": "Hyundai Verna",
                                  "model": "SX",
                                  "plate_number": "UP 16 XY 9876"
                                },
                                "start_time": "2026-10-20T10:00:00Z",
                                "end_time": "2026-10-20T14:00:00Z"
                              },
                              "uuid": "BK-XYZ-7788",
                              "seats_booked": 2,
                              "booking_type": 1,
                              "seat_type": 1,
                              "source": "Delhi",
                              "destination": "Agra",
                              "total_amount": "800.00",
                              "booking_status": 2,
                              "reason": null,
                              "payment_mode": 1
                            }
                          ],
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val bookings = bookingRepo.getCustomerBookings()

        assertTrue(remoteListCalled, "Must call /v1/rides/bookings/customer/list/")
        assertEquals(1, bookings.size)
        val firstBooking = bookings.first()
        assertEquals("401", firstBooking.id)
        assertEquals("99", firstBooking.rideId)
        assertEquals("Delhi", firstBooking.origin)
        assertEquals("Agra", firstBooking.destination)
        assertEquals("Hammad Khan", firstBooking.driverName)
        assertEquals("https://example.com/hammad.png", firstBooking.driverAvatar)
        assertTrue(firstBooking.vehicleName.contains("Hyundai Verna"))
        assertTrue(firstBooking.vehicleName.contains("UP 16 XY 9876"))
        assertEquals(2, firstBooking.seatsBooked)
        assertEquals(800, firstBooking.totalFare)
        assertEquals("Confirmed", firstBooking.status)
        assertEquals("7788", firstBooking.boardingPin)

        // Reactive StateFlow should also have this booking
        val stateList = bookingRepo.customerBookings.first()
        assertTrue(stateList.any { it.id == "401" })
    }

    @Test
    fun bookingRepositoryFetchesDriverRideBookings() = runTest {
        var remoteDriverBookingsCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/105/driver/bookings/") {
                remoteDriverBookingsCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 99,
                              "customer": {
                                "id": 5,
                                "name": "Pooja Hegde",
                                "email": "pooja@example.com",
                                "profile_image": null
                              },
                              "uuid": "9fa85f64-5717-4562-b3fc-2c963f66af11",
                              "seats_booked": 2,
                              "booking_type": 1,
                              "seat_type": 1,
                              "source": "Delhi ISBT",
                              "destination": "Agra Fort",
                              "total_amount": "800.00",
                              "booking_status": 2,
                              "reason": null,
                              "payment_mode": 1,
                              "ride": 105
                            }
                          ],
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val bookings = bookingRepo.getDriverRideBookings("105")

        assertTrue(remoteDriverBookingsCalled, "Must call /v1/rides/105/driver/bookings/")
        assertEquals(1, bookings.size)
        assertEquals("99", bookings[0].id)
        assertEquals("Delhi ISBT", bookings[0].origin)
        assertEquals(2, bookings[0].seatsBooked)
        assertEquals(800, bookings[0].totalFare)
    }

    @Test
    fun bookingRepositoryFetchesRatingsListSuccessfully() = runTest {
        var remoteGetRatingsCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/feedbacks/ratings/list/") {
                remoteGetRatingsCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                assertEquals("1", request.url.parameters["page"])
                assertEquals("20", request.url.parameters["page_size"])
                respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 1,
                              "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                              "action_by": 1,
                              "rating": "5.0",
                              "comment": "Great co-passenger! Highly recommend.",
                              "ride": 105,
                              "rating_by": 10,
                              "rating_to": 20
                            }
                          ],
                          "errors": null,
                          "message": null,
                          "pagination": {
                            "page": 1,
                            "page_size": 20,
                            "total": 1,
                            "total_pages": 1,
                            "next": null,
                            "previous": null
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")

        val bookingRepo = BookingRepositoryImpl(
            httpClient = mockClient,
            appConfig = AppConfig,
            tokenManager = tokenManager
        )

        val ratings = bookingRepo.getRatings(page = 1, pageSize = 20)

        assertTrue(remoteGetRatingsCalled, "Must call GET /v1/feedbacks/ratings/list/")
        assertEquals(1, ratings.size)
        val firstRating = ratings[0]
        assertEquals("3fa85f64-5717-4562-b3fc-2c963f66afa6", firstRating.id)
        assertEquals(5, firstRating.rating)
        assertEquals("Driver", firstRating.role)
        assertEquals("Ride #105", firstRating.route)
        assertEquals("Great co-passenger! Highly recommend.", firstRating.comment)
    }

    @Test
    fun chatRepositoryFetchesInboxSuccessfully() = runTest {
        var remoteGetInboxCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/messaging/inbox/") {
                remoteGetInboxCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                assertEquals("1", request.url.parameters["page"])
                assertEquals("20", request.url.parameters["page_size"])
                respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 10,
                              "text": "Hello, see you at the pickup point!",
                              "date_created": "2026-10-09T04:34:25.280Z",
                              "is_read": false,
                              "user": {
                                "id": 42,
                                "name": "Vikram Singh",
                                "profile_image": null
                              },
                              "ride": {
                                "id": 88,
                                "source": "Delhi",
                                "destination": "Jaipur",
                                "start_time": "2026-10-09T06:00:00Z"
                              }
                            }
                          ],
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")

        val chatRepo = ChatRepositoryImpl(
            httpClient = mockClient,
            appConfig = AppConfig,
            tokenManager = tokenManager
        )

        val result = chatRepo.getInbox(page = 1, pageSize = 20)

        assertTrue(remoteGetInboxCalled, "Must call GET /v1/messaging/inbox/")
        assertTrue(result.isSuccess)
        val conversations = result.getOrThrow()
        assertEquals(1, conversations.size)
        val firstConv = conversations[0]
        assertEquals("chat_88_42", firstConv.id)
        assertEquals("Vikram Singh", firstConv.participantName)
        assertEquals("Delhi → Jaipur", firstConv.route)
        assertEquals("Hello, see you at the pickup point!", firstConv.lastMessage)
        assertTrue(firstConv.isUnread)
        assertEquals(88, firstConv.rideId)
        assertEquals(42, firstConv.userId)
    }

    @Test
    fun chatRepositorySendsMessageSuccessfully() = runTest {
        var remoteSendMessageCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/messaging/messages/" && request.method == HttpMethod.Post) {
                remoteSendMessageCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                val body = (request.body as? TextContent)?.text ?: ""
                assertTrue(body.contains("\"receiver\":42"))
                assertTrue(body.contains("\"ride\":88"))
                assertTrue(body.contains("\"text\":\"On my way\""))
                respond(
                    content = """
                        {
                          "data": {
                            "id": 105,
                            "ride": 88,
                            "sender": 10,
                            "receiver": 42,
                            "text": "On my way",
                            "is_read": false,
                            "date_created": "2026-10-09T05:08:29.122Z"
                          },
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")

        val chatRepo = ChatRepositoryImpl(
            httpClient = mockClient,
            appConfig = AppConfig,
            tokenManager = tokenManager
        )

        val result = chatRepo.sendMessage(rideId = 88, receiverId = 42, text = "On my way")

        assertTrue(remoteSendMessageCalled, "Must call POST /v1/messaging/messages/")
        assertTrue(result.isSuccess)
        val message = result.getOrThrow()
        assertEquals("105", message.id)
        assertEquals("On my way", message.text)
        assertTrue(message.isFromMe)
    }

    @Test
    fun chatRepositoryFetchesChatHistorySuccessfully() = runTest {
        var remoteGetChatHistoryCalled = false
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/messaging/rides/88/chat/42/" && request.method == HttpMethod.Get) {
                remoteGetChatHistoryCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                assertEquals("1", request.url.parameters["page"])
                assertEquals("50", request.url.parameters["page_size"])
                respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 1,
                              "ride": 88,
                              "sender": 42,
                              "receiver": 10,
                              "text": "Where are you waiting?",
                              "is_read": true,
                              "date_created": "2026-10-09T05:20:36.429Z"
                            }
                          ],
                          "errors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")

        val chatRepo = ChatRepositoryImpl(
            httpClient = mockClient,
            appConfig = AppConfig,
            tokenManager = tokenManager
        )

        val result = chatRepo.getChatHistory(rideId = 88, otherUserId = 42, page = 1, pageSize = 50)

        assertTrue(remoteGetChatHistoryCalled, "Must call GET /v1/messaging/rides/88/chat/42/")
        assertTrue(result.isSuccess)
        val messages = result.getOrThrow()
        assertEquals(1, messages.size)
        val msg = messages[0]
        assertEquals("1", msg.id)
        assertEquals("Where are you waiting?", msg.text)
        assertEquals(false, msg.isFromMe)
    }

    @Test
    fun chatRepositoryMarksThreadReadSuccessfully() = runTest {
        var remoteMarkReadCalled = false
        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")

        val mockClient = createMockHttpClient(tokenManager) { request ->
            if (request.url.encodedPath == "/v1/messaging/rides/88/chat/42/read/" && request.method == HttpMethod.Post) {
                remoteMarkReadCalled = true
                assertEquals("ride_sharing", request.headers["Product"])
                assertEquals("ride_sharing", request.headers["X-Product"])
                assertEquals("1", request.headers["X-Tunnel-Skip-Anti-Phishing-Page"])
                assertEquals("Bearer valid_token", request.headers["Authorization"])
                respond(
                    content = "",
                    status = HttpStatusCode.NoContent
                )
            } else {
                respond(
                    content = """{"error": "Not Found"}""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val chatRepo = ChatRepositoryImpl(
            httpClient = mockClient,
            appConfig = AppConfig,
            tokenManager = tokenManager
        )

        val result = chatRepo.markChatThreadRead(rideId = 88, otherUserId = 42)

        assertTrue(remoteMarkReadCalled, "Must call POST /v1/messaging/rides/88/chat/42/read/")
        assertTrue(result)
    }

    @Test
    fun multiSeatBookingWithFrontSeatSendsSingleAtomicRequest() = runTest {
        val bookingCalls = mutableListOf<String>()
        var capturedIdempotencyKey: String? = null

        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                        val bodyText = (request.body as? TextContent)?.text ?: ""
                        bookingCalls.add(bodyText)
                        capturedIdempotencyKey = request.headers["X-Idempotency-Key"]
                        respond(
                            content = """
                                {
                                  "data": {
                                    "id": 101,
                                    "uuid": "uuid_101",
                                    "ride": 999,
                                    "customer": 1,
                                    "seats_booked": 2,
                                    "booking_type": 1,
                                    "seat_type": 2,
                                    "source": "Delhi",
                                    "destination": "Agra",
                                    "source_point": { "latitude": 28.6139, "longitude": 77.2090 },
                                    "destination_point": { "latitude": 27.1767, "longitude": 78.0081 },
                                    "total_amount": "900.00",
                                    "booking_status": 1,
                                    "reason": null,
                                    "payment_mode": 1
                                  },
                                  "errors": null
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.Created,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "999",
            pickupStopIndex = 0,
            seats = 2,
            isFrontSeat = true,
            passengerName = "Hammad",
            source = "Delhi",
            destination = "Agra",
            pickupLatitude = 28.6139,
            pickupLongitude = 77.2090,
            destinationLatitude = 27.1767,
            destinationLongitude = 78.0081
        )

        assertTrue(result.isSuccess, "Multi-seat booking with front seat should succeed atomically")
        val booking = result.getOrThrow()
        assertEquals(2, booking.seatsBooked, "Total seats booked should be 2")
        assertEquals(900, booking.totalFare, "Total fare should match the atomic reservation fare")

        // Verify exactly ONE atomic request was sent to the backend
        assertEquals(1, bookingCalls.size, "Should make exactly 1 atomic request for all seats")
        assertTrue(bookingCalls[0].contains("\"seats\":[{\"seat_type\":2,\"count\":1},{\"seat_type\":1,\"count\":1}]"), "Request must split 1 front + remaining normal seats")
        assertNotNull(capturedIdempotencyKey, "Request must include an X-Idempotency-Key header for safe retries")
    }

    @Test
    fun bookingRepositoryPreservesSeatTypeWhenInitialSeatTypeRejected() = runTest {
        var attempts = 0
        val bookingBodies = mutableListOf<String>()
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                        attempts++
                        val bodyText = (request.body as? TextContent)?.text ?: ""
                        bookingBodies.add(bodyText)
                        if (attempts == 1) {
                            respond(
                                content = """
                                    {
                                      "data": null,
                                      "errors": {
                                        "seat_type": ["\"2\" is not a valid choice."]
                                      }
                                    }
                                """.trimIndent(),
                                status = HttpStatusCode.BadRequest,
                                headers = headersOf(HttpHeaders.ContentType, "application/json")
                            )
                        } else {
                            respond(
                                content = """
                                    {
                                      "data": {
                                        "id": 101,
                                        "uuid": "uuid_101",
                                        "ride": 999,
                                        "customer": 1,
                                        "seats_booked": 1,
                                        "booking_type": 1,
                                        "seat_type": 1,
                                        "source": "Delhi",
                                        "destination": "Agra",
                                        "total_amount": "400.00",
                                        "booking_status": 1
                                      },
                                      "errors": null
                                    }
                                """.trimIndent(),
                                status = HttpStatusCode.Created,
                                headers = headersOf(HttpHeaders.ContentType, "application/json")
                            )
                        }
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "999",
            pickupStopIndex = 0,
            seats = 1,
            isFrontSeat = true,
            source = "Delhi",
            destination = "Agra",
            pickupLatitude = 28.6139,
            pickupLongitude = 77.2090,
            destinationLatitude = 27.1767,
            destinationLongitude = 78.0081
        )

        assertTrue(result.isFailure, "A rejected seat type must be surfaced without changing the selection")
        assertEquals(1, attempts, "Must send only the selected seat type")
        assertTrue(bookingBodies[0].contains("\"seats\":[{\"seat_type\":2,\"count\":1}]"), "Initial attempt should send seat_type 2")

    }

    @Test
    fun bookingRepositoryDoesNotFallbackToFrontSeatWhenFrontSeatIsUnavailable() = runTest {
        var attempts = 0
        val bookingBodies = mutableListOf<String>()
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                        attempts++
                        val bodyText = (request.body as? TextContent)?.text ?: ""
                        bookingBodies.add(bodyText)
                        respond(
                            content = """
                                {
                                  "data": null,
                                  "errors": {
                                    "seat_type": ["\"1\" is not a valid choice."]
                                  }
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.BadRequest,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "999",
            pickupStopIndex = 0,
            seats = 1,
            isFrontSeat = false,
            source = "Delhi",
            destination = "Agra",
            isFrontSeatAvailable = false,
            pickupLatitude = 28.6139,
            pickupLongitude = 77.2090,
            destinationLatitude = 27.1767,
            destinationLongitude = 78.0081
        )

        assertTrue(result.isFailure, "Booking must fail without retrying seat_type 2 when front seat is unavailable")
        assertEquals(1, attempts, "Should only attempt once and NEVER retry with seat_type 2 when front seat is unavailable")
        assertTrue(bookingBodies[0].contains("\"seats\":[{\"seat_type\":1,\"count\":1}]"), "Initial attempt should send seat_type 1")
    }

    @Test
    fun bookingRepositorySanitizesBookingTypeToOneForSeatBookings() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                        capturedBody = (request.body as? TextContent)?.text
                        respond(
                            content = """
                                {
                                  "data": {
                                    "id": 102,
                                    "uuid": "uuid_102",
                                    "ride": 999,
                                    "customer": 1,
                                    "seats_booked": 1,
                                    "booking_type": 1,
                                    "seat_type": 2,
                                    "source": "Delhi",
                                    "destination": "Agra",
                                    "total_amount": "400.00",
                                    "booking_status": 1
                                  },
                                  "errors": null
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.Created,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "999",
            pickupStopIndex = 0,
            seats = 1,
            isFrontSeat = false,
            bookingType = 2, // Caller erroneously passes 2 for seat booking
            source = "Delhi",
            destination = "Agra",
            isFrontSeatAvailable = false,
            pickupLatitude = 28.6139,
            pickupLongitude = 77.2090,
            destinationLatitude = 27.1767,
            destinationLongitude = 78.0081
        )

        assertTrue(result.isSuccess)
        assertNotNull(capturedBody)
        assertTrue(capturedBody!!.contains("\"booking_type\":1"), "Booking request must sanitize bookingType 2 to 1 for seat bookings")
    }

    @Test
    fun bookingRepositorySendsBookingTypeTwoWhenIsWholeCarIsTrue() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                        capturedBody = (request.body as? TextContent)?.text
                        respond(
                            content = """
                                {
                                  "data": {
                                    "id": 103,
                                    "uuid": "uuid_103",
                                    "ride": 999,
                                    "customer": 1,
                                    "seats_booked": 4,
                                    "booking_type": 2,
                                    "seat_type": 1,
                                    "source": "Delhi",
                                    "destination": "Agra",
                                    "total_amount": "1500.00",
                                    "booking_status": 1
                                  },
                                  "errors": null
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.Created,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "999",
            pickupStopIndex = 0,
            seats = 4,
            isFrontSeat = true,
            bookingType = 2,
            source = "Delhi",
            destination = "Agra",
            isFrontSeatAvailable = true,
            pickupLatitude = 28.6139,
            pickupLongitude = 77.2090,
            destinationLatitude = 27.1767,
            destinationLongitude = 78.0081,
            isWholeCar = true
        )

        assertTrue(result.isSuccess)
        assertNotNull(capturedBody)
        assertTrue(capturedBody!!.contains("\"booking_type\":2"), "Whole car booking must send booking_type 2")
        assertTrue(capturedBody!!.contains("\"seats\":[]"), "Whole car booking must send empty seats list")
    }

    @Test
    fun searchRidesParsesCustomFrontSeatPrice() = runTest {
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/search/") {
                        respond(
                            content = """
                                {
                                  "data": [
                                    {
                                      "id": 888,
                                      "source": "Chandigarh",
                                      "destination": "Delhi",
                                      "start_time": "2026-10-18T08:00:00Z",
                                      "end_time": "2026-10-18T12:00:00Z",
                                      "price_per_seat": "500.00",
                                      "available_seats": 3,
                                      "front_seat_is_available": true,
                                      "seat_options": [
                                        {
                                          "id": 1,
                                          "seat_type": 2,
                                          "additional_price": "100.00"
                                        }
                                      ],
                                      "stops": []
                                    }
                                  ]
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val searchRepo = SearchRepositoryImpl(mockClient, AppConfig)
        val results = searchRepo.searchRidesSync(
            origin = "Chandigarh",
            destination = "Delhi",
            originLat = 30.7333,
            originLng = 76.7794,
            destLat = 28.6139,
            destLng = 77.2090,
            date = "Tomorrow",
            time = "08:00 AM",
            seats = 1
        )

        assertEquals(1, results.size)
        val rideItem = results[0]
        assertEquals("888", rideItem.id)
        assertTrue(rideItem.frontSeatIsAvailable)
        assertEquals(100, rideItem.frontSeatPrice)
    }

    @Test
    fun searchRidesWithoutSeatOptionsDefaultsFrontSeatPriceToZero() = runTest {
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/search/") {
                        respond(
                            content = """
                                {
                                  "data": [
                                    {
                                      "id": 999,
                                      "source": "Chandigarh",
                                      "destination": "Delhi",
                                      "start_time": "2026-10-18T08:00:00Z",
                                      "end_time": "2026-10-18T12:00:00Z",
                                      "price_per_seat": "500.00",
                                      "available_seats": 3,
                                      "seat_options": [],
                                      "stops": []
                                    }
                                  ]
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val searchRepo = SearchRepositoryImpl(mockClient, AppConfig)
        val results = searchRepo.searchRidesSync(
            origin = "Chandigarh",
            destination = "Delhi",
            originLat = 30.7333,
            originLng = 76.7794,
            destLat = 28.6139,
            destLng = 77.2090,
            date = "Tomorrow",
            time = "08:00 AM",
            seats = 1
        )

        assertEquals(1, results.size)
        val rideItem = results[0]
        assertEquals("999", rideItem.id)
        assertFalse(rideItem.frontSeatIsAvailable, "Front seat should not be available when seat_options are empty")
        assertEquals(0, rideItem.frontSeatPrice, "Front seat price must default to 0 when seat_options are empty")
    }

    @Test
    fun searchRidesFromOtherDriverWithFrontSeatPriceEnablesFrontSeatAvailability() = runTest {
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/search/") {
                        respond(
                            content = """
                                {
                                  "data": [
                                    {
                                      "id": 1234,
                                      "driver": {
                                        "id": 88,
                                        "name": "Other Driver",
                                        "email": "driver@example.com"
                                      },
                                      "source": "Delhi",
                                      "destination": "Dehradun",
                                      "start_time": "2026-10-18T09:00:00Z",
                                      "end_time": "2026-10-18T14:00:00Z",
                                      "price_per_seat": "600.00",
                                      "available_seats": 2,
                                      "front_seat_price": "150.00",
                                      "stops": []
                                    }
                                  ]
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val searchRepo = SearchRepositoryImpl(mockClient, AppConfig)
        val results = searchRepo.searchRidesSync(
            origin = "Delhi",
            destination = "Dehradun",
            originLat = 28.6139,
            originLng = 77.2090,
            destLat = 30.3165,
            destLng = 78.0322,
            date = "Today",
            time = "09:00 AM",
            seats = 1
        )

        assertEquals(1, results.size)
        val rideItem = results[0]
        assertEquals("1234", rideItem.id)
        assertEquals("Other Driver", rideItem.driverName)
        assertTrue(rideItem.frontSeatIsAvailable, "Front seat should be available when front_seat_price > 0")
        assertEquals(150, rideItem.frontSeatPrice)
    }

    @Test
    fun searchRidesWithNestedRideObjectParsesFrontSeatDetails() = runTest {
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/search/") {
                        respond(
                            content = """
                                {
                                  "data": [
                                    {
                                      "id": 1,
                                      "ride": {
                                        "id": 7777,
                                        "source": "Mumbai",
                                        "destination": "Pune",
                                        "start_time": "2026-10-18T06:00:00Z",
                                        "end_time": "2026-10-18T09:00:00Z",
                                        "price_per_seat": "300.00",
                                        "available_seats": 3,
                                        "front_seat_is_available": true,
                                        "front_seat_price": "100.00",
                                        "seat_options": [
                                          {
                                            "id": 1,
                                            "seat_type": 1,
                                            "additional_price": "100.00"
                                          }
                                        ]
                                      }
                                    }
                                  ]
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val searchRepo = SearchRepositoryImpl(mockClient, AppConfig)
        val results = searchRepo.searchRidesSync(
            origin = "Mumbai",
            destination = "Pune",
            originLat = 19.0760,
            originLng = 72.8777,
            destLat = 18.5204,
            destLng = 73.8567,
            date = "Today",
            time = "06:00 AM",
            seats = 1
        )

        assertEquals(1, results.size)
        val rideItem = results[0]
        assertEquals("7777", rideItem.id)
        assertTrue(rideItem.frontSeatIsAvailable)
        assertEquals(100, rideItem.frontSeatPrice)
    }

    @Test
    fun publishRideWithSeatPreferencesSendsFrontSeatOptionsAndSetsAvailability() = runTest {
        var postRideRequestBody: String? = null
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/create/") {
                        postRideRequestBody = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString()
                        respond(
                            content = """
                                {
                                  "data": {
                                    "id": 555,
                                    "source": "Delhi",
                                    "destination": "Agra",
                                    "start_time": "2026-10-18T08:00:00Z",
                                    "end_time": "2026-10-18T12:00:00Z",
                                    "price_per_seat": "1000.00",
                                    "available_seats": 3,
                                    "seat_options": [
                                      {
                                        "id": 1,
                                        "seat_type": 1,
                                        "additional_price": "100.00"
                                      }
                                    ],
                                    "stops": [],
                                    "front_seat_is_available": true
                                  },
                                  "errors": null
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val rideRepo = RideRepositoryImpl(mockClient, AppConfig)

        val published = rideRepo.publishRide(
            origin = "Delhi",
            destination = "Agra",
            stops = emptyList(),
            departureDate = "2026-10-18",
            departureTime = "08:00 AM",
            arrivalDate = "2026-10-18",
            arrivalTime = "12:00 PM",
            totalSeats = 3,
            pricePerSeat = 1000,
            destinationPrices = emptyMap(),
            vehicleName = "Honda City",
            isDraft = false,
            originLocation = PlaceLocation("Delhi", latitude = 28.6139, longitude = 77.2090),
            destinationLocation = PlaceLocation("Agra", latitude = 27.1767, longitude = 78.0081),
            pickupLocations = emptyList(),
            allowFullVehicle = false,
            wholeCarPrice = null,
            autoAcceptBooking = false,
            hasRoofRack = false,
            isSeatPreferencesEnabled = true,
            frontSeatPrice = 100,
            windowSeatPrice = 0
        )

        val body = postRideRequestBody
        assertNotNull(body)
        assertTrue(body.contains("\"seat_type\":2"))
        assertTrue(body.contains("\"additional_price\":\"100\""))
        assertTrue(body.contains("\"front_seat_is_available\":true"))
        assertTrue(published.frontSeatIsAvailable)
        assertEquals(100, published.frontSeatPrice)
    }

    @Test
    fun chatRepositoryExtractErrorMessageHandlesAllFormatsSafely() {
        val chatRepo = ChatRepositoryImpl(createMockHttpClient { respond("") }, AppConfig, InMemoryTokenManager())

        // 1. Recognized JSON error object
        val objErr = chatRepo.extractErrorMessage(400, "{\"errors\": {\"text\": [\"Message cannot be blank\"]}}")
        assertEquals("text: Message cannot be blank", objErr)

        // 2. Recognized JSON error string
        val strErr = chatRepo.extractErrorMessage(400, "{\"errors\": \"Recipient not found\"}")
        assertEquals("Recipient not found", strErr)

        // 3. Recognized JSON detail
        val detailErr = chatRepo.extractErrorMessage(403, "{\"detail\": \"Not authorized\"}")
        assertEquals("Not authorized", detailErr)

        // 4. Recognized JSON message
        val msgErr = chatRepo.extractErrorMessage(429, "{\"message\": \"Rate limit exceeded\"}")
        assertEquals("Rate limit exceeded", msgErr)

        // 5. Malformed JSON returns generic status message
        val malformedErr = chatRepo.extractErrorMessage(400, "{ malformed json content")
        assertEquals("Request failed with status 400", malformedErr)

        // 6. HTML response returns generic status message
        val htmlErr = chatRepo.extractErrorMessage(502, "<html><body>502 Bad Gateway</body></html>")
        assertEquals("Request failed with status 502", htmlErr)

        // 7. Plain text response returns generic status message
        val plainTextErr = chatRepo.extractErrorMessage(500, "Internal Server Error")
        assertEquals("Request failed with status 500", plainTextErr)

        // 8. JSON with only unrecognized fields returns generic status message
        val unrecErr = chatRepo.extractErrorMessage(422, "{\"stack_trace\": \"at line 42\", \"raw_dump\": \"sensitive\"}")
        assertEquals("Request failed with status 422", unrecErr)
    }

    @Test
    fun rideRepositoryExtractErrorMessageHandlesAllFormatsSafely() {
        val rideRepo = RideRepositoryImpl(createMockHttpClient { respond("") }, AppConfig, InMemoryTokenManager(), com.juko.app.core.location.DefaultPlacesAutocompleteService())

        // 1. Recognized JSON error object
        val objErr = rideRepo.extractErrorMessage(400, "{\"errors\": {\"origin\": [\"Origin is required\"]}}")
        assertEquals("origin: Origin is required", objErr)

        // 2. Recognized JSON non_field_errors
        val nonFieldErr = rideRepo.extractErrorMessage(400, "{\"non_field_errors\": [\"Driver has another active ride\"]}")
        assertEquals("Driver has another active ride", nonFieldErr)

        // 3. Malformed JSON returns generic status message
        val malformedErr = rideRepo.extractErrorMessage(400, "{ not json")
        assertEquals("Request failed with status 400", malformedErr)

        // 4. HTML response returns generic status message
        val htmlErr = rideRepo.extractErrorMessage(504, "<html><title>504 Gateway Timeout</title></html>")
        assertEquals("Request failed with status 504", htmlErr)

        // 5. Plain text response returns generic status message
        val plainTextErr = rideRepo.extractErrorMessage(503, "Service Unavailable")
        assertEquals("Request failed with status 503", plainTextErr)
    }

    @Test
    fun bookingRepositoryExtractErrorMessageHandlesAllFormatsSafely() {
        val bookingRepo = BookingRepositoryImpl(createMockHttpClient { respond("") }, AppConfig, InMemoryTokenManager())

        // 1. Recognized JSON error object
        val objErr = bookingRepo.extractErrorMessage(400, "{\"errors\": {\"seats_booked\": [\"Exceeds capacity\"]}}")
        assertEquals("seats_booked: Exceeds capacity", objErr)

        // 2. Recognized JSON errors array
        val arrErr = bookingRepo.extractErrorMessage(400, "{\"errors\": [\"Ride has already departed\", \"Booking closed\"]}")
        assertEquals("Ride has already departed, Booking closed", arrErr)

        // 3. Malformed JSON returns generic status message
        val malformedErr = bookingRepo.extractErrorMessage(400, "{ bad: json")
        assertEquals("Request failed with status 400", malformedErr)

        // 4. HTML response returns generic status message
        val htmlErr = bookingRepo.extractErrorMessage(502, "<html><body><h1>502 Bad Gateway</h1></body></html>")
        assertEquals("Request failed with status 502", htmlErr)

        // 5. Plain text response returns generic status message
        val plainTextErr = bookingRepo.extractErrorMessage(500, "Critical Failure")
        assertEquals("Request failed with status 500", plainTextErr)
    }

    @Test
    fun chatRepositoryPropagatesGenericErrorOnHtml502() = runTest {
        val mockClient = createMockHttpClient {
            respond(
                content = "<html><body><h1>502 Bad Gateway</h1><p>proxy failed</p></body></html>",
                status = HttpStatusCode.BadGateway,
                headers = headersOf(HttpHeaders.ContentType, "text/html")
            )
        }
        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")
        val chatRepo = ChatRepositoryImpl(mockClient, AppConfig, tokenManager)

        val result = chatRepo.sendMessage(rideId = 1, receiverId = 2, text = "Hello")
        assertTrue(result.isFailure)
        val errorMsg = result.exceptionOrNull()?.message
        assertEquals("Request failed with status 502", errorMsg)
        assertFalse(errorMsg?.contains("html") == true)
        assertFalse(errorMsg?.contains("proxy") == true)
    }

    @Test
    fun rideRepositoryPropagatesGenericErrorOnPlainText500() = runTest {
        val mockClient = createMockHttpClient {
            respond(
                content = "Internal Server Error: Database unreachable at 192.168.1.100",
                status = HttpStatusCode.InternalServerError,
                headers = headersOf(HttpHeaders.ContentType, "text/plain")
            )
        }
        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")
        val rideRepo = RideRepositoryImpl(mockClient, AppConfig, tokenManager, com.juko.app.core.location.DefaultPlacesAutocompleteService())

        var thrownException: Throwable? = null
        try {
            rideRepo.publishRide(
                origin = "Delhi",
                destination = "Agra",
                stops = emptyList(),
                departureDate = "2026-10-18",
                departureTime = "08:00 AM",
                arrivalDate = "2026-10-18",
                arrivalTime = "12:00 PM",
                totalSeats = 3,
                pricePerSeat = 1000,
                destinationPrices = emptyMap(),
                vehicleName = "Honda City",
                isDraft = false,
                originLocation = PlaceLocation("Delhi", latitude = 28.6139, longitude = 77.2090),
                destinationLocation = PlaceLocation("Agra", latitude = 27.1767, longitude = 78.0081),
                pickupLocations = emptyList(),
                allowFullVehicle = false,
                wholeCarPrice = null,
                autoAcceptBooking = false,
                hasRoofRack = false,
                isSeatPreferencesEnabled = false,
                frontSeatPrice = 0,
                windowSeatPrice = 0
            )
        } catch (e: Throwable) {
            thrownException = e
        }

        assertNotNull(thrownException)
        assertEquals("Request failed with status 500", thrownException.message)
        assertFalse(thrownException.message?.contains("Database") == true)
        assertFalse(thrownException.message?.contains("192.168") == true)
    }

    @Test
    fun bookingRepositoryPropagatesGenericErrorOnMalformedJson400() = runTest {
        val mockClient = createMockHttpClient {
            respond(
                content = "{ corrupted payload without proper json syntax",
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val tokenManager = InMemoryTokenManager()
        tokenManager.saveAccessToken("valid_token")
        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig, tokenManager)

        val result = bookingRepo.bookRide(
            rideId = "101",
            pickupStopIndex = 0,
            seats = 1,
            isFrontSeat = false,
            isWindowSeat = false,
            passengerName = "Test User",
            destination = "Agra",
            bookingType = 1,
            source = "Delhi",
            pickupLatitude = 28.6139,
            pickupLongitude = 77.2090,
            destinationLatitude = 27.1767,
            destinationLongitude = 78.0081,
            driverName = "Driver",
            driverAvatar = null,
            vehicleName = "Car",
            departureDate = "2026-10-18",
            departureTime = "08:00 AM",
            driverId = 1
        )

        assertTrue(result.isFailure)
        val errorMsg = result.exceptionOrNull()?.message
        assertEquals("Request failed with status 400", errorMsg)
        assertFalse(errorMsg?.contains("corrupted") == true)
    }
@Test
    fun searchRidesReturnsEmptyListWithoutDispatchingNetworkCallWhenCoordinatesAreUnresolved() = runTest {
        var networkDispatched = false
        val mockClient = createMockHttpClient {
            networkDispatched = true
            respond(
                content = """{"data": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val repo = SearchRepositoryImpl(mockClient, AppConfig)
        val results = repo.searchRidesSync("Unknown Origin Place", "Unknown Dest Place")
        assertTrue(results.isEmpty())
        assertFalse(networkDispatched, "Zero HTTP calls should be made when coordinates cannot be resolved")
    }

    @Test
    fun searchRidesReturnsEmptyListWithoutDispatchingNetworkCallWhenCoordinatesAreZeroZero() = runTest {
        var networkDispatched = false
        val mockClient = createMockHttpClient {
            networkDispatched = true
            respond(
                content = """{"data": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val repo = SearchRepositoryImpl(mockClient, AppConfig)
        val results = repo.searchRidesSync(
            origin = "Origin",
            destination = "Dest",
            originLat = 0.0,
            originLng = 0.0,
            destLat = 28.6139,
            destLng = 77.2090
        )
        assertTrue(results.isEmpty())
        assertFalse(networkDispatched, "Silent fallback to 0.0, 0.0 must never dispatch an HTTP request")
    }

    @Test
    fun estimateFaresSendsCoordinatesAndParsesRecommendedRange() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/fares/estimate/") {
                        capturedBody = (request.body as? TextContent)?.text
                        respond(
                            content = """
                                {
                                  "data": [
                                    {
                                      "latitude": "29.205900",
                                      "longitude": "78.463100",
                                      "distance_km": "213.50",
                                      "recommended_price": "420.00",
                                      "minimum_price": "300.00",
                                      "maximum_price": "550.00"
                                    },
                                    {
                                      "latitude": "29.150000",
                                      "longitude": "78.410000",
                                      "distance_km": "192.80",
                                      "recommended_price": "380.00",
                                      "minimum_price": "270.00",
                                      "maximum_price": "500.00"
                                    }
                                  ],
                                  "errors": null
                                }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val repo = RideRepositoryImpl(mockClient, AppConfig)
        val estimates = repo.estimateFares(
            startLocations = listOf(
                PlaceLocation(name = "Seohara", latitude = 29.2059, longitude = 78.4631, isConfirmed = true),
                PlaceLocation(name = "Noorpur", latitude = 29.1500, longitude = 78.4100, isConfirmed = true)
            ),
            destination = PlaceLocation(name = "Delhi", latitude = 28.6139, longitude = 77.2090, isConfirmed = true)
        )

        assertNotNull(capturedBody)
        assertTrue(capturedBody!!.contains("\"start_locations\""))
        assertTrue(capturedBody!!.contains("\"destination_latitude\":\"28.6139\""))
        assertEquals(2, estimates.size)
        assertEquals(420, estimates[0].recommendedPrice)
        assertEquals(300, estimates[0].minimumPrice)
        assertEquals(550, estimates[0].maximumPrice)
        assertEquals(380, estimates[1].recommendedPrice)
    }

    @Test
    fun updatePublishedRidePreservesExistingSettings() = runTest {
        var capturedUpdateBody: String? = null
        val existingRide = PublishedRideModel(
            id = "808",
            origin = "Delhi",
            destination = "Agra",
            dateTime = "15 Oct, 09:00 AM",
            departureDate = "2026-10-15",
            departureTime = "09:00 AM",
            totalSeats = 4,
            pricePerSeat = 400,
            frontSeatIsAvailable = true,
            frontSeatPrice = 120,
            autoAcceptBooking = true,
            allowFullVehicle = true,
            wholeCarPrice = 1500,
            hasRoofRack = true,
            routeLocations = listOf(
                com.juko.app.core.model.RouteLocation(id = "s0", name = "Delhi", order = 0, isSource = true, latitude = 28.6139, longitude = 77.2090),
                com.juko.app.core.model.RouteLocation(id = "s1", name = "Agra", order = 1, isDestination = true, latitude = 27.1767, longitude = 78.0081)
            )
        )
        RideStateManager.setPublishedRides(listOf(existingRide))

        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/rides/808/update/") {
                        capturedUpdateBody = (request.body as? TextContent)?.text
                        respond(
                            content = """{"data":{"id":808,"source":"Delhi","destination":"Agra","price_per_seat":"450","available_seats":4,"allow_full_vehicle":true,"whole_car_price":"1500","auto_accept_booking":true},"errors":null}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(content = """{"error":"Not Found"}""", status = HttpStatusCode.NotFound, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                }
            }
        }

        val repo = RideRepositoryImpl(mockClient, AppConfig)
        val ok = repo.updatePublishedRide(rideId = "808", pricePerSeat = 450, routeDurationMinutes = 180)
        assertTrue(ok)
        assertNotNull(capturedUpdateBody)
        assertTrue(capturedUpdateBody!!.contains("\"allow_full_vehicle\":true"))
        assertTrue(capturedUpdateBody!!.contains("\"whole_car_price\":\"1500\""))
        assertTrue(capturedUpdateBody!!.contains("\"auto_accept_booking\":true"))
        assertTrue(capturedUpdateBody!!.contains("\"has_roof_rack\":true"))
        assertTrue(capturedUpdateBody!!.contains("\"seat_type\":2"))
    }

    @Test
    fun publishAndUpdateRideSendStopPricesAsDecimalStrings() = runTest {
        var createBody: String? = null
        var updateBody: String? = null
        val mockClient = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(json) }
            engine {
                addHandler { request ->
                    when (request.url.encodedPath) {
                        "/v1/rides/create/" -> {
                            createBody = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString()
                                ?: (request.body as? TextContent)?.text
                            respond(
                                content = """
                                    {
                                      "data": {
                                        "id": 909,
                                        "source": "Seohara",
                                        "destination": "Delhi",
                                        "pickup_latitude": "29.205900",
                                        "pickup_longitude": "78.463100",
                                        "destination_latitude": "28.613900",
                                        "destination_longitude": "77.209000",
                                        "start_time": "2026-10-18T08:00:00Z",
                                        "end_time": "2026-10-18T12:00:00Z",
                                        "price_per_seat": "450.00",
                                        "available_seats": 3,
                                        "stops": [
                                          { "id": 1, "location": "Noorpur", "latitude": "29.150000", "longitude": "78.410000", "sequence": 0, "price_per_seat": "350.00" }
                                        ]
                                      },
                                      "errors": null
                                    }
                                """.trimIndent(),
                                status = HttpStatusCode.Created,
                                headers = headersOf(HttpHeaders.ContentType, "application/json")
                            )
                        }
                        "/v1/rides/909/update/" -> {
                            updateBody = (request.body as? io.ktor.http.content.OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString()
                                ?: (request.body as? TextContent)?.text
                            respond(
                                content = """
                                    {
                                      "data": {
                                        "id": 909,
                                        "source": "Seohara",
                                        "destination": "Delhi",
                                        "start_time": "2026-10-18T08:00:00Z",
                                        "end_time": "2026-10-18T12:00:00Z",
                                        "price_per_seat": "450.00",
                                        "available_seats": 3,
                                        "stops": [
                                          { "id": 1, "location": "Noorpur", "sequence": 0, "price_per_seat": "320.00" }
                                        ]
                                      },
                                      "errors": null
                                    }
                                """.trimIndent(),
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json")
                            )
                        }
                        else -> respond(
                            content = """{"error": "Not Found"}""",
                            status = HttpStatusCode.NotFound,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            }
        }

        val repo = RideRepositoryImpl(mockClient, AppConfig)
        val published = repo.publishRide(
            origin = "Seohara",
            destination = "Delhi",
            stops = listOf("Noorpur"),
            departureDate = "2026-10-18",
            departureTime = "08:00 AM",
            arrivalDate = "2026-10-18",
            arrivalTime = "12:00 PM",
            totalSeats = 3,
            pricePerSeat = 450,
            destinationPrices = mapOf("Seohara" to 450, "Noorpur" to 350),
            originLocation = PlaceLocation("Seohara", latitude = 29.2059, longitude = 78.4631),
            destinationLocation = PlaceLocation("Delhi", latitude = 28.6139, longitude = 77.2090),
            pickupLocations = listOf(PlaceLocation("Noorpur", latitude = 29.1500, longitude = 78.4100))
        )
        assertNotNull(createBody)
        assertTrue(createBody!!.contains("\"price_per_seat\":\"350.00\""), "Expected decimal stop price in createBody: $createBody")
        assertEquals(350, published.destinationPrices["Noorpur"])

        val updated = repo.updatePublishedRide(
            rideId = "909",
            intermediateStops = listOf("Noorpur"),
            destinationPrices = mapOf("Seohara" to 450, "Noorpur" to 320),
            routeDurationMinutes = 240
        )
        assertTrue(updated)
        assertNotNull(updateBody)
        assertTrue(updateBody!!.contains("\"price_per_seat\":\"320.00\""), "Expected decimal stop price in updateBody: $updateBody")
    }

    @Test
    fun `bookRide sends ride_stop for shared seat stop and omits for origin or whole car`() = runTest {
        val capturedBodies = mutableListOf<String>()
        val mockClient = HttpClient(MockEngine { request ->
            if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                capturedBodies.add((request.body as TextContent).text)
                respond(
                    content = """{"data":{"id":901,"ride":105,"booking_type":1,"seats_booked":1,"booking_status":1,"source":"Chandpur","destination":"Delhi","total_amount":"320.00","ride_stop":43},"errors":null}""",
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond("{}", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(createJson()) }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)

        val stopResult = bookingRepo.bookRide(
            rideId = "105",
            pickupStopIndex = 2,
            seats = 1,
            source = "Chandpur",
            destination = "Delhi",
            pickupLatitude = 29.1369,
            pickupLongitude = 78.2683,
            destinationLatitude = 28.6139,
            destinationLongitude = 77.2090,
            bookingType = 1,
            isWholeCar = false,
            rideStopId = 43
        )
        assertTrue(stopResult.isSuccess)
        assertTrue(capturedBodies[0].contains("\"ride_stop\":43"), "Expected ride_stop=43 in: ${capturedBodies[0]}")

        val wholeCarResult = bookingRepo.bookRide(
            rideId = "105",
            pickupStopIndex = 2,
            seats = 3,
            source = "Chandpur",
            destination = "Delhi",
            pickupLatitude = 29.1369,
            pickupLongitude = 78.2683,
            destinationLatitude = 28.6139,
            destinationLongitude = 77.2090,
            bookingType = 2,
            isWholeCar = true,
            rideStopId = 43
        )
        assertTrue(wholeCarResult.isSuccess)
        assertFalse(capturedBodies[1].contains("ride_stop"), "Whole car must omit ride_stop in: ${capturedBodies[1]}")

        val originResult = bookingRepo.bookRide(
            rideId = "105",
            pickupStopIndex = 0,
            seats = 1,
            source = "Seohara",
            destination = "Delhi",
            pickupLatitude = 29.2059,
            pickupLongitude = 78.4631,
            destinationLatitude = 28.6139,
            destinationLongitude = 77.2090,
            bookingType = 1,
            isWholeCar = false,
            rideStopId = 43
        )
        assertTrue(originResult.isSuccess)
        assertFalse(capturedBodies[2].contains("ride_stop"), "Origin pickup must omit ride_stop in: ${capturedBodies[2]}")
    }

    @Test
    fun getBookingByIdUsesTrailingSlashOnRetrieveEndpoint() = runTest {
        var requestedPath = ""
        val mockClient = createMockHttpClient { request ->
            requestedPath = request.url.encodedPath
            respond(
                content = """
                    {
                      "data": {
                        "id": 42,
                        "uuid": "abc12345",
                        "seats_booked": 1,
                        "source": "Seohara",
                        "destination": "Delhi",
                        "total_amount": "450.00",
                        "booking_status": 2
                      },
                      "errors": null
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val booking = bookingRepo.getBookingById("42")
        assertNotNull(booking)
        assertEquals("/v1/rides/bookings/42/retrieve/", requestedPath)
        assertEquals("Confirmed", booking.status)
    }

    @Test
    fun getDriverRideBookingsAutoAcceptUpdatesReturnedBookingStatusOnlyOnSuccess() = runTest {
        RideStateManager.reset()
        val rideId = "777"
        RideStateManager.addOrUpdatePublishedRide(
            PublishedRideModel(
                id = rideId,
                origin = "Seohara",
                destination = "Delhi",
                dateTime = "2026-10-10 • 08:00 AM",
                departureDate = "Today",
                departureTime = "08:00 AM",
                vehicleName = "Swift",
                totalSeats = 4,
                filledSeats = 0,
                pricePerSeat = 450,
                autoAcceptBooking = true
            )
        )

        val mockClient = createMockHttpClient { request ->
            when {
                request.url.encodedPath == "/v1/rides/777/driver/bookings/" -> respond(
                    content = """
                        {
                          "data": [
                            { "id": 10, "seats_booked": 1, "source": "Seohara", "destination": "Delhi", "total_amount": "450", "booking_status": 1, "ride": 777 },
                            { "id": 11, "seats_booked": 1, "source": "Noorpur", "destination": "Delhi", "total_amount": "380", "booking_status": 1, "ride": 777 }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                request.url.encodedPath == "/v1/rides/driver/bookings/10/update/" -> respond(
                    content = """{"data":{},"errors":null}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                request.url.encodedPath == "/v1/rides/driver/bookings/11/update/" -> respond(
                    content = """{"errors":"Cannot accept"}""",
                    status = HttpStatusCode.BadRequest,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond(
                    content = "{}",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val bookings = bookingRepo.getDriverRideBookings(rideId)
        assertEquals(2, bookings.size)
        assertEquals("Confirmed", bookings.first { it.id == "10" }.status)
        assertEquals("Pending", bookings.first { it.id == "11" }.status)
    }

    @Test
    fun updatePublishedRideSendsStopIdAndThrowsOnUnresolvedStopCoordinates() = runTest {
        RideStateManager.reset()
        val rideId = "888"
        RideStateManager.addOrUpdatePublishedRide(
            PublishedRideModel(
                id = rideId,
                origin = "Seohara",
                destination = "Delhi",
                dateTime = "2026-10-10 • 08:00 AM",
                departureDate = "2026-10-10",
                departureTime = "08:00 AM",
                vehicleName = "Swift",
                totalSeats = 4,
                filledSeats = 0,
                pricePerSeat = 450,
                routeLocations = listOf(
                    com.juko.app.core.model.RouteLocation(
                        id = "src",
                        name = "Seohara",
                        order = 0,
                        isSource = true,
                        latitude = 29.2059,
                        longitude = 78.4631
                    ),
                    com.juko.app.core.model.RouteLocation(
                        id = "stop_42",
                        name = "Noorpur",
                        order = 1,
                        latitude = 29.1528,
                        longitude = 78.4146,
                        backendStopId = 42
                    ),
                    com.juko.app.core.model.RouteLocation(
                        id = "dst",
                        name = "Delhi",
                        order = 2,
                        isDestination = true,
                        latitude = 28.6139,
                        longitude = 77.2090
                    )
                )
            )
        )

        var capturedUpdateBody = ""
        val mockClient = createMockHttpClient { request ->
            if (request.url.encodedPath == "/v1/rides/888/update/" && request.method == HttpMethod.Put) {
                capturedUpdateBody = (request.body as TextContent).text
                respond(
                    content = """{"data":{},"errors":null}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"data":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val noResultsPlaces = object : PlacesAutocompleteService by DefaultPlacesAutocompleteService() {
            override suspend fun resolveCoordinatesForPlace(query: String): Pair<Double, Double>? = null
            override suspend fun calculateRouteDurationMinutes(
                origin: String,
                destination: String,
                originLoc: PlaceLocation?,
                destinationLoc: PlaceLocation?,
                pickupPoints: List<PlaceLocation>
            ): Int = 180
        }

        val rideRepo = RideRepositoryImpl(mockClient, AppConfig, placesService = noResultsPlaces)

        val updated = rideRepo.updatePublishedRide(
            rideId = rideId,
            origin = "Seohara",
            destination = "Delhi",
            intermediateStops = listOf("Noorpur"),
            departureDate = "2026-10-10",
            departureTime = "08:00 AM",
            totalSeats = 4,
            pricePerSeat = 450,
            routeDurationMinutes = 180
        )
        assertTrue(updated)
        assertTrue(capturedUpdateBody.contains("\"id\":42"), "Expected stop id=42 in: $capturedUpdateBody")

        var thrown: Throwable? = null
        try {
            rideRepo.updatePublishedRide(
                rideId = rideId,
                origin = "Seohara",
                destination = "Delhi",
                intermediateStops = listOf("UnknownNonexistentTownXYZ"),
                departureDate = "2026-10-10",
                departureTime = "08:00 AM",
                totalSeats = 4,
                pricePerSeat = 450,
                routeDurationMinutes = 180
            )
        } catch (e: Exception) {
            thrown = e
        }
        assertTrue(thrown is IllegalArgumentException, "Expected IllegalArgumentException, got: $thrown")
        assertTrue(thrown.message?.contains("UnknownNonexistentTownXYZ") == true)
    }

    @Test
    fun getDriverRideBookingsOfflineFallbackPreservesPassengerStatusInsteadOfConfirming() = runTest {
        RideStateManager.reset()
        val rideId = "offline_ride"
        RideStateManager.addOrUpdatePublishedRide(
            PublishedRideModel(
                id = rideId,
                origin = "Seohara",
                destination = "Delhi",
                dateTime = "2026-10-10 • 08:00 AM",
                departureDate = "2026-10-10",
                departureTime = "08:00 AM",
                vehicleName = "Swift",
                totalSeats = 4,
                filledSeats = 1,
                pricePerSeat = 450,
                passengersList = listOf(
                    com.juko.app.core.model.PassengerEntry(id = "p1", name = "Asha", boardingStop = "Seohara", seats = 1, totalFare = 450, status = "Pending", bookingStatus = 1),
                    com.juko.app.core.model.PassengerEntry(id = "p2", name = "Ravi", boardingStop = "Noorpur", seats = 1, totalFare = 380, status = "", bookingStatus = 0)
                )
            )
        )

        val mockClient = createMockHttpClient { respond(content = "{}", status = HttpStatusCode.NotFound) }
        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val bookings = bookingRepo.getDriverRideBookings(rideId)
        assertEquals(2, bookings.size)
        assertEquals("Pending", bookings.first { it.id == "p1" }.status)
        assertEquals("Unknown", bookings.first { it.id == "p2" }.status)
    }
}
