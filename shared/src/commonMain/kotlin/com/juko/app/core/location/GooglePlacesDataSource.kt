package com.juko.app.core.location

import com.juko.app.core.config.AppConfig
import com.juko.app.core.network.createJson
import com.juko.app.core.network.createPlatformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class RouteDirectionsResult(
    val durationSeconds: Long,
    val distanceMeters: Long,
    val durationText: String,
    val legDistanceMeters: List<Long> = emptyList()
)

/**
 * Universal Multiplatform Google Places and Directions API client using Ktor.
 * Supports modern Google Places API (New) & Routes API with seamless fallback.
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

            // 1. Backend Proxy Route
            if (AppConfig.useBackendPlacesProxy) {
                val urlString = "${AppConfig.baseUrl}/v1/places/autocomplete?query=$encodedQuery&sessiontoken=$sessionToken&components=country:in&types=(regions)"
                val response = client.get(urlString)
                if (!response.status.isSuccess()) return@withContext emptyList()
                return@withContext parseLegacyPredictions(response.bodyAsText())
            }

            if (!AppConfig.isGooglePlacesConfigured) return@withContext emptyList()

            // 2. Modern Google Places API (New) - strictly restricted to India & major geographic regions
            val newApiUrl = "https://places.googleapis.com/v1/places:autocomplete"
            val requestBody = buildJsonObject {
                put("input", JsonPrimitive(query))
                put("includedRegionCodes", buildJsonArray {
                    add(JsonPrimitive("in"))
                })
                put("includedPrimaryTypes", buildJsonArray {
                    add(JsonPrimitive("(regions)"))
                })
                put("locationRestriction", buildJsonObject {
                    put("rectangle", buildJsonObject {
                        put("low", buildJsonObject {
                            put("latitude", JsonPrimitive(6.75))
                            put("longitude", JsonPrimitive(68.16))
                        })
                        put("high", buildJsonObject {
                            put("latitude", JsonPrimitive(37.08))
                            put("longitude", JsonPrimitive(97.40))
                        })
                    })
                })
                put("sessionToken", JsonPrimitive(sessionToken))
            }.toString()

            val response = client.post(newApiUrl) {
                contentType(ContentType.Application.Json)
                header("X-Goog-Api-Key", apiKey)
                applyAndroidRestrictionHeaders()
                setBody(requestBody)
            }

            if (response.status.isSuccess()) {
                val body = response.bodyAsText()
                val root = json.parseToJsonElement(body).jsonObject
                val suggestionsArray = root["suggestions"]?.jsonArray ?: return@withContext emptyList()
                val list = mutableListOf<PlaceSuggestion>()
                for (elem in suggestionsArray) {
                    val pred = elem.jsonObject["placePrediction"]?.jsonObject ?: continue
                    val placeId = pred["placeId"]?.jsonPrimitive?.content ?: continue
                    val structured = pred["structuredFormat"]?.jsonObject
                    val mainText = structured?.get("mainText")?.jsonObject?.get("text")?.jsonPrimitive?.content
                        ?: pred["text"]?.jsonObject?.get("text")?.jsonPrimitive?.content
                        ?: ""
                    val secondaryText = structured?.get("secondaryText")?.jsonObject?.get("text")?.jsonPrimitive?.content ?: ""

                    list.add(
                        PlaceSuggestion(
                            placeId = placeId,
                            primaryText = mainText,
                            secondaryText = secondaryText
                        )
                    )
                }
                return@withContext list
            }

            // 3. Fallback to Legacy Places API if needed
            val legacyUrl = "https://maps.googleapis.com/maps/api/place/autocomplete/json" +
                    "?input=$encodedQuery" +
                    "&components=country:in" +
                    "&types=(regions)" +
                    "&sessiontoken=${sessionToken.encodeURLParameter()}" +
                    "&key=${apiKey.encodeURLParameter()}"
            val legacyResp = client.get(legacyUrl) {
                applyAndroidRestrictionHeaders()
            }
            if (legacyResp.status.isSuccess()) {
                parseLegacyPredictions(legacyResp.bodyAsText())
            } else {
                emptyList()
            }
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
            // 1. Backend Proxy Route
            if (AppConfig.useBackendPlacesProxy) {
                val urlString = "${AppConfig.baseUrl}/v1/places/details?place_id=$placeId&sessiontoken=$sessionToken"
                val response = client.get(urlString)
                if (!response.status.isSuccess()) return@withContext null
                return@withContext parseLegacyPlaceDetails(placeId, response.bodyAsText())
            }

            if (!AppConfig.isGooglePlacesConfigured) return@withContext null

            // 2. Modern Google Places API (New)
            val newDetailsUrl = "https://places.googleapis.com/v1/places/${placeId.encodeURLPathPart()}" +
                    "?fields=id,displayName,formattedAddress,location" +
                    "&sessionToken=${sessionToken.encodeURLParameter()}"
            val response = client.get(newDetailsUrl) {
                header("X-Goog-Api-Key", apiKey)
                applyAndroidRestrictionHeaders()
            }

            if (response.status.isSuccess()) {
                val body = response.bodyAsText()
                val root = json.parseToJsonElement(body).jsonObject
                val name = root["displayName"]?.jsonObject?.get("text")?.jsonPrimitive?.content
                    ?: root["formattedAddress"]?.jsonPrimitive?.content
                    ?: ""
                val formattedAddress = root["formattedAddress"]?.jsonPrimitive?.content
                val location = root["location"]?.jsonObject
                val lat = location?.get("latitude")?.jsonPrimitive?.content?.toDoubleOrNull()
                val lng = location?.get("longitude")?.jsonPrimitive?.content?.toDoubleOrNull()

                if (lat != null && lng != null) {
                    return@withContext PlaceLocation(
                        name = name,
                        placeId = placeId,
                        secondaryText = formattedAddress,
                        latitude = lat,
                        longitude = lng,
                        isConfirmed = true
                    )
                }
                return@withContext null
            }

            // 3. Fallback to Legacy Place Details API
            val legacyUrl = "https://maps.googleapis.com/maps/api/place/details/json" +
                    "?place_id=${placeId.encodeURLParameter()}" +
                    "&fields=geometry,name,formatted_address" +
                    "&sessiontoken=${sessionToken.encodeURLParameter()}" +
                    "&key=${apiKey.encodeURLParameter()}"
            val legacyResp = client.get(legacyUrl) {
                applyAndroidRestrictionHeaders()
            }
            if (legacyResp.status.isSuccess()) {
                parseLegacyPlaceDetails(placeId, legacyResp.bodyAsText())
            } else {
                null
            }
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
            // 1. Backend Proxy Route
            if (AppConfig.useBackendPlacesProxy) {
                val encodedOrigin = origin.encodeURLParameter()
                val encodedDest = destination.encodeURLParameter()
                val waypointsParam = if (waypoints.isNotEmpty()) {
                    "&waypoints=" + waypoints.joinToString("|").encodeURLParameter()
                } else ""
                val urlString = "${AppConfig.baseUrl}/v1/routes/directions?origin=$encodedOrigin&destination=$encodedDest$waypointsParam"
                val response = client.get(urlString)
                if (!response.status.isSuccess()) return@withContext null
                return@withContext parseLegacyDirections(response.bodyAsText())
            }

            if (!AppConfig.isGooglePlacesConfigured) return@withContext null

            // 2. Modern Google Routes API (computeRoutes)
            val routesApiUrl = "https://routes.googleapis.com/directions/v2:computeRoutes"
            val requestBody = buildJsonObject {
                put("origin", buildLocationOrAddressElement(origin))
                put("destination", buildLocationOrAddressElement(destination))
                if (waypoints.isNotEmpty()) {
                    put("intermediates", buildJsonArray {
                        waypoints.forEach { add(buildLocationOrAddressElement(it)) }
                    })
                }
                put("travelMode", JsonPrimitive("DRIVE"))
            }.toString()

            val response = client.post(routesApiUrl) {
                contentType(ContentType.Application.Json)
                header("X-Goog-Api-Key", apiKey)
                header("X-Goog-FieldMask", "routes.duration,routes.distanceMeters,routes.legs.distanceMeters")
                applyAndroidRestrictionHeaders()
                setBody(requestBody)
            }

            if (response.status.isSuccess()) {
                val body = response.bodyAsText()
                val root = json.parseToJsonElement(body).jsonObject
                val routes = root["routes"]?.jsonArray
                if (routes != null && routes.isNotEmpty()) {
                    val firstRoute = routes[0].jsonObject
                    val durationStr = firstRoute["duration"]?.jsonPrimitive?.content ?: ""
                    val durationSeconds = durationStr.removeSuffix("s").toLongOrNull() ?: 0L
                    val distanceMeters = firstRoute["distanceMeters"]?.jsonPrimitive?.longOrNull ?: 0L
                    val legDistances = firstRoute["legs"]?.jsonArray
                        ?.mapNotNull { it.jsonObject["distanceMeters"]?.jsonPrimitive?.longOrNull }
                        ?: emptyList()

                    if (durationSeconds > 0) {
                        val hours = durationSeconds / 3600
                        val mins = (durationSeconds % 3600) / 60
                        val durationText = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
                        return@withContext RouteDirectionsResult(
                            durationSeconds = durationSeconds,
                            distanceMeters = distanceMeters,
                            durationText = durationText,
                            legDistanceMeters = legDistances
                        )
                    }
                }
                return@withContext null
            }

            // 3. Fallback to Legacy Directions API
            val encodedOrigin = origin.encodeURLParameter()
            val encodedDest = destination.encodeURLParameter()
            val waypointsParam = if (waypoints.isNotEmpty()) {
                "&waypoints=" + waypoints.joinToString("|").encodeURLParameter()
            } else ""
            val legacyUrl = "https://maps.googleapis.com/maps/api/directions/json" +
                    "?origin=$encodedOrigin" +
                    "&destination=$encodedDest" +
                    waypointsParam +
                    "&key=${apiKey.encodeURLParameter()}"
            val legacyResp = client.get(legacyUrl) {
                applyAndroidRestrictionHeaders()
            }
            if (legacyResp.status.isSuccess()) {
                parseLegacyDirections(legacyResp.bodyAsText())
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun HttpRequestBuilder.applyAndroidRestrictionHeaders() {
        val identity = AppConfig.androidAppIdentityProvider() ?: return
        val pkg = identity.packageName.trim()
        val cert = identity.sha1CertHex.replace(":", "").trim().uppercase()
        if (pkg.isNotEmpty() && cert.isNotEmpty()) {
            header("X-Android-Package", pkg)
            header("X-Android-Cert", cert)
        }
    }

    private fun buildLocationOrAddressElement(input: String): JsonElement {
        val trimmed = input.trim()
        if (trimmed.contains(",")) {
            val parts = trimmed.split(",")
            val lat = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
            val lon = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
            if (lat != null && lon != null) {
                return buildJsonObject {
                    put("location", buildJsonObject {
                        put("latLng", buildJsonObject {
                            put("latitude", JsonPrimitive(lat))
                            put("longitude", JsonPrimitive(lon))
                        })
                    })
                }
            }
        }
        return buildJsonObject {
            put("address", JsonPrimitive(trimmed))
        }
    }

    private fun parseLegacyPredictions(body: String): List<PlaceSuggestion> {
        val root = json.parseToJsonElement(body).jsonObject
        val status = root["status"]?.jsonPrimitive?.content ?: ""
        if (status != "OK" && status != "ZERO_RESULTS") return emptyList()

        val predictions = root["predictions"]?.jsonArray ?: return emptyList()
        val list = mutableListOf<PlaceSuggestion>()
        for (element in predictions) {
            val item = element.jsonObject
            val placeId = item["place_id"]?.jsonPrimitive?.content ?: continue
            val structured = item["structured_formatting"] as? JsonObject
            val mainText = structured?.get("main_text")?.jsonPrimitive?.content
                ?: item["description"]?.jsonPrimitive?.content
                ?: ""
            val secondaryText = structured?.get("secondary_text")?.jsonPrimitive?.content ?: ""
            list.add(PlaceSuggestion(placeId = placeId, primaryText = mainText, secondaryText = secondaryText))
        }
        return list
    }

    private fun parseLegacyPlaceDetails(placeId: String, body: String): PlaceLocation? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root["status"]?.jsonPrimitive?.content != "OK") return null

        val result = root["result"]?.jsonObject ?: return null
        val name = result["name"]?.jsonPrimitive?.content ?: ""
        val formattedAddress = result["formatted_address"]?.jsonPrimitive?.content
        val location = result["geometry"]?.jsonObject?.get("location")?.jsonObject
        val lat = location?.get("lat")?.jsonPrimitive?.content?.toDoubleOrNull()
        val lng = location?.get("lng")?.jsonPrimitive?.content?.toDoubleOrNull()

        return PlaceLocation(
            name = name,
            placeId = placeId,
            secondaryText = formattedAddress,
            latitude = lat,
            longitude = lng,
            isConfirmed = true
        )
    }

    private fun parseLegacyDirections(body: String): RouteDirectionsResult? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root["status"]?.jsonPrimitive?.content != "OK") return null

        val routes = root["routes"]?.jsonArray ?: return null
        if (routes.isEmpty()) return null
        val legs = routes[0].jsonObject["legs"]?.jsonArray ?: return null

        var totalSeconds = 0L
        var totalMeters = 0L
        val legDistances = mutableListOf<Long>()
        for (element in legs) {
            val leg = element.jsonObject
            totalSeconds += leg["duration"]?.jsonObject?.get("value")?.jsonPrimitive?.longOrNull ?: 0L
            val legDist = leg["distance"]?.jsonObject?.get("value")?.jsonPrimitive?.longOrNull ?: 0L
            totalMeters += legDist
            legDistances.add(legDist)
        }

        val hours = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val durationText = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

        return RouteDirectionsResult(
            durationSeconds = totalSeconds,
            distanceMeters = totalMeters,
            durationText = durationText,
            legDistanceMeters = legDistances
        )
    }
}
