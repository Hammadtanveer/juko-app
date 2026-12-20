package com.juko.app.core.location

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.RecentSearchesManager
import com.juko.app.core.util.JukoLogger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock

/**
 * Place suggestion item returned by autocomplete queries.
 */
data class PlaceSuggestion(
    val placeId: String,
    val primaryText: String,
    val secondaryText: String = "",
    val fullText: String = if (secondaryText.isNotBlank()) "$primaryText, $secondaryText" else primaryText,
    val latitude: Double? = null,
    val longitude: Double? = null
)

/**
 * Confirmed place location model representing a validated geographic point.
 */
data class PlaceLocation(
    val name: String,
    val placeId: String? = null,
    val secondaryText: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isConfirmed: Boolean = false
) {
    val displayName: String
        get() = name
}

data class RouteScheduleSummary(
    val durationMinutes: Int,
    val distancesToDestinationKm: Map<String, Double> = emptyMap()
)

/**
 * Clean abstraction for Location and Google Places Autocomplete.
 * Can be swapped with the official Google Places SDK/REST API by providing an alternative implementation.
 */
interface PlacesAutocompleteService {
    suspend fun searchPlaces(query: String): List<PlaceSuggestion>
    suspend fun getPlaceDetails(placeId: String): PlaceLocation?
    suspend fun calculateRouteDurationMinutes(
        origin: String,
        destination: String,
        originLoc: PlaceLocation? = null,
        destinationLoc: PlaceLocation? = null,
        pickupPoints: List<PlaceLocation> = emptyList()
    ): Int
    suspend fun calculateRouteSummary(
        origin: String,
        destination: String,
        originLoc: PlaceLocation? = null,
        destinationLoc: PlaceLocation? = null,
        pickupPoints: List<PlaceLocation> = emptyList()
    ): RouteScheduleSummary = RouteScheduleSummary(
        durationMinutes = calculateRouteDurationMinutes(origin, destination, originLoc, destinationLoc, pickupPoints)
    )
    suspend fun resolveCoordinatesForPlace(query: String): Pair<Double, Double>?
}


/**
 * Default implementation of PlacesAutocompleteService.
 * Connects directly to Google Places API when configured via local.properties / AppConfig,
 * and seamlessly falls back to a rich curated local database when offline or unconfigured.
 */
