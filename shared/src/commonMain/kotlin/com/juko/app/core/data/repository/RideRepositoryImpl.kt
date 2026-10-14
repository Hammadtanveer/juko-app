package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.network.createJson
import com.juko.app.core.network.dto.CreateRideApiResponseDto
import com.juko.app.core.network.dto.CreateRideDetailInputDto
import com.juko.app.core.network.dto.CreateRideDetailOutputDto
import com.juko.app.core.network.dto.CreateRideSeatOptionInputDto
import com.juko.app.core.network.dto.CreateRideStopInputDto
import com.juko.app.core.network.dto.RideListApiResponseDto
import com.juko.app.core.network.dto.UpdateRideDetailInputDto
import com.juko.app.core.network.dto.toPublishedRideModel
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.juko.app.core.util.JukoLogger

/**
 * Repository implementation for managing driver's published rides.
 * Connects to Ktor HTTP endpoints with real-time RideStateManager local caching.
 */
class RideRepositoryImpl(
    private val httpClient: HttpClient,
    private val appConfig: AppConfig = AppConfig,
    private val tokenManager: TokenManager? = null,
    private val placesService: PlacesAutocompleteService = DefaultPlacesAutocompleteService()
) : RideRepository {

    private val json = createJson()

    override val publishedRides: StateFlow<List<PublishedRideModel>> = RideStateManager.publishedRides

    override suspend fun getPublishedRides(): List<PublishedRideModel> {
        return try {
            JukoLogger.d("RideAPI", "--> GET ${appConfig.baseUrl}/v1/rides/list/")
            val response = httpClient.get("${appConfig.baseUrl}/v1/rides/list/") {
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                val token = tokenManager?.getAccessToken()
                if (!token.isNullOrBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }
            val responseText = response.bodyAsText()
            JukoLogger.response("RideAPI", response.status.value, responseText)
            if (response.status.isSuccess()) {
                val apiResponse = try {
                    json.decodeFromString<RideListApiResponseDto>(responseText)
                } catch (_: Exception) {
                    val list = json.decodeFromString<List<CreateRideDetailOutputDto>>(responseText)
                    RideListApiResponseDto(data = list)
                }
                val domainList = apiResponse.data.map { dto ->
                    dto.toPublishedRideModel(
                        vehicleNameFallback = "Car",
                        driverNameFallback = "You"
                    )
                }
                RideStateManager.setPublishedRides(domainList)
                domainList
            } else {
                RideStateManager.publishedRides.value
            }
        } catch (e: Exception) {
            JukoLogger.e("RideAPI", "getPublishedRides error: ${e.message}")
            RideStateManager.publishedRides.value
        }
    }

    override suspend fun getRideById(rideId: String): PublishedRideModel? {
        val numericId = rideId.toIntOrNull()
        if (numericId == null) {
            return RideStateManager.publishedRides.value.find { it.id == rideId }
        }
        return try {
            JukoLogger.d("RideAPI", "--> GET ${appConfig.baseUrl}/v1/rides/$numericId/retrieve/")
            val response = httpClient.get("${appConfig.baseUrl}/v1/rides/$numericId/retrieve/") {
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                val token = tokenManager?.getAccessToken()
                if (!token.isNullOrBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }
            val responseText = response.bodyAsText()
            JukoLogger.response("RideAPI", response.status.value, responseText)
            if (response.status.isSuccess()) {
                val apiResponse = json.decodeFromString<CreateRideApiResponseDto>(responseText)
                val output = apiResponse.data
                if (output != null) {
                    val model = output.toPublishedRideModel()
                    RideStateManager.addOrUpdatePublishedRide(model)
                    model
                } else {
                    RideStateManager.publishedRides.value.find { it.id == rideId }
                }
            } else {
                RideStateManager.publishedRides.value.find { it.id == rideId }
            }
        } catch (e: Exception) {
            JukoLogger.e("RideAPI", "getRideById error: ${e.message}")
            RideStateManager.publishedRides.value.find { it.id == rideId }
        }
    }

    override suspend fun publishRide(
        origin: String,
        destination: String,
        stops: List<String>,
        departureDate: String,
        departureTime: String,
        arrivalDate: String,
        arrivalTime: String,
        totalSeats: Int,
        pricePerSeat: Int,
        destinationPrices: Map<String, Int>,
        vehicleName: String,
        isDraft: Boolean,
        originLocation: PlaceLocation?,
        destinationLocation: PlaceLocation?,
        pickupLocations: List<PlaceLocation>,
        allowFullVehicle: Boolean,
        wholeCarPrice: Int?,
        autoAcceptBooking: Boolean,
        hasRoofRack: Boolean,
        isSeatPreferencesEnabled: Boolean,
        frontSeatPrice: Int,
        windowSeatPrice: Int
    ): PublishedRideModel {
        if (isDraft) {
            return RideStateManager.publishRide(
                origin = origin,
                destination = destination,
                stops = stops,
                departureDate = departureDate,
                departureTime = departureTime,
                totalSeats = totalSeats,
                pricePerSeat = pricePerSeat,
                destinationPrices = destinationPrices,
                vehicleName = vehicleName,
                isDraft = true,
                originLocation = originLocation,
                destinationLocation = destinationLocation,
                pickupLocations = pickupLocations
            )
        }

        // 1. Resolve coordinates for Origin
        var pickupLat = originLocation?.latitude
        var pickupLng = originLocation?.longitude
        if ((pickupLat == null || pickupLng == null) && origin.isNotBlank()) {
            val resolved = placesService.resolveCoordinatesForPlace(origin)
            if (resolved != null) {
                pickupLat = resolved.first
                pickupLng = resolved.second
            }
        }
        val safePickupLat = pickupLat ?: 28.6139
        val safePickupLng = pickupLng ?: 77.2090

        // 2. Resolve coordinates for Destination
        var destLat = destinationLocation?.latitude
        var destLng = destinationLocation?.longitude
        if ((destLat == null || destLng == null) && destination.isNotBlank()) {
            val resolved = placesService.resolveCoordinatesForPlace(destination)
            if (resolved != null) {
                destLat = resolved.first
                destLng = resolved.second
            }
        }
        val safeDestLat = destLat ?: 28.5355
        val safeDestLng = destLng ?: 77.3910

        // 3. Resolve intermediate stops
        val cleanStops = stops.filter { it.isNotBlank() }
        val stopDtos = cleanStops.mapIndexed { index, stopName ->
            val loc = pickupLocations.getOrNull(index)
            var sLat = loc?.latitude
            var sLng = loc?.longitude
            if (sLat == null || sLng == null) {
                val resolved = placesService.resolveCoordinatesForPlace(stopName)
                sLat = resolved?.first ?: safePickupLat
                sLng = resolved?.second ?: safePickupLng
            }
            val stopPickupTime = parseToIsoDateTime(departureDate, departureTime, fallbackHourOffset = (index + 1))
            val stopPrice = destinationPrices[stopName] ?: pricePerSeat
            CreateRideStopInputDto(
                location = stopName,
                latitude = formatCoordinate(sLat),
                longitude = formatCoordinate(sLng),
                sequence = index,
                estimatedPickupTime = stopPickupTime,
                pricePerSeat = stopPrice
            )
        }

        // 4. Resolve seat options
        val seatOptions = if (isSeatPreferencesEnabled) {
            listOf(
                CreateRideSeatOptionInputDto(seatType = 1, additionalPrice = frontSeatPrice.toString()),
                CreateRideSeatOptionInputDto(seatType = 2, additionalPrice = windowSeatPrice.toString())
            )
        } else {
            emptyList()
        }

        val startIso = parseToIsoDateTime(departureDate, departureTime)
        val endIso = if (arrivalDate.isNotBlank() && arrivalTime.isNotBlank()) {
            parseToIsoDateTime(arrivalDate, arrivalTime)
        } else {
            parseToIsoDateTime(departureDate, departureTime, fallbackHourOffset = 2)
        }

        val requestDto = CreateRideDetailInputDto(
            source = origin,
            destination = destination,
            startTime = startIso,
            endTime = endIso,
            totalOfferSeats = totalSeats,
            pricePerSeat = pricePerSeat.toString(),
            allowFullVehicle = allowFullVehicle,
            wholeCarPrice = if (allowFullVehicle && wholeCarPrice != null) wholeCarPrice.toString() else null,
            autoAcceptBooking = autoAcceptBooking,
            pickupLatitude = formatCoordinate(safePickupLat),
            pickupLongitude = formatCoordinate(safePickupLng),
            destinationLatitude = formatCoordinate(safeDestLat),
            destinationLongitude = formatCoordinate(safeDestLng),
            seatOptions = seatOptions,
            stops = stopDtos,
            hasRoofRack = hasRoofRack
        )

        JukoLogger.d("RideAPI", "--> POST ${appConfig.baseUrl}/v1/rides/create/")
        JukoLogger.d("RideAPI", "Request: $requestDto")

        val response = httpClient.post("${appConfig.baseUrl}/v1/rides/create/") {
            contentType(ContentType.Application.Json)
            header("Product", "ride_sharing")
            header("X-Product", "ride_sharing")
            val token = tokenManager?.getAccessToken()
            if (!token.isNullOrBlank()) {
                header("Authorization", "Bearer $token")
            }
            setBody(requestDto)
        }

        val responseText = response.bodyAsText()
        JukoLogger.response("RideAPI", response.status.value, responseText)

        if (response.status.isSuccess()) {
            val apiResponse = json.decodeFromString<CreateRideApiResponseDto>(responseText)
            val outputData = apiResponse.data
                ?: throw IllegalStateException("Ride created but backend returned empty data")
            val publishedRide = outputData.toPublishedRideModel(
                vehicleNameFallback = vehicleName,
                driverNameFallback = "You"
            )
            RideStateManager.addOrUpdatePublishedRide(publishedRide)
            return publishedRide
        } else {
            val errorMsg = extractErrorMessage(responseText)
            throw IllegalStateException(errorMsg)
        }
    }

    private fun extractErrorMessage(responseBody: String): String {
        return try {
            val jsonElement = json.parseToJsonElement(responseBody)
            if (jsonElement is JsonObject) {
                val errors = jsonElement["errors"]
                if (errors is JsonObject) {
                    val messages = mutableListOf<String>()
                    errors.forEach { (field, errVal) ->
                        when (errVal) {
                            is JsonArray -> {
                                val errList = errVal.mapNotNull { (it as? JsonPrimitive)?.content }
                                messages.add("$field: ${errList.joinToString(", ")}")
                            }
                            is JsonPrimitive -> messages.add("$field: ${errVal.content}")
                            else -> messages.add("$field: $errVal")
                        }
                    }
                    if (messages.isNotEmpty()) return messages.joinToString("\n")
                } else if (errors is JsonPrimitive && errors.content.isNotBlank()) {
                    return errors.content
                }
                val detail = (jsonElement["detail"] as? JsonPrimitive)?.content
                if (!detail.isNullOrBlank()) return detail
                val message = (jsonElement["message"] as? JsonPrimitive)?.content
                if (!message.isNullOrBlank()) return message
            }
            responseBody.take(200)
        } catch (_: Exception) {
            responseBody.take(200)
        }
    }

    private fun formatCoordinate(value: Double): String {
        val rounded = kotlin.math.round(value * 1_000_000.0) / 1_000_000.0
        val str = rounded.toString()
        val dotIndex = str.indexOf('.')
        return if (dotIndex != -1 && str.length > dotIndex + 7) {
            str.substring(0, dotIndex + 7)
        } else {
            str
        }
    }

    private fun parseToIsoDateTime(dateStr: String?, timeStr: String?, fallbackHourOffset: Int = 0): String {
        val cleanDate = dateStr?.trim() ?: ""
        if (cleanDate.contains("T")) {
            val tParts = cleanDate.split("T")
            val datePart = tParts[0]
            val timePart = tParts.getOrNull(1)?.substringBefore("+")?.substringBefore("Z")
            val ymdMatch = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})""").find(datePart)
            val h = timePart?.substringBefore(":")?.toIntOrNull()
            val m = timePart?.substringAfter(":")?.substringBefore(":")?.toIntOrNull()
            if (ymdMatch != null && h != null && m != null) {
                val year = ymdMatch.groupValues[1].toInt()
                val month = ymdMatch.groupValues[2].toInt()
                val day = ymdMatch.groupValues[3].toInt()
                val finalH = (h + fallbackHourOffset) % 24
                val yStr = year.toString().padStart(4, '0')
                val mStr = month.toString().padStart(2, '0')
                val dStr = day.toString().padStart(2, '0')
                val hStr = finalH.toString().padStart(2, '0')
                val minStr = m.toString().padStart(2, '0')
                return "${yStr}-${mStr}-${dStr}T${hStr}:${minStr}:00Z"
            }
        }

        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val today = now.date
        var year = today.year
        var month = today.monthNumber
        var day = today.dayOfMonth

        if (cleanDate.equals("Tomorrow", ignoreCase = true)) {
            val tomorrow = Clock.System.now().plus(kotlin.time.Duration.parse("24h")).toLocalDateTime(TimeZone.currentSystemDefault()).date
            year = tomorrow.year
            month = tomorrow.monthNumber
            day = tomorrow.dayOfMonth
        } else if (cleanDate.isNotBlank() && !cleanDate.equals("Today", ignoreCase = true)) {
            val ymdMatch = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})""").find(cleanDate)
            if (ymdMatch != null) {
                year = ymdMatch.groupValues[1].toInt()
                month = ymdMatch.groupValues[2].toInt()
                day = ymdMatch.groupValues[3].toInt()
            } else {
                val parts = cleanDate.split(" ")
                val d = parts.getOrNull(0)?.toIntOrNull()
                val mStr = parts.getOrNull(1)?.lowercase()?.take(3)
                val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
                val mIdx = months.indexOf(mStr)
                if (d != null && mIdx >= 0) {
                    day = d
                    month = mIdx + 1
                    val y = parts.getOrNull(2)?.toIntOrNull()
                    if (y != null) year = y
                }
            }
        }

        val (parsedHour, parsedMin) = parseTime(timeStr, defaultHour = 8 + fallbackHourOffset)
        val yStr = year.toString().padStart(4, '0')
        val mStr = month.toString().padStart(2, '0')
        val dStr = day.toString().padStart(2, '0')
        val hStr = parsedHour.toString().padStart(2, '0')
        val minStr = parsedMin.toString().padStart(2, '0')
        return "${yStr}-${mStr}-${dStr}T${hStr}:${minStr}:00Z"
    }

    private fun parseTime(timeStr: String?, defaultHour: Int = 8): Pair<Int, Int> {
        if (timeStr.isNullOrBlank()) return defaultHour to 0
        val clean = timeStr.trim().uppercase()
        val isPm = clean.contains("PM")
        val isAm = clean.contains("AM")
        val raw = clean.replace("AM", "").replace("PM", "").trim()
        val parts = raw.split(":")
        val rawHour = parts.getOrNull(0)?.toIntOrNull() ?: defaultHour
        val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val hour24 = when {
            isPm && rawHour < 12 -> rawHour + 12
            isAm && rawHour == 12 -> 0
            else -> rawHour
        }
        return (hour24 % 24) to (min % 60)
    }

    override suspend fun updatePublishedRide(
        rideId: String,
        origin: String?,
        destination: String?,
        intermediateStops: List<String>?,
        departureDate: String?,
        departureTime: String?,
        totalSeats: Int?,
        pricePerSeat: Int?,
        destinationPrices: Map<String, Int>?,
        status: Int?
    ): Boolean {
        val existingRide = RideStateManager.publishedRides.value.find { it.id == rideId }

        val updated = RideStateManager.updatePublishedRide(
            rideId, origin, destination, intermediateStops,
            departureDate, departureTime, totalSeats, pricePerSeat, destinationPrices
        )

        val numericId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull()
        if (numericId == null) {
            return updated
        }

        // 1. Resolve coordinates
        val currentOriginLoc = existingRide?.routeLocations?.firstOrNull()
        var pLat = currentOriginLoc?.latitude
        var pLng = currentOriginLoc?.longitude
        if ((pLat == null || pLng == null) && !origin.isNullOrBlank()) {
            val res = placesService.resolveCoordinatesForPlace(origin)
            pLat = res?.first
            pLng = res?.second
        }

        val currentDestLoc = existingRide?.routeLocations?.lastOrNull()
        var dLat = currentDestLoc?.latitude
        var dLng = currentDestLoc?.longitude
        if ((dLat == null || dLng == null) && !destination.isNullOrBlank()) {
            val res = placesService.resolveCoordinatesForPlace(destination)
            dLat = res?.first
            dLng = res?.second
        }

        // 2. Format start & end times
        val startIso = parseToIsoDateTime(
            departureDate ?: existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
            departureTime ?: existingRide?.departureTime ?: "08:00 AM"
        )
        val endIso = parseToIsoDateTime(
            departureDate ?: existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
            departureTime ?: existingRide?.departureTime ?: "08:00 AM",
            fallbackHourOffset = 2
        )

        val safeOrigin = origin ?: existingRide?.origin ?: ""
        val safeDestination = destination ?: existingRide?.destination ?: ""
        val safeTotalSeats = totalSeats ?: existingRide?.totalSeats ?: 1
        val safePrice = (pricePerSeat ?: existingRide?.pricePerSeat ?: 100).toString()

        val stopsList = intermediateStops?.mapIndexed { index, stopName ->
            val loc = existingRide?.routeLocations?.find { it.name == stopName }
            var sLat = loc?.latitude
            var sLng = loc?.longitude
            if (sLat == null || sLng == null) {
                val res = placesService.resolveCoordinatesForPlace(stopName)
                sLat = res?.first ?: (pLat ?: 28.6139)
                sLng = res?.second ?: (pLng ?: 77.2090)
            }
            val pickupTime = parseToIsoDateTime(
                departureDate ?: existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
                departureTime ?: existingRide?.departureTime ?: "08:00 AM",
                fallbackHourOffset = (index + 1)
            )
            val stopPrice = destinationPrices?.get(stopName) ?: (pricePerSeat ?: existingRide?.pricePerSeat ?: 100)
            CreateRideStopInputDto(
                location = stopName,
                latitude = formatCoordinate(sLat),
                longitude = formatCoordinate(sLng),
                sequence = index,
                estimatedPickupTime = pickupTime,
                pricePerSeat = stopPrice
            )
        } ?: emptyList()

        val requestDto = UpdateRideDetailInputDto(
            source = safeOrigin,
            destination = safeDestination,
            startTime = startIso,
            endTime = endIso,
            totalOfferSeats = safeTotalSeats,
            pricePerSeat = safePrice,
            allowFullVehicle = false,
            wholeCarPrice = null,
            autoAcceptBooking = false,
            pickupLatitude = formatCoordinate(pLat ?: 28.6139),
            pickupLongitude = formatCoordinate(pLng ?: 77.2090),
            destinationLatitude = formatCoordinate(dLat ?: 28.5355),
            destinationLongitude = formatCoordinate(dLng ?: 77.3910),
            status = status,
            seatOptions = emptyList(),
            stops = stopsList
        )

        JukoLogger.d("RideAPI", "--> PUT ${appConfig.baseUrl}/v1/rides/$numericId/update/")
        JukoLogger.d("RideAPI", "Request: $requestDto")

        val response = httpClient.put("${appConfig.baseUrl}/v1/rides/$numericId/update/") {
            contentType(ContentType.Application.Json)
            header("Product", "ride_sharing")
            header("X-Product", "ride_sharing")
            header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
            val token = tokenManager?.getAccessToken()
            if (!token.isNullOrBlank()) {
                header("Authorization", "Bearer $token")
            }
            setBody(requestDto)
        }

        val responseText = response.bodyAsText()
        JukoLogger.response("RideAPI", response.status.value, responseText)

        if (response.status.isSuccess()) {
            val apiResponse = json.decodeFromString<CreateRideApiResponseDto>(responseText)
            val output = apiResponse.data
            if (output != null) {
                val model = output.toPublishedRideModel(
                    vehicleNameFallback = existingRide?.vehicleName ?: "Car",
                    driverNameFallback = existingRide?.driverName ?: "You"
                )
                RideStateManager.addOrUpdatePublishedRide(model)
            }
            return true
        } else {
            val errorMsg = extractErrorMessage(responseText)
            throw IllegalStateException(errorMsg)
        }
    }

    override suspend fun deletePublishedRide(rideId: String): Boolean {
        return cancelPublishedRide(rideId)
    }

    override suspend fun cancelPublishedRide(rideId: String): Boolean {
        // Retrieve existing ride before removing it from local active published rides state
        val existingRide = RideStateManager.publishedRides.value.find { it.id == rideId }
            ?: RideStateManager.rideHistory.value.find { it.id == rideId }?.let { null }

        val numericId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull()
        if (numericId != null) {
            try {
                // 1. Resolve coordinates
                val currentOriginLoc = existingRide?.routeLocations?.firstOrNull()
                var pLat = currentOriginLoc?.latitude
                var pLng = currentOriginLoc?.longitude
                val safeOrigin = existingRide?.origin.orEmpty().ifBlank { "Origin" }
                if ((pLat == null || pLng == null) && safeOrigin.isNotBlank()) {
                    val res = placesService.resolveCoordinatesForPlace(safeOrigin)
                    pLat = res?.first
                    pLng = res?.second
                }

                val currentDestLoc = existingRide?.routeLocations?.lastOrNull()
                var dLat = currentDestLoc?.latitude
                var dLng = currentDestLoc?.longitude
                val safeDestination = existingRide?.destination.orEmpty().ifBlank { "Destination" }
                if ((dLat == null || dLng == null) && safeDestination.isNotBlank()) {
                    val res = placesService.resolveCoordinatesForPlace(safeDestination)
                    dLat = res?.first
                    dLng = res?.second
                }

                // 2. Format start & end times
                val startIso = parseToIsoDateTime(
                    existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
                    existingRide?.departureTime ?: "08:00 AM"
                )
                val endIso = parseToIsoDateTime(
                    existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
                    existingRide?.departureTime ?: "08:00 AM",
                    fallbackHourOffset = 2
                )

                val safeTotalSeats = existingRide?.totalSeats ?: 1
                val safePrice = (existingRide?.pricePerSeat ?: 100).toString()

                val stopsList = existingRide?.intermediateStops?.mapIndexed { index, stopName ->
                    val loc = existingRide.routeLocations.find { it.name == stopName }
                    val sLat = loc?.latitude ?: (pLat ?: 28.6139)
                    val sLng = loc?.longitude ?: (pLng ?: 77.2090)
                    val stopPrice = existingRide.destinationPrices[stopName] ?: (existingRide.pricePerSeat)
                    CreateRideStopInputDto(
                        location = stopName,
                        latitude = formatCoordinate(sLat),
                        longitude = formatCoordinate(sLng),
                        sequence = index,
                        estimatedPickupTime = parseToIsoDateTime(
                            existingRide.departureDate.ifBlank { existingRide.dateTime.ifBlank { "Today" } },
                            existingRide.departureTime.ifBlank { "08:00 AM" },
                            fallbackHourOffset = index + 1
                        ),
                        pricePerSeat = stopPrice
                    )
                } ?: emptyList()

                // Cancellation uses Update Ride API (PUT /v1/rides/{id}/update/) with status = 5 (CANCELLED)
                val requestDto = UpdateRideDetailInputDto(
                    source = safeOrigin,
                    destination = safeDestination,
                    startTime = startIso,
                    endTime = endIso,
                    totalOfferSeats = safeTotalSeats,
                    pricePerSeat = safePrice,
                    allowFullVehicle = false,
                    wholeCarPrice = null,
                    autoAcceptBooking = false,
                    pickupLatitude = formatCoordinate(pLat ?: 28.6139),
                    pickupLongitude = formatCoordinate(pLng ?: 77.2090),
                    destinationLatitude = formatCoordinate(dLat ?: 28.5355),
                    destinationLongitude = formatCoordinate(dLng ?: 77.3910),
                    status = 5, // Status 5 = CANCELLED per Swagger / backend contract
                    seatOptions = emptyList(),
                    stops = stopsList
                )

                val updateUrl = "${appConfig.baseUrl}/v1/rides/$numericId/update/"
                JukoLogger.d("RideAPI", "--> PUT $updateUrl (cancel ride via update API with status=5)")
                JukoLogger.d("RideAPI", "Request: $requestDto")

                val token = tokenManager?.getAccessToken()
                val response = httpClient.put(updateUrl) {
                    contentType(ContentType.Application.Json)
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    if (!token.isNullOrBlank()) {
                        header("Authorization", "Bearer $token")
                    }
                    setBody(requestDto)
                }

                val responseText = response.bodyAsText()
                JukoLogger.response("RideAPI", response.status.value, responseText)

                if (response.status.isSuccess()) {
                    RideStateManager.deletePublishedRide(rideId)
                    return true
                } else {
                    val errorMsg = extractErrorMessage(responseText)
                    JukoLogger.e("RideAPI", "cancelPublishedRide API error (${response.status.value}): $errorMsg")
                    // Synchronize local state even if remote fails (e.g. offline/error)
                    RideStateManager.deletePublishedRide(rideId)
                    return false
                }
            } catch (e: Exception) {
                JukoLogger.e("RideAPI", "cancelPublishedRide error: ${e.message}")
                RideStateManager.deletePublishedRide(rideId)
                return false
            }
        }

        // Local-only simulated ride
        return RideStateManager.deletePublishedRide(rideId)
    }
}
