package com.juko.app.core.data.repository

import com.juko.app.core.config.AppConfig
import com.juko.app.core.data.AuthStateManager
import com.juko.app.core.data.RideStateManager
import com.juko.app.core.data.TokenManager
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.model.FareEstimate
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.network.createJson
import com.juko.app.core.network.dto.CreateRideApiResponseDto
import com.juko.app.core.network.dto.CreateRideDetailInputDto
import com.juko.app.core.network.dto.CreateRideDetailOutputDto
import com.juko.app.core.network.dto.CreateRideSeatOptionInputDto
import com.juko.app.core.network.dto.CreateRideStopInputDto
import com.juko.app.core.network.dto.EstimateFareApiResponseDto
import com.juko.app.core.network.dto.EstimateFareInputDto
import com.juko.app.core.network.dto.EstimateFareStartLocationInputDto
import com.juko.app.core.network.dto.RideListApiResponseDto
import com.juko.app.core.network.dto.UpdateRideDetailInputDto
import com.juko.app.core.network.dto.UpdateRideStatusInputDto
import com.juko.app.core.network.dto.formatDecimalPrice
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
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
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
        val normalizedId = rideId.trim().removePrefix("ride_")
        val numericId = normalizedId.toIntOrNull()?.takeIf { it > 0 }
        val cachedLookup = {
            RideStateManager.publishedRides.value.find { it.id == rideId || it.id == normalizedId }
        }
        if (numericId == null) {
            return cachedLookup()
        }
        return try {
            JukoLogger.d("RideAPI", "--> GET ${appConfig.baseUrl}/v1/rides/$numericId/retrieve/")
            val response = httpClient.get("${appConfig.baseUrl}/v1/rides/$numericId/retrieve/") {
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
            }
            val responseText = response.bodyAsText()
            JukoLogger.response("RideAPI", response.status.value, responseText)
            if (response.status.isSuccess()) {
                val apiResponse = json.decodeFromString<CreateRideApiResponseDto>(responseText)
                val output = apiResponse.data
                if (output != null) {
                    val existing = cachedLookup()
                    val baseModel = output.toPublishedRideModel()
                    val model = if (existing != null && output.frontSeatIsAvailable == null && output.isFrontSeatAvailable == null && output.seatOptions.isEmpty()) {
                        baseModel.copy(
                            frontSeatIsAvailable = existing.frontSeatIsAvailable,
                            frontSeatPrice = existing.frontSeatPrice
                        )
                    } else {
                        baseModel
                    }
                    val currentUserId = AuthStateManager.currentUserId.value
                    val isOwnedActiveRide = (currentUserId != null && currentUserId > 0 && model.driverId == currentUserId) &&
                        model.status != "Cancelled" && model.status != "Completed"
                    if (existing != null || isOwnedActiveRide) {
                        RideStateManager.addOrUpdatePublishedRide(model)
                    }
                    model
                } else {
                    cachedLookup()
                }
            } else {
                cachedLookup()
            }
        } catch (e: Exception) {
            JukoLogger.e("RideAPI", "getRideById error: ${e.message}")
            cachedLookup()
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
                pickupLocations = pickupLocations,
                frontSeatPrice = frontSeatPrice
            )
        }

        // 1. Resolve coordinates for Origin
        val originCoords = resolvePlaceCoordinates(origin, originLocation)
            ?: throw IllegalArgumentException(
                "We couldn't find this departure location. Please select it again. (Unable to resolve valid geographic coordinates for departure location: '$origin'. Please select a valid location.)"
            )

        // 2. Resolve coordinates for Destination
        val destCoords = resolvePlaceCoordinates(destination, destinationLocation)
            ?: throw IllegalArgumentException(
                "We couldn't find this destination. Please select it again. (Unable to resolve valid geographic coordinates for destination: '$destination'. Please select a valid location.)"
            )

        // 3. Resolve intermediate stops
        val cleanStops = stops.filter { it.isNotBlank() }
        val stopDtos = cleanStops.mapIndexed { index, stopName ->
            val loc = pickupLocations.getOrNull(index)
            val stopCoords = resolvePlaceCoordinates(stopName, loc)
                ?: throw IllegalArgumentException(
                    "We couldn't find this stop. Please select it again. (Unable to resolve valid geographic coordinates for intermediate stop: '$stopName'. Please select a valid location.)"
                )
            val stopPickupTime = parseToIsoDateTime(departureDate, departureTime, fallbackHourOffset = (index + 1))
            val stopPrice = destinationPrices[stopName] ?: pricePerSeat
            CreateRideStopInputDto(
                location = stopName,
                latitude = formatCoordinate(stopCoords.first),
                longitude = formatCoordinate(stopCoords.second),
                sequence = index,
                estimatedPickupTime = stopPickupTime,
                pricePerSeat = formatDecimalPrice(stopPrice)
            )
        }

        // 4. Resolve seat options (Window seat is not handled for now, only front seat option)
        val seatOptions = if (isSeatPreferencesEnabled && frontSeatPrice >= 0) {
            listOf(
                CreateRideSeatOptionInputDto(seatType = 2, additionalPrice = frontSeatPrice.toString())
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
            pickupLatitude = formatCoordinate(originCoords.first),
            pickupLongitude = formatCoordinate(originCoords.second),
            destinationLatitude = formatCoordinate(destCoords.first),
            destinationLongitude = formatCoordinate(destCoords.second),
            seatOptions = seatOptions,
            stops = stopDtos,
            hasRoofRack = hasRoofRack,
            frontSeatIsAvailable = isSeatPreferencesEnabled,
            isFrontSeatAvailable = isSeatPreferencesEnabled,
            frontSeatPrice = if (isSeatPreferencesEnabled) frontSeatPrice else 0
        )

        JukoLogger.d("RideAPI", "--> POST ${appConfig.baseUrl}/v1/rides/create/")
        JukoLogger.d("RideAPI", "Request: Create ride (seats=${requestDto.totalOfferSeats})")

        val response = httpClient.post("${appConfig.baseUrl}/v1/rides/create/") {
            contentType(ContentType.Application.Json)
            header("Product", "ride_sharing")
            header("X-Product", "ride_sharing")
            setBody(requestDto)
        }

        val responseText = response.bodyAsText()
        JukoLogger.response("RideAPI", response.status.value, responseText)

        if (response.status.isSuccess()) {
            val apiResponse = json.decodeFromString<CreateRideApiResponseDto>(responseText)
            val outputData = apiResponse.data
                ?: throw IllegalStateException("Ride created but backend returned empty data")
            val baseRide = outputData.toPublishedRideModel(
                vehicleNameFallback = vehicleName,
                driverNameFallback = "You"
            )
            val enrichedRouteLocations = baseRide.routeLocations.map { loc ->
                when {
                    loc.isSource && (loc.latitude == null || loc.longitude == null) ->
                        loc.copy(latitude = originCoords.first, longitude = originCoords.second)
                    loc.isDestination && (loc.latitude == null || loc.longitude == null) ->
                        loc.copy(latitude = destCoords.first, longitude = destCoords.second)
                    else -> loc
                }
            }
            val publishedRide = baseRide.copy(
                routeLocations = enrichedRouteLocations,
                frontSeatPrice = if (isSeatPreferencesEnabled) frontSeatPrice else baseRide.frontSeatPrice,
                frontSeatIsAvailable = if (isSeatPreferencesEnabled) true else baseRide.frontSeatIsAvailable
            )
            RideStateManager.addOrUpdatePublishedRide(publishedRide)
            return publishedRide
        } else {
            val errorMsg = extractErrorMessage(response.status.value, responseText)
            throw IllegalStateException(errorMsg)
        }
    }

    internal fun extractErrorMessage(statusCode: Int, responseBody: String): String {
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
                } else if (errors is JsonArray) {
                    val errList = errors.mapNotNull { (it as? JsonPrimitive)?.content }
                    if (errList.isNotEmpty()) return errList.joinToString(", ")
                }
                val nonField = jsonElement["non_field_errors"]
                if (nonField is JsonArray) {
                    val errList = nonField.mapNotNull { (it as? JsonPrimitive)?.content }
                    if (errList.isNotEmpty()) return errList.joinToString(", ")
                } else if (nonField is JsonPrimitive && nonField.content.isNotBlank()) {
                    return nonField.content
                }
                val detail = (jsonElement["detail"] as? JsonPrimitive)?.content
                if (!detail.isNullOrBlank()) return detail
                val message = (jsonElement["message"] as? JsonPrimitive)?.content
                if (!message.isNullOrBlank()) return message
            }
            "Request failed with status $statusCode"
        } catch (_: Exception) {
            "Request failed with status $statusCode"
        }
    }

    private fun isValidCoordinate(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (latitude.isNaN() || latitude.isInfinite() || longitude.isNaN() || longitude.isInfinite()) return false
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    private suspend fun resolvePlaceCoordinates(
        placeName: String,
        location: PlaceLocation?
    ): Pair<Double, Double>? {
        // 1. Direct coordinates from PlaceLocation (e.g., from map picker or autocomplete suggestion)
        val directLat = location?.latitude
        val directLng = location?.longitude
        if (isValidCoordinate(directLat, directLng)) {
            return directLat!! to directLng!!
        }

        // 2. Resolve placeId via Places details lookup if placeId is present but coordinates are not
        val placeId = location?.placeId?.takeIf { it.isNotBlank() }
        if (placeId != null) {
            val details = placesService.getPlaceDetails(placeId)
            val dLat = details?.latitude
            val dLng = details?.longitude
            if (isValidCoordinate(dLat, dLng)) {
                return dLat!! to dLng!!
            }
        }

        // 3. Resolve via place name query using Places autocomplete/geocoding service
        val query = placeName.trim()
        if (query.isNotBlank()) {
            val resolved = placesService.resolveCoordinatesForPlace(query)
            if (resolved != null && isValidCoordinate(resolved.first, resolved.second)) {
                return resolved
            }
        }

        return null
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
        val zone = TimeZone.currentSystemDefault()
        if (cleanDate.contains("T")) {
            val hasExplicitZone = cleanDate.endsWith("Z", ignoreCase = true) ||
                Regex("""[+-]\d{2}:?\d{2}$""").containsMatchIn(cleanDate.substringAfter("T"))
            if (hasExplicitZone) {
                try {
                    return (Instant.parse(cleanDate) + fallbackHourOffset.hours).toString()
                } catch (_: Exception) {}
            }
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
                val instant = LocalDateTime(year, month, day, h.coerceIn(0, 23), m.coerceIn(0, 59), 0).toInstant(zone)
                return (instant + fallbackHourOffset.hours).toString()
            }
        }

        val now = Clock.System.now().toLocalDateTime(zone)
        val today = now.date
        var year = today.year
        var month = today.monthNumber
        var day = today.dayOfMonth

        if (cleanDate.equals("Tomorrow", ignoreCase = true)) {
            val tomorrow = Clock.System.now().plus(24.hours).toLocalDateTime(zone).date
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

        val (parsedHour, parsedMin) = parseTime(timeStr, defaultHour = 8)
        val localInstant = LocalDateTime(year, month, day, parsedHour.coerceIn(0, 23), parsedMin.coerceIn(0, 59), 0).toInstant(zone)
        return (localInstant + fallbackHourOffset.hours).toString()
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
        status: Int?,
        routeDurationMinutes: Int?
    ): Boolean {
        val existingRide = RideStateManager.publishedRides.value.find { it.id == rideId }

        val numericId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull()
        if (numericId == null) {
            return RideStateManager.updatePublishedRide(
                rideId, origin, destination, intermediateStops,
                departureDate, departureTime, totalSeats, pricePerSeat, destinationPrices
            )
        }

        val safeOrigin = origin ?: existingRide?.origin ?: ""
        val safeDestination = destination ?: existingRide?.destination ?: ""
        val safeTotalSeats = totalSeats ?: existingRide?.totalSeats ?: 1
        val safePrice = (pricePerSeat ?: existingRide?.pricePerSeat ?: 100).toString()

        // 1. Resolve coordinates
        val currentOriginLoc = existingRide?.routeLocations?.firstOrNull { it.isSource }
            ?: existingRide?.routeLocations?.firstOrNull()
        var pLat = currentOriginLoc?.latitude
        var pLng = currentOriginLoc?.longitude
        if (!origin.isNullOrBlank() && !origin.equals(existingRide?.origin, ignoreCase = true)) {
            val res = resolvePlaceCoordinates(origin, null)
            pLat = res?.first
            pLng = res?.second
        } else if (!isValidCoordinate(pLat, pLng) && safeOrigin.isNotBlank()) {
            val res = resolvePlaceCoordinates(safeOrigin, null)
            pLat = res?.first
            pLng = res?.second
        }

        if (!isValidCoordinate(pLat, pLng)) {
            JukoLogger.e("RideAPI", "Update ride aborted: Unable to resolve valid coordinates for origin '$safeOrigin'")
            return false
        }

        val currentDestLoc = existingRide?.routeLocations?.firstOrNull { it.isDestination }
            ?: existingRide?.routeLocations?.lastOrNull()
        var dLat = currentDestLoc?.latitude
        var dLng = currentDestLoc?.longitude
        if (!destination.isNullOrBlank() && !destination.equals(existingRide?.destination, ignoreCase = true)) {
            val res = resolvePlaceCoordinates(destination, null)
            dLat = res?.first
            dLng = res?.second
        } else if (!isValidCoordinate(dLat, dLng) && safeDestination.isNotBlank()) {
            val res = resolvePlaceCoordinates(safeDestination, null)
            dLat = res?.first
            dLng = res?.second
        }

        if (!isValidCoordinate(dLat, dLng)) {
            JukoLogger.e("RideAPI", "Update ride aborted: Unable to resolve valid coordinates for destination '$safeDestination'")
            return false
        }

        // Use the same route duration shown by the edit screen for the update request.
        val startInstant = Instant.parse(parseToIsoDateTime(
            departureDate ?: existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
            departureTime ?: existingRide?.departureTime ?: "08:00 AM"
        ))
        val duration = routeDurationMinutes ?: placesService.calculateRouteDurationMinutes(
            origin = safeOrigin,
            destination = safeDestination,
            originLoc = PlaceLocation(name = safeOrigin, latitude = pLat, longitude = pLng),
            destinationLoc = PlaceLocation(name = safeDestination, latitude = dLat, longitude = dLng),
            pickupPoints = (intermediateStops ?: emptyList()).map { PlaceLocation(name = it) }
        )
        require(duration > 0) { "We couldn't calculate the arrival time. Please try again." }
        val startIso = startInstant.toString()
        val endIso = (startInstant + duration.minutes).toString()

        val stopsList = intermediateStops?.mapIndexed { index, stopName ->
            val loc = existingRide?.routeLocations?.find {
                !it.isSource && !it.isDestination && it.name.equals(stopName, ignoreCase = true)
            }
            var sLat = loc?.latitude
            var sLng = loc?.longitude
            if (!isValidCoordinate(sLat, sLng)) {
                val res = resolvePlaceCoordinates(stopName, null)
                sLat = res?.first
                sLng = res?.second
            }
            if (!isValidCoordinate(sLat, sLng)) {
                JukoLogger.e("RideAPI", "Update ride aborted: Unable to resolve valid coordinates for stop '$stopName'")
                throw IllegalArgumentException("We couldn't find coordinates for the stop \"$stopName\". Please re-select it and try again.")
            }
            val pickupTime = parseToIsoDateTime(
                departureDate ?: existingRide?.departureDate ?: existingRide?.dateTime ?: "Today",
                departureTime ?: existingRide?.departureTime ?: "08:00 AM",
                fallbackHourOffset = (index + 1)
            )
            val stopPrice = destinationPrices?.get(stopName) ?: (pricePerSeat ?: existingRide?.pricePerSeat ?: 100)
            CreateRideStopInputDto(
                id = loc?.backendStopId,
                location = stopName,
                latitude = formatCoordinate(sLat!!),
                longitude = formatCoordinate(sLng!!),
                sequence = index,
                estimatedPickupTime = pickupTime,
                pricePerSeat = formatDecimalPrice(stopPrice)
            )
        } ?: emptyList()

        val preservedSeatOptions = if (existingRide?.frontSeatIsAvailable == true) {
            listOf(
                CreateRideSeatOptionInputDto(
                    seatType = 2,
                    additionalPrice = existingRide.frontSeatPrice.toString()
                )
            )
        } else {
            emptyList()
        }

        val requestDto = UpdateRideDetailInputDto(
            source = safeOrigin,
            destination = safeDestination,
            startTime = startIso,
            endTime = endIso,
            totalOfferSeats = safeTotalSeats,
            pricePerSeat = safePrice,
            allowFullVehicle = existingRide?.allowFullVehicle ?: false,
            wholeCarPrice = existingRide?.wholeCarPrice?.toString(),
            autoAcceptBooking = existingRide?.autoAcceptBooking ?: false,
            pickupLatitude = formatCoordinate(pLat!!),
            pickupLongitude = formatCoordinate(pLng!!),
            destinationLatitude = formatCoordinate(dLat!!),
            destinationLongitude = formatCoordinate(dLng!!),
            seatOptions = preservedSeatOptions,
            stops = stopsList,
            hasRoofRack = existingRide?.hasRoofRack ?: false
        )

        JukoLogger.d("RideAPI", "--> PUT ${appConfig.baseUrl}/v1/rides/$numericId/update/")
        JukoLogger.d("RideAPI", "Request: Update ride (seats=${requestDto.totalOfferSeats})")

        val response = httpClient.put("${appConfig.baseUrl}/v1/rides/$numericId/update/") {
            contentType(ContentType.Application.Json)
            header("Product", "ride_sharing")
            header("X-Product", "ride_sharing")
            header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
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
            } else {
                RideStateManager.updatePublishedRide(
                    rideId, origin, destination, intermediateStops,
                    departureDate, departureTime, totalSeats, pricePerSeat, destinationPrices
                )
            }
            return true
        } else {
            val errorMsg = extractErrorMessage(response.status.value, responseText)
            throw IllegalStateException(errorMsg)
        }
    }

    override suspend fun deletePublishedRide(rideId: String): Boolean {
        return cancelPublishedRide(rideId)
    }

    override suspend fun cancelPublishedRide(rideId: String): Boolean {
        val numericId = rideId.toIntOrNull() ?: rideId.filter { it.isDigit() }.toIntOrNull()
        if (numericId != null) {
            try {
                // Backend requires status to be updated alone: "You cannot update ride details and status together."
                val statusDto = UpdateRideStatusInputDto(status = 5) // Status 5 = CANCELLED

                val updateUrl = "${appConfig.baseUrl}/v1/rides/$numericId/update/"
                JukoLogger.d("RideAPI", "--> PUT $updateUrl (cancel ride via update API with status=5)")
                JukoLogger.d("RideAPI", "Request: $statusDto")

                val response = httpClient.put(updateUrl) {
                    contentType(ContentType.Application.Json)
                    header("Product", "ride_sharing")
                    header("X-Product", "ride_sharing")
                    header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                    setBody(statusDto)
                }

                val responseText = response.bodyAsText()
                JukoLogger.response("RideAPI", response.status.value, responseText)

                if (response.status.isSuccess()) {
                    RideStateManager.deletePublishedRide(rideId)
                    return true
                } else {
                    val errorMsg = extractErrorMessage(response.status.value, responseText)
                    JukoLogger.e("RideAPI", "cancelPublishedRide API error (${response.status.value}): $errorMsg")
                    return false
                }
            } catch (e: Exception) {
                JukoLogger.e("RideAPI", "cancelPublishedRide error: ${e.message}")
                return false
            }
        }

        // Local-only simulated ride
        return RideStateManager.deletePublishedRide(rideId)
    }

    override suspend fun estimateFares(
        startLocations: List<PlaceLocation>,
        destination: PlaceLocation
    ): List<FareEstimate> {
        val destLat = destination.latitude ?: return emptyList()
        val destLng = destination.longitude ?: return emptyList()
        val validStarts = startLocations.mapNotNull { loc ->
            val lat = loc.latitude ?: return@mapNotNull null
            val lng = loc.longitude ?: return@mapNotNull null
            EstimateFareStartLocationInputDto(
                latitude = formatCoordinate(lat),
                longitude = formatCoordinate(lng)
            )
        }
        if (validStarts.isEmpty()) return emptyList()

        return try {
            val payload = EstimateFareInputDto(
                startLocations = validStarts,
                destinationLatitude = formatCoordinate(destLat),
                destinationLongitude = formatCoordinate(destLng)
            )
            JukoLogger.d("RideAPI", "--> POST ${appConfig.baseUrl}/v1/fares/estimate/")
            val response = httpClient.post("${appConfig.baseUrl}/v1/fares/estimate/") {
                contentType(ContentType.Application.Json)
                header("Product", "ride_sharing")
                header("X-Product", "ride_sharing")
                header("X-Tunnel-Skip-Anti-Phishing-Page", "1")
                setBody(payload)
            }
            val responseText = response.bodyAsText()
            JukoLogger.response("RideAPI", response.status.value, responseText)
            if (!response.status.isSuccess()) {
                JukoLogger.w("RideAPI", "estimateFares failed (${response.status.value}): $responseText")
                return emptyList()
            }

            val parsed = json.decodeFromString<EstimateFareApiResponseDto>(responseText)
            parsed.data.map { item ->
                FareEstimate(
                    latitude = item.latitude.toDoubleOrNull() ?: 0.0,
                    longitude = item.longitude.toDoubleOrNull() ?: 0.0,
                    distanceKm = item.distanceKm.toDoubleOrNull() ?: 0.0,
                    recommendedPrice = item.recommendedPrice.toDoubleOrNull()?.let { kotlin.math.round(it).toInt() } ?: 0,
                    minimumPrice = item.minimumPrice.toDoubleOrNull()?.let { kotlin.math.round(it).toInt() } ?: 0,
                    maximumPrice = item.maximumPrice.toDoubleOrNull()?.let { kotlin.math.round(it).toInt() } ?: 0
                )
            }
        } catch (e: Exception) {
            JukoLogger.e("RideAPI", "estimateFares error: ${e.message}")
            emptyList()
        }
    }
}
