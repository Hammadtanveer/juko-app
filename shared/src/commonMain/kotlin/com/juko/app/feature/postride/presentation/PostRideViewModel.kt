package com.juko.app.feature.postride.presentation

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.location.PlacesAutocompleteService
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.profile.domain.DriverProfileManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class PostRideViewModel(
    private val placesAutocompleteService: PlacesAutocompleteService,
    private val rideRepository: RideRepository
) : ScreenModel {

    private val _state = MutableStateFlow(PostRideState())
    val state = _state.asStateFlow()

    private val _effect = Channel<PostRideSideEffect>()
    val effect = _effect.receiveAsFlow()

    private var originSearchJob: Job? = null
    private var destinationSearchJob: Job? = null
    private val pickupSearchJobs = mutableMapOf<Int, Job>()
    private var routeCalcJob: Job? = null
    private var scheduleGeneration = 0

    init {
        initializeDefaults()
    }

    private fun initializeDefaults() {
        val futureInstant = Clock.System.now() + 15.minutes
        val future = futureInstant.toLocalDateTime(TimeZone.currentSystemDefault())
        val rounded = ((future.minute + 14) / 15) * 15
        val initialDeparture = (futureInstant + (rounded - future.minute).minutes)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        val initialFutureTime = formatScheduleTime(initialDeparture)
        val initialDate = formatScheduleDate(initialDeparture)

        val primaryVehicle = DriverProfileManager.vehicles.firstOrNull()
        // Driver occupies 1 seat; passenger seats offered = (total vehicle seating capacity - 1), clamped between 1 and 6
        val defaultSeats = primaryVehicle?.let { (it.seatingCapacity - 1).coerceIn(1, 6) } ?: 3

        _state.update {
            it.copy(
                departureDate = initialDate,
                departureTime = initialFutureTime,
                arrivalDate = initialDate,
                departureDateTime = LocalDateTime(initialDeparture.year, initialDeparture.monthNumber, initialDeparture.dayOfMonth, initialDeparture.hour, initialDeparture.minute),
                selectedVehicle = primaryVehicle,
                vehicleName = primaryVehicle?.let { v -> "${v.brand} ${v.model} - ${v.plateNumber}" } ?: it.vehicleName,
                maxAvailableSeats = 6,
                availableSeats = defaultSeats
            )
        }
        updateDestinationPrices()
        recalculateRouteSchedule()
    }

    fun onEvent(event: PostRideEvent) {
        when (event) {
            // Origin Autocomplete
            is PostRideEvent.OriginQueryChanged -> {
                _state.update {
                    it.copy(
                        origin = event.query,
                        originLocation = if (it.originLocation?.name == event.query) it.originLocation else null
                    )
                }
                originSearchJob?.cancel()
                if (event.query.isBlank()) {
                    recalculateRouteSchedule()
                }
                originSearchJob = screenModelScope.launch {
                    delay(150)
                    if (event.query.trim().length >= 3) {
                        val suggestions = placesAutocompleteService.searchPlaces(event.query)
                        _state.update { it.copy(originSuggestions = suggestions) }
                    } else {
                        _state.update { it.copy(originSuggestions = emptyList()) }
                    }
                }
            }
            is PostRideEvent.OriginSelected -> {
                val initialLoc = PlaceLocation(
                    name = event.suggestion.primaryText,
                    placeId = event.suggestion.placeId,
                    secondaryText = event.suggestion.secondaryText,
                    latitude = event.suggestion.latitude,
                    longitude = event.suggestion.longitude,
                    isConfirmed = true
                )
                _state.update {
                    it.copy(
                        origin = event.suggestion.primaryText,
                        originLocation = initialLoc,
                        originSuggestions = emptyList()
                    )
                }
                screenModelScope.launch {
                    val detailed = placesAutocompleteService.getPlaceDetails(event.suggestion.placeId)
                    if (detailed != null) {
                        _state.update { it.copy(originLocation = detailed) }
                        recalculateRouteSchedule(refreshFares = true)
                    }
                }
                updateDestinationPrices()
                recalculateRouteSchedule(refreshFares = true)
            }

            // Destination Autocomplete
            is PostRideEvent.DestinationQueryChanged -> {
                _state.update {
                    it.copy(
                        destination = event.query,
                        destinationLocation = if (it.destinationLocation?.name == event.query) it.destinationLocation else null
                    )
                }
                destinationSearchJob?.cancel()
                if (event.query.isBlank()) {
                    recalculateRouteSchedule()
                }
                destinationSearchJob = screenModelScope.launch {
                    delay(150)
                    if (event.query.trim().length >= 3) {
                        val suggestions = placesAutocompleteService.searchPlaces(event.query)
                        _state.update { it.copy(destinationSuggestions = suggestions) }
                    } else {
                        _state.update { it.copy(destinationSuggestions = emptyList()) }
                    }
                }
            }
            is PostRideEvent.DestinationSelected -> {
                val initialLoc = PlaceLocation(
                    name = event.suggestion.primaryText,
                    placeId = event.suggestion.placeId,
                    secondaryText = event.suggestion.secondaryText,
                    latitude = event.suggestion.latitude,
                    longitude = event.suggestion.longitude,
                    isConfirmed = true
                )
                _state.update {
                    it.copy(
                        destination = event.suggestion.primaryText,
                        destinationLocation = initialLoc,
                        destinationSuggestions = emptyList()
                    )
                }
                screenModelScope.launch {
                    val detailed = placesAutocompleteService.getPlaceDetails(event.suggestion.placeId)
                    if (detailed != null) {
                        _state.update { it.copy(destinationLocation = detailed) }
                        recalculateRouteSchedule(refreshFares = true)
                    }
                }
                updateDestinationPrices()
                recalculateRouteSchedule(refreshFares = true)
            }

            // Pickup Points (formerly "Stops")
            is PostRideEvent.AddPickupPoint -> {
                _state.update {
                    it.copy(pickupPoints = it.pickupPoints + PlaceLocation(name = "", isConfirmed = false))
                }
                updateDestinationPrices()
            }
            is PostRideEvent.PickupQueryChanged -> {
                _state.update { current ->
                    val updated = current.pickupPoints.toMutableList()
                    if (event.index in updated.indices) {
                        val currentLoc = updated[event.index]
                        updated[event.index] = currentLoc.copy(
                            name = event.query,
                            isConfirmed = if (currentLoc.name == event.query) currentLoc.isConfirmed else false
                        )
                    }
                    current.copy(pickupPoints = updated)
                }
                pickupSearchJobs[event.index]?.cancel()
                pickupSearchJobs[event.index] = screenModelScope.launch {
                    delay(150)
                    if (event.query.trim().length >= 3) {
                        val suggestions = placesAutocompleteService.searchPlaces(event.query)
                        _state.update { state ->
                            val map = state.activePickupSuggestions.toMutableMap()
                            map[event.index] = suggestions
                            state.copy(activePickupSuggestions = map)
                        }
                    } else {
                        _state.update { state ->
                            val map = state.activePickupSuggestions.toMutableMap()
                            map.remove(event.index)
                            state.copy(activePickupSuggestions = map)
                        }
                    }
                }
            }
            is PostRideEvent.PickupSelected -> {
                val initialLoc = PlaceLocation(
                    name = event.suggestion.primaryText,
                    placeId = event.suggestion.placeId,
                    secondaryText = event.suggestion.secondaryText,
                    latitude = event.suggestion.latitude,
                    longitude = event.suggestion.longitude,
                    isConfirmed = true
                )
                _state.update { current ->
                    val updated = current.pickupPoints.toMutableList()
                    if (event.index in updated.indices) {
                        updated[event.index] = initialLoc
                    }
                    val map = current.activePickupSuggestions.toMutableMap()
                    map.remove(event.index)
                    current.copy(pickupPoints = updated, activePickupSuggestions = map)
                }
                screenModelScope.launch {
                    val detailed = placesAutocompleteService.getPlaceDetails(event.suggestion.placeId)
                    if (detailed != null) {
                        _state.update { current ->
                            val updated = current.pickupPoints.toMutableList()
                            if (event.index in updated.indices) {
                                updated[event.index] = detailed
                            }
                            current.copy(pickupPoints = updated)
                        }
                        recalculateRouteSchedule(refreshFares = true)
                    }
                }
                updateDestinationPrices()
                recalculateRouteSchedule(refreshFares = true)
            }
            is PostRideEvent.RemovePickupPoint -> {
                _state.update { current ->
                    val updated = current.pickupPoints.toMutableList()
                    if (event.index in updated.indices) {
                        updated.removeAt(event.index)
                    }
                    val map = current.activePickupSuggestions.toMutableMap()
                    map.remove(event.index)
                    current.copy(pickupPoints = updated, activePickupSuggestions = map)
                }
                updateDestinationPrices()
                recalculateRouteSchedule(refreshFares = true)
            }

            // Destination-Anchored Pricing
            is PostRideEvent.DestinationPriceChanged -> {
                _state.update { current ->
                    val updated = current.destinationPrices.toMutableMap()
                    updated[event.boardingPoint] = event.price
                    val updatedBasePrice = if (event.boardingPoint == current.origin) event.price else current.pricePerSeat
                    current.copy(destinationPrices = updated, pricePerSeat = updatedBasePrice)
                }
            }

            // Schedule
            is PostRideEvent.DepartureDateChanged -> {
                val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                val todayFormatted = "${now.dayOfMonth} ${now.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
                val isToday = event.value.equals("Today", ignoreCase = true) ||
                        event.value.equals(todayFormatted, ignoreCase = true) ||
                        event.value.startsWith(todayFormatted, ignoreCase = true)

                val currentTime = _state.value.departureTime
                val (hour, minute) = parseTimeString(currentTime)
                val isPast = isToday && ((hour < now.hour) || (hour == now.hour && minute <= now.minute))

                val updatedTime = if (isPast) {
                    calculateNextFutureDepartureTime(now)
                } else {
                    currentTime
                }

                _state.update { it.copy(departureDate = event.value, departureTime = updatedTime, departureDateTime = event.date?.let { date ->
                    val (h, m) = parseTimeString(updatedTime)
                    LocalDateTime(date.year, date.monthNumber, date.dayOfMonth, h, m)
                }) }
                recalculateRouteSchedule()
            }
            is PostRideEvent.DepartureTimeChanged -> {
                _state.update { it.copy(departureTime = event.value) }
                recalculateRouteSchedule()
            }
            is PostRideEvent.ArrivalDateChanged -> _state.update { it.copy(arrivalDate = event.value) }
            is PostRideEvent.ArrivalTimeChanged -> _state.update { it.copy(arrivalTime = event.value) }

            // Step 2: Vehicle & Seats
            is PostRideEvent.VehicleSelected -> {
                val passengerSeats = (event.vehicle.seatingCapacity - 1).coerceIn(1, 6)
                _state.update {
                    it.copy(
                        selectedVehicle = event.vehicle,
                        vehicleName = "${event.vehicle.brand} ${event.vehicle.model} - ${event.vehicle.plateNumber}",
                        availableSeats = passengerSeats
                    )
                }
            }
            is PostRideEvent.SeatsChanged -> {
                _state.update { it.copy(availableSeats = event.value.coerceIn(1, 6)) }
            }

            // Preferences
            is PostRideEvent.ToggleLuggage -> _state.update { it.copy(luggageAllowed = !it.luggageAllowed) }
            is PostRideEvent.ToggleAC -> _state.update { it.copy(acAvailable = !it.acAvailable) }
            is PostRideEvent.ToggleMaxTwoBack -> _state.update { it.copy(maxTwoBackSeat = !it.maxTwoBackSeat) }
            is PostRideEvent.ToggleSmoking -> _state.update { it.copy(smokingAllowed = !it.smokingAllowed) }
            is PostRideEvent.TogglePets -> _state.update { it.copy(petsAllowed = !it.petsAllowed) }
            is PostRideEvent.ToggleRoofCarrier -> _state.update { it.copy(roofCarrierAvailable = !it.roofCarrierAvailable) }
            is PostRideEvent.ToggleAutoAccept -> _state.update { it.copy(autoAccept = !it.autoAccept) }
            is PostRideEvent.ToggleSeatPreferences -> _state.update { it.copy(isSeatPreferencesEnabled = !it.isSeatPreferencesEnabled) }
            is PostRideEvent.FrontSeatPriceChanged -> _state.update { it.copy(frontSeatPrice = event.value) }
            is PostRideEvent.WindowSeatPriceChanged -> _state.update { it.copy(windowSeatPrice = event.value) }
            is PostRideEvent.ToggleWholeCarBooking -> _state.update { it.copy(isWholeCarBookingEnabled = !it.isWholeCarBookingEnabled) }
            is PostRideEvent.WholeCarPriceChanged -> _state.update { it.copy(wholeCarPrice = event.value) }
            is PostRideEvent.NotesChanged -> _state.update { it.copy(notes = event.value) }

            // Publish / Draft
            is PostRideEvent.Submit -> performPublish()
            is PostRideEvent.ResetForm -> resetForm()
            is PostRideEvent.SaveDraft -> {
                screenModelScope.launch {
                    val published = rideRepository.publishRide(
                        origin = _state.value.origin.ifBlank { "Draft Route" },
                        destination = _state.value.destination.ifBlank { "Destination Pending" },
                        stops = _state.value.pickupPoints.map { it.name }.filter { it.isNotBlank() },
                        departureDate = _state.value.departureDate,
                        departureTime = _state.value.departureTime,
                        totalSeats = _state.value.availableSeats,
                        pricePerSeat = _state.value.pricePerSeat,
                        destinationPrices = _state.value.destinationPrices,
                        vehicleName = _state.value.vehicleName,
                        isDraft = true,
                        originLocation = _state.value.originLocation,
                        destinationLocation = _state.value.destinationLocation,
                        pickupLocations = _state.value.pickupPoints
                    )
                    _effect.send(PostRideSideEffect.ShowToast("Draft saved successfully."))
                    _effect.send(PostRideSideEffect.NavigateToPublishedDetail(published.id))
                }
            }
        }
    }

    fun resetForm() {
        _state.value = PostRideState()
        initializeDefaults()
    }

    /**
     * Updates destinationPrices to ensure every boarding point (Origin + each Pickup Point)
     * maps directly to the Final Destination price.
     * E.g.:
     * Seohara -> Delhi: ₹450
     * Noorpur -> Delhi: ₹350
     * Chandpur -> Delhi: ₹250
     */
    private fun updateDestinationPrices() {
        _state.update { current ->
            val boardingPoints = listOf(current.origin) + current.pickupPoints.map { it.name }.filter { it.isNotBlank() }
            val updatedMap = mutableMapOf<String, Int>()

            boardingPoints.forEach { point ->
                val existing = current.destinationPrices[point]
                if (existing != null && existing > 0) {
                    updatedMap[point] = existing
                } else {
                    val rec = current.fareEstimates[point]?.recommendedPrice ?: 0
                    if (rec > 0) {
                        updatedMap[point] = rec
                    }
                }
            }

            current.copy(
                destinationPrices = updatedMap,
                pricePerSeat = updatedMap[current.origin] ?: 0
            )
        }
    }

    fun validateStep1(): String? {
        val s = _state.value
        if (s.origin.isBlank()) return "Please enter and select a departure location"
        if (s.destination.isBlank()) return "Please enter and select a final destination"
        if (s.origin.trim().equals(s.destination.trim(), ignoreCase = true)) {
            return "Start location and destination cannot be the same"
        }

        val allPoints = listOf(s.origin.trim().lowercase()) +
                s.pickupPoints.map { it.name.trim().lowercase() }.filter { it.isNotBlank() }

        val duplicates = allPoints.groupingBy { it }.eachCount().filter { it.value > 1 }
        if (duplicates.isNotEmpty()) {
            return "The stop '${duplicates.keys.first()}' is already in your route. Please remove the duplicate."
        }

        if (allPoints.contains(s.destination.trim().lowercase())) {
            return "Your final destination cannot also be added as a pickup stop"
        }

        // Validate Departure Time is not in past
        if (isDepartureTimeInPast(s.departureDate, s.departureTime)) {
            return "Departure time cannot be in the past. Please select a future time."
        }

        val boardingPoints = listOf(s.origin) + s.pickupPoints.map { it.name }.filter { it.isNotBlank() }
        boardingPoints.forEach { point ->
            val price = s.destinationPrices[point] ?: 0
            if (price <= 0) {
                return "Please enter a valid price per seat for $point"
            }
            val estimate = s.fareEstimates[point] ?: return@forEach
            if (estimate.minimumPrice > 0 && estimate.maximumPrice >= estimate.minimumPrice &&
                (price < estimate.minimumPrice || price > estimate.maximumPrice)
            ) {
                return "Price for $point must be between ₹${estimate.minimumPrice} and ₹${estimate.maximumPrice}"
            }
        }

        return null
    }

    private fun performPublish() {
        val validation = validateStep1()
        if (validation != null) {
            screenModelScope.launch {
                _effect.send(PostRideSideEffect.ShowError(validation))
            }
            return
        }

        screenModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val s = _state.value
                val publishedRide = rideRepository.publishRide(
                    origin = s.origin,
                    destination = s.destination,
                    stops = s.pickupPoints.map { it.name }.filter { it.isNotBlank() },
                    departureDate = s.departureDate,
                    departureTime = s.departureTime,
                    arrivalDate = s.arrivalDate,
                    arrivalTime = s.arrivalTime,
                    totalSeats = s.availableSeats,
                    pricePerSeat = s.pricePerSeat,
                    destinationPrices = s.destinationPrices,
                    vehicleName = s.vehicleName,
                    isDraft = false,
                    originLocation = s.originLocation,
                    destinationLocation = s.destinationLocation,
                    pickupLocations = s.pickupPoints,
                    allowFullVehicle = s.isWholeCarBookingEnabled,
                    wholeCarPrice = if (s.isWholeCarBookingEnabled) s.wholeCarPrice else null,
                    autoAcceptBooking = s.autoAccept,
                    hasRoofRack = s.roofCarrierAvailable,
                    isSeatPreferencesEnabled = s.isSeatPreferencesEnabled,
                    frontSeatPrice = s.frontSeatPrice,
                    windowSeatPrice = s.windowSeatPrice
                )

                _state.update { it.copy(isLoading = false) }
                _effect.send(PostRideSideEffect.ShowToast("Your ride has been published successfully."))
                _effect.send(PostRideSideEffect.NavigateToPublishedDetail(publishedRide.id))
            } catch (e: Exception) {
                val friendly = e.toUserFriendlyMessage("We couldn't publish your ride. Please try again.")
                _state.update { it.copy(isLoading = false, error = friendly) }
                _effect.send(PostRideSideEffect.ShowError(friendly))
            }
        }
    }

    private fun recalculateRouteSchedule(refreshFares: Boolean = false) {
        routeCalcJob?.cancel()
        val generation = ++scheduleGeneration
        val snapshot = _state.value
        val departure = parseDeparture(snapshot)
        _state.update {
            it.copy(
                departureDateTime = departure,
                arrivalDateTime = null,
                arrivalTime = "",
                journeyTime = "",
                routeDistancesKm = emptyMap(),
                fareEstimates = if (refreshFares) emptyMap() else it.fareEstimates
            )
        }
        routeCalcJob = screenModelScope.launch {
            if (snapshot.origin.isBlank() || snapshot.destination.isBlank()) return@launch
            val shouldEstimateFares = refreshFares || snapshot.fareEstimates.isEmpty()

            val (summary, resolvedBoardingLocs, estimates) = coroutineScope {
                val summaryDeferred = async {
                    placesAutocompleteService.calculateRouteSummary(
                        origin = snapshot.origin,
                        destination = snapshot.destination,
                        originLoc = snapshot.originLocation,
                        destinationLoc = snapshot.destinationLocation,
                        pickupPoints = snapshot.pickupPoints
                    )
                }
                val faresDeferred = async {
                    if (!shouldEstimateFares) {
                        emptyList<Pair<String, PlaceLocation>>() to emptyList()
                    } else {
                        val originCoords = snapshot.originLocation?.takeIf { it.latitude != null && it.longitude != null }
                            ?: placesAutocompleteService.resolveCoordinatesForPlace(snapshot.origin)?.let { (lat, lng) ->
                                PlaceLocation(name = snapshot.origin, latitude = lat, longitude = lng, isConfirmed = true)
                            }
                        val destCoords = snapshot.destinationLocation?.takeIf { it.latitude != null && it.longitude != null }
                            ?: placesAutocompleteService.resolveCoordinatesForPlace(snapshot.destination)?.let { (lat, lng) ->
                                PlaceLocation(name = snapshot.destination, latitude = lat, longitude = lng, isConfirmed = true)
                            }
                        val boardingLocs = buildList {
                            if (originCoords != null) add(snapshot.origin to originCoords)
                            snapshot.pickupPoints.forEach { point ->
                                if (point.name.isNotBlank()) {
                                    val loc = point.takeIf { it.latitude != null && it.longitude != null }
                                        ?: placesAutocompleteService.resolveCoordinatesForPlace(point.name)?.let { (lat, lng) ->
                                            point.copy(latitude = lat, longitude = lng)
                                        }
                                    if (loc != null) add(point.name to loc)
                                }
                            }
                        }
                        if (boardingLocs.isNotEmpty() && destCoords != null) {
                            boardingLocs to rideRepository.estimateFares(boardingLocs.map { it.second }, destCoords)
                        } else {
                            boardingLocs to emptyList()
                        }
                    }
                }
                val s = summaryDeferred.await()
                val (locs, est) = faresDeferred.await()
                Triple(s, locs, est)
            }
            currentCoroutineContext().ensureActive()
            if (generation != scheduleGeneration) return@launch
            val durationMinutes = summary.durationMinutes.coerceAtLeast(1)
            val zone = TimeZone.currentSystemDefault()
            val arrival = departure?.let { (it.toInstant(zone) + durationMinutes.minutes).toLocalDateTime(zone) }
            val hours = durationMinutes / 60
            val minutes = durationMinutes % 60
            val journey = if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
            _state.update { current ->
                if (generation != scheduleGeneration) {
                    current
                } else {
                    val updatedEstimates = if (estimates.isNotEmpty()) {
                        buildMap {
                            for (i in 0 until minOf(resolvedBoardingLocs.size, estimates.size)) {
                                put(resolvedBoardingLocs[i].first, estimates[i])
                            }
                        }
                    } else {
                        current.fareEstimates
                    }
                    val updatedPrices = if (estimates.isNotEmpty()) {
                        current.destinationPrices.toMutableMap().apply {
                            for (i in 0 until minOf(resolvedBoardingLocs.size, estimates.size)) {
                                val rec = estimates[i].recommendedPrice
                                if (rec > 0) put(resolvedBoardingLocs[i].first, rec)
                            }
                        }
                    } else {
                        current.destinationPrices
                    }
                    current.copy(
                        arrivalDateTime = arrival,
                        arrivalDate = arrival?.let(::formatScheduleDate) ?: "",
                        arrivalTime = arrival?.let(::formatScheduleTime) ?: "",
                        journeyTime = if (arrival != null) journey else "",
                        routeDistancesKm = summary.distancesToDestinationKm,
                        fareEstimates = updatedEstimates,
                        destinationPrices = updatedPrices,
                        pricePerSeat = updatedPrices[current.origin] ?: current.pricePerSeat
                    )
                }
            }
        }
    }

    private fun parseDeparture(state: PostRideState): LocalDateTime? {
        val match = Regex("""^(\d{1,2}) (\w{3})(?: (\d{4}))?$""")
            .matchEntire(state.departureDate.trim()) ?: return null
        val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        val month = months.indexOf(match.groupValues[2].lowercase()) + 1
        val day = match.groupValues[1].toIntOrNull() ?: return null
        val year = match.groupValues[3].toIntOrNull() ?: state.departureDateTime?.year
            ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year
        val time = Regex("""^(\d{1,2}):(\d{2})\s*(AM|PM)$""", RegexOption.IGNORE_CASE)
            .matchEntire(state.departureTime.trim()) ?: return null
        val hour12 = time.groupValues[1].toIntOrNull() ?: return null
        val minute = time.groupValues[2].toIntOrNull() ?: return null
        if (hour12 !in 1..12 || minute !in 0..59) return null
        val hour = hour12 % 12 + if (time.groupValues[3].equals("PM", ignoreCase = true)) 12 else 0
        return try { LocalDateTime(year, month, day, hour, minute) } catch (_: IllegalArgumentException) { null }
    }

    private fun formatScheduleDate(value: LocalDateTime): String =
        "${value.dayOfMonth} ${value.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"

    private fun formatScheduleTime(value: LocalDateTime): String {
        val hour = if (value.hour % 12 == 0) 12 else value.hour % 12
        val amPm = if (value.hour >= 12) "PM" else "AM"
        return "${hour.toString().padStart(2, '0')}:${value.minute.toString().padStart(2, '0')} $amPm"
    }

    private fun calculateNextFutureDepartureTime(now: kotlinx.datetime.LocalDateTime): String {
        val targetMins = now.minute + 15
        val roundedMins = ((targetMins + 14) / 15) * 15
        val futureHour = (now.hour + (roundedMins / 60)) % 24
        val futureMinute = roundedMins % 60
        val amPm = if (futureHour >= 12) "PM" else "AM"
        val hour12 = if (futureHour % 12 == 0) 12 else futureHour % 12
        return "${hour12.toString().padStart(2, '0')}:${futureMinute.toString().padStart(2, '0')} $amPm"
    }

    private fun isDepartureTimeInPast(dateStr: String, timeStr: String): Boolean {
        val trimmed = dateStr.trim()
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val todayFormatted = "${now.dayOfMonth} ${now.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
        val isToday = trimmed.equals("Today", ignoreCase = true) ||
                trimmed.equals(todayFormatted, ignoreCase = true) ||
                trimmed.startsWith(todayFormatted, ignoreCase = true)

        if (!isToday) return false

        val (hour, minute) = parseTimeString(timeStr)
        return (hour < now.hour) || (hour == now.hour && minute <= now.minute)
    }

    private fun parseTimeString(time: String): Pair<Int, Int> {
        val clean = time.trim().uppercase()
        val isPm = clean.contains("PM")
        val isAm = clean.contains("AM")
        val raw = clean.replace("AM", "").replace("PM", "").trim()
        val parts = raw.split(":")
        val rawHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val hour24 = when {
            isPm && rawHour < 12 -> rawHour + 12
            isAm && rawHour == 12 -> 0
            else -> rawHour
        }
        return hour24 to min
    }
}
