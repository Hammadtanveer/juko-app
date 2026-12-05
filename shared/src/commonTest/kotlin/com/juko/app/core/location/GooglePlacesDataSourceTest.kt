package com.juko.app.core.location

import com.juko.app.core.config.AppConfig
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GooglePlacesDataSourceTest {

    private val originalApiKey = AppConfig.googlePlacesApiKey
    private val originalProxy = AppConfig.useBackendPlacesProxy

    @BeforeTest
    fun setUp() {
        AppConfig.googlePlacesApiKey = "AIzaSyTestValidApiKey123"
        AppConfig.useBackendPlacesProxy = false
    }

    @AfterTest
    fun tearDown() {
        AppConfig.googlePlacesApiKey = originalApiKey
        AppConfig.useBackendPlacesProxy = originalProxy
    }

    @Test
    fun fetchPredictionsIncludesRegionsAndIndiaFilterInModernApi() = runTest {
        var capturedBody: String? = null

        val mockEngine = MockEngine { request ->
            assertEquals("https://places.googleapis.com/v1/places:autocomplete", request.url.toString())
            capturedBody = (request.body as? TextContent)?.text
            respond(
                content = """
                    {
                        "suggestions": [
                            {
                                "placePrediction": {
                                    "placeId": "ChIJL_P_CXMEDTkRw0ZiGTVITQI",
                                    "structuredFormat": {
                                        "mainText": { "text": "Indira Nagar" },
                                        "secondaryText": { "text": "Lucknow, Uttar Pradesh, India" }
                                    }
                                }
                            }
                        ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }

        val dataSource = GooglePlacesDataSource(client)
        val results = dataSource.fetchPredictions("Indira", AppConfig.googlePlacesApiKey, "sess_123")

        assertEquals(1, results.size)
        assertEquals("Indira Nagar", results.first().primaryText)
        assertEquals("Lucknow, Uttar Pradesh, India", results.first().secondaryText)

        // Verify captured JSON body contains includedPrimaryTypes with (regions)
        val json = Json { ignoreUnknownKeys = true }
        val root = json.parseToJsonElement(capturedBody!!).jsonObject
        val primaryTypes = root["includedPrimaryTypes"]?.jsonArray?.map { it.jsonPrimitive.content }
        assertEquals(listOf("(regions)"), primaryTypes)

        val regionCodes = root["includedRegionCodes"]?.jsonArray?.map { it.jsonPrimitive.content }
        assertEquals(listOf("in"), regionCodes)
    }

    @Test
    fun fetchPredictionsIncludesRegionsInBackendProxy() = runTest {
        AppConfig.useBackendPlacesProxy = true
        var capturedUrl: String? = null

        val mockEngine = MockEngine { request ->
            capturedUrl = request.url.toString()
            respond(
                content = """{"status": "OK", "predictions": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val client = HttpClient(mockEngine)
        val dataSource = GooglePlacesDataSource(client)
        dataSource.fetchPredictions("Delhi", AppConfig.googlePlacesApiKey, "sess_456")

        assertTrue(capturedUrl?.contains("types=(regions)") == true)
        assertTrue(capturedUrl?.contains("components=country:in") == true)
    }

    @Test
    fun calculateRouteSummaryComputesPerLegRoadDistancesAndHaversineFallback() = runTest {
        val originalKey = AppConfig.googlePlacesApiKey
        try {
            AppConfig.googlePlacesApiKey = "test_key"
            val mockEngine = MockEngine { request ->
                assertTrue(request.headers["X-Goog-FieldMask"]?.contains("routes.legs.distanceMeters") == true)
                respond(
                    content = """
                        {
                          "routes": [
                            {
                              "duration": "7200s",
                              "distanceMeters": 160000,
                              "legs": [
                                {"distanceMeters": 50000},
                                {"distanceMeters": 110000}
                              ]
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
            val service = DefaultPlacesAutocompleteService(GooglePlacesDataSource(HttpClient(mockEngine)))
            val summary = service.calculateRouteSummary(
                origin = "Seohara",
                destination = "Delhi",
                originLoc = PlaceLocation("Seohara", latitude = 29.21, longitude = 78.58, isConfirmed = true),
                destinationLoc = PlaceLocation("Delhi", latitude = 28.61, longitude = 77.21, isConfirmed = true),
                pickupPoints = listOf(PlaceLocation("Noorpur", latitude = 29.15, longitude = 78.41, isConfirmed = true))
            )

            assertEquals(120, summary.durationMinutes)
            assertEquals(160.0, summary.distancesToDestinationKm["Seohara"])
            assertEquals(110.0, summary.distancesToDestinationKm["Noorpur"])

            // Verify Haversine fallback when API key is not configured
            AppConfig.googlePlacesApiKey = ""
            val fallbackSummary = service.calculateRouteSummary(
                origin = "Seohara",
                destination = "Delhi",
                originLoc = PlaceLocation("Seohara", latitude = 29.21, longitude = 78.58, isConfirmed = true),
                destinationLoc = PlaceLocation("Delhi", latitude = 28.61, longitude = 77.21, isConfirmed = true),
                pickupPoints = listOf(PlaceLocation("Noorpur", latitude = 29.15, longitude = 78.41, isConfirmed = true))
            )
            val seoharaKm = fallbackSummary.distancesToDestinationKm["Seohara"] ?: 0.0
            val noorpurKm = fallbackSummary.distancesToDestinationKm["Noorpur"] ?: 0.0
            assertTrue(seoharaKm > 100.0 && seoharaKm < 200.0)
            assertTrue(noorpurKm > 90.0 && noorpurKm < seoharaKm)
        } finally {
            AppConfig.googlePlacesApiKey = originalKey
        }
    }
}
