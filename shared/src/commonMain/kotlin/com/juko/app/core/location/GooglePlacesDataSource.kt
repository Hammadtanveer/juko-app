package com.juko.app.core.location

import com.juko.app.core.config.AppConfig
import com.juko.app.core.network.createJson
import com.juko.app.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class RouteDirectionsResult(
    val durationSeconds: Long,
    val distanceMeters: Long,
    val durationText: String
)

/**
 * Universal Multiplatform Google Places and Directions API client using Ktor.
 * Replaces platform-specific HttpURLConnection to provide identical functionality on Android & iOS.
 */
class GooglePlacesDataSource(
    private val client: HttpClient = createPlatformHttpClient(),
    private val json: kotlinx.serialization.json.Json = createJson()
) {

    suspend fun fetchPredictions(
        query: String,
        apiKey: String,
        sessionToken: String
    ): List<PlaceSuggestion> = withContext(Dispatchers.IO) {
        try {
            val encodedQuery = query.encodeURLParameter()
            val urlString = if (AppConfig.useBackendPlacesProxy) {
                "${AppConfig.baseUrl}/v1/places/autocomplete?query=$encodedQuery&sessiontoken=$sessionToken"
            } else {
                if (!AppConfig.isGooglePlacesConfigured) return@withContext emptyList()
                "https://maps.googleapis.com/maps/api/place/autocomplete/json" +
                        "?input=$encodedQuery" +
                        "&components=country:in" +
                        "&sessiontoken=$sessionToken" +
                        "&key=$apiKey"
            }

            val response = client.get(urlString)
            if (response.status.value !in 200..299) return@withContext emptyList()

            val body = response.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val status = root["status"]?.jsonPrimitive?.content ?: ""

            if (status != "OK" && status != "ZERO_RESULTS") {
                return@withContext emptyList()
            }

            val predictions = root["predictions"]?.jsonArray ?: return@withContext emptyList()
            val list = mutableListOf<PlaceSuggestion>()

            for (element in predictions) {
                val item = element.jsonObject
                val placeId = item["place_id"]?.jsonPrimitive?.content ?: continue
                val structured = item["structured_formatting"] as? JsonObject
                val mainText = structured?.get("main_text")?.jsonPrimitive?.content
                    ?: item["description"]?.jsonPrimitive?.content
                    ?: ""
                val secondaryText = structured?.get("secondary_text")?.jsonPrimitive?.content ?: ""

                list.add(
                    PlaceSuggestion(
                        placeId = placeId,
                        primaryText = mainText,
                        secondaryText = secondaryText
                    )
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun fetchPlaceDetails(
        placeId: String,
        apiKey: String,
        sessionToken: String
    ): PlaceLocation? = withContext(Dispatchers.IO) {
        try {
            val urlString = if (AppConfig.useBackendPlacesProxy) {
                "${AppConfig.baseUrl}/v1/places/details?place_id=$placeId&sessiontoken=$sessionToken"
            } else {
                if (!AppConfig.isGooglePlacesConfigured) return@withContext null
                "https://maps.googleapis.com/maps/api/place/details/json" +
                        "?place_id=$placeId" +
                        "&fields=geometry,name,formatted_address" +
                        "&sessiontoken=$sessionToken" +
                        "&key=$apiKey"
            }

            val response = client.get(urlString)
            if (response.status.value !in 200..299) return@withContext null

            val body = response.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val status = root["status"]?.jsonPrimitive?.content ?: ""

            if (status != "OK") return@withContext null

            val result = root["result"]?.jsonObject ?: return@withContext null
            val name = result["name"]?.jsonPrimitive?.content ?: ""
            val formattedAddress = result["formatted_address"]?.jsonPrimitive?.content
            val geometry = result["geometry"]?.jsonObject
            val location = geometry?.get("location")?.jsonObject
            val lat = location?.get("lat")?.jsonPrimitive?.content?.toDoubleOrNull()
            val lng = location?.get("lng")?.jsonPrimitive?.content?.toDoubleOrNull()

            PlaceLocation(
                name = name,
                placeId = placeId,
                secondaryText = formattedAddress,
                latitude = lat,
                longitude = lng,
                isConfirmed = true
            )
        } catch (e: Exception) {
            null
        }
    }

    suspend fun calculateRouteDirections(
        origin: String,
        destination: String,
        waypoints: List<String> = emptyList(),
        apiKey: String
    ): RouteDirectionsResult? = withContext(Dispatchers.IO) {
        try {
            val encodedOrigin = origin.encodeURLParameter()
            val encodedDest = destination.encodeURLParameter()
            val waypointsParam = if (waypoints.isNotEmpty()) {
                "&waypoints=" + waypoints.joinToString("|").encodeURLParameter()
            } else ""

            val urlString = if (AppConfig.useBackendPlacesProxy) {
                "${AppConfig.baseUrl}/v1/routes/directions?origin=$encodedOrigin&destination=$encodedDest$waypointsParam"
            } else {
                if (!AppConfig.isGooglePlacesConfigured) return@withContext null
                "https://maps.googleapis.com/maps/api/directions/json" +
                        "?origin=$encodedOrigin" +
                        "&destination=$encodedDest" +
                        waypointsParam +
                        "&key=$apiKey"
            }

            val response = client.get(urlString)
            if (response.status.value !in 200..299) return@withContext null

            val body = response.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val status = root["status"]?.jsonPrimitive?.content ?: ""
            if (status != "OK") return@withContext null

            val routes = root["routes"]?.jsonArray ?: return@withContext null
            if (routes.isEmpty()) return@withContext null
            val route = routes[0].jsonObject
            val legs = route["legs"]?.jsonArray ?: return@withContext null

            var totalSeconds = 0L
            var totalMeters = 0L
            for (element in legs) {
                val leg = element.jsonObject
                totalSeconds += leg["duration"]?.jsonObject?.get("value")?.jsonPrimitive?.longOrNull ?: 0L
                totalMeters += leg["distance"]?.jsonObject?.get("value")?.jsonPrimitive?.longOrNull ?: 0L
            }

            val hours = totalSeconds / 3600
            val mins = (totalSeconds % 3600) / 60
            val durationText = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

            RouteDirectionsResult(
                durationSeconds = totalSeconds,
                distanceMeters = totalMeters,
                durationText = durationText
            )
        } catch (e: Exception) {
            null
        }
    }
}
