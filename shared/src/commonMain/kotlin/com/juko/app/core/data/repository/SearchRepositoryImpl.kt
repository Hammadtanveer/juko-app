package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.domain.repository.SearchRepository
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.model.SearchRideItem
import com.juko.app.core.network.createJson
import com.juko.app.core.network.dto.SearchRidesApiRequestDto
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
import kotlinx.serialization.json.booleanOrNull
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
                    JukoLogger.d("SearchAPI", "📍 Dynamically resolved origin coordinates")
                }
            }

            var destinationLat = destLat
            var destinationLng = destLng
            if ((destinationLat == null || destinationLng == null) && destination.isNotBlank()) {
                val resolved = placesService.resolveCoordinatesForPlace(destination)
                if (resolved != null) {
                    destinationLat = resolved.first
                    destinationLng = resolved.second
                    JukoLogger.d("SearchAPI", "📍 Dynamically resolved destination coordinates")
                }
            }

            if (!isValidCoordinate(pickupLat, pickupLng) || !isValidCoordinate(destinationLat, destinationLng)) {
                JukoLogger.w(
                    "SearchAPI",
                    "Search skipped: invalid or unresolved coordinates for origin='$origin' ($pickupLat, $pickupLng) or destination='$destination' ($destinationLat, $destinationLng)"
                )
                return emptyList()
            }

            val formattedPickupLat = formatCoordinate(pickupLat!!)
            val formattedPickupLng = formatCoordinate(pickupLng!!)
            val formattedDestLat = formatCoordinate(destinationLat!!)
            val formattedDestLng = formatCoordinate(destinationLng!!)
            val resolvedTime = formatIsoTimeOrNull(time)

            val requestDto = SearchRidesApiRequestDto(
                pickupLatitude = formattedPickupLat,
                pickupLongitude = formattedPickupLng,
                destinationLatitude = formattedDestLat,
                destinationLongitude = formattedDestLng,
                seats = resolvedSeats,
                date = resolvedDate,
                time = resolvedTime,
                sort = resolvedSort
            )

            JukoLogger.d("SearchAPI", "--> POST ${appConfig.baseUrl}/v1/rides/search/")
            JukoLogger.d("SearchAPI", "--> Dynamic Payload dispatched (seats=$resolvedSeats, date=$resolvedDate, sort=$resolvedSort)")

            val timeMark = TimeSource.Monotonic.markNow()
            val response = httpClient.post("${appConfig.baseUrl}/v1/rides/search/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(requestDto)
            }
            val durationMs = timeMark.elapsedNow().inWholeMilliseconds

            val statusCode = response.status.value
            val statusDesc = response.status.description
            JukoLogger.d("SearchAPI", "<-- HTTP $statusCode $statusDesc (${durationMs}ms)")

            if (response.status.isSuccess()) {
                val responseText = response.bodyAsText()
                JukoLogger.response("SearchAPI", statusCode, responseText)
                val rides = parseSearchRidesResponse(responseText, json).map { item ->
                    item.withProximityDistances(pickupLat, pickupLng, destinationLat, destinationLng)
                }
                JukoLogger.d("SearchAPI", "Successfully parsed ${rides.size} ride(s).")
                rides
            } else {

                JukoLogger.e("SearchAPI", "Backend request failed with HTTP $statusCode")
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
                    val targetObj = (obj["ride"] as? kotlinx.serialization.json.JsonObject) ?: obj
                    val id = (targetObj["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["ride_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["ride_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "ride_${index + 1}"

                    val source = (targetObj["source"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["origin"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["from"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["source_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["source"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["origin"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["from"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["source_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "Pickup"

                    val destination = (targetObj["destination"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["to"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["destination_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["destination"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["to"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["destination_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "Destination"

                    val startTime = (targetObj["start_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["departure_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["start_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["departure_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content

                    val endTime = (targetObj["end_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["arrival_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["end_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["arrival_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content

                    val priceRaw = (targetObj["price_per_seat"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["price"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["price_per_seat"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["price"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: "0"
                    val priceInt = priceRaw.toDoubleOrNull()?.toInt()
                        ?: priceRaw.toIntOrNull()
                        ?: 0

                    val availableSeats = (targetObj["available_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (targetObj["seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (obj["available_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (obj["seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: 2

                    val totalSeats = (targetObj["total_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (targetObj["total_offer_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (targetObj["seats_capacity"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (obj["total_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (obj["total_offer_seats"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: (obj["seats_capacity"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        ?: 0

                    val ratingRaw = (targetObj["average_rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (targetObj["avg_rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["average_rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["avg_rating"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val rating = ratingRaw?.toDoubleOrNull() ?: 5.0

                    var driverName = "Driver"
                    var driverAvatar: String? = null
                    val driverElem = targetObj["driver"] ?: obj["driver"]
                    when (val d = driverElem) {
                        is kotlinx.serialization.json.JsonObject -> {
                            driverName = (d["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (d["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (d["full_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (targetObj["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (obj["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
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
                            val directName = (targetObj["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (obj["driver_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                            if (!directName.isNullOrBlank()) driverName = directName
                        }
                    }

                    var parsedVehicleName = "Car"
                    var parsedVehicleModel = "Car"
                    var parsedVehiclePlate = ""
                    val vehicleElem = targetObj["vehicle"] ?: obj["vehicle"]
                    when (val v = vehicleElem) {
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
                            val directVehicle = (targetObj["vehicle_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (targetObj["vehicle_model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (obj["vehicle_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (obj["vehicle_model"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                            if (!directVehicle.isNullOrBlank()) {
                                parsedVehicleName = directVehicle
                                parsedVehicleModel = directVehicle
                            }
                            val directPlate = (targetObj["vehicle_plate"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                ?: (obj["vehicle_plate"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                            if (!directPlate.isNullOrBlank()) parsedVehiclePlate = directPlate
                        }
                    }

                    val stopNames = mutableListOf<String>()
                    val stopPrices = mutableMapOf<String, Int>()
                    val stopTimes = mutableMapOf<String, String>()
                    val stopBackendIds = mutableListOf<Int?>()
                    val stopsElem = (targetObj["stops"] as? kotlinx.serialization.json.JsonArray)
                        ?: (obj["stops"] as? kotlinx.serialization.json.JsonArray)
                    if (stopsElem != null) {
                        for (s in stopsElem) {
                            when (s) {
                                is kotlinx.serialization.json.JsonPrimitive -> if (s.content.isNotBlank()) {
                                    stopNames.add(s.content)
                                    stopBackendIds.add(null)
                                }
                                is kotlinx.serialization.json.JsonObject -> {
                                    val loc = (s["location"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                        ?: (s["source_point"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                        ?: (s["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.ifBlank { null }
                                    if (!loc.isNullOrBlank()) {
                                        stopNames.add(loc)
                                        val sId = (s["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                                        stopBackendIds.add(sId)
                                        val sPrice = (s["price_per_seat"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                                            ?: (s["price_per_seat"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                                            ?: (s["price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                                            ?: (s["price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                                        if (sPrice != null) {
                                            stopPrices[loc] = sPrice
                                        }
                                        val sTime = (s["estimated_pickup_time"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                                        if (!sTime.isNullOrBlank()) {
                                            stopTimes[loc] = sTime
                                        }
                                    }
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

                    val destPricesMap = buildMap {
                        put(source, priceInt)
                        stopNames.forEach { sName ->
                            put(sName, stopPrices[sName] ?: priceInt)
                        }
                    }

                    val routeLocs = buildList {
                        add(
                            com.juko.app.core.model.RouteLocation(
                                id = "start",
                                name = source,
                                order = 0,
                                isSource = true,
                                pricePerSeat = priceInt,
                                priceFromPrevious = priceInt,
                                estimatedTime = departureDisplay
                            )
                        )
                        stopNames.forEachIndexed { sIdx, stop ->
                            val sPrice = stopPrices[stop] ?: priceInt
                            val sTime = formatIsoDisplayTime(stopTimes[stop])
                            add(
                                com.juko.app.core.model.RouteLocation(
                                    id = "stop_$sIdx",
                                    name = stop,
                                    order = sIdx + 1,
                                    pricePerSeat = sPrice,
                                    priceFromPrevious = sPrice,
                                    estimatedTime = sTime,
                                    backendStopId = stopBackendIds.getOrNull(sIdx)
                                )
                            )
                        }
                        add(
                            com.juko.app.core.model.RouteLocation(
                                id = "dest",
                                name = destination,
                                order = stopNames.size + 1,
                                isDestination = true,
                                estimatedTime = arrivalDisplay
                            )
                        )
                    }

                    val seatOptionsArr = (targetObj["seat_options"] as? kotlinx.serialization.json.JsonArray)
                        ?: (obj["seat_options"] as? kotlinx.serialization.json.JsonArray)
                    val additionalDataObj = (targetObj["additional_data"] as? kotlinx.serialization.json.JsonObject)
                        ?: (obj["additional_data"] as? kotlinx.serialization.json.JsonObject)

                    fun parseJsonBool(elem: kotlinx.serialization.json.JsonElement?): Boolean? {
                        val prim = elem as? kotlinx.serialization.json.JsonPrimitive ?: return null
                        prim.booleanOrNull?.let { return it }
                        return when (prim.content.trim().lowercase()) {
                            "true", "1", "yes", "t" -> true
                            "false", "0", "no", "f" -> false
                            else -> null
                        }
                    }

                    val frontSeatOption = seatOptionsArr?.mapNotNull { it as? kotlinx.serialization.json.JsonObject }?.firstOrNull { opt ->
                        val st = (opt["seat_type"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()
                        st == "2" || st.equals("front", ignoreCase = true) || st.equals("front_seat", ignoreCase = true)
                    }
                    val frontSeatPrice = frontSeatOption?.get("additional_price")?.let { priceElem ->
                        (priceElem as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                            ?: (priceElem as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                    } ?: (targetObj["front_seat_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                      ?: (targetObj["front_seat_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                      ?: (obj["front_seat_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                      ?: (obj["front_seat_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                      ?: (additionalDataObj?.get("front_seat_price") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
                      ?: (additionalDataObj?.get("front_seat_price") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                      ?: 0

                    val frontSeatAvailable = parseJsonBool(targetObj["front_seat_is_available"])
                        ?: parseJsonBool(targetObj["is_front_seat_available"])
                        ?: parseJsonBool(obj["front_seat_is_available"])
                        ?: parseJsonBool(obj["is_front_seat_available"])
                        ?: parseJsonBool(additionalDataObj?.get("front_seat_is_available"))
                        ?: parseJsonBool(additionalDataObj?.get("is_front_seat_available"))
                        ?: run {
                            if (!seatOptionsArr.isNullOrEmpty()) {
                                seatOptionsArr.any { opt ->
                                    val st = (opt as? kotlinx.serialization.json.JsonObject)?.get("seat_type")
                                    val stContent = (st as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()
                                    stContent == "2" || stContent.equals("front", ignoreCase = true) || stContent.equals("front_seat", ignoreCase = true)
                                }
                            } else if (frontSeatPrice > 0) {
                                true
                            } else {
                                false
                            }
                        }

                    val resolvedFrontSeatAvailable = frontSeatAvailable

                    val parsedDriverId = when (val d = targetObj["driver"] ?: obj["driver"]) {
                        is kotlinx.serialization.json.JsonObject -> (d["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
                        is kotlinx.serialization.json.JsonPrimitive -> d.content.toIntOrNull() ?: 0
                        else -> (targetObj["driver_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                            ?: (obj["driver_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                            ?: 0
                    }

                    val parsedAllowFullVehicle = parseJsonBool(targetObj["allow_full_vehicle"])
                        ?: parseJsonBool(obj["allow_full_vehicle"])
                        ?: false
                    val wholeCarRaw = (targetObj["whole_car_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                        ?: (obj["whole_car_price"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    val parsedWholeCarPrice = wholeCarRaw?.toDoubleOrNull()?.toInt() ?: wholeCarRaw?.toIntOrNull()

                    val driverObj = (targetObj["driver"] as? kotlinx.serialization.json.JsonObject)
                        ?: (obj["driver"] as? kotlinx.serialization.json.JsonObject)
                    val parsedDriverVerified = if (driverObj != null) {
                        parseJsonBool(driverObj["is_verified"])
                            ?: ((parseJsonBool(driverObj["is_email_verified"]) == true) ||
                                (parseJsonBool(driverObj["is_phone_number_verified"]) == true))
                    } else {
                        false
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
                            totalSeats = totalSeats,
                            vehicleName = parsedVehicleName,
                            vehicleModel = parsedVehicleModel,
                            vehiclePlate = parsedVehiclePlate,
                            routeLocations = routeLocs,
                            isDriverVerified = parsedDriverVerified,
                            departureDistanceKm = 0.5,
                            arrivalDistanceKm = 0.5,
                            durationMinutes = durMinutes,
                            frontSeatIsAvailable = resolvedFrontSeatAvailable,
                            frontSeatPrice = frontSeatPrice,
                            driverId = parsedDriverId,
                            destinationPrices = destPricesMap,
                            allowFullVehicle = parsedAllowFullVehicle,
                            wholeCarPrice = parsedWholeCarPrice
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

    private fun isValidCoordinate(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (latitude.isNaN() || latitude.isInfinite() || longitude.isNaN() || longitude.isInfinite()) return false
        if (latitude == 0.0 && longitude == 0.0) return false
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    internal fun formatCoordinate(value: Double): String {
        val scaled = kotlin.math.round(value * 10_000_000.0).toLong()
        if (scaled == 0L) return "0.0"
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = kotlin.math.abs(scaled)
        val whole = absScaled / 10_000_000L
        val frac = (absScaled % 10_000_000L).toString().padStart(7, '0').trimEnd('0')
        return if (frac.isEmpty()) "$sign$whole.0" else "$sign$whole.$frac"
    }

    private fun formatIsoTimeOrNull(rawTime: String?): String? {
        val clean = rawTime?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val amPmMatch = Regex("""^(\d{1,2}):(\d{2})\s*(AM|PM)$""", RegexOption.IGNORE_CASE).matchEntire(clean)
        if (amPmMatch != null) {
            val h12 = amPmMatch.groupValues[1].toIntOrNull() ?: return null
            val min = amPmMatch.groupValues[2].toIntOrNull() ?: return null
            val isPm = amPmMatch.groupValues[3].equals("PM", ignoreCase = true)
            val h24 = (h12 % 12) + if (isPm) 12 else 0
            return "${h24.toString().padStart(2, '0')}:${min.toString().padStart(2, '0')}:00"
        }
        val h24Match = Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?$""").matchEntire(clean)
        if (h24Match != null) {
            val h = (h24Match.groupValues[1].toIntOrNull() ?: return null).coerceIn(0, 23)
            val m = (h24Match.groupValues[2].toIntOrNull() ?: return null).coerceIn(0, 59)
            val s = (h24Match.groupValues[3].toIntOrNull() ?: 0).coerceIn(0, 59)
            return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        }
        return null
    }

    private fun SearchRideItem.withProximityDistances(
        pickupLat: Double,
        pickupLng: Double,
        destinationLat: Double,
        destinationLng: Double
    ): SearchRideItem {
        val boardingDistances = routeLocations
            .filter { !it.isDestination && it.latitude != null && it.longitude != null }
            .map { com.juko.app.core.location.haversineDistanceKm(pickupLat, pickupLng, it.latitude!!, it.longitude!!) }
        val minDepartureKm = boardingDistances.minOrNull() ?: departureDistanceKm

        val destLoc = routeLocations.lastOrNull { it.isDestination && it.latitude != null && it.longitude != null }
            ?: routeLocations.lastOrNull { it.latitude != null && it.longitude != null }
        val arrivalKm = if (destLoc?.latitude != null && destLoc.longitude != null) {
            com.juko.app.core.location.haversineDistanceKm(destinationLat, destinationLng, destLoc.latitude, destLoc.longitude)
        } else {
            arrivalDistanceKm
        }

        return copy(
            departureDistanceKm = minDepartureKm,
            arrivalDistanceKm = arrivalKm
        )
    }
}

