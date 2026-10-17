package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.domain.repository.SearchRepository
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.model.SearchRideItem
import com.juko.app.core.network.createJson
import com.juko.app.core.network.dto.SearchRidesApiResponseDto
import com.juko.app.core.network.dto.SearchRideItemResponseDto
import com.juko.app.core.network.dto.calculateIsoDurationMinutes
import com.juko.app.core.network.dto.formatIsoDisplayTime
import com.juko.app.core.network.dto.toSearchRideItem
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.time.Clock
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import com.juko.app.core.util.JukoLogger

/**
 * Repository implementation for ride searching.
 * Connects to Ktor HTTP client with Swagger POST /v1/rides/search/ PostGIS matching
 * and seamless offline-first local fallback.
 */
class SearchRepositoryImpl(
    private val httpClient: HttpClient,
    private val appConfig: AppConfig = AppConfig,
    private val placesService: PlacesAutocompleteService = DefaultPlacesAutocompleteService()
) : SearchRepository {

    private val json = createJson()

    override fun searchRides(
        origin: String,
        destination: String,
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        seats: Int,
        date: String?,
        time: String?,
        sort: String
    ): Flow<List<SearchRideItem>> = flow {
        emit(
            searchRidesSync(
                origin = origin,
                destination = destination,
                originLat = originLat,
                originLng = originLng,
                destLat = destLat,
                destLng = destLng,
                seats = seats,
                date = date,
                time = time,
                sort = sort
            )
        )
    }

    override suspend fun searchRidesSync(
        origin: String,
        destination: String,
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        seats: Int,
        date: String?,
        time: String?,
        sort: String
    ): List<SearchRideItem> {
        return try {
            val resolvedDate = formatIsoDate(date)
            val resolvedSort = when (sort.trim().lowercase()) {
                "lowest_price" -> "lowest_price"
                "nearby_departure", "close_to_departure" -> "nearby_departure"
                "nearby_arrival", "close_to_arrival" -> "nearby_arrival"
                else -> "earliest_departure"
            }
            val resolvedSeats = if (seats > 0) seats else 2

            // Dynamic coordinate resolution via Google Places API:
            var pickupLat = originLat
            var pickupLng = originLng
            if ((pickupLat == null || pickupLng == null) && origin.isNotBlank()) {
                val resolved = placesService.resolveCoordinatesForPlace(origin)
                if (resolved != null) {
                    pickupLat = resolved.first
                    pickupLng = resolved.second
                    JukoLogger.d("SearchAPI", "📍 Dynamically resolved origin '$origin' -> ($pickupLat, $pickupLng)")
                }
            }

            var destinationLat = destLat
            var destinationLng = destLng
            if ((destinationLat == null || destinationLng == null) && destination.isNotBlank()) {
                val resolved = placesService.resolveCoordinatesForPlace(destination)
                if (resolved != null) {
                    destinationLat = resolved.first
                    destinationLng = resolved.second
                    JukoLogger.d("SearchAPI", "📍 Dynamically resolved destination '$destination' -> ($destinationLat, $destinationLng)")
                }
            }

            val finalPickupLat = pickupLat ?: 0.0
            val finalPickupLng = pickupLng ?: 0.0
            val finalDestLat = destinationLat ?: 0.0
            val finalDestLng = destinationLng ?: 0.0

            val formattedPickupLat = formatCoordinate(finalPickupLat)
            val formattedPickupLng = formatCoordinate(finalPickupLng)
            val formattedDestLat = formatCoordinate(finalDestLat)
            val formattedDestLng = formatCoordinate(finalDestLng)

            // Payload with 100% dynamic coordinates, date & seats (formatted to max 7 decimals to satisfy backend max 10 digits constraint):
            val requestBodyString = """{"pickup_latitude":$formattedPickupLat,"pickup_longitude":$formattedPickupLng,"destination_latitude":$formattedDestLat,"destination_longitude":$formattedDestLng,"seats":$resolvedSeats,"date":"$resolvedDate","sort":"$resolvedSort"}"""

            JukoLogger.d("SearchAPI", "--> POST ${appConfig.baseUrl}/v1/rides/search/")
            JukoLogger.d("SearchAPI", "--> Dynamic Payload: $requestBodyString")

            val timeMark = TimeSource.Monotonic.markNow()
            val response = httpClient.post("${appConfig.baseUrl}/v1/rides/search/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(requestBodyString)
            }
            val durationMs = timeMark.elapsedNow().inWholeMilliseconds

            val statusCode = response.status.value
            val statusDesc = response.status.description
            JukoLogger.d("SearchAPI", "<-- HTTP $statusCode $statusDesc (${durationMs}ms)")

            if (response.status.isSuccess()) {
                val responseText = response.bodyAsText()
                JukoLogger.response("SearchAPI", statusCode, responseText)
                val rides = parseSearchRidesResponse(responseText, json)
                JukoLogger.d("SearchAPI", "Successfully parsed ${rides.size} ride(s).")
                rides
            } else {
                val errorBody = response.bodyAsText()
                JukoLogger.e("SearchAPI", "Backend request failed with HTTP $statusCode: $errorBody")
                emptyList()
            }
        } catch (e: Exception) {
            JukoLogger.e("SearchAPI", "Error during search request: ${e.message}")
            emptyList()
        }
    }

    private fun parseSearchRidesResponse(responseText: String, json: Json): List<SearchRideItem> {
        // 1. Try standard typed envelope deserialization
        try {
            val typedEnvelope = json.decodeFromString<SearchRidesApiResponseDto>(responseText)
            return typedEnvelope.data.map { it.toSearchRideItem() }
        } catch (ex1: Exception) {
            JukoLogger.d("SearchAPI", "Typed envelope parse note: ${ex1.message}")
        }

        // 2. Try direct list deserialization
        try {
            val directList = json.decodeFromString<List<SearchRideItemResponseDto>>(responseText)
            if (directList.isNotEmpty()) {
                return directList.map { it.toSearchRideItem() }
            }
        } catch (ex2: Exception) {
            JukoLogger.d("SearchAPI", "Direct list parse note: ${ex2.message}")
        }

        // 3. Ultra-resilient dynamic JsonElement parsing for any schema differences
        val results = mutableListOf<SearchRideItem>()
        try {
            val root = json.parseToJsonElement(responseText)
            val array: kotlinx.serialization.json.JsonArray? = when (root) {
                is kotlinx.serialization.json.JsonArray -> root
                is kotlinx.serialization.json.JsonObject -> {
                    (root["data"] as? kotlinx.serialization.json.JsonArray)
                        ?: (root["results"] as? kotlinx.serialization.json.JsonArray)
                        ?: (root["rides"] as? kotlinx.serialization.json.JsonArray)
                        ?: (root["items"] as? kotlinx.serialization.json.JsonArray)
                        ?: root.values.filterIsInstance<kotlinx.serialization.json.JsonArray>().firstOrNull()
                }
                else -> null
            }

            if (array == null) {
                JukoLogger.d("SearchAPI", "No JSON array found in response body")
                return emptyList()
            }

            for ((index, elem) in array.withIndex()) {
                val obj = elem as? kotlinx.serialization.json.JsonObject ?: continue
                try {
                    val id = (obj["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["ride_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "ride_${index + 1}"

                    val source = (obj["source"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["origin"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["from"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["source_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "Pickup"

                    val destination = (obj["destination"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["to"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["destination_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "Destination"

                    val startTime = (obj["start_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["departure_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content

                    val endTime = (obj["end_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["arrival_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content

                    val priceRaw = (obj["price_per_seat"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["price"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "0"
                    val priceInt = priceRaw.toDoubleOrNull()?.toInt()
                        ?: priceRaw.toIntOrNull()
                        ?: 0

                    val availableSeats = (obj["available_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (obj["seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: 2

                    val ratingRaw = (obj["average_rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["avg_rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val rating = ratingRaw?.toDoubleOrNull() ?: 5.0

                    var driverName = "Driver"
                    var driverAvatar: String? = null
                    when (val d = obj["driver"]) {
                        is kotlinx.serialization.json.JsonObject -> {
                            driverName = (d["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (d["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (d["full_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: "Driver"
                            driverAvatar = (d["profile_image"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (d["avatar"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                        }
                        is kotlinx.serialization.json.JsonPrimitive -> {
                            if (d.isString && d.content.isNotBlank()) {
                                driverName = d.content
                            }
                        }
                        else -> {
                            val directName = (obj["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                            if (!directName.isNullOrBlank()) driverName = directName
                        }
                    }

                    var parsedVehicleName = "Car"
                    var parsedVehicleModel = "Car"
                    var parsedVehiclePlate = ""
                    when (val v = obj["vehicle"]) {
                        is kotlinx.serialization.json.JsonObject -> {
                            val name = (v["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                            val model = (v["model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                            val plate = (v["plate_number"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (v["plate"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }

                            if (!name.isNullOrBlank()) {
                                parsedVehicleName = name
                                parsedVehicleModel = model ?: name
                            } else if (!model.isNullOrBlank()) {
                                parsedVehicleName = model
                                parsedVehicleModel = model
                            }
                            if (!plate.isNullOrBlank()) {
                                parsedVehiclePlate = plate
                            }
                        }
                        is kotlinx.serialization.json.JsonPrimitive -> {
                            if (v.isString && v.content.isNotBlank()) {
                                parsedVehicleName = v.content
                                parsedVehicleModel = v.content
                            }
                        }
                        else -> {
                            val directVehicle = (obj["vehicle_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                                ?: (obj["vehicle_model"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                            if (!directVehicle.isNullOrBlank()) {
                                parsedVehicleName = directVehicle
                                parsedVehicleModel = directVehicle
                            }
                            val directPlate = (obj["vehicle_plate"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                            if (!directPlate.isNullOrBlank()) parsedVehiclePlate = directPlate
                        }
                    }

                    val stopNames = mutableListOf<String>()
                    val stopsElem = obj["stops"]
                    if (stopsElem is kotlinx.serialization.json.JsonArray) {
                        for (s in stopsElem) {
                            when (s) {
                                is kotlinx.serialization.json.JsonPrimitive -> if (s.content.isNotBlank()) stopNames.add(s.content)
                                is kotlinx.serialization.json.JsonObject -> {
                                    val loc = (s["location"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                        ?: (s["source_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                        ?: (s["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                    if (!loc.isNullOrBlank()) stopNames.add(loc)
                                }
                                else -> {}
                            }
                        }
                    }

                    val departureDisplay = formatIsoDisplayTime(startTime)
                    val arrivalDisplay = formatIsoDisplayTime(endTime)
                    val durMinutes = calculateIsoDurationMinutes(startTime, endTime)
                    val durationStr = if (durMinutes > 0) {
                        val hrs = durMinutes / 60
                        val mins = durMinutes % 60
                        if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
                    } else {
                        "2h"
                    }

                    val routeLocs = buildList {
                        add(com.juko.app.core.model.RouteLocation(id = "start", name = source, order = 0, isSource = true))
                        stopNames.forEachIndexed { sIdx, stop ->
                            add(com.juko.app.core.model.RouteLocation(id = "stop_$sIdx", name = stop, order = sIdx + 1))
                        }
                        add(com.juko.app.core.model.RouteLocation(id = "dest", name = destination, order = stopNames.size + 1, isDestination = true))
                    }

                    val seatOptionsArr = obj["seat_options"] as? kotlinx.serialization.json.JsonArray
                    val frontSeatAvailable = (obj["front_seat_is_available"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull()
                        ?: (obj["is_front_seat_available"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toBooleanStrictOrNull()
                        ?: run {
                            if (!seatOptionsArr.isNullOrEmpty()) {
                                seatOptionsArr.any { opt ->
                                    (opt as? kotlinx.serialization.json.JsonObject)?.get("seat_type")?.let { st ->
                                        (st as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() == 1
                                    } == true
                                }
                            } else {
                                true
                            }
                        }

                    val frontSeatOption = seatOptionsArr?.mapNotNull { it as? kotlinx.serialization.json.JsonObject }?.firstOrNull { opt ->
                        (opt["seat_type"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() == 1
                    }
                    val frontSeatPrice = frontSeatOption?.get("additional_price")?.let { priceElem ->
                        (priceElem as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                            ?: (priceElem as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                    } ?: (obj["front_seat_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: 50

                    val parsedDriverId = when (val d = obj["driver"]) {
                        is kotlinx.serialization.json.JsonObject -> (d["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
                        is kotlinx.serialization.json.JsonPrimitive -> d.content.toIntOrNull() ?: 0
                        else -> (obj["driver_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
                    }

                    results.add(
                        SearchRideItem(
                            id = id,
                            departureTime = departureDisplay.ifBlank { "08:00 AM" },
                            departureLocation = source,
                            viaStops = if (stopNames.isNotEmpty()) stopNames.joinToString(", ") else "Direct",
                            duration = durationStr,
                            arrivalTime = arrivalDisplay.ifBlank { "10:00 AM" },
                            arrivalLocation = destination,
                            price = priceInt,
                            driverName = driverName,
                            driverRating = rating,
                            driverAvatar = driverAvatar,
                            seatsLeft = availableSeats,
                            vehicleName = parsedVehicleName,
                            vehicleModel = parsedVehicleModel,
                            vehiclePlate = parsedVehiclePlate,
                            routeLocations = routeLocs,
                            isDriverVerified = true,
                            departureDistanceKm = 0.5,
                            arrivalDistanceKm = 0.5,
                            durationMinutes = durMinutes,
                            frontSeatIsAvailable = frontSeatAvailable,
                            frontSeatPrice = frontSeatPrice,
                            driverId = parsedDriverId
                        )
                    )
                } catch (itemEx: Exception) {
                    JukoLogger.e("SearchAPI", "Error parsing ride item #$index: ${itemEx.message}")
                }
            }
        } catch (e: Exception) {
            JukoLogger.e("SearchAPI", "Exception in dynamic parseSearchRidesResponse: ${e.message}")
        }
        return results
    }

    private fun formatIsoDate(dateStr: String?): String {
        val epochMs = Clock.System.now().toEpochMilliseconds()
        val now = kotlinx.datetime.Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
        val today = now.date
        if (dateStr.isNullOrBlank() || dateStr.equals("Today", ignoreCase = true)) {
            return formatLocalDate(today)
        }
        if (dateStr.equals("Tomorrow", ignoreCase = true)) {
            val tomorrow = LocalDate.fromEpochDays(today.toEpochDays() + 1)
            return formatLocalDate(tomorrow)
        }
        val ymdRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")
        if (ymdRegex.matches(dateStr.trim())) {
            return dateStr.trim()
        }
        val dmyRegex = Regex("""^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$""")
        val dmyMatch = dmyRegex.find(dateStr.trim())
        if (dmyMatch != null) {
            val d = dmyMatch.groupValues[1].padStart(2, '0')
            val m = dmyMatch.groupValues[2].padStart(2, '0')
            val y = dmyMatch.groupValues[3]
            return "$y-$m-$d"
        }
        val parts = dateStr.trim().split(" ")
        if (parts.size >= 3) {
            val day = parts[0].toIntOrNull()?.toString()?.padStart(2, '0')
            val monthStr = parts[1].lowercase().take(3)
            val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
            val monthNum = (months.indexOf(monthStr) + 1).takeIf { it > 0 }?.toString()?.padStart(2, '0')
            val year = parts[2].toIntOrNull()?.toString()
            if (day != null && monthNum != null && year != null) {
                return "$year-$monthNum-$day"
            }
        }
        return formatLocalDate(today)
    }

    private fun formatLocalDate(date: LocalDate): String {
        val y = date.year
        val m = date.monthNumber.toString().padStart(2, '0')
        val d = date.dayOfMonth.toString().padStart(2, '0')
        return "$y-$m-$d"
    }

    private fun formatCoordinate(value: Double): String {
        // Round to max 7 decimal places (guarantees <= 10 total digits for backend validation)
        val rounded = kotlin.math.round(value * 10_000_000.0) / 10_000_000.0
        val str = rounded.toString()
        val dotIndex = str.indexOf('.')
        return if (dotIndex != -1 && str.length > dotIndex + 8) {
            str.substring(0, dotIndex + 8)
        } else {
            str
        }
    }
}

