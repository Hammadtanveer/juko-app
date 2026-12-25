package com.juko.app.feature.rides.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlaceLocation
import com.juko.app.core.presentation.components.JukoButton
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import com.juko.app.core.util.toUserFriendlyMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.datetime.LocalDate
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.koinInject

/**
 * Screen to edit an existing published ride when no seats have been booked yet.
 */
data class EditPublishedRideScreen(val rideId: String) : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val coroutineScope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        val primaryBlue = JukoPrimary
        val rideRepository = koinInject<RideRepository>()

        val publishedList by rideRepository.publishedRides.collectAsState()
        var fetchedRide by remember(rideId) { mutableStateOf<com.juko.app.core.model.PublishedRideModel?>(null) }
        val normalizedId = rideId.trim().removePrefix("ride_")
        val ride = remember(publishedList, fetchedRide, rideId) {
            publishedList.find { it.id == rideId || it.id == normalizedId } ?: fetchedRide
        }
        var isFetching by remember(rideId) { mutableStateOf(ride == null) }

        LaunchedEffect(rideId) {
            isFetching = ride == null
            try {
                fetchedRide = rideRepository.getRideById(rideId)
            } finally {
                isFetching = false
            }
        }

        if (ride == null) {
            Scaffold(
                topBar = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(56.dp)
                            .padding(horizontal = spacing.edgeMargin),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { navigator.pop() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                        Text("Edit Ride", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    if (isFetching) {
                        CircularProgressIndicator(color = primaryBlue)
                    } else {
                        Text("Ride not found or removed", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            return
        }

        // Editable state fields
        var origin by remember { mutableStateOf(ride.origin) }
        var destination by remember { mutableStateOf(ride.destination) }
        var intermediateStops by remember { mutableStateOf(ride.intermediateStops) }
        var departureDate by remember { mutableStateOf(ride.departureDate) }
        var departureTime by remember { mutableStateOf(ride.departureTime) }
        var departureYear by remember(rideId, ride.departureYear) { mutableStateOf(ride.departureYear) }
        var totalSeats by remember { mutableStateOf(ride.totalSeats) }
        var pricePerSeat by remember { mutableStateOf(ride.pricePerSeat.toString()) }
        var newStopInput by remember { mutableStateOf("") }
        var showAddStopDialog by remember { mutableStateOf(false) }

        fun calculateDefaultDestinationPrices(
            currentOrigin: String,
            currentStops: List<String>,
            baseFare: Int,
            existingMap: Map<String, Int> = emptyMap()
        ): Map<String, Int> {
            val boardingPoints = listOf(currentOrigin) + currentStops.filter { it.isNotBlank() }
            val map = mutableMapOf<String, Int>()

            boardingPoints.forEachIndexed { index, point ->
                val existing = existingMap[point]
                if (existing != null && existing > 0) {
                    map[point] = existing
                } else {
                    map[point] = baseFare
                }
            }
            return map
        }

        var destinationPrices by remember {
            mutableStateOf(
                calculateDefaultDestinationPrices(
                    currentOrigin = ride.origin,
                    currentStops = ride.intermediateStops,
                    baseFare = ride.pricePerSeat,
                    existingMap = ride.destinationPrices
                )
            )
        }

        fun onBasePriceChanged(newBase: Int) {
            pricePerSeat = newBase.toString()
            val boardingPoints = listOf(origin) + intermediateStops.filter { it.isNotBlank() }
            val updated = mutableMapOf<String, Int>()

            boardingPoints.forEachIndexed { index, point ->
                if (index == 0) {
                    updated[point] = newBase
                } else {
                    val current = destinationPrices[point]
                    updated[point] = if (current != null && current > 0) current else newBase
                }
            }
            destinationPrices = updated
        }

        // Route Calculation State
        var estimatedArrival by remember { mutableStateOf("") }
        var approxJourneyTime by remember { mutableStateOf("") }
        var arrivalDate by remember { mutableStateOf("") }
        var routeDurationMinutes by remember { mutableStateOf<Int?>(null) }
        var isSaving by remember { mutableStateOf(false) }
        val placesService = remember { DefaultPlacesAutocompleteService() }

        suspend fun recalculateSchedule() {
                val dummyPickup = intermediateStops.map { PlaceLocation(name = it, isConfirmed = true) }
                val rawDurationMins = try {
                    placesService.calculateRouteDurationMinutes(
                        origin = origin,
                        destination = destination,
                        pickupPoints = dummyPickup
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    0
                }
                currentCoroutineContext().ensureActive()
                val durationMins = if (rawDurationMins > 0) rawDurationMins else ride.durationMinutes
                if (durationMins <= 0) {
                    snackbarHostState.showSnackbar("Unable to estimate route duration. Please check the route and try again.")
                    return
                }
                val hours = durationMins / 60
                val mins = durationMins % 60
                approxJourneyTime = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

                // Calculate Arrival Time
                val cleanTime = departureTime.trim().uppercase()
                val isPm = cleanTime.contains("PM")
                val isAm = cleanTime.contains("AM")
                val raw = cleanTime.replace("AM", "").replace("PM", "").trim()
                val parts = raw.split(":")
                val rawHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
                val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val startHour = when {
                    isPm && rawHour < 12 -> rawHour + 12
                    isAm && rawHour == 12 -> 0
                    else -> rawHour
                }
                val totalMins = startHour * 60 + minute + durationMins
                val arrHour24 = (totalMins % (24 * 60)) / 60
                val arrMin = totalMins % 60
                val arrAmPm = if (arrHour24 >= 12) "PM" else "AM"
                val arrHour12 = when {
                    arrHour24 == 0 -> 12
                    arrHour24 > 12 -> arrHour24 - 12
                    else -> arrHour24
                }
                val partsDate = departureDate.trim().split(" ")
                val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
                val day = partsDate.firstOrNull()?.toIntOrNull()
                val month = months.indexOf(partsDate.getOrNull(1)?.lowercase()) + 1
                val year = departureYear
                val date = if (day != null && month in 1..12 && year != null) {
                    try { LocalDate(year, month, day) } catch (_: IllegalArgumentException) { null }
                } else {
                    null
                }
                if (date == null) {
                    snackbarHostState.showSnackbar("Please select a valid departure date.")
                    return
                }
                val endDate = date.plus(DatePeriod(days = totalMins / (24 * 60)))
                arrivalDate = "${endDate.dayOfMonth} ${endDate.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
                estimatedArrival = "${arrHour12.toString().padStart(2, '0')}:${arrMin.toString().padStart(2, '0')} $arrAmPm"
                routeDurationMinutes = durationMins
        }

        LaunchedEffect(origin, destination, intermediateStops, departureDate, departureTime, departureYear) {
            routeDurationMinutes = null
            estimatedArrival = ""
            arrivalDate = ""
            approxJourneyTime = ""
            recalculateSchedule()
        }

        // Date & Time Picker Dialogs
        var showDatePicker by remember { mutableStateOf(false) }
        var showTimePicker by remember { mutableStateOf(false) }

        val datePickerState = rememberDatePickerState(
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val todayDate = Clock.System.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault()).date
                    val selectedDate = kotlinx.datetime.Instant.fromEpochMilliseconds(utcTimeMillis)
                        .toLocalDateTime(TimeZone.UTC).date
                    return selectedDate >= todayDate
                }
            }
        )

        if (showDatePicker) {
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val instant = kotlinx.datetime.Instant.fromEpochMilliseconds(millis)
                            val localDate = instant.toLocalDateTime(TimeZone.UTC).date
                            departureYear = localDate.year
                            departureDate = "${localDate.dayOfMonth} ${localDate.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
                        }
                        showDatePicker = false
                    }) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
                }
            ) {
                DatePicker(state = datePickerState)
            }
        }

        if (showTimePicker) {
            val (initH, rawM) = remember(departureDate, departureTime) {
                val isPm = departureTime.contains("PM", ignoreCase = true)
                val isAm = departureTime.contains("AM", ignoreCase = true)
                val raw = departureTime.replace("AM", "", ignoreCase = true).replace("PM", "", ignoreCase = true).trim()
                val timeParts = raw.split(":")
                val rawH = timeParts.getOrNull(0)?.toIntOrNull() ?: 8
                val m = timeParts.getOrNull(1)?.toIntOrNull() ?: 0
                val h = when {
                    isPm && rawH < 12 -> rawH + 12
                    isAm && rawH == 12 -> 0
                    else -> rawH
                }
                val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                val todayFormatted = "${now.dayOfMonth} ${now.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
                val isToday = departureDate.equals("Today", ignoreCase = true) || departureDate.startsWith(todayFormatted, ignoreCase = true)
                val isPast = isToday && (h < now.hour || (h == now.hour && m <= now.minute))
                if (isPast) {
                    val targetMins = now.minute + 15
                    val roundedMins = ((targetMins + 14) / 15) * 15
                    val futureHour = (now.hour + (roundedMins / 60)) % 24
                    val futureMinute = roundedMins % 60
                    futureHour to futureMinute
                } else {
                    h to m
                }
            }
            val timePickerState = rememberTimePickerState(initialHour = initH, initialMinute = rawM, is24Hour = false)

            val now = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) }
            val todayFormatted = remember(now) { "${now.dayOfMonth} ${now.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}" }
            val isToday = departureDate.equals("Today", ignoreCase = true) || departureDate.startsWith(todayFormatted, ignoreCase = true)
            val isSelectedPast = isToday && (timePickerState.hour < now.hour || (timePickerState.hour == now.hour && timePickerState.minute <= now.minute))

            Dialog(
                onDismissRequest = { showTimePicker = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    modifier = Modifier.wrapContentWidth().wrapContentHeight().padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Select Departure Time",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                        )
                        TimePicker(state = timePickerState)

                        if (isSelectedPast) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Please select a future departure time.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                enabled = !isSelectedPast,
                                onClick = {
                                    val h = timePickerState.hour
                                    val m = timePickerState.minute
                                    val amPm = if (h >= 12) "PM" else "AM"
                                    val h12 = if (h % 12 == 0) 12 else h % 12
                                    departureTime = "${h12.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')} $amPm"
                                    showTimePicker = false
                                }
                            ) { Text("OK") }
                        }
                    }
                }
            }
        }

        // Add Stop Dialog
        if (showAddStopDialog) {
            AlertDialog(
                onDismissRequest = { showAddStopDialog = false },
                title = { Text("Add Pickup Stop", fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newStopInput,
                        onValueChange = { newStopInput = it },
                        label = { Text("Stop / Town Name") },
                        placeholder = { Text("e.g. Chandpur, Noorpur") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            errorCursorColor = Color.White
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newStopInput.isNotBlank()) {
                                val stopName = newStopInput.trim()
                                val updatedStops = intermediateStops + stopName
                                intermediateStops = updatedStops
                                destinationPrices = calculateDefaultDestinationPrices(
                                    currentOrigin = origin,
                                    currentStops = updatedStops,
                                    baseFare = pricePerSeat.toIntOrNull() ?: ride.pricePerSeat,
                                    existingMap = destinationPrices
                                )
                                newStopInput = ""
                                showAddStopDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                    ) {
                        Text("Add")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddStopDialog = false }) { Text("Cancel") }
                }
            )
        }

        Scaffold(
            topBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(56.dp)
                            .padding(horizontal = spacing.edgeMargin),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                            }
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                text = "Edit Published Ride",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Surface(
                            color = if (ride.status == "Active") JukoSuccessContainer else JukoSecondaryContainer,
                            shape = RoundedCornerShape(percent = 50)
                        ) {
                            Text(
                                text = ride.status.uppercase(),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ride.status == "Active") JukoSuccess else JukoOnSecondaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .padding(spacing.md)
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        OutlinedButton(
                            onClick = { navigator.pop() },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancel")
                        }

                        JukoButton(
                            text = "Save Changes",
                            onClick = {
                                if (isSaving) return@JukoButton
                                val priceInt = pricePerSeat.toIntOrNull()
                                if (priceInt == null || priceInt <= 0) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Please enter a valid price per seat")
                                    }
                                    return@JukoButton
                                }
                                val invalidStop = intermediateStops.firstOrNull { stopName ->
                                    (destinationPrices[stopName] ?: priceInt) <= 0
                                }
                                if (invalidStop != null) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Please enter a valid price per seat for $invalidStop")
                                    }
                                    return@JukoButton
                                }
                                if (origin.isBlank() || destination.isBlank()) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Please select both a departure location and destination")
                                    }
                                    return@JukoButton
                                }

                                isSaving = true
                                coroutineScope.launch {
                                    try {
                                        val updated = rideRepository.updatePublishedRide(
                                            rideId = ride.id,
                                            origin = origin.trim(),
                                            destination = destination.trim(),
                                            intermediateStops = intermediateStops,
                                            departureDate = "$departureDate $departureYear",
                                            departureTime = departureTime,
                                            routeDurationMinutes = routeDurationMinutes,
                                            totalSeats = totalSeats,
                                            pricePerSeat = priceInt,
                                            destinationPrices = destinationPrices
                                        )
                                        if (updated) navigator.pop() else snackbarHostState.showSnackbar("We couldn't update your ride. Please check the route and try again.")
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        snackbarHostState.showSnackbar(e.toUserFriendlyMessage("We couldn't update your ride. Please try again."))
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            },
                            isLoading = isSaving,
                            enabled = routeDurationMinutes != null && !isSaving,
                            modifier = Modifier.weight(1.5f).height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                // Route Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = JukoSurfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("ROUTE & STOPS", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant, fontWeight = FontWeight.Bold)

                        OutlinedTextField(
                            value = origin,
                            onValueChange = { origin = it },
                            label = { Text("Departure Origin") },
                            leadingIcon = { Icon(Icons.Outlined.TripOrigin, contentDescription = null, tint = primaryBlue) },
                            modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Color.White,
                                errorCursorColor = Color.White
                            )
                        )

                        // Intermediate Stops List
                        if (intermediateStops.isNotEmpty()) {
                            Text("Intermediate Pickup Stops", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = JukoOnSurfaceVariant)
                            intermediateStops.forEachIndexed { index, stopName ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(JukoSurfaceContainer, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = JukoPrimary, modifier = Modifier.size(18.dp))
                                        Text("${index + 1}. $stopName", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    }
                                    IconButton(
                                        onClick = {
                                            val updatedStops = intermediateStops.toMutableList().also { it.removeAt(index) }
                                            intermediateStops = updatedStops
                                            destinationPrices = calculateDefaultDestinationPrices(
                                                currentOrigin = origin,
                                                currentStops = updatedStops,
                                                baseFare = pricePerSeat.toIntOrNull() ?: ride.pricePerSeat,
                                                existingMap = destinationPrices
                                            )
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Remove", tint = JukoOnSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showAddStopDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("+ Add Pickup Stop", style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedTextField(
                            value = destination,
                            onValueChange = { destination = it },
                            label = { Text("Final Destination") },
                            leadingIcon = { Icon(Icons.Outlined.Place, contentDescription = null, tint = JukoSuccess) },
                            modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Color.White,
                                errorCursorColor = Color.White
                            )
                        )
                    }
                }

                // Schedule Card with automatic route calculation
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = JukoSurfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("SCHEDULE", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant, fontWeight = FontWeight.Bold)

                        // DEPARTURE
                        Text("DEPARTURE", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, JukoBrandTint, RoundedCornerShape(8.dp))
                                    .clickable { showDatePicker = true }
                                    .padding(12.dp)
                            ) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(spacing.xs))
                                Text(departureDate, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, JukoBrandTint, RoundedCornerShape(8.dp))
                                    .clickable { showTimePicker = true }
                                    .padding(12.dp)
                            ) {
                                Icon(Icons.Outlined.AccessTime, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(spacing.xs))
                                Text(departureTime, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        HorizontalDivider(color = JukoSurfaceContainerLow)

                        // ESTIMATED ARRIVAL (Auto-calculated on the basis of route)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ESTIMATED ARRIVAL", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(12.dp))
                                    Text("Calculated via Route", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = primaryBlue)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = JukoOnSurfaceVariant, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(spacing.xs))
                                    Text(arrivalDate.ifBlank { departureDate }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                                    Icon(Icons.Outlined.AccessTime, contentDescription = null, tint = JukoOnSurfaceVariant, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(spacing.xs))
                                    Text(estimatedArrival.ifBlank { "--:-- --" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (departureYear == null) {
                            Text("Select a departure date to calculate arrival.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                        }

                        Surface(color = JukoSuccessContainer, shape = RoundedCornerShape(8.dp)) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Timer, contentDescription = null, tint = JukoSuccess, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Approx. journey time: ${approxJourneyTime.ifBlank { "calculating..." }}", style = MaterialTheme.typography.labelSmall, color = JukoSuccess, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Seats & Pricing Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = JukoSurfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("SEATS & PRICING", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant, fontWeight = FontWeight.Bold)

                        // Seats Stepper
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Passenger Seats Offered", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Available for passengers", style = MaterialTheme.typography.bodySmall, color = JukoOnSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                IconButton(
                                    onClick = { if (totalSeats > 1) totalSeats-- },
                                    modifier = Modifier.size(36.dp).background(JukoSurfaceContainerHigh, CircleShape)
                                ) {
                                    Icon(Icons.Outlined.Remove, contentDescription = "Decrease", tint = if (totalSeats > 1) MaterialTheme.colorScheme.onSurface else JukoOutlineVariant)
                                }
                                Text("$totalSeats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = { if (totalSeats < 6) totalSeats++ },
                                    modifier = Modifier.size(36.dp).background(JukoSurfaceContainerHigh, CircleShape)
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = "Increase", tint = if (totalSeats < 6) MaterialTheme.colorScheme.onSurface else JukoOutlineVariant)
                                }
                            }
                        }

                        HorizontalDivider(color = JukoSurfaceContainerLow)

                        // Full Fare per Seat (Base: Origin to Destination)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = pricePerSeat,
                                onValueChange = { input ->
                                    val digits = input.filter { ch -> ch.isDigit() }.take(5)
                                    pricePerSeat = digits
                                    val intVal = digits.toIntOrNull() ?: 0
                                    if (intVal > 0) {
                                        onBasePriceChanged(intVal)
                                    }
                                },
                                label = { Text("Price per Seat (Full Fare: $origin → $destination)") },
                                prefix = { Text("₹ ", fontWeight = FontWeight.Bold, color = Color.White) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = Color.White,
                                    errorCursorColor = Color.White
                                )
                            )
                            Text(
                                "Base fare from origin to final destination",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = JukoOnSurfaceVariant
                            )
                        }

                        // Dynamic Pickup Points Pricing Section
                        if (intermediateStops.isNotEmpty()) {
                            HorizontalDivider(color = JukoSurfaceContainerLow)

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "PICKUP POINT FARES (TO $destination)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JukoOnSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Dynamically calculated based on route distance. You can adjust each stop's price individually:",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = JukoOnSurfaceVariant
                                )

                                intermediateStops.forEach { stopName ->
                                    val stopPrice = destinationPrices[stopName] ?: (((pricePerSeat.toIntOrNull() ?: 350) * 2 / 3) / 10 * 10).coerceAtLeast(50)
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = JukoSurfaceContainer,
                                        border = BorderStroke(1.dp, JukoBrandTint)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(stopName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(12.dp), tint = JukoOnSurfaceVariant)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(destination, style = MaterialTheme.typography.bodyMedium, color = JukoSecondary)
                                                }
                                                Text("Pickup to final destination", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = JukoOnSurfaceVariant)
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        val updated = destinationPrices.toMutableMap()
                                                        val curr = updated[stopName] ?: stopPrice
                                                        updated[stopName] = (curr - 20).coerceAtLeast(50)
                                                        destinationPrices = updated
                                                    },
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .background(JukoSurfaceContainerHigh, CircleShape)
                                                        .border(1.dp, JukoOutlineVariant, CircleShape)
                                                ) {
                                                    Icon(Icons.Outlined.Remove, contentDescription = "Decrease", modifier = Modifier.size(14.dp))
                                                }

                                                Surface(
                                                    color = JukoSurface,
                                                    shape = RoundedCornerShape(6.dp),
                                                    border = BorderStroke(1.dp, JukoOutlineVariant),
                                                    modifier = Modifier.width(68.dp).height(32.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.Center,
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    ) {
                                                        Text("₹", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                                        Spacer(modifier = Modifier.width(2.dp))
                                                        BasicTextField(
                                                            value = stopPrice.toString(),
                                                            onValueChange = { input ->
                                                                val num = input.filter { ch -> ch.isDigit() }.take(5).toIntOrNull() ?: 0
                                                                val updated = destinationPrices.toMutableMap()
                                                                updated[stopName] = num
                                                                destinationPrices = updated
                                                            },
                                                            modifier = Modifier.bringIntoViewOnFocus(),
                                                            cursorBrush = SolidColor(Color.White),
                                                            keyboardOptions = KeyboardOptions(
                                                                keyboardType = KeyboardType.Number,
                                                                imeAction = ImeAction.Done
                                                            ),
                                                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Color.White),
                                                            singleLine = true
                                                        )
                                                    }
                                                }

                                                IconButton(
                                                    onClick = {
                                                        val updated = destinationPrices.toMutableMap()
                                                        val curr = updated[stopName] ?: stopPrice
                                                        updated[stopName] = curr + 20
                                                        destinationPrices = updated
                                                    },
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .background(primaryBlue, CircleShape)
                                                ) {
                                                    Icon(Icons.Outlined.Add, contentDescription = "Increase", tint = JukoOnPrimary, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Vehicle Info
                        Row(
                            modifier = Modifier.fillMaxWidth().background(JukoSurfaceContainer, RoundedCornerShape(8.dp)).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = primaryBlue)
                            Text(ride.vehicleName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
