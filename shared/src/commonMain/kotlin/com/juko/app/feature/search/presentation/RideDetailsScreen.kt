package com.juko.app.feature.search.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.domain.repository.BookingRepository
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.model.CustomerBookingModel
import org.koin.compose.koinInject
import com.juko.app.core.model.RouteHelper
import com.juko.app.core.model.RouteLocation
import com.juko.app.core.model.RouteLocationState
import com.juko.app.core.model.SearchRideItem
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import com.juko.app.feature.inbox.presentation.ChatScreen
import com.juko.app.feature.profile.presentation.ProfileRole
import com.juko.app.feature.profile.presentation.PublicUserProfileScreen
import kotlinx.coroutines.launch

data class RideDetailsScreen(
    val ride: SearchRideItem
) : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        val bookingRepository = koinInject<BookingRepository>()
        val rideRepository = koinInject<RideRepository>()

        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        var showAuthRequiredDialog by remember { mutableStateOf(false) }

        var isFrontSeatAvailable by remember(ride) { mutableStateOf(ride.frontSeatIsAvailable) }
        var frontSeatPrice by remember(ride) { mutableStateOf(ride.frontSeatPrice) }
        var isFrontSeatSelected by remember { mutableStateOf(false) }
        var selectedSeats by remember { mutableStateOf(1) }
        var currentAvailableSeats by remember(ride) { mutableStateOf(ride.seatsLeft) }

        var currentRouteLocations by remember(ride) {
            mutableStateOf(
                if (ride.routeLocations.isNotEmpty()) {
                    ride.routeLocations
                } else {
                    listOf(
                        RouteLocation(id = "loc_start", name = ride.departureLocation, order = 0, isSource = true, estimatedTime = ride.departureTime),
                        RouteLocation(id = "loc_end", name = ride.arrivalLocation, order = 1, isDestination = true, estimatedTime = ride.arrivalTime)
                    )
                }
            )
        }
        var destinationPrices by remember(ride) { mutableStateOf(ride.destinationPrices) }
        var currentBasePrice by remember(ride) { mutableStateOf(ride.price) }
        var allowFullVehicle by remember(ride) { mutableStateOf(ride.allowFullVehicle) }
        var wholeCarPrice by remember(ride) { mutableStateOf(ride.wholeCarPrice) }
        var isWholeCarSelected by remember(ride) { mutableStateOf(false) }

        LaunchedEffect(ride.id) {
            try {
                val latest = rideRepository.getRideById(ride.id)
                if (latest != null) {
                    isFrontSeatAvailable = latest.frontSeatIsAvailable
                    frontSeatPrice = latest.frontSeatPrice
                    if (!latest.frontSeatIsAvailable) {
                        isFrontSeatSelected = false
                    }
                    allowFullVehicle = latest.allowFullVehicle
                    if (latest.wholeCarPrice != null) {
                        wholeCarPrice = latest.wholeCarPrice
                    }
                    if (!latest.allowFullVehicle || (latest.wholeCarPrice ?: 0) <= 0) {
                        isWholeCarSelected = false
                    }
                    if (latest.availableSeats >= 0) {
                        currentAvailableSeats = latest.availableSeats
                        if (selectedSeats > latest.availableSeats && latest.availableSeats > 0) {
                            selectedSeats = latest.availableSeats
                        }
                    }
                    if (latest.routeLocations.isNotEmpty()) {
                        currentRouteLocations = latest.routeLocations
                    }
                    if (latest.destinationPrices.isNotEmpty()) {
                        destinationPrices = latest.destinationPrices
                    }
                    if (latest.pricePerSeat > 0) {
                        currentBasePrice = latest.pricePerSeat
                    }
                }
            } catch (_: Exception) {}
        }

        val primaryBlue = JukoPrimary

        val maxPickupIndex = (currentRouteLocations.size - 2).coerceAtLeast(0)
        var selectedPickupIndex by remember {
            mutableStateOf(ride.initialSelectedStopIndex.coerceIn(0, maxPickupIndex))
        }
        var confirmedBooking by remember { mutableStateOf<CustomerBookingModel?>(null) }

        // Dynamic forward-only states
        val routeStates = remember(currentRouteLocations, selectedPickupIndex) {
            RouteHelper.getRouteLocationStates(currentRouteLocations, selectedPickupIndex)
        }

        val selectedPickupLocation = currentRouteLocations.getOrNull(selectedPickupIndex) ?: currentRouteLocations.first()
        val destinationLocation = currentRouteLocations.last()

        val currentPricePerSeat = remember(currentRouteLocations, selectedPickupIndex, currentBasePrice, destinationPrices) {
            RouteHelper.calculateRidePrice(currentRouteLocations, selectedPickupIndex, currentBasePrice, destinationPrices)
        }

        val canBookWholeCar = allowFullVehicle && (wholeCarPrice ?: 0) > 0 && currentAvailableSeats > 0
        val isWholeCarActive = isWholeCarSelected && canBookWholeCar
        val basePrice = if (isWholeCarActive) (wholeCarPrice ?: 0) else currentPricePerSeat * selectedSeats
        val extraCost = if (!isWholeCarActive && isFrontSeatSelected && isFrontSeatAvailable) frontSeatPrice else 0
        val totalPrice = basePrice + extraCost

        var showBookingSuccessDialog by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = primaryBlue
                                )
                            }
                            Text(
                                text = "Ride Details",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(onClick = {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Ride link copied to clipboard")
                            }
                        }) {
                            Icon(
                                Icons.Outlined.Share,
                                contentDescription = "Share",
                                tint = primaryBlue
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.edgeMargin, vertical = spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "TOTAL PRICE",
                                style = MaterialTheme.typography.labelSmall,
                                color = JukoOnSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "₹$totalPrice",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = primaryBlue
                            )
                        }

                        Button(
                            onClick = {
                                if (!isLoggedIn) {
                                    showAuthRequiredDialog = true
                                    return@Button
                                }
                                if (ride.driverId > 0 && com.juko.app.feature.profile.domain.DriverProfileManager.driverDetailId == ride.driverId) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("You cannot book your own ride as the driver.")
                                    }
                                    return@Button
                                }
                                coroutineScope.launch {
                                    val resolvedPickupLat = selectedPickupLocation.latitude
                                        ?: ride.routeLocations.firstOrNull { it.name.equals(selectedPickupLocation.name, ignoreCase = true) }?.latitude
                                        ?: ride.routeLocations.firstOrNull { it.isSource }?.latitude
                                    val resolvedPickupLng = selectedPickupLocation.longitude
                                        ?: ride.routeLocations.firstOrNull { it.name.equals(selectedPickupLocation.name, ignoreCase = true) }?.longitude
                                        ?: ride.routeLocations.firstOrNull { it.isSource }?.longitude

                                    val resolvedDestLat = destinationLocation.latitude
                                        ?: ride.routeLocations.firstOrNull { it.name.equals(destinationLocation.name, ignoreCase = true) }?.latitude
                                        ?: ride.routeLocations.firstOrNull { it.isDestination }?.latitude
                                    val resolvedDestLng = destinationLocation.longitude
                                        ?: ride.routeLocations.firstOrNull { it.name.equals(destinationLocation.name, ignoreCase = true) }?.longitude
                                        ?: ride.routeLocations.firstOrNull { it.isDestination }?.longitude

                                    val result = bookingRepository.bookRide(
                                        rideId = ride.id,
                                        pickupStopIndex = selectedPickupIndex,
                                        seats = if (isWholeCarActive) currentAvailableSeats else selectedSeats,
                                        isFrontSeat = !isWholeCarActive && isFrontSeatSelected && isFrontSeatAvailable,
                                        isWindowSeat = false,
                                        passengerName = com.juko.app.core.data.AuthStateManager.currentUserName.value?.ifBlank { null }
                                            ?: com.juko.app.feature.profile.domain.DriverProfileManager.fullName.ifBlank { "Passenger" },
                                        source = selectedPickupLocation.name,
                                        destination = destinationLocation.name,
                                        pickupLatitude = resolvedPickupLat,
                                        pickupLongitude = resolvedPickupLng,
                                        destinationLatitude = resolvedDestLat,
                                        destinationLongitude = resolvedDestLng,
                                        bookingType = if (isWholeCarActive) 2 else 1,
                                        driverName = ride.driverName,
                                        driverAvatar = ride.driverAvatar,
                                        vehicleName = ride.vehicleName,
                                        departureDate = com.juko.app.core.network.dto.formatIsoDisplayDate(ride.departureTime).ifBlank { "Today" },
                                        departureTime = com.juko.app.core.network.dto.formatIsoDisplayTime(ride.departureTime).ifBlank { ride.departureTime },
                                        driverId = ride.driverId,
                                        isFrontSeatAvailable = isFrontSeatAvailable,
                                        isWholeCar = isWholeCarActive
                                    )
                                    result.onSuccess { booking ->
                                        confirmedBooking = booking
                                        bookingRepository.selectRidesTab(1)
                                        coroutineScope.launch {
                                            bookingRepository.getCustomerBookings()
                                        }
                                        showBookingSuccessDialog = true
                                    }.onFailure { error ->
                                        val rawMsg = error.message ?: "We couldn't complete your booking. Please try again."
                                        val displayMsg = when {
                                            rawMsg.contains("front", ignoreCase = true) && rawMsg.contains("available", ignoreCase = true) ->
                                                "The front seat is no longer available. Please deselect front seat and try again."
                                            rawMsg.contains("seat", ignoreCase = true) && (rawMsg.contains("cannot be booked", ignoreCase = true) || rawMsg.contains("not available", ignoreCase = true)) ->
                                                "These seats are no longer available. Please select fewer seats or choose another ride."
                                            else -> error.toUserFriendlyMessage("We couldn't complete your booking. Please try again.")
                                        }
                                        snackbarHostState.showSnackbar(displayMsg)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            enabled = currentAvailableSeats > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryBlue,
                                disabledContainerColor = JukoOutlineVariant
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(
                                text = when {
                                    currentAvailableSeats <= 0 -> "Sold Out"
                                    isWholeCarActive -> "Book Whole Car"
                                    else -> "Book $selectedSeats Seat${if (selectedSeats > 1) "s" else ""}"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = JukoOnPrimary
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = spacing.edgeMargin),
                contentPadding = PaddingValues(top = spacing.md, bottom = spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                // Route & Dynamic Pickup Selection Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = JukoBrandTint,
                                    shape = RoundedCornerShape(percent = 50)
                                ) {
                                    Text(
                                        text = "TODAY • ${ride.duration}",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Text(
                                    text = "$currentAvailableSeats seats available",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (currentAvailableSeats > 0) JukoSuccess else JukoError,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            HorizontalDivider(color = JukoOutlineVariant)

                            // Boarding Point Selection Header
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "SELECT BOARDING POINT",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryBlue
                                )
                                Text(
                                    text = "Tap any stop below to choose your pickup location.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JukoOnSurfaceVariant
                                )
                            }

                            // Interactive Timeline of Stops
                            Column(modifier = Modifier.fillMaxWidth()) {
                                routeStates.forEachIndexed { index, stateItem ->
                                    val isLast = index == routeStates.size - 1
                                    BoardingStopTimelineRow(
                                        stateItem = stateItem,
                                        isLast = isLast,
                                        onSelect = {
                                            if (!stateItem.location.isDestination) {
                                                selectedPickupIndex = index
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Driver & Vehicle Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            navigator.push(
                                                PublicUserProfileScreen(
                                                    userName = ride.driverName,
                                                    userAvatar = ride.driverAvatar,
                                                    role = ProfileRole.DRIVER,
                                                    rating = ride.driverRating,
                                                    vehicleModel = ride.vehicleModel,
                                                    vehiclePlate = ride.vehiclePlate,
                                                    userId = ride.driverId,
                                                    rideId = ride.id.toIntOrNull() ?: 0
                                                )
                                            )
                                        },
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    JukoAvatar(imageUrl = ride.driverAvatar, size = 52.dp)
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = ride.driverName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = null,
                                                tint = JukoWarning,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "${ride.driverRating} Â· Verified Driver",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (!isLoggedIn) {
                                            showAuthRequiredDialog = true
                                            return@OutlinedButton
                                        }
                                        val parsedRideId = ride.id.toIntOrNull() ?: 0
                                        navigator.push(
                                            ChatScreen(
                                                conversationId = "chat_${parsedRideId}_${ride.driverId}",
                                                participantName = ride.driverName,
                                                participantAvatar = ride.driverAvatar,
                                                routeInfo = "${selectedPickupLocation.name} → ${destinationLocation.name}",
                                                participantRole = ProfileRole.DRIVER,
                                                rideId = parsedRideId,
                                                receiverId = ride.driverId
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, primaryBlue)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Chat,
                                        contentDescription = null,
                                        tint = primaryBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Chat", color = primaryBlue, fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(color = JukoOutlineVariant)

                            // Vehicle & Amenities
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    Icon(
                                        Icons.Outlined.DirectionsCar,
                                        contentDescription = null,
                                        tint = primaryBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = ride.vehicleName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AmenityBadge(icon = Icons.Outlined.Roofing, label = "Roof Rail / Carrier")
                            }
                        }
                    }
                }

                // Interactive Seat Selection Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.md)
                        ) {
                            Text(
                                text = "Select Seats & Add-ons",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            if (canBookWholeCar) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Book Whole Car", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "₹${wholeCarPrice ?: 0} for all $currentAvailableSeats seats",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = JukoOnSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = isWholeCarSelected,
                                        onCheckedChange = { isWholeCarSelected = it }
                                    )
                                }

                                if (!isWholeCarActive) {
                                    HorizontalDivider(color = JukoOutlineVariant)
                                }
                            }

                            if (!isWholeCarActive) {
                            // Seat Count Stepper
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Number of Seats", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("₹$currentPricePerSeat per seat from ${selectedPickupLocation.name}", style = MaterialTheme.typography.bodySmall, color = JukoOnSurfaceVariant)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    IconButton(
                                        onClick = { if (selectedSeats > 1) selectedSeats-- },
                                        modifier = Modifier.border(1.dp, JukoOutlineVariant, CircleShape).size(32.dp)
                                    ) {
                                        Icon(Icons.Outlined.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                                    }

                                    Text(
                                        text = selectedSeats.toString(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )

                                    IconButton(
                                        onClick = { if (selectedSeats < currentAvailableSeats) selectedSeats++ },
                                        enabled = selectedSeats < currentAvailableSeats,
                                        modifier = Modifier.background(if (selectedSeats < currentAvailableSeats) primaryBlue else JukoOutlineVariant, CircleShape).size(32.dp)
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = "Increase", tint = if (selectedSeats < currentAvailableSeats) JukoOnPrimary else JukoOnSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            // Seat Add-on Options (Shown if front seat is available)
                            if (isFrontSeatAvailable) {
                                HorizontalDivider(color = JukoOutlineVariant)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Front Seat Guarantee", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        val subtitle = if (frontSeatPrice > 0) "+₹$frontSeatPrice extra comfort" else "Included"
                                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = JukoOnSurfaceVariant)
                                    }
                                    Switch(
                                        checked = isFrontSeatSelected,
                                        onCheckedChange = { isFrontSeatSelected = it }
                                    )
                                }
                            }
                            }


                        }
                    }
                }

                // Safety & Cancellation Info
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = JukoBrandTint.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, JukoOutlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Shield, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Juko Safety Guarantee", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryBlue)
                            }
                            Text(
                                text = "Free cancellation up to 2 hours before departure. Drivers and passengers are verified via Government ID.",
                                style = MaterialTheme.typography.bodySmall,
                                color = JukoOnSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Booking Success Dialog
        if (showBookingSuccessDialog) {
            AlertDialog(
                onDismissRequest = { showBookingSuccessDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = JukoSuccess,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Booking Confirmed!", fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("You have booked $selectedSeats seat(s) with ${ride.driverName} for ₹$totalPrice.")
                        
                        Surface(
                            color = JukoSuccessContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = JukoSuccess,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Direct Boarding: No OTP or PIN required. Simply arrive at your boarding stop and board the vehicle!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JukoSuccess,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Text(
                            "Boarding: ${selectedPickupLocation.name} (${selectedPickupLocation.estimatedTime})",
                            fontWeight = FontWeight.SemiBold,
                            color = primaryBlue
                        )
                        Text(
                            "Drop-off: ${destinationLocation.name} (${destinationLocation.estimatedTime})",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("You can chat with your driver anytime from 'Your Rides'.", color = JukoOnSurfaceVariant, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showBookingSuccessDialog = false
                            bookingRepository.selectRidesTab(1)
                            navigator.push(com.juko.app.feature.rides.presentation.MyRidesScreen(initialTab = 1))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                    ) {
                        Text("View Bookings")
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            showBookingSuccessDialog = false
                            bookingRepository.selectRidesTab(1)
                            navigator.pop()
                        }
                    ) {
                        Text("Done")
                    }
                }
            )
        }

        // Auth Required Dialog for Guest Users
        if (showAuthRequiredDialog) {
            AlertDialog(
                onDismissRequest = { showAuthRequiredDialog = false },
                icon = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(JukoBrandTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = primaryBlue
                        )
                    }
                },
                title = {
                    Text("Log In Required", fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(
                        "Please log in or sign up to book this ride or chat with the driver. You can continue browsing and searching rides without logging in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showAuthRequiredDialog = false
                            navigator.push(AuthScreen())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Log In / Sign Up", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAuthRequiredDialog = false }) {
                        Text("Keep Browsing")
                    }
                }
            )
        }
    }
}