class DefaultPlacesAutocompleteService(
    private val dataSource: GooglePlacesDataSource = GooglePlacesDataSource()
) : PlacesAutocompleteService {

    private val mutex = Mutex()
    private var currentSessionToken: String = generateSessionToken()

    private fun generateSessionToken(): String {
        return "sess_${Clock.System.now().toEpochMilliseconds()}_${(1000..9999).random()}"
    }

    private data class CachedPredictions(
        val timestamp: Long,
        val suggestions: List<PlaceSuggestion>
    )

    private val predictionsCache = mutableMapOf<String, CachedPredictions>()
    private val detailsCache = mutableMapOf<String, PlaceLocation>()
    private val PREDICTIONS_CACHE_TTL_MS = 10 * 60 * 1000L // 10 minutes

    // Rate limiting: Maximum 15 remote requests per 30-second window
    private val requestTimestamps = ArrayDeque<Long>()
    private val MAX_REQUESTS_PER_WINDOW = 15
    private val WINDOW_DURATION_MS = 30_000L

    private fun isRateLimited(now: Long): Boolean {
        while (requestTimestamps.isNotEmpty() && (now - requestTimestamps.first()) > WINDOW_DURATION_MS) {
            requestTimestamps.removeFirst()
        }
        return if (requestTimestamps.size >= MAX_REQUESTS_PER_WINDOW) {
            true
        } else {
            requestTimestamps.addLast(now)
            false
        }
    }

    override suspend fun searchPlaces(query: String): List<PlaceSuggestion> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        // 0. Instant local recent searches match (0ms, 0 billable calls)
        val recentMatches = RecentSearchesManager.findRecentSuggestions(trimmed)

        val now = Clock.System.now().toEpochMilliseconds()
        val cacheKey = trimmed.lowercase()
        val cached = mutex.withLock {
            val entry = predictionsCache[cacheKey]
            if (entry != null && (now - entry.timestamp) < PREDICTIONS_CACHE_TTL_MS) {
                entry.suggestions
            } else {
                null
            }
        }
        if (cached != null) {
            JukoLogger.d("PlacesAPI", "⚡ In-memory cache hit (0ms, 0 billable calls)")
            return (recentMatches + cached).distinctBy { it.primaryText.trim().lowercase() }
        }

        // 1. If Google Places API is configured and query length >= 3, call Google Places Autocomplete
        if (trimmed.length >= 3 && AppConfig.isGooglePlacesConfigured) {
            val limited = mutex.withLock { isRateLimited(now) }
            if (limited) {
                JukoLogger.w("PlacesAPI", "⚠️ Rate limit active (max $MAX_REQUESTS_PER_WINDOW calls / 30s). Serving local recent searches.")
                return recentMatches
            } else {
                val token = mutex.withLock { currentSessionToken }
                JukoLogger.d("PlacesAPI", "--> Requesting Google Places predictions (length=${trimmed.length})")
                val remoteResults = dataSource.fetchPredictions(
                    query = trimmed,
                    apiKey = AppConfig.googlePlacesApiKey,
                    sessionToken = token
                )
                if (remoteResults.isNotEmpty()) {
                    mutex.withLock {
                        if (predictionsCache.size >= 100) {
                            predictionsCache.remove(predictionsCache.keys.first())
                        }
                        predictionsCache[cacheKey] = CachedPredictions(now, remoteResults)
                    }
                    JukoLogger.d("PlacesAPI", "<-- Received ${remoteResults.size} live Google Place suggestions")
                    return (recentMatches + remoteResults).distinctBy { it.primaryText.trim().lowercase() }
                }
            }
        }

        // 2. Return recent matches if Google API returned no results or is unconfigured
        return recentMatches
    }

    override suspend fun getPlaceDetails(placeId: String): PlaceLocation? {
        // 0. If this is a local recent search place, resolve directly from local storage
        if (placeId.startsWith("recent_")) {
            val name = placeId.removePrefix("recent_").replace("_", " ")
            val match = RecentSearchesManager.findMatchingPlace(name)
            if (match != null) {
                return PlaceLocation(
                    name = match.first,
                    placeId = placeId,
                    latitude = match.second.first,
                    longitude = match.second.second,
                    isConfirmed = true
                )
            }
        }

        val cachedLoc = mutex.withLock { detailsCache[placeId] }
        if (cachedLoc != null) {
            return cachedLoc
        }

        // 1. If Google Places API is configured and placeId is from Google, fetch place details
        if (AppConfig.isGooglePlacesConfigured && placeId.isNotBlank()) {
            val token = mutex.withLock { currentSessionToken }
            JukoLogger.d("PlacesAPI", "--> Fetching details for placeId: $placeId")
            val remoteDetails = dataSource.fetchPlaceDetails(
                placeId = placeId,
                apiKey = AppConfig.googlePlacesApiKey,
                sessionToken = token
            )
            if (remoteDetails != null) {
                mutex.withLock {
                    if (detailsCache.size >= 100) {
                        detailsCache.remove(detailsCache.keys.first())
                    }
                    detailsCache[placeId] = remoteDetails
                    currentSessionToken = generateSessionToken()
                }
                JukoLogger.d("PlacesAPI", "<-- Resolved place coordinates successfully")
                return remoteDetails
            }
        }

        return null
    }

    override suspend fun calculateRouteDurationMinutes(
        origin: String,
        destination: String,
        originLoc: PlaceLocation?,
        destinationLoc: PlaceLocation?,
        pickupPoints: List<PlaceLocation>
    ): Int = calculateRouteSummary(origin, destination, originLoc, destinationLoc, pickupPoints).durationMinutes

    override suspend fun calculateRouteSummary(
        origin: String,
        destination: String,
        originLoc: PlaceLocation?,
        destinationLoc: PlaceLocation?,
        pickupPoints: List<PlaceLocation>
    ): RouteScheduleSummary {
        if (origin.isBlank() || destination.isBlank()) {
            return RouteScheduleSummary(durationMinutes = 0)
        }

        val activePickups = pickupPoints.filter { it.name.isNotBlank() }
        val boardingPoints = listOf(origin) + activePickups.map { it.name }
        val distancesKm = mutableMapOf<String, Double>()
        var apiDurationMinutes: Int? = null

        // 1. Try Google Directions / Routes API if configured
        if (AppConfig.isGooglePlacesConfigured) {
            val originQuery = if (originLoc?.latitude != null && originLoc.longitude != null) {
                "${originLoc.latitude},${originLoc.longitude}"
            } else origin
            val destQuery = if (destinationLoc?.latitude != null && destinationLoc.longitude != null) {
                "${destinationLoc.latitude},${destinationLoc.longitude}"
            } else destination
            val waypoints = activePickups.map {
                if (it.latitude != null && it.longitude != null) "${it.latitude},${it.longitude}" else it.name
            }

            val result = dataSource.calculateRouteDirections(
                origin = originQuery,
                destination = destQuery,
                waypoints = waypoints,
                apiKey = AppConfig.googlePlacesApiKey
            )
            if (result != null) {
                if (result.durationSeconds > 0) {
                    apiDurationMinutes = (result.durationSeconds / 60).toInt()
                }
                if (result.legDistanceMeters.size == boardingPoints.size) {
                    for (i in boardingPoints.indices) {
                        val remainingMeters = result.legDistanceMeters.subList(i, result.legDistanceMeters.size).sum()
                        if (remainingMeters > 0L) {
                            distancesKm[boardingPoints[i]] = remainingMeters / 1000.0
                        }
                    }
                } else if (boardingPoints.size == 1 && result.distanceMeters > 0L) {
                    distancesKm[origin] = result.distanceMeters / 1000.0
                }
            }
        }

        // 2. Fill any missing distances using coordinate Haversine geometry
        val destLat = destinationLoc?.latitude ?: findCoord(destination)?.first
        val destLon = destinationLoc?.longitude ?: findCoord(destination)?.second
        if (destLat != null && destLon != null) {
            if (origin !in distancesKm) {
                val oLat = originLoc?.latitude ?: findCoord(origin)?.first
                val oLon = originLoc?.longitude ?: findCoord(origin)?.second
                if (oLat != null && oLon != null) {
                    distancesKm[origin] = haversineDistanceKm(oLat, oLon, destLat, destLon)
                }
            }
            for (p in activePickups) {
                if (p.name !in distancesKm) {
                    val pLat = p.latitude ?: findCoord(p.name)?.first
                    val pLon = p.longitude ?: findCoord(p.name)?.second
                    if (pLat != null && pLon != null) {
                        distancesKm[p.name] = haversineDistanceKm(pLat, pLon, destLat, destLon)
                    }
                }
            }
        }

        if (apiDurationMinutes != null) {
            return RouteScheduleSummary(durationMinutes = apiDurationMinutes, distancesToDestinationKm = distancesKm)
        }

        // 3. Distance-based duration fallback calculation using coordinate geometry
        val validPoints = mutableListOf<Pair<Double, Double>>()
        val originLat = originLoc?.latitude ?: findCoord(origin)?.first
        val originLon = originLoc?.longitude ?: findCoord(origin)?.second
        if (originLat != null && originLon != null) validPoints.add(originLat to originLon)

        for (p in activePickups) {
            val pLat = p.latitude ?: findCoord(p.name)?.first
            val pLon = p.longitude ?: findCoord(p.name)?.second
            if (pLat != null && pLon != null) validPoints.add(pLat to pLon)
        }

        if (destLat != null && destLon != null) validPoints.add(destLat to destLon)

        val fallbackMinutes = if (validPoints.size >= 2) {
            var totalAerialKm = 0.0
            for (i in 0 until validPoints.size - 1) {
                val p1 = validPoints[i]
                val p2 = validPoints[i + 1]
                totalAerialKm += haversineDistanceKm(p1.first, p1.second, p2.first, p2.second)
            }
            val roadKm = totalAerialKm * 1.25
            val drivingMins = (roadKm / 45.0 * 60.0).toInt()
            val stopBufferMins = activePickups.size * 10
            (drivingMins + stopBufferMins).coerceAtLeast(30)
        } else {
            180 + (activePickups.size * 45)
        }

        return RouteScheduleSummary(durationMinutes = fallbackMinutes, distancesToDestinationKm = distancesKm)
    }

    private suspend fun findCoord(name: String): Pair<Double, Double>? {
        if (name.isBlank()) return null
        val match = mutex.withLock {
            detailsCache.values.find {
                it.name.equals(name, ignoreCase = true) || it.secondaryText?.contains(name, ignoreCase = true) == true
            }
        }
        return if (match?.latitude != null && match.longitude != null) {
            match.latitude to match.longitude
        } else null
    }

    override suspend fun resolveCoordinatesForPlace(query: String): Pair<Double, Double>? {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return null

        // 1. Check if coordinates can be found in detailsCache
        val cached = findCoord(trimmed)
        if (cached != null) {
            return cached
        }

        // 2. Check local recent searches (saved in local storage with coordinates)
        val recentMatch = RecentSearchesManager.findMatchingPlace(trimmed)
        if (recentMatch != null) {
            JukoLogger.d("PlacesAPI", "⚡ Instant Cache HIT from Recent Searches")
            return recentMatch.second
        }

        // 3. If query is already in "lat,lng" format
        val parts = trimmed.split(",")
        if (parts.size == 2) {
            val lat = parts[0].trim().toDoubleOrNull()
            val lng = parts[1].trim().toDoubleOrNull()
            if (lat != null && lng != null) {
                return lat to lng
            }
        }

        // 4. Search via Google Places API (New) autocomplete
        val suggestions = searchPlaces(trimmed)
        val firstMatch = suggestions.firstOrNull() ?: return null
        if (firstMatch.latitude != null && firstMatch.longitude != null) {
            return firstMatch.latitude to firstMatch.longitude
        }
        val details = getPlaceDetails(firstMatch.placeId)
        if (details?.latitude != null && details.longitude != null) {
            return details.latitude to details.longitude
        }

        return null
    }
}

fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = (lat2 - lat1) * (kotlin.math.PI / 180.0)
    val dLon = (lon2 - lon1) * (kotlin.math.PI / 180.0)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(lat1 * (kotlin.math.PI / 180.0)) * kotlin.math.cos(lat2 * (kotlin.math.PI / 180.0)) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    return r * c
}
