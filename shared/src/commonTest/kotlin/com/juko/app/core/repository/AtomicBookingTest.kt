package com.juko.app.core.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.data.repository.BookingRepositoryImpl
import com.juko.app.core.network.createJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.io.IOException
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AtomicBookingTest {

    private val json = createJson()

    private suspend fun attempt(repository: BookingRepositoryImpl, seats: Int = 2) = repository.bookRide(
        rideId = "888", pickupStopIndex = 0, seats = seats, isFrontSeat = false,
        source = "Mumbai", destination = "Pune",
        pickupLatitude = 18.9696, pickupLongitude = 72.8193,
        destinationLatitude = 18.5284, destinationLongitude = 73.8739
    )

    @Test
    fun retryAfterLostResponseReusesTheOriginalKeyAndPayload() = runTest {
        val keys = mutableListOf<String?>()
        val bodies = mutableListOf<String>()
        val client = HttpClient(MockEngine { request ->
            keys += request.headers["X-Idempotency-Key"]
            bodies += (request.body as TextContent).text
            if (keys.size == 1) throw IOException("Response lost after server commit")
            respond(successfulBookingJson(seats = 2, seatType = 1), HttpStatusCode.Created)
        }) { install(ContentNegotiation) { json(json) } }
        val repository = BookingRepositoryImpl(client, AppConfig)
        assertTrue(attempt(repository).isFailure)
        assertTrue(attempt(repository).isSuccess)
        assertEquals(2, keys.size)
        assertNotNull(keys[0])
        assertEquals(keys[0], keys[1])
        assertEquals(bodies[0], bodies[1])
        client.close()
    }

    @Test
    fun unknownBookingOutcomePreventsChangingPayloadAndSendingAnotherOperation() = runTest {
        var requests = 0
        val client = HttpClient(MockEngine { requests++; throw IOException("Response lost") }) {
            install(ContentNegotiation) { json(json) }
        }
        val repository = BookingRepositoryImpl(client, AppConfig)
        assertTrue(attempt(repository, seats = 2).isFailure)
        val changedSelection = attempt(repository, seats = 3)
        assertTrue(changedSelection.isFailure)
        assertTrue(changedSelection.exceptionOrNull()?.message.orEmpty().contains("unknown outcome"))
        assertEquals(1, requests)
        client.close()
    }

    @Test
    fun overlappingBookingActionsDoNotDispatchTwice() = runTest {
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var requests = 0
        val client = HttpClient(MockEngine {
            requests++
            entered.complete(Unit)
            finish.await()
            respond(successfulBookingJson(seats = 2, seatType = 1), HttpStatusCode.Created)
        }) { install(ContentNegotiation) { json(json) } }
        val repository = BookingRepositoryImpl(client, AppConfig)
        val first = async { attempt(repository) }
        entered.await()
        assertTrue(attempt(repository).isFailure)
        finish.complete(Unit)
        assertTrue(first.await().isSuccess)
        assertEquals(1, requests)
        client.close()
    }

    @Test
    fun unavailableFrontSeatDoesNotDispatchABooking() = runTest {
        var requests = 0
        val client = HttpClient(MockEngine { requests++; respond("{}") })
        val result = BookingRepositoryImpl(client, AppConfig).bookRide(
            rideId = "888", pickupStopIndex = 0, seats = 1, isFrontSeat = true,
            isFrontSeatAvailable = false, source = "Mumbai", destination = "Pune",
            pickupLatitude = 18.9696, pickupLongitude = 72.8193,
            destinationLatitude = 18.5284, destinationLongitude = 73.8739
        )
        assertTrue(result.isFailure)
        assertEquals(0, requests)
        client.close()
    }

    @BeforeTest
    fun setup() {
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
        RideStateManager.reset()
    }

    private fun successfulBookingJson(seats: Int = 3, seatType: Int = 2): String = """
        {
          "data": {
            "id": 201,
            "uuid": "uuid_booking_201",
            "ride": 888,
            "customer": 10,
            "seats_booked": $seats,
            "booking_type": 1,
            "seat_type": $seatType,
            "source": "Mumbai",
            "destination": "Pune",
            "source_point": { "latitude": 18.9696, "longitude": 72.8193 },
            "destination_point": { "latitude": 18.5284, "longitude": 73.8739 },
            "total_amount": "1350.00",
            "booking_status": 1,
            "reason": null,
            "payment_mode": 1
          },
          "errors": null
        }
    """.trimIndent()

    // 7. A multi-seat selection sends one atomic booking request
    @Test
    fun multiSeatSelectionSendsSingleAtomicBookingRequest() = runTest {
        var requestCount = 0
        var capturedBody: String? = null
        var capturedIdempotencyKey: String? = null

        val mockClient = HttpClient(MockEngine { request ->
            if (request.url.encodedPath == "/v1/rides/bookings/create/") {
                requestCount++
                capturedBody = (request.body as? TextContent)?.text
                capturedIdempotencyKey = request.headers["X-Idempotency-Key"]
                respond(
                    content = successfulBookingJson(seats = 3, seatType = 2),
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond("Not Found", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "888",
            pickupStopIndex = 0,
            seats = 3,
            isFrontSeat = true,
            passengerName = "Aarav Sharma",
            source = "Mumbai",
            destination = "Pune",
            pickupLatitude = 18.9696,
            pickupLongitude = 72.8193,
            destinationLatitude = 18.5284,
            destinationLongitude = 73.8739
        )

        assertTrue(result.isSuccess, "Atomic multi-seat booking must succeed")
        val booking = result.getOrThrow()
        assertEquals(3, booking.seatsBooked)
        assertEquals("201", booking.id)

        // Verifies exactly ONE atomic request was sent (never split sequentially)
        assertEquals(1, requestCount, "Multi-seat booking must be sent in a single atomic request")
        assertTrue(capturedBody!!.contains("\"seats_booked\":3"))
        assertTrue(capturedBody!!.contains("\"seat_type\":2"))
        assertNotNull(capturedIdempotencyKey, "Request must have an X-Idempotency-Key header")

        // Verifies only 1 customer booking exists in local state
        assertEquals(1, RideStateManager.customerBookings.value.size)
    }

    // 8. A server failure is reported without falsely showing a successful booking or leaving partial state
    @Test
    fun serverFailureIsReportedWithoutLeavingPartialBookingOrCallingCancelRollback() = runTest {
        var createRequestCount = 0
        var cancelRequestCount = 0

        val mockClient = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/rides/bookings/create/" -> {
                    createRequestCount++
                    respond(
                        content = """{"data": null, "errors": "Not enough seats available"}""",
                        status = HttpStatusCode.BadRequest,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
                else -> {
                    if (request.url.encodedPath.contains("/update/")) {
                        cancelRequestCount++
                    }
                    respond("Not Found", HttpStatusCode.NotFound)
                }
            }
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "888",
            pickupStopIndex = 0,
            seats = 3,
            isFrontSeat = true,
            source = "Mumbai",
            destination = "Pune",
            pickupLatitude = 18.9696,
            pickupLongitude = 72.8193,
            destinationLatitude = 18.5284,
            destinationLongitude = 73.8739
        )

        assertTrue(result.isFailure, "Booking must report failure when server rejects reservation")
        assertEquals(1, createRequestCount, "Exactly 1 booking request was dispatched")
        assertEquals(0, cancelRequestCount, "No compensating cancellation rollback should be attempted")
        assertEquals(0, RideStateManager.customerBookings.value.size, "No partial customer booking should be stored")
    }

    // 9. Ambiguous network failures are handled cleanly without falsely reporting success
    @Test
    fun ambiguousNetworkFailurePropagatesFailureCleanlyWithoutCreatingLocalBookings() = runTest {
        val mockClient = HttpClient(MockEngine {
            throw IOException("Socket timeout connecting to /v1/rides/bookings/create/")
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "888",
            pickupStopIndex = 0,
            seats = 2,
            isFrontSeat = true,
            source = "Mumbai",
            destination = "Pune",
            pickupLatitude = 18.9696,
            pickupLongitude = 72.8193,
            destinationLatitude = 18.5284,
            destinationLongitude = 73.8739
        )

        assertTrue(result.isFailure, "Network timeout must result in Result.failure")
        assertEquals(0, RideStateManager.customerBookings.value.size, "No local bookings recorded on network failure")
    }

    // 10. Existing single-seat booking behavior remains correct
    @Test
    fun singleSeatBookingBehaviorRemainsCorrect() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine { request ->
            capturedBody = (request.body as? TextContent)?.text
            respond(
                content = successfulBookingJson(seats = 1, seatType = 1),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "888",
            pickupStopIndex = 0,
            seats = 1,
            isFrontSeat = false,
            passengerName = "Single Passenger",
            source = "Mumbai",
            destination = "Pune",
            pickupLatitude = 18.9696,
            pickupLongitude = 72.8193,
            destinationLatitude = 18.5284,
            destinationLongitude = 73.8739
        )

        assertTrue(result.isSuccess)
        val booking = result.getOrThrow()
        assertEquals(1, booking.seatsBooked)
        assertTrue(capturedBody!!.contains("\"seats_booked\":1"))
        assertTrue(capturedBody!!.contains("\"seat_type\":1"))
        assertEquals(1, RideStateManager.customerBookings.value.size)
    }
@Test
    fun unresolvedCoordinatesFailBookingWithoutDelhiFallback() = runTest {
        var httpRequestsMade = 0
        val mockClient = HttpClient(MockEngine {
            httpRequestsMade++
            respond(
                content = successfulBookingJson(seats = 1, seatType = 1),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        })

        val bookingRepo = BookingRepositoryImpl(mockClient, AppConfig)
        val result = bookingRepo.bookRide(
            rideId = "888",
            pickupStopIndex = 0,
            seats = 1,
            isFrontSeat = false,
            passengerName = "Unknown Passenger",
            source = "Unresolvable Place A",
            destination = "Unresolvable Place B",
            pickupLatitude = null,
            pickupLongitude = null,
            destinationLatitude = null,
            destinationLongitude = null
        )

        assertTrue(result.isFailure, "Booking must fail when coordinates cannot be resolved")
        assertEquals(0, httpRequestsMade, "No network request should be made with unresolvable coordinates")
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(result.exceptionOrNull()?.message?.contains("Unable to resolve valid geographic coordinates") == true)
    }
}
