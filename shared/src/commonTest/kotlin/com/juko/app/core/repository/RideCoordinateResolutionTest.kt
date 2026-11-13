package com.juko.app.core.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.data.repository.RideRepositoryImpl
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.location.PlaceSuggestion
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.network.createJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RideCoordinateResolutionTest {

    private val json = createJson()

    @BeforeTest
    fun setup() {
        AppConfig.environment = AppEnvironment.DEV
        AppConfig.customBaseUrl = null
        RideStateManager.reset()
    }

    private class TestPlacesService(
        var detailsMap: Map<String, PlaceLocation> = emptyMap(),
        var resolveMap: Map<String, Pair<Double, Double>> = emptyMap()
    ) : PlacesAutocompleteService {
        val detailsCalls = mutableListOf<String>()
        val resolveCalls = mutableListOf<String>()

        override suspend fun searchPlaces(query: String): List<PlaceSuggestion> = emptyList()

        override suspend fun getPlaceDetails(placeId: String): PlaceLocation? {
            detailsCalls.add(placeId)
            return detailsMap[placeId]
        }

        override suspend fun calculateRouteDurationMinutes(
            origin: String,
            destination: String,
            originLoc: PlaceLocation?,
            destinationLoc: PlaceLocation?,
            pickupPoints: List<PlaceLocation>
        ): Int = 90

        override suspend fun resolveCoordinatesForPlace(query: String): Pair<Double, Double>? {
            resolveCalls.add(query)
            return resolveMap[query]
        }
    }

    private fun successfulRideResponse(): String = """
        {
          "data": {
            "id": 101,
            "driver": 1,
            "vehicle": 1,
            "source": "Mumbai",
            "destination": "Pune",
            "start_time": "2026-10-02T08:00:00Z",
            "end_time": "2026-10-02T11:00:00Z",
            "price_per_seat": "450",
            "available_seats": 3,
            "allow_full_vehicle": false,
            "whole_car_price": null,
            "auto_accept_booking": false,
            "seat_options": [],
            "stops": []
          },
          "errors": null
        }
    """.trimIndent()

    // 1. Valid selected Google Place with available coordinates publishes using those exact coordinates
    @Test
    fun validSelectedGooglePlaceWithCoordinatesPublishesUsingExactCoordinates() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine { request ->
            capturedBody = (request.body as? TextContent)?.text
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val placesService = TestPlacesService()
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = placesService)

        val published = repo.publishRide(
            origin = "Mumbai Central",
            destination = "Pune Station",
            stops = emptyList(),
            originLocation = PlaceLocation("Mumbai Central", placeId = "mumbai_id", latitude = 18.9696, longitude = 72.8193),
            destinationLocation = PlaceLocation("Pune Station", placeId = "pune_id", latitude = 18.5284, longitude = 73.8739)
        )

        assertEquals("101", published.id)
        val payload = json.parseToJsonElement(capturedBody!!) as JsonObject
        assertEquals("18.9696", payload["pickup_latitude"]?.jsonPrimitive?.content)
        assertEquals("72.8193", payload["pickup_longitude"]?.jsonPrimitive?.content)
        assertEquals("18.5284", payload["destination_latitude"]?.jsonPrimitive?.content)
        assertEquals("73.8739", payload["destination_longitude"]?.jsonPrimitive?.content)

        // Verifies no redundant geocoding lookup when coordinates are already present
        assertEquals(0, placesService.detailsCalls.size)
        assertEquals(0, placesService.resolveCalls.size)
    }

    // 2. Place ID requiring a details lookup resolves to the correct coordinates
    @Test
    fun placeIdRequiringDetailsLookupResolvesToCorrectCoordinates() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine { request ->
            capturedBody = (request.body as? TextContent)?.text
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val placesService = TestPlacesService(
            detailsMap = mapOf(
                "blr_airport_id" to PlaceLocation("BLR Airport", latitude = 13.1986, longitude = 77.7066)
            )
        )
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = placesService)

        repo.publishRide(
            origin = "Bengaluru Airport",
            destination = "Mysuru Palace",
            stops = emptyList(),
            originLocation = PlaceLocation("Bengaluru Airport", placeId = "blr_airport_id", latitude = null, longitude = null),
            destinationLocation = PlaceLocation("Mysuru Palace", latitude = 12.3052, longitude = 76.6552)
        )

        assertTrue(placesService.detailsCalls.contains("blr_airport_id"))
        val payload = json.parseToJsonElement(capturedBody!!) as JsonObject
        assertEquals("13.1986", payload["pickup_latitude"]?.jsonPrimitive?.content)
        assertEquals("77.7066", payload["pickup_longitude"]?.jsonPrimitive?.content)
    }

    // 3. Failed Google Places or geocoding request prevents publication
    @Test
    fun failedGooglePlacesOrGeocodingRequestPreventsPublication() = runTest {
        var httpRequestsMade = 0
        val mockClient = HttpClient(MockEngine {
            httpRequestsMade++
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        })

        val placesService = TestPlacesService() // Empty detailsMap and resolveMap
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = placesService)

        val exception = assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Unknown Ghost Town",
                destination = "Known City",
                stops = emptyList(),
                originLocation = PlaceLocation("Unknown Ghost Town", placeId = "unknown_ghost_id"),
                destinationLocation = PlaceLocation("Known City", latitude = 18.5284, longitude = 73.8739)
            )
        }

        assertTrue(exception.message?.contains("Unable to resolve valid geographic coordinates for departure location") == true)
        assertEquals(0, httpRequestsMade, "No network request must be sent when coordinates fail to resolve")
    }

    // 4. Selected place with missing coordinates cannot silently use fallback coordinates
    @Test
    fun selectedPlaceWithMissingCoordinatesCannotSilentlyUseFallbackCoordinates() = runTest {
        var httpRequestsMade = 0
        val mockClient = HttpClient(MockEngine {
            httpRequestsMade++
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        })

        val placesService = TestPlacesService()
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = placesService)

        val exception = assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Unresolved Origin",
                destination = "Unresolved Destination",
                stops = emptyList()
            )
        }

        assertTrue(exception.message?.contains("Unable to resolve valid geographic coordinates") == true)
        assertEquals(0, httpRequestsMade, "Silent fallback to New Delhi (28.6139, 77.2090) must never occur")
    }

    // 5. Invalid latitude and longitude values are rejected
    @Test
    fun invalidLatitudeAndLongitudeValuesAreRejected() = runTest {
        var httpRequestsMade = 0
        val mockClient = HttpClient(MockEngine {
            httpRequestsMade++
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        })

        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = TestPlacesService())

        // Out of bounds latitude (> 90)
        assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Bad Lat",
                destination = "Valid Dest",
                stops = emptyList(),
                originLocation = PlaceLocation("Bad Lat", latitude = 95.0, longitude = 72.8193),
                destinationLocation = PlaceLocation("Valid Dest", latitude = 18.5284, longitude = 73.8739)
            )
        }

        // Out of bounds longitude (> 180)
        assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Valid Origin",
                destination = "Bad Lng",
                stops = emptyList(),
                originLocation = PlaceLocation("Valid Origin", latitude = 18.9696, longitude = 72.8193),
                destinationLocation = PlaceLocation("Bad Lng", latitude = 18.5284, longitude = 185.0)
            )
        }

        // NaN latitude
        assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "NaN Lat",
                destination = "Valid Dest",
                stops = emptyList(),
                originLocation = PlaceLocation("NaN Lat", latitude = Double.NaN, longitude = 72.8193),
                destinationLocation = PlaceLocation("Valid Dest", latitude = 18.5284, longitude = 73.8739)
            )
        }

        // Infinite longitude
        assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Valid Origin",
                destination = "Inf Lng",
                stops = emptyList(),
                originLocation = PlaceLocation("Valid Origin", latitude = 18.9696, longitude = 72.8193),
                destinationLocation = PlaceLocation("Inf Lng", latitude = 18.5284, longitude = Double.POSITIVE_INFINITY)
            )
        }

        assertEquals(0, httpRequestsMade)
    }

    // 6. Valid manually selected map location remains supported
    @Test
    fun validManuallySelectedMapLocationRemainsSupported() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine { request ->
            capturedBody = (request.body as? TextContent)?.text
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            install(ContentNegotiation) { json(json) }
        }

        val placesService = TestPlacesService()
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = placesService)

        val manualOrigin = PlaceLocation(name = "Custom Highway Marker", latitude = 15.2993, longitude = 74.1240, isConfirmed = true)
        val manualDest = PlaceLocation(name = "Beach Shack Pin", latitude = 15.5494, longitude = 73.7535, isConfirmed = true)

        val published = repo.publishRide(
            origin = "Custom Highway Marker",
            destination = "Beach Shack Pin",
            stops = emptyList(),
            originLocation = manualOrigin,
            destinationLocation = manualDest
        )

        assertEquals("101", published.id)
        val payload = json.parseToJsonElement(capturedBody!!) as JsonObject
        assertEquals("15.2993", payload["pickup_latitude"]?.jsonPrimitive?.content)
        assertEquals("74.124", payload["pickup_longitude"]?.jsonPrimitive?.content)
        assertEquals("15.5494", payload["destination_latitude"]?.jsonPrimitive?.content)
        assertEquals("73.7535", payload["destination_longitude"]?.jsonPrimitive?.content)

        assertEquals(0, placesService.detailsCalls.size)
        assertEquals(0, placesService.resolveCalls.size)
    }

    // 7. Failed origin lookup and failed destination lookup are handled independently
    @Test
    fun failedOriginAndFailedDestinationAreHandledIndependently() = runTest {
        val repo = RideRepositoryImpl(HttpClient(MockEngine { respond("") }), AppConfig, placesService = TestPlacesService())

        // Origin fails, destination is valid
        val originError = assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Unresolved Departure",
                destination = "Valid Destination",
                stops = emptyList(),
                originLocation = null,
                destinationLocation = PlaceLocation("Valid Destination", latitude = 18.5284, longitude = 73.8739)
            )
        }
        assertTrue(originError.message?.contains("departure location: 'Unresolved Departure'") == true)

        // Origin is valid, destination fails
        val destError = assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Valid Origin",
                destination = "Unresolved Destination",
                stops = emptyList(),
                originLocation = PlaceLocation("Valid Origin", latitude = 18.9696, longitude = 72.8193),
                destinationLocation = null
            )
        }
        assertTrue(destError.message?.contains("destination: 'Unresolved Destination'") == true)
    }

    // 8. No ride-publishing request is sent when required coordinates are invalid
    @Test
    fun noRidePublishingRequestIsSentWhenRequiredCoordinatesAreInvalid() = runTest {
        var networkCalls = 0
        val mockClient = HttpClient(MockEngine {
            networkCalls++
            respond(successfulRideResponse(), HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        })

        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = TestPlacesService())

        assertFailsWith<IllegalArgumentException> {
            repo.publishRide(
                origin = "Unresolved City",
                destination = "Valid City",
                stops = emptyList(),
                originLocation = PlaceLocation("Unresolved City", latitude = null, longitude = null),
                destinationLocation = PlaceLocation("Valid City", latitude = 18.5284, longitude = 73.8739)
            )
        }

        assertEquals(0, networkCalls, "Publishing HTTP request must never be dispatched when coordinates are invalid")
    }

    // 9. Update published ride rejects unresolvable coordinates without mutating local state or sending fallback
    @Test
    fun updatePublishedRideRejectsUnresolvableCoordinates() = runTest {
        val originalRide = RideStateManager.publishRide(
            origin = "Original Departure",
            destination = "Original Destination",
            stops = emptyList()
        )

        var updatePutCalls = 0
        val mockClient = HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Put) {
                updatePutCalls++
            }
            respond(successfulRideResponse(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })

        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = TestPlacesService())

        val result = repo.updatePublishedRide(
            rideId = "101",
            origin = "Unresolvable Place",
            destination = "Another Unresolvable Place"
        )

        assertFalse(result, "Update must fail when coordinates cannot be resolved")
        assertEquals(0, updatePutCalls, "No PUT request must be sent when coordinates are unresolvable")
        val currentRide = RideStateManager.publishedRides.value.first { it.id == originalRide.id }
        assertEquals("Original Departure", currentRide.origin, "Local state must not be mutated when update validation fails")
    }

    // 10. Update published ride does not mutate local state when backend returns error
    @Test
    fun updatePublishedRideDoesNotMutateLocalStateWhenBackendReturnsError() = runTest {
        val originalRide = RideStateManager.publishRide(
            origin = "Valid Origin",
            destination = "Valid Destination",
            stops = emptyList()
        )

        val mockClient = HttpClient(MockEngine {
            respond(
                content = """{"errors": {"detail": "Server rejected update"}}""",
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        })

        val placesService = TestPlacesService(
            resolveMap = mapOf(
                "New City" to Pair(28.6139, 77.2090),
                "Valid Destination" to Pair(27.1767, 78.0081)
            )
        )
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = placesService)

        assertFailsWith<IllegalStateException> {
            repo.updatePublishedRide(
                rideId = "101",
                origin = "New City",
                destination = "Valid Destination"
            )
        }

        val currentRide = RideStateManager.publishedRides.value.first { it.id == originalRide.id }
        assertEquals("Valid Origin", currentRide.origin, "Local state must remain untouched when remote update fails")
    }
    @Test
    fun updateRideUsesCalculatedDurationAcrossMidnight() = runTest {
        var capturedBody: String? = null
        val mockClient = HttpClient(MockEngine { request ->
            capturedBody = (request.body as TextContent).text
            respond(successfulRideResponse(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(json) } }
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = TestPlacesService(
            resolveMap = mapOf("Origin" to (28.6 to 77.2), "Destination" to (27.1 to 78.0))
        ))
        repo.updatePublishedRide(
            rideId = "101", origin = "Origin", destination = "Destination",
            departureDate = "31 Dec 2026", departureTime = "11:00 PM", routeDurationMinutes = 180
        )
        val payload = json.parseToJsonElement(capturedBody!!) as JsonObject
        val start = kotlinx.datetime.Instant.parse(payload.getValue("start_time").jsonPrimitive.content)
        val end = kotlinx.datetime.Instant.parse(payload.getValue("end_time").jsonPrimitive.content)
        assertEquals(180L * 60, (end - start).inWholeSeconds)
        val endLocal = end.toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
        assertEquals(2027, endLocal.year)
        assertEquals(1, endLocal.monthNumber)
        assertEquals(1, endLocal.dayOfMonth)
        assertEquals(2, endLocal.hour)
    }

    @Test
    fun updateRideRejectsInvalidDurationBeforeSending() = runTest {
        var calls = 0
        val mockClient = HttpClient(MockEngine { calls++; respond(successfulRideResponse()) })
        val repo = RideRepositoryImpl(mockClient, AppConfig, placesService = TestPlacesService(
            resolveMap = mapOf("Origin" to (28.6 to 77.2), "Destination" to (27.1 to 78.0))
        ))
        assertFailsWith<IllegalArgumentException> {
            repo.updatePublishedRide(
                rideId = "101", origin = "Origin", destination = "Destination",
                departureDate = "11 Nov 2026", departureTime = "7:45 PM", routeDurationMinutes = 0
            )
        }
        assertEquals(0, calls)
    }

}