@Composable
private fun BoardingStopTimelineRow(
    stateItem: RouteLocationState,
    isLast: Boolean,
    onSelect: () -> Unit
) {
    val loc = stateItem.location
    val primaryBlue = JukoPrimary
    val passedGray = JukoOnSurfaceVariant
    val trackColor = if (stateItem.isDisabled) JukoSurfaceContainerHighest else JukoOutlineVariant

    val isDestination = loc.isDestination
    val isClickable = !isDestination && !stateItem.isSelected

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isClickable) {
                    Modifier.clickable { onSelect() }
                } else Modifier
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Timeline Indicator Column
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(32.dp).padding(top = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            stateItem.isSelected -> primaryBlue
                            stateItem.isDisabled -> JukoSurfaceContainerHigh
                            isDestination -> JukoSuccessContainer
                            else -> JukoBrandTint
                        }
                    )
                    .border(
                        2.dp,
                        when {
                            stateItem.isSelected -> primaryBlue
                            stateItem.isDisabled -> passedGray
                            isDestination -> JukoSuccess
                            else -> primaryBlue
                        },
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (stateItem.isSelected) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(JukoSurface))
                } else if (stateItem.isDisabled) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = null,
                        tint = passedGray,
                        modifier = Modifier.size(10.dp)
                    )
                } else if (isDestination) {
                    Icon(
                        Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = JukoSuccess,
                        modifier = Modifier.size(12.dp)
                    )
                } else {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(primaryBlue))
                }
            }

            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(44.dp)
                        .background(trackColor)
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Content Column
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (!isLast) 12.dp else 0.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = loc.name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (stateItem.isSelected || isDestination) FontWeight.Bold else FontWeight.SemiBold,
                                color = when {
                                    stateItem.isDisabled -> passedGray
                                    stateItem.isSelected -> primaryBlue
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        )

                        if (loc.isSource) {
                            Surface(
                                color = JukoBrandTint,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "ORIGIN",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = primaryBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (isDestination) {
                            Surface(
                                color = JukoSuccessContainer,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "DESTINATION",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = JukoSuccess,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Text(
                        text = if (loc.estimatedTime.isNotBlank()) "Est. time: ${loc.estimatedTime}" else "Scheduled stop",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stateItem.isDisabled) passedGray else JukoOnSurfaceVariant
                    )
                }

                // Action / Status Badge
                when {
                    stateItem.isSelected -> {
                        Surface(
                            color = primaryBlue,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = JukoOnPrimary, modifier = Modifier.size(12.dp))
                                Text(
                                    text = "Selected Pickup",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = JukoOnPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    stateItem.isDisabled -> {
                        Surface(
                            color = JukoSurfaceContainerLow,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Passed (No backward travel)",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = passedGray,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    isDestination -> {
                        Text(
                            text = "Drop-off Only",
                            style = MaterialTheme.typography.labelSmall,
                            color = JukoSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    else -> {
                        Surface(
                            color = JukoBrandTint,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, JukoOutlineVariant)
                        ) {
                            Text(
                                text = "Tap to Board",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = primaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmenityBadge(icon: ImageVector, label: String) {
    Surface(
        color = JukoSurfaceContainerLow,
        shape = RoundedCornerShape(percent = 50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = JukoPrimary, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = JukoOnSurface, fontWeight = FontWeight.Medium)
        }
    }
}
