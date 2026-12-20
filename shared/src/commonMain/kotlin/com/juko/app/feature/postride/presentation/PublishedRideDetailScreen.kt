package com.juko.app.feature.postride.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import com.juko.app.core.presentation.components.JukoAvatar
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import com.juko.app.core.domain.repository.BookingRepository
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.presentation.components.JukoButton
import com.juko.app.feature.main.YourRidesTab
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Dedicated Full Screen details for a Published Ride.
 * Accessible:
 * 1. Immediately following successful ride publishing (Step 3 redirect).
 * 2. By tapping any card in Your Rides -> PUBLISH tab.
 */
class PublishedRideDetailScreen(
    val rideId: String,
    val notificationTitle: String = "",
    val notificationBody: String = "",
    val refreshKey: Long = 0L
) : Screen {

    override val key: ScreenKey
        get() = "PublishedRideDetail_${rideId}_$refreshKey"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val tabNavigator = LocalTabNavigator.current
        val spacing = LocalSpacing.current
        val scrollState = rememberScrollState()
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        val rideRepository = koinInject<RideRepository>()
        val bookingRepository = koinInject<BookingRepository>()

        val publishedList by rideRepository.publishedRides.collectAsState()
        var fetchedRide by remember(rideId) { mutableStateOf<com.juko.app.core.model.PublishedRideModel?>(null) }
        var fetchedPassengers by remember(rideId) { mutableStateOf<List<com.juko.app.core.model.PassengerEntry>>(emptyList()) }
        val baseRide = publishedList.find { it.id == rideId || it.id == rideId.removePrefix("ride_") } ?: fetchedRide
        val ride = baseRide?.let {
            if (it.passengersList.isEmpty() && fetchedPassengers.isNotEmpty()) {
                it.copy(passengersList = fetchedPassengers)
            } else {
                it
            }
        }
        var isLoading by remember(rideId) { mutableStateOf(ride == null) }

        val refreshTick by com.juko.app.core.navigation.NotificationRouter.refreshTick.collectAsState()
        LaunchedEffect(rideId, refreshTick) {
            isLoading = ride == null
            try {
                fetchedRide = rideRepository.getRideById(rideId)
                bookingRepository.getDriverRideBookings(rideId)
                fetchedPassengers = com.juko.app.core.data.RideStateManager.getPassengersForRide(rideId)
            } finally {
                isLoading = false
            }
        }

        val isCancelled = ride?.status?.equals("Cancelled", ignoreCase = true) == true ||
            ride?.status?.equals("Canceled", ignoreCase = true) == true

        val primaryBlue = JukoPrimary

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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                bookingRepository.selectRidesTab(0)
                                tabNavigator.current = YourRidesTab
                                if (navigator.canPop) {
                                    navigator.popUntilRoot()
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                            }
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                text = "Published Ride Details",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (ride != null) {
                                if (ride.filledSeats == 0 && !isCancelled) {
                                    IconButton(
                                        onClick = {
                                            navigator.push(com.juko.app.feature.rides.presentation.EditPublishedRideScreen(ride.id))
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit Ride", tint = primaryBlue, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Surface(
                                    color = when {
                                        isCancelled -> JukoErrorContainer
                                        ride.status == "Active" -> JukoSuccessContainer
                                        else -> JukoWarningContainer
                                    },
                                    shape = RoundedCornerShape(percent = 50)
                                ) {
                                    Text(
                                        text = ride.status.uppercase(),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isCancelled -> JukoError
                                            ride.status == "Active" -> JukoSuccess
                                            else -> JukoWarning
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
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
                        if (ride != null && !isCancelled) {
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch {
                                        val success = rideRepository.cancelPublishedRide(ride.id)
                                        if (success) {
                                            snackbarHostState.showSnackbar("Ride cancelled successfully.")
                                            bookingRepository.selectRidesTab(0)
                                            tabNavigator.current = YourRidesTab
                                            navigator.popUntilRoot()
                                        } else {
                                            snackbarHostState.showSnackbar("We couldn't cancel this ride. Please try again.")
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                            ) {
                                Text("Cancel Ride", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }

                        JukoButton(
                            text = "Back to Rides",
                            onClick = {
                                bookingRepository.selectRidesTab(0)
                                tabNavigator.current = YourRidesTab
                                navigator.popUntilRoot()
                            },
                            modifier = Modifier.weight(1.2f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            if (ride == null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = spacing.edgeMargin),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = primaryBlue)
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(
                                imageVector = if (notificationBody.isNotBlank()) Icons.Outlined.Cancel else Icons.Outlined.Info,
                                contentDescription = null,
                                tint = if (notificationBody.isNotBlank()) JukoError else JukoOnSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = notificationTitle.ifBlank { "Ride details unavailable" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = notificationBody.ifBlank { "This ride may have been cancelled or removed." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = JukoOnSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(scrollState)
                        .padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    // Status Banner
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = if (isCancelled) JukoErrorContainer else JukoSuccessContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isCancelled) JukoError else JukoSuccess),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isCancelled) Icons.Outlined.Close else Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = if (isCancelled) JukoOnError else JukoOnSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (isCancelled) "Ride Cancelled" else "Ride published successfully.",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCancelled) JukoError else JukoSuccess
                                )
                                Text(
                                    text = if (isCancelled) "This ride has been cancelled and is no longer active."
                                           else "Passengers can now search and book seats on your route.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = (if (isCancelled) JukoError else JukoSuccess).copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    // Route Timeline Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Complete Route", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Surface(color = JukoBrandTint, shape = RoundedCornerShape(4.dp)) {
                                    Text(
                                        "${ride.routeLocations.size} STOPS",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            ride.routeLocations.forEachIndexed { index, loc ->
                                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(28.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        loc.isSource -> primaryBlue
                                                        loc.isDestination -> JukoSuccess
                                                        else -> JukoPrimary
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(JukoSurface))
                                        }
                                        if (index < ride.routeLocations.size - 1) {
                                            Box(modifier = Modifier.weight(1f).width(2.dp).background(JukoOutlineVariant))
                                        }
                                    }
                                    Column(modifier = Modifier.padding(start = 8.dp, bottom = if (index < ride.routeLocations.size - 1) 14.dp else 0.dp)) {
                                        Text(
                                            text = when {
                                                loc.isSource -> "START LOCATION"
                                                loc.isDestination -> "FINAL DESTINATION"
                                                else -> "PICKUP POINT $index"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = JukoOnSurfaceVariant,
                                            fontSize = 10.sp
                                        )
                                        Text(loc.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Destination-Anchored Pricing Breakdown
                    if (ride.destinationPrices.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = JukoSurface,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, JukoBrandTint)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Pricing to Destination", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("FARE", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant, fontWeight = FontWeight.Bold)
                                }

                                ride.destinationPrices.forEach { (point, fare) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(JukoSurfaceContainer, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(point, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(12.dp), tint = JukoOnSurfaceVariant)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(ride.destination, style = MaterialTheme.typography.bodyMedium, color = JukoSecondary)
                                        }
                                        Text("₹$fare / seat", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = primaryBlue)
                                    }
                                }
                            }
                        }
                    }

                    // Ride Info Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Ride Info", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("SEATS OFFERED", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                                    Text("${ride.totalSeats} seats", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("STATUS", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                                    Text(ride.status, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (ride.status == "Active") JukoSuccess else JukoWarning)
                                }
                            }

                            HorizontalDivider(color = JukoSurfaceContainerLow)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("DEPARTURE DATE & TIME", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                                    Text(ride.dateTime, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Passengers & Ride Requests Card
                    val isAutoAccept = ride.autoAcceptBooking
                    val pendingRequests = if (isAutoAccept) emptyList() else ride.passengersList.filter { it.bookingStatus == 1 }
                    val confirmedPassengers = if (isAutoAccept) {
                        ride.passengersList.filter { it.bookingStatus in listOf(1, 2) }
                    } else {
                        ride.passengersList.filter { it.bookingStatus == 2 }
                    }

                    val attemptedAutoAcceptIds = remember(ride.id) { mutableSetOf<String>() }

                    LaunchedEffect(ride.id, isAutoAccept, ride.passengersList) {
                        if (isAutoAccept) {
                            val toAccept = ride.passengersList.filter { it.bookingStatus == 1 && it.id !in attemptedAutoAcceptIds }
                            if (toAccept.isNotEmpty()) {
                                toAccept.forEach { p ->
                                    attemptedAutoAcceptIds.add(p.id)
                                    bookingRepository.acceptRequest(p.id)
                                }
                                bookingRepository.getDriverRideBookings(rideId)
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isAutoAccept) "Passengers" else "Passengers & Requests", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${ride.passengersList.size} Total", style = MaterialTheme.typography.labelSmall, color = primaryBlue, fontWeight = FontWeight.Bold)
                            }

                            if (ride.passengersList.isEmpty()) {
                                Text(
                                    text = "No passengers or ride requests yet for this ride.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JukoOnSurfaceVariant
                                )
                            } else {
                                // Pending Requests (Only displayed if auto-accept is OFF)
                                if (pendingRequests.isNotEmpty()) {
                                    Text("RIDE REQUESTS (${pendingRequests.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = JukoWarning)
                                    pendingRequests.forEach { p ->
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = JukoSurface,
                                            border = BorderStroke(1.dp, JukoOutlineVariant)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        JukoAvatar(imageUrl = p.avatar, initials = p.name.take(2), size = 38.dp)
                                                        Column {
                                                            Text(text = p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                            if (p.phone.isNotBlank()) {
                                                                Text(text = p.phone, style = MaterialTheme.typography.bodySmall, color = JukoOnSurfaceVariant)
                                                            }
                                                        }
                                                    }
                                                    Surface(color = JukoWarningContainer, shape = RoundedCornerShape(percent = 50)) {
                                                        Text("REQUESTED", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), fontWeight = FontWeight.Bold, color = JukoWarning)
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("${p.boardingStop} → ${p.destination.ifBlank { ride.destination }}", style = MaterialTheme.typography.bodySmall, color = primaryBlue, fontWeight = FontWeight.SemiBold)
                                                    Text("${p.seats} seat(s) • ₹${p.totalFare}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                                }
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = {
                                                            coroutineScope.launch {
                                                                val success = bookingRepository.acceptRequest(p.id)
                                                                if (success) {
                                                                    snackbarHostState.showSnackbar("Booking accepted successfully.")
                                                                } else {
                                                                    snackbarHostState.showSnackbar("We couldn't accept this booking. Please try again.")
                                                                }
                                                                bookingRepository.getDriverRideBookings(rideId)
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f).height(32.dp),
                                                        shape = RoundedCornerShape(6.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = JukoSuccess),
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            coroutineScope.launch {
                                                                val success = bookingRepository.rejectRequest(p.id)
                                                                if (success) {
                                                                    snackbarHostState.showSnackbar("Booking declined.")
                                                                } else {
                                                                    snackbarHostState.showSnackbar("We couldn't decline this booking. Please try again.")
                                                                }
                                                                bookingRepository.getDriverRideBookings(rideId)
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f).height(32.dp),
                                                        shape = RoundedCornerShape(6.dp),
                                                        border = BorderStroke(1.dp, JukoError),
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = JukoError),
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Decline", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (confirmedPassengers.isNotEmpty()) {
                                    Text("CONFIRMED PASSENGERS (${confirmedPassengers.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = JukoSuccess)
                                    confirmedPassengers.forEach { p ->
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = JukoSurface,
                                            border = BorderStroke(1.dp, JukoOutlineVariant)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    JukoAvatar(imageUrl = p.avatar, initials = p.name.take(2), size = 38.dp)
                                                    Column {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            Text(text = p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                            Surface(
                                                                color = JukoSuccessContainer,
                                                                shape = RoundedCornerShape(percent = 50)
                                                            ) {
                                                                Text(
                                                                    text = "CONFIRMED",
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = JukoSuccess
                                                                )
                                                            }
                                                        }
                                                        Text("${p.boardingStop} → ${p.destination.ifBlank { ride.destination }}", style = MaterialTheme.typography.bodySmall, color = primaryBlue)
                                                        Text("${p.seats} seat(s) • ₹${p.totalFare}${if (p.phone.isNotBlank()) " • ${p.phone}" else ""}", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                                                    }
                                                }
                                                IconButton(onClick = {
                                                    val targetRideId = if (p.rideId > 0) p.rideId else (ride.id.toIntOrNull() ?: 0)
                                                    navigator.push(
                                                        com.juko.app.feature.inbox.presentation.ChatScreen(
                                                            conversationId = "chat_${targetRideId}_${p.customerId}",
                                                            participantName = p.name,
                                                            participantAvatar = p.avatar,
                                                            routeInfo = "${p.boardingStop} → ${p.destination.ifBlank { ride.destination }}",
                                                            participantRole = com.juko.app.feature.profile.presentation.ProfileRole.PASSENGER,
                                                            rideId = targetRideId,
                                                            receiverId = p.customerId
                                                        )
                                                    )
                                                }) {
                                                    Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = "Chat", tint = primaryBlue, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.xl))
                }
            }
        }
    }
}
