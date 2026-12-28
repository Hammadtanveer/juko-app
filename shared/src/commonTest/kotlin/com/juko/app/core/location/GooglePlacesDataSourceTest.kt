package com.juko.app.core.location

import com.juko.app.core.config.AndroidAppIdentity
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GooglePlacesDataSourceTest {

    private val originalApiKey = AppConfig.googlePlacesApiKey
    private val originalProxy = AppConfig.useBackendPlacesProxy
    private val originalIdentityProvider = AppConfig.androidAppIdentityProvider

    @BeforeTest
    fun setUp() {
        AppConfig.googlePlacesApiKey = "AIzaSyTestValidApiKey123"
        AppConfig.useBackendPlacesProxy = false
        AppConfig.androidAppIdentityProvider = { null }
    }

    @AfterTest
    fun tearDown() {
        AppConfig.googlePlacesApiKey = originalApiKey
        AppConfig.useBackendPlacesProxy = originalProxy
        AppConfig.androidAppIdentityProvider = originalIdentityProvider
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

    @Test
    fun modernApisAttachAndroidRestrictionHeadersAndKeepKeyOutOfDetailsUrl() = runTest {
        AppConfig.androidAppIdentityProvider = {
            AndroidAppIdentity(
                packageName = " in.co.juko ",
                sha1CertHex = "c5:6f:e9:50:26:ba:92:2d:b8:1f:e7:28:aa:9f:70:2e:af:b7:6b:00"
            )
        }
        val expectedCert = "C56FE95026BA922DB81FE728AA9F702EAFB76B00"
        val capturedRequests = mutableListOf<Triple<String, Map<String, String?>, String>>()

        val mockEngine = MockEngine { request ->
            val headers = mapOf(
                "X-Goog-Api-Key" to request.headers["X-Goog-Api-Key"],
                "X-Android-Package" to request.headers["X-Android-Package"],
                "X-Android-Cert" to request.headers["X-Android-Cert"]
            )
            capturedRequests.add(Triple(request.url.toString(), headers, request.method.value))
            val body = when {
                request.url.encodedPath.endsWith(":autocomplete") ->
                    """{"suggestions":[{"placePrediction":{"placeId":"place_1","structuredFormat":{"mainText":{"text":"Noorpur"},"secondaryText":{"text":"UP, India"}}}}]}"""
                request.url.encodedPath.startsWith("/v1/places/") ->
                    """{"id":"place_1","displayName":{"text":"Noorpur"},"formattedAddress":"Noorpur, UP, India","location":{"latitude":29.15,"longitude":78.41}}"""
                request.url.encodedPath.endsWith(":computeRoutes") ->
                    """{"routes":[{"duration":"7200s","distanceMeters":160000,"legs":[{"distanceMeters":160000}]}]}"""
                else -> "{}"
            }
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val dataSource = GooglePlacesDataSource(HttpClient(mockEngine))
        val predictions = dataSource.fetchPredictions("Noorpur", AppConfig.googlePlacesApiKey, "sess_1")
        val details = dataSource.fetchPlaceDetails("place_1", AppConfig.googlePlacesApiKey, "sess_1")
        val route = dataSource.calculateRouteDirections("Seohara", "Delhi", emptyList(), AppConfig.googlePlacesApiKey)

        assertEquals(1, predictions.size)
        assertEquals(29.15, details?.latitude)
        assertEquals(160000L, route?.distanceMeters)
        assertEquals(3, capturedRequests.size)

        for ((url, headers, _) in capturedRequests) {
            assertEquals(AppConfig.googlePlacesApiKey, headers["X-Goog-Api-Key"], "Missing X-Goog-Api-Key for $url")
            assertEquals("in.co.juko", headers["X-Android-Package"], "Missing X-Android-Package for $url")
            assertEquals(expectedCert, headers["X-Android-Cert"], "Wrong X-Android-Cert for $url")
            assertFalse(url.contains("key="), "API key must not appear in query string for $url")
        }
    }

    @Test
    fun legacyFallbacksAttachAndroidRestrictionHeaders() = runTest {
        AppConfig.androidAppIdentityProvider = {
            AndroidAppIdentity("in.co.juko", "C56FE95026BA922DB81FE728AA9F702EAFB76B00")
        }
        val legacyRequests = mutableListOf<Pair<String, Pair<String?, String?>>>()

        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            if (url.startsWith("https://maps.googleapis.com/")) {
                legacyRequests.add(url to (request.headers["X-Android-Package"] to request.headers["X-Android-Cert"]))
                respond(
                    content = """{"status":"REQUEST_DENIED","predictions":[],"routes":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val dataSource = GooglePlacesDataSource(HttpClient(mockEngine))
        dataSource.fetchPredictions("Noorpur", AppConfig.googlePlacesApiKey, "sess_1")
        dataSource.fetchPlaceDetails("place_1", AppConfig.googlePlacesApiKey, "sess_1")
        dataSource.calculateRouteDirections("Seohara", "Delhi", emptyList(), AppConfig.googlePlacesApiKey)

        assertEquals(3, legacyRequests.size)
        for ((url, headers) in legacyRequests) {
            assertEquals("in.co.juko", headers.first, "Missing X-Android-Package on legacy fallback $url")
            assertEquals("C56FE95026BA922DB81FE728AA9F702EAFB76B00", headers.second, "Missing X-Android-Cert on legacy fallback $url")
        }
    }

    @Test
    fun omitsAndroidRestrictionHeadersWhenIdentityMissingBlankOrUsingBackendProxy() = runTest {
        val observedHeaders = mutableListOf<Pair<String?, String?>>()
        val mockEngine = MockEngine { request ->
            observedHeaders.add(request.headers["X-Android-Package"] to request.headers["X-Android-Cert"])
            respond(
                content = """{"status":"OK","predictions":[],"suggestions":[]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val dataSource = GooglePlacesDataSource(HttpClient(mockEngine))

        // Null identity
        AppConfig.androidAppIdentityProvider = { null }
        dataSource.fetchPredictions("Delhi", AppConfig.googlePlacesApiKey, "sess_null")

        // Blank identity fields
        AppConfig.androidAppIdentityProvider = { AndroidAppIdentity("  ", "C56FE95026BA922DB81FE728AA9F702EAFB76B00") }
        dataSource.fetchPredictions("Delhi", AppConfig.googlePlacesApiKey, "sess_blank_pkg")

        // Valid identity, but backend proxy enabled -> must not leak Android headers to backend proxy
        AppConfig.androidAppIdentityProvider = { AndroidAppIdentity("in.co.juko", "C56FE95026BA922DB81FE728AA9F702EAFB76B00") }
        AppConfig.useBackendPlacesProxy = true
        dataSource.fetchPredictions("Delhi", AppConfig.googlePlacesApiKey, "sess_proxy")

        assertTrue(observedHeaders.isNotEmpty())
        for ((pkg, cert) in observedHeaders) {
            assertNull(pkg)
            assertNull(cert)
        }
    }

    @Test
    fun modernHttp200EmptyOrZeroDurationResultsDoNotFallBackToLegacyApi() = runTest {
        AppConfig.androidAppIdentityProvider = {
            AndroidAppIdentity("in.co.juko", "C56FE95026BA922DB81FE728AA9F702EAFB76B00")
        }
        val requestedUrls = mutableListOf<String>()

        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            requestedUrls.add(url)
            val body = when {
                request.url.encodedPath.endsWith(":autocomplete") -> "{}"
                request.url.encodedPath.startsWith("/v1/places/") -> """{"id":"place_1"}"""
                request.url.encodedPath.endsWith(":computeRoutes") -> """{"routes":[{"legs":[{}],"duration":"0s"}]}"""
                else -> error("Unexpected fallback request to $url")
            }
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val dataSource = GooglePlacesDataSource(HttpClient(mockEngine))
        val predictions = dataSource.fetchPredictions("zzzzqqqqxxxx999", AppConfig.googlePlacesApiKey, "sess_empty")
        val details = dataSource.fetchPlaceDetails("place_1", AppConfig.googlePlacesApiKey, "sess_empty")
        val route = dataSource.calculateRouteDirections("Seohara", "Seohara", emptyList(), AppConfig.googlePlacesApiKey)

        assertTrue(predictions.isEmpty())
        assertNull(details)
        assertNull(route)
        assertEquals(3, requestedUrls.size)
        for (url in requestedUrls) {
            assertFalse(url.startsWith("https://maps.googleapis.com/"), "Should not fall back to legacy API: $url")
            assertFalse(url.contains("key="), "API key must not appear in URL: $url")
        }
    }

    @Test
    fun encodesSpecialCharactersInPlaceDetailsAndLegacyFallbackUrls() = runTest {
        AppConfig.androidAppIdentityProvider = {
            AndroidAppIdentity("in.co.juko", "C56FE95026BA922DB81FE728AA9F702EAFB76B00")
        }
        val urls = mutableListOf<String>()

        val mockEngine = MockEngine { request ->
            urls.add(request.url.toString())
            if (request.url.encodedPath.startsWith("/v1/places/")) {
                respond(
                    content = """{"error":{"code":403,"status":"PERMISSION_DENIED"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"status":"REQUEST_DENIED","predictions":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val dataSource = GooglePlacesDataSource(HttpClient(mockEngine))
        dataSource.fetchPlaceDetails("place/with?q#f&special=chars", AppConfig.googlePlacesApiKey, "tok&a=b")

        assertEquals(2, urls.size)
        val modernUrl = urls[0]
        val legacyUrl = urls[1]
        assertTrue(modernUrl.contains("/v1/places/place%2Fwith%3Fq%23f"), "Modern placeId path delimiters not encoded: $modernUrl")
        assertTrue(modernUrl.contains("sessionToken=tok%26a%3Db"), "Modern sessionToken not encoded: $modernUrl")
        assertFalse(modernUrl.contains("key="), "Modern URL leaked key: $modernUrl")
        assertTrue(legacyUrl.contains("place_id=place%2Fwith%3Fq%23f%26special%3Dchars"), "Legacy place_id not encoded: $legacyUrl")
        assertTrue(legacyUrl.contains("sessiontoken=tok%26a%3Db"), "Legacy sessiontoken not encoded: $legacyUrl")
    }
}
