package com.juko.app.core.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.repository.SearchRepositoryImpl
import com.juko.app.core.network.createJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchProximityTest {

    @Test
    fun searchRidesComputesRealDepartureAndArrivalProximityDistances() = runTest {
        val responseJson = """
            {
              "data": [
                {
                  "id": 10,
                  "source": "Far Origin",
                  "destination": "Delhi",
                  "pickup_latitude": 29.5000,
                  "pickup_longitude": 78.8000,
                  "destination_latitude": 28.7000,
                  "destination_longitude": 77.3000,
                  "start_time": "2026-12-05T08:00:00Z",
                  "end_time": "2026-12-05T11:00:00Z",
                  "price_per_seat": "300",
                  "available_seats": 2,
                  "stops": []
                },
                {
                  "id": 11,
                  "source": "Nearby Origin",
                  "destination": "Delhi",
                  "pickup_latitude": 28.6200,
                  "pickup_longitude": 77.2200,
                  "destination_latitude": 28.6150,
                  "destination_longitude": 77.2100,
                  "start_time": "2026-12-05T09:00:00Z",
                  "end_time": "2026-12-05T12:00:00Z",
                  "price_per_seat": "350",
                  "available_seats": 3,
                  "allow_full_vehicle": true,
                  "whole_car_price": "1200",
                  "stops": []
                }
              ]
            }
        """.trimIndent()

        val client = HttpClient(MockEngine {
            respond(
                content = responseJson,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) { install(ContentNegotiation) { json(createJson()) } }

        val repo = SearchRepositoryImpl(client, AppConfig)
        val rides = repo.searchRides(
            origin = "Connaught Place",
            destination = "India Gate",
            date = "2026-12-05",
            seats = 1,
            originLat = 28.6300,
            originLng = 77.2180,
            destLat = 28.6129,
            destLng = 77.2295
        ).first()

        assertEquals(2, rides.size)
        val farRide = rides.first { it.id == "10" }
        val nearRide = rides.first { it.id == "11" }

        assertTrue(nearRide.departureDistanceKm < 5.0, "Nearby pickup should be < 5 km, was ${nearRide.departureDistanceKm}")
        assertTrue(farRide.departureDistanceKm > 100.0, "Far pickup should be > 100 km, was ${farRide.departureDistanceKm}")
        assertTrue(nearRide.departureDistanceKm < farRide.departureDistanceKm)
        assertTrue(nearRide.arrivalDistanceKm < farRide.arrivalDistanceKm)
        assertEquals(true, nearRide.allowFullVehicle)
        assertEquals(1200, nearRide.wholeCarPrice)
        assertEquals(false, farRide.allowFullVehicle)
        assertEquals(null, farRide.wholeCarPrice)
        assertEquals(false, farRide.isDriverVerified)
        client.close()
    }

    @Test
    fun formatCoordinateAvoidsScientificNotationAndSearchSerializesDecimalStringsAndTime() = runTest {
        var capturedRequestBody: String? = null
        val client = HttpClient(MockEngine { request ->
            capturedRequestBody = (request.body as? io.ktor.http.content.TextContent)?.text
            respond(
                content = """{"data":[]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) { install(ContentNegotiation) { json(createJson()) } }

        val repo = SearchRepositoryImpl(client, AppConfig)
        assertEquals("0.00001", repo.formatCoordinate(0.00001))
        assertEquals("-0.00001", repo.formatCoordinate(-0.00001))

        repo.searchRidesSync(
            origin = "Origin",
            destination = "Dest",
            originLat = 28.6139,
            originLng = 77.2090,
            destLat = 27.1767,
            destLng = 78.0081,
            date = "2026-12-10",
            time = "08:30 AM",
            seats = 2
        )

        assertTrue(capturedRequestBody!!.contains("\"pickup_latitude\":\"28.6139\""))
        assertTrue(capturedRequestBody!!.contains("\"time\":\"08:30:00\""))
        client.close()
    }
}
