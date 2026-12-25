package com.juko.app.feature.rides.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.domain.repository.BookingRepository
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.model.*
import com.juko.app.core.network.dto.RatingActionBy
import com.juko.app.core.network.dto.formatIsoDisplayDateTime
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import com.juko.app.feature.inbox.presentation.ChatScreen
import com.juko.app.feature.profile.presentation.ProfileRole
import com.juko.app.feature.profile.presentation.PublicUserProfileScreen
import com.juko.app.feature.sidebar.presentation.LocalDrawerController
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

class MyRidesScreen(val initialTab: Int = 0) : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val rootNavigator = com.juko.app.core.presentation.components.LocalRootNavigator.current
        val spacing = LocalSpacing.current
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        val drawerController = LocalDrawerController.current
        val bookingRepository = koinInject<BookingRepository>()
        val rideRepository = koinInject<RideRepository>()

        val activeTabFromManager by bookingRepository.selectedRidesTab.collectAsState()
        // 0: PUBLISH, 1: BOOKING, 2: HISTORY (Default is 0: PUBLISH)
        var selectedTab by remember { mutableStateOf(initialTab) }

        LaunchedEffect(activeTabFromManager) {
            selectedTab = activeTabFromManager
        }

        var isRefreshing by remember { mutableStateOf(false) }

        suspend fun refreshData(showIndicator: Boolean = false) {
            if (showIndicator) isRefreshing = true
            try {
                if (selectedTab == 0) {
                    val rides = rideRepository.getPublishedRides()
                    rides.forEach { r ->
                        bookingRepository.getDriverRideBookings(r.id)
                    }
                    bookingRepository.getCustomerBookings()
                } else if (selectedTab == 1) {
                    bookingRepository.getCustomerBookings()
                    val rides = rideRepository.getPublishedRides()
                    rides.forEach { r ->
                        bookingRepository.getDriverRideBookings(r.id)
                    }
                } else {
                    bookingRepository.getCustomerBookings()
                    rideRepository.getPublishedRides()
                }
            } catch (_: Exception) {
                // Silently handle transient network errors during auto-sync
            } finally {
                if (showIndicator) isRefreshing = false
            }
        }

        // Reactive State from Repositories
        val bookingsList by bookingRepository.customerBookings.collectAsState()
        val publishedList by rideRepository.publishedRides.collectAsState()
        val historyList by bookingRepository.rideHistory.collectAsState()

        // Modals & Dialogs State
        var selectedRideForPassengers by remember { mutableStateOf<PublishedRideModel?>(null) }
        var lockedEditRideMessage by remember { mutableStateOf<String?>(null) }
        var reviewTargetRide by remember { mutableStateOf<HistoryRideModel?>(null) }
        var statusFilter by remember { mutableStateOf("All") }
        var showStatusFilterMenu by remember { mutableStateOf(false) }

        // Auto-refresh: Poll every 12 seconds only while screen is foregrounded (RESUMED), pausing when dialog is open
        LifecycleResumeEffect(selectedTab, selectedRideForPassengers) {
            val pollingJob = coroutineScope.launch {
                refreshData(showIndicator = false)
                while (isActive) {
                    delay(12_000L)
                    if (selectedRideForPassengers == null) {
                        refreshData(showIndicator = false)
                    }
                }
            }
            onPauseOrDispose {
                pollingJob.cancel()
            }
        }

        val primaryBlue = JukoPrimary

        Scaffold(
            topBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = spacing.edgeMargin)
                    ) {
                        // Header with Hamburger Menu and Notifications
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconButton(
                                    onClick = { drawerController.open() },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    Icon(
                                        Icons.Outlined.Menu,
                                        contentDescription = "Open Drawer",
                                        tint = primaryBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "Your Rides",
                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.juko.app.core.presentation.components.NotificationBellButton(
                                    onClick = {
                                        com.juko.app.core.presentation.components.openNotificationsScreen(navigator, rootNavigator)
                                    },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer),
                                    iconModifier = Modifier.size(20.dp),
                                    tint = primaryBlue
                                )
                            }
                        }

                        // 3 Sub-Tabs: PUBLISH | BOOKING | HISTORY
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        ) {
                            SubTabItem(
                                title = "PUBLISH",
                                badgeCount = publishedList.size,
                                selected = selectedTab == 0,
                                onClick = {
                                    selectedTab = 0
                                    bookingRepository.selectRidesTab(0)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SubTabItem(
                                title = "BOOKING",
                                badgeCount = bookingsList.size,
                                selected = selectedTab == 1,
                                onClick = {
                                    selectedTab = 1
                                    bookingRepository.selectRidesTab(1)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SubTabItem(
                                title = "HISTORY",
                                selected = selectedTab == 2,
                                onClick = {
                                    selectedTab = 2
                                    bookingRepository.selectRidesTab(2)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.navigationBars
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    coroutineScope.launch {
                        refreshData(showIndicator = true)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (selectedTab) {
                    0 -> {
                        // 0: PUBLISH TAB (Driver Published Rides)
                        if (publishedList.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Outlined.AddCircleOutline,
                                title = "No Published Rides",
                                subtitle = "Offer a ride and share travel costs with passengers on your route."
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = spacing.edgeMargin),
                                contentPadding = PaddingValues(top = spacing.md, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                items(publishedList) { ride ->
                                    DriverPublishedCard(
                                        ride = ride,
                                        onClick = {
                                            navigator.push(com.juko.app.feature.postride.presentation.PublishedRideDetailScreen(ride.id))
                                        },
                                        onEditClick = {
                                            if (ride.filledSeats > 0) {
                                                val seatText = if (ride.filledSeats == 1) "1 passenger has" else "${ride.filledSeats} passengers have"
                                                lockedEditRideMessage = "This ride cannot be edited because $seatText already booked seats. To make changes, please contact your passengers or cancel the ride."
                                            } else {
                                                navigator.push(EditPublishedRideScreen(ride.id))
                                            }
                                        },
                                        onViewPassengers = { selectedRideForPassengers = ride },
                                        onDelete = {
                                            coroutineScope.launch {
                                                val success = rideRepository.cancelPublishedRide(ride.id)
                                                if (success) {
                                                    snackbarHostState.showSnackbar("Ride cancelled successfully.")
                                                } else {
                                                    snackbarHostState.showSnackbar("We couldn't cancel this ride. Please try again.")
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    1 -> {
                        // 1: BOOKING TAB (User's Bookings)
                        if (bookingsList.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Outlined.DirectionsCar,
                                title = "No Bookings",
                                subtitle = "You don't have any active ride bookings."
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = spacing.edgeMargin),
                                contentPadding = PaddingValues(top = spacing.md, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                item {
                                    Text(
                                        text = "YOUR BOOKINGS (${bookingsList.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryBlue,
                                        modifier = Modifier.padding(top = spacing.xs, bottom = 2.dp)
                                    )
                                }
                                items(bookingsList) { booking ->
                                    PassengerBookingCard(
                                        booking = booking,
                                        onClick = {
                                            navigator.push(BookedRideDetailScreen(booking.id))
                                        },
                                        onChat = {
                                            val parsedRideId = booking.rideId.toIntOrNull() ?: 0
                                            navigator.push(
                                                ChatScreen(
                                                    conversationId = "chat_${parsedRideId}_${booking.driverId}",
                                                    participantName = booking.driverName,
                                                    participantAvatar = booking.driverAvatar,
                                                    routeInfo = "${booking.boardingStop} → ${booking.destination}",
                                                    participantRole = ProfileRole.DRIVER,
                                                    rideId = parsedRideId,
                                                    receiverId = booking.driverId
                                                )
                                            )
                                        },
                                        onCancel = {
                                            coroutineScope.launch {
                                                val success = bookingRepository.cancelBooking(booking.id)
                                                if (success) {
                                                    snackbarHostState.showSnackbar("Booking cancelled successfully.")
                                                } else {
                                                    snackbarHostState.showSnackbar("We couldn't cancel your booking. Please try again.")
                                                }
                                            }
                                        },
                                        onDriverClick = {
                                            navigator.push(
                                                PublicUserProfileScreen(
                                                    userName = booking.driverName,
                                                    userAvatar = booking.driverAvatar,
                                                    role = ProfileRole.DRIVER,
                                                    vehicleModel = booking.vehicleName,
                                                    userId = booking.driverId,
                                                    rideId = booking.rideId.toIntOrNull() ?: 0
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                    2 -> {
                        // 2: HISTORY TAB (Default Tab)
                        HistorySection(
                            historyList = historyList,
                            statusFilter = statusFilter,
                            onFilterChange = { statusFilter = it },
                            showFilterMenu = showStatusFilterMenu,
                            onToggleFilterMenu = { showStatusFilterMenu = it },
                            onReviewClick = { ride -> reviewTargetRide = ride }
                        )
                    }
                }
            }
        }

        // View Passengers Bottom Sheet
        if (selectedRideForPassengers != null) {
            val currentPublishedRide = selectedRideForPassengers!!
            ViewPassengersDialog(
                ride = currentPublishedRide,
                onDismiss = { selectedRideForPassengers = null },
                snackbarHostState = snackbarHostState,
                onChatPassenger = { passenger ->
                    selectedRideForPassengers = null
                    val targetRideId = if (passenger.rideId > 0) passenger.rideId else (currentPublishedRide.id.toIntOrNull() ?: 0)
                    navigator.push(
                        ChatScreen(
                            conversationId = "chat_${targetRideId}_${passenger.customerId}",
                            participantName = passenger.name,
                            participantAvatar = passenger.avatar,
                            routeInfo = "${passenger.boardingStop} → ${passenger.destination.ifBlank { currentPublishedRide.destination }}",
                            participantRole = ProfileRole.PASSENGER,
                            rideId = targetRideId,
                            receiverId = passenger.customerId
                        )
                    )
                },
                onViewPassengerProfile = { passenger ->
                    selectedRideForPassengers = null
                    val targetRideId = if (passenger.rideId > 0) passenger.rideId else (currentPublishedRide.id.toIntOrNull() ?: 0)
                    navigator.push(
                        PublicUserProfileScreen(
                            userName = passenger.name,
                            userAvatar = passenger.avatar,
                            role = ProfileRole.PASSENGER,
                            boardingStop = passenger.boardingStop,
                            seatsBooked = passenger.seats,
                            userId = passenger.customerId,
                            rideId = targetRideId
                        )
                    )
                }
            )
        }

        // Locked Ride Edit Warning Dialog
        if (lockedEditRideMessage != null) {
            AlertDialog(
                onDismissRequest = { lockedEditRideMessage = null },
                icon = {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(JukoWarningContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = JukoWarning)
                    }
                },
                title = {
                    Text("Editing Unavailable", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                },
                text = {
                    Text(
                        lockedEditRideMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { lockedEditRideMessage = null },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                    ) {
                        Text("Understood")
                    }
                }
            )
        }

        // Two-Way Review Dialog (Customer <-> Driver)
        if (reviewTargetRide != null) {
            val isPassenger = reviewTargetRide!!.userRole == "PASSENGER"
            ReviewSubmissionDialog(
                ride = reviewTargetRide!!,
                isReviewingDriver = isPassenger,
                onDismiss = { reviewTargetRide = null },
                onSubmit = { rating, comment ->
                    val targetRide = reviewTargetRide!!
                    val targetId = targetRide.numericRideId?.toString() ?: targetRide.id
                    val ratingToId = targetRide.targetUserId ?: 0
                    reviewTargetRide = null
                    coroutineScope.launch {
                        if (ratingToId <= 0) {
                            snackbarHostState.showSnackbar("Unable to submit review: missing recipient details.")
                            return@launch
                        }
                        val success = bookingRepository.submitReview(
                            rideId = targetId,
                            rating = rating,
                            comment = comment,
                            ratingToId = ratingToId
                        )
                        if (success) {
                            snackbarHostState.showSnackbar("Thank you! Review submitted successfully.")
                        } else {
                            snackbarHostState.showSnackbar("We couldn't submit your review. Please try again.")
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun SubTabItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    val primaryColor = JukoPrimary
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    letterSpacing = 0.2.sp
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
            if (badgeCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = JukoErrorContainer,
                    shadowElevation = 0.dp
                ) {
                    Box(
                        modifier = Modifier
                            .height(18.dp)
                            .defaultMinSize(minWidth = 18.dp)
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            color = JukoOnErrorContainer,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 10.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(primaryColor)
                    .align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun PassengerBookingCard(
    booking: CustomerBookingModel,
    onClick: () -> Unit = {},
    onChat: () -> Unit,
    onCancel: () -> Unit,
    onDriverClick: () -> Unit = {}
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary
    val statusText = booking.status.ifBlank { "Unknown" }
    val isConfirmed = statusText.equals("Confirmed", ignoreCase = true) || statusText.equals("Accepted", ignoreCase = true)
    val isPending = statusText.equals("Pending", ignoreCase = true) || statusText.equals("Requested", ignoreCase = true)
    val isNegative = statusText.equals("Cancelled", ignoreCase = true) ||
        statusText.equals("Rejected", ignoreCase = true) ||
        statusText.equals("Declined", ignoreCase = true)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = JukoSurface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, JukoBrandTint)
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            // Header: Route & Status (clickable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = spacing.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(Icons.Outlined.NearMe, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${booking.boardingStop} → ${booking.destination}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForwardIos,
                            contentDescription = "View Ride Details",
                            tint = primaryBlue,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = when {
                            booking.departureTime.isNotBlank() && !booking.departureDate.contains(booking.departureTime) ->
                                "${booking.departureDate} • ${booking.departureTime}"
                            else -> booking.departureDate
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = JukoOnSurfaceVariant
                    )
                }

                val statusBg = when {
                    isConfirmed -> JukoSuccessContainer
                    isPending -> JukoWarningContainer
                    isNegative -> JukoErrorContainer
                    else -> JukoSurfaceContainerHigh
                }
                val statusFg = when {
                    isConfirmed -> JukoSuccess
                    isPending -> JukoWarning
                    isNegative -> JukoError
                    else -> JukoOnSurfaceVariant
                }

                Surface(
                    modifier = Modifier.wrapContentWidth(),
                    color = statusBg,
                    shape = RoundedCornerShape(percent = 50)
                ) {
                    Text(
                        text = statusText.uppercase(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = statusFg,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            HorizontalDivider(color = JukoSurfaceContainerLow)

            // Boarding Stop & Driver Details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.clickable { onDriverClick() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    JukoAvatar(imageUrl = booking.driverAvatar, size = 42.dp)
                    Column {
                        Text(text = booking.driverName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(text = booking.vehicleName, style = MaterialTheme.typography.bodySmall, color = JukoOnSurfaceVariant)
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹${booking.totalFare}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryBlue
                    )
                    Text(
                        text = "${booking.seatsBooked} ${if (booking.seatsBooked == 1) "Seat" else "Seats"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = JukoOnSurfaceVariant
                    )
                }
            }

            // Boarding Location Callout
            Surface(
                color = JukoBrandTint,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.PinDrop, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Boarding: ${booking.boardingStop}",
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Actions: Cancel & Chat
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (isConfirmed || isPending) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text("Cancel Booking", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = onChat,
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Chat Driver", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DriverPublishedCard(
    ride: PublishedRideModel,
    onClick: () -> Unit = {},
    onEditClick: () -> Unit,
    onViewPassengers: () -> Unit,
    onDelete: () -> Unit
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary
    val isDraft = ride.status == "Draft"
    val isLocked = ride.filledSeats > 0

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = JukoSurface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, JukoBrandTint)
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = spacing.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(Icons.Outlined.NearMe, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${ride.origin} → ${ride.destination}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatIsoDisplayDateTime(ride.dateTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = JukoOnSurfaceVariant
                    )
                }

                Surface(
                    modifier = Modifier.wrapContentWidth(),
                    color = if (isDraft) JukoSecondaryContainer else primaryBlue,
                    shape = RoundedCornerShape(percent = 50)
                ) {
                    Text(
                        text = ride.status.uppercase(),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDraft) JukoOnSecondaryContainer else JukoOnPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Seats progress & Price
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${ride.filledSeats}/${ride.totalSeats} Seats Booked",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isLocked) JukoSuccess else primaryBlue
                    )
                    Box(
                        modifier = Modifier
                            .width(130.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(JukoBrandTint)
                    ) {
                        val progress = if (ride.totalSeats > 0) ride.filledSeats.toFloat() / ride.totalSeats.toFloat() else 0f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(percent = 50))
                                .background(if (isLocked) JukoSuccess else primaryBlue)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹${ride.pricePerSeat}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = JukoWarning
                    )
                    Text(
                        text = "FULL FARE",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = JukoOnSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = JukoSurfaceContainerLow)

            // Actions: Edit (with lock validation) & View Passengers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    IconButton(onClick = onEditClick) {
                        Icon(
                            if (isLocked) Icons.Outlined.Lock else Icons.Outlined.Edit,
                            contentDescription = "Edit Ride",
                            tint = if (isLocked) JukoWarning else primaryBlue
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Close, contentDescription = "Delete Ride", tint = MaterialTheme.colorScheme.error)
                    }
                }

                Button(
                    onClick = onViewPassengers,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(Icons.Outlined.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Passengers (${ride.filledSeats})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HistorySection(
    historyList: List<HistoryRideModel>,
    statusFilter: String,
    onFilterChange: (String) -> Unit,
    showFilterMenu: Boolean,
    onToggleFilterMenu: (Boolean) -> Unit,
    onReviewClick: (HistoryRideModel) -> Unit
) {
    val navigator = LocalNavigator.currentOrThrow
    val spacing = LocalSpacing.current
    val rideRepository = koinInject<RideRepository>()
    val bookingRepository = koinInject<BookingRepository>()
    val filteredHistory = when (statusFilter) {
        "Completed" -> historyList.filter { it.status == "Completed" }
        "Cancelled" -> historyList.filter { it.status == "Cancelled" }
        else -> historyList
    }.distinctBy { "${it.origin}_${it.destination}_${it.dateTime}_${it.userRole}_${it.status}" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = spacing.edgeMargin),
        contentPadding = PaddingValues(top = spacing.sm, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FILTER: ${statusFilter.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = JukoOnSurfaceVariant
                )
                Box {
                    IconButton(onClick = { onToggleFilterMenu(true) }) {
                        Icon(Icons.Outlined.FilterList, contentDescription = "Filter", tint = JukoSecondary)
                    }
                    DropdownMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { onToggleFilterMenu(false) }
                    ) {
                        listOf("All", "Completed", "Cancelled").forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    onFilterChange(opt)
                                    onToggleFilterMenu(false)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (filteredHistory.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = JukoOnSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No ride history yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Completed and cancelled rides will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JukoOnSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
        items(filteredHistory) { historyItem ->
            HistoryCardItem(
                history = historyItem,
                isPassengerView = historyItem.userRole == "PASSENGER",
                onClick = {
                    if (historyItem.userRole == "DRIVER") {
                        val targetRideId = historyItem.numericRideId?.takeIf { it > 0 }?.toString()
                            ?: historyItem.id.removePrefix("hist_ride_").removePrefix("hist_").takeIf { it.toIntOrNull()?.let { n -> n > 0 } == true }
                        if (!targetRideId.isNullOrBlank()) {
                            navigator.push(com.juko.app.feature.postride.presentation.PublishedRideDetailScreen(targetRideId))
                        }
                    } else {
                        val targetBookingId = historyItem.id.removePrefix("hist_booking_").removePrefix("hist_")
                        val booking = bookingRepository.customerBookings.value.find {
                            it.id == targetBookingId || (historyItem.numericRideId != null && it.rideId == historyItem.numericRideId.toString())
                        }
                        if (booking != null) {
                            navigator.push(BookedRideDetailScreen(booking.id))
                        } else if (targetBookingId.toIntOrNull()?.let { it > 0 } == true) {
                            navigator.push(BookedRideDetailScreen(targetBookingId))
                        }
                    }
                },
                onReviewClick = { onReviewClick(historyItem) }
            )
        }
        }
    }
}

@Composable
private fun HistoryCardItem(
    history: HistoryRideModel,
    isPassengerView: Boolean,
    onClick: () -> Unit = {},
    onReviewClick: () -> Unit
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary
    val isCancelled = history.status == "Cancelled"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = JukoSurface,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, JukoBrandTint)
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = spacing.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Icon(Icons.Outlined.NearMe, contentDescription = null, tint = if (isCancelled) JukoSecondary else primaryBlue, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${history.origin} → ${history.destination}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatIsoDisplayDateTime(history.dateTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = JukoOnSurfaceVariant
                    )
                }

                Surface(
                    modifier = Modifier.wrapContentWidth(),
                    color = if (isCancelled) JukoErrorContainer else JukoSuccessContainer,
                    shape = RoundedCornerShape(percent = 50)
                ) {
                    Text(
                        text = history.status.uppercase(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isCancelled) JukoError else JukoSuccess,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₹${history.price}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCancelled) JukoOnSurfaceVariant else JukoWarning,
                    textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None
                )

                if (!isCancelled) {
                    if (history.isReviewed) {
                        Surface(
                            color = JukoWarningContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = JukoWarning, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Reviewed (${history.userSubmittedRating}★)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = JukoWarning
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onReviewClick,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Outlined.StarRate, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPassengerView) "Review Driver" else "Review Passenger",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewPassengersDialog(
    ride: PublishedRideModel,
    onDismiss: () -> Unit,
    onChatPassenger: (PassengerEntry) -> Unit,
    onViewPassengerProfile: (PassengerEntry) -> Unit = {},
    snackbarHostState: SnackbarHostState? = null
) {
    val primaryBlue = JukoPrimary
    val bookingRepository = koinInject<BookingRepository>()
    val rideRepository = koinInject<RideRepository>()
    val publishedList by rideRepository.publishedRides.collectAsState()
    val liveRide = publishedList.find { it.id == ride.id } ?: ride

    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val attemptedAutoAcceptIds = remember(ride.id) { mutableSetOf<String>() }

    LaunchedEffect(ride.id) {
        isLoading = true
        bookingRepository.getDriverRideBookings(ride.id)
        if (liveRide.autoAcceptBooking) {
            liveRide.passengersList.filter { it.bookingStatus == 1 && it.id !in attemptedAutoAcceptIds }.forEach { p ->
                attemptedAutoAcceptIds.add(p.id)
                bookingRepository.acceptRequest(p.id)
            }
        }
        isLoading = false
    }

    val isAutoAccept = liveRide.autoAcceptBooking
    val pendingRequests = if (isAutoAccept) emptyList() else liveRide.passengersList.filter { it.bookingStatus == 1 }
    val confirmedPassengers = if (isAutoAccept) {
        liveRide.passengersList.filter { it.bookingStatus in listOf(1, 2) }
    } else {
        liveRide.passengersList.filter { it.bookingStatus == 2 }
    }
    val otherBookings = liveRide.passengersList.filter { it.bookingStatus != 1 && it.bookingStatus != 2 }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Group, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(24.dp))
                    Text(if (isAutoAccept) "Passengers" else "Passengers & Requests", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = primaryBlue)
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Section 1: Ride Requests / Pending (Only shown when auto-accept is OFF)
                if (pendingRequests.isNotEmpty()) {
                    item {
                        Text(
                            text = "RIDE REQUESTS (${pendingRequests.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = JukoWarning
                        )
                    }

                    items(pendingRequests) { p ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = JukoSurface,
                            shadowElevation = 1.dp,
                            border = BorderStroke(1.dp, JukoOutlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).clickable { onViewPassengerProfile(p) },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        JukoAvatar(imageUrl = p.avatar, initials = p.name.take(2), size = 42.dp)
                                        Column {
                                            Text(text = p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            if (p.phone.isNotBlank()) {
                                                Text(text = p.phone, style = MaterialTheme.typography.bodySmall, color = JukoOnSurfaceVariant)
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            color = JukoWarningContainer,
                                            shape = RoundedCornerShape(percent = 50)
                                        ) {
                                            Text(
                                                text = "REQUESTED",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = JukoWarning
                                            )
                                        }
                                        IconButton(
                                            onClick = { onChatPassenger(p) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = "Chat", tint = primaryBlue, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${p.boardingStop} → ${p.destination.ifBlank { liveRide.destination }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryBlue
                                    )
                                    Text(
                                        text = "${p.seats} seat(s) • ₹${p.totalFare}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            coroutineScope.launch {
                                                val success = bookingRepository.acceptRequest(p.id)
                                                if (success) {
                                                    snackbarHostState?.showSnackbar("Booking accepted successfully.")
                                                } else {
                                                    snackbarHostState?.showSnackbar("We couldn't accept this booking. Please try again.")
                                                }
                                                bookingRepository.getDriverRideBookings(ride.id)
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = JukoSuccess),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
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
                                                    snackbarHostState?.showSnackbar("Booking declined.")
                                                } else {
                                                    snackbarHostState?.showSnackbar("We couldn't decline this booking. Please try again.")
                                                }
                                                bookingRepository.getDriverRideBookings(ride.id)
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, JukoError),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = JukoError),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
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

                // Section 2: Confirmed Passengers
                if (confirmedPassengers.isNotEmpty()) {
                    item {
                        Text(
                            text = "CONFIRMED PASSENGERS (${confirmedPassengers.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = JukoSuccess
                        )
                    }

                    items(confirmedPassengers) { p ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onViewPassengerProfile(p) },
                            shape = RoundedCornerShape(12.dp),
                            color = JukoSurface,
                            shadowElevation = 1.dp,
                            border = BorderStroke(1.dp, JukoOutlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    JukoAvatar(imageUrl = p.avatar, initials = p.name.take(2), size = 42.dp)
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                        Text(
                                            text = "${p.boardingStop} → ${p.destination.ifBlank { liveRide.destination }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = primaryBlue
                                        )
                                        Text(
                                            text = "${p.seats} seat(s) • ₹${p.totalFare}${if (p.phone.isNotBlank()) " • ${p.phone}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = JukoOnSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onChatPassenger(p) }) {
                                    Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = "Chat", tint = primaryBlue, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                // Section 3: Other Bookings (Cancelled / Rejected)
                if (otherBookings.isNotEmpty()) {
                    item {
                        Text(
                            text = "PAST / OTHER (${otherBookings.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = JukoOnSurfaceVariant
                        )
                    }

                    items(otherBookings) { p ->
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
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    JukoAvatar(imageUrl = p.avatar, initials = p.name.take(2), size = 36.dp)
                                    Column {
                                        Text(text = p.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Text(text = "${p.boardingStop} • ${p.seats} seat(s)", style = MaterialTheme.typography.labelSmall, color = JukoOnSurfaceVariant)
                                    }
                                }
                                Surface(
                                    color = JukoErrorContainer,
                                    shape = RoundedCornerShape(percent = 50)
                                ) {
                                    Text(
                                        text = p.status.uppercase(),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = JukoOnErrorContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Empty State
                if (liveRide.passengersList.isEmpty() && !isLoading) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Group, contentDescription = null, tint = JukoOnSurfaceVariant, modifier = Modifier.size(40.dp))
                            Text(
                                text = "No passengers or ride requests yet for this ride.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JukoOnSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
            ) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun ReviewSubmissionDialog(
    ride: HistoryRideModel,
    isReviewingDriver: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Int, String) -> Unit
) {
    var selectedStars by remember { mutableStateOf(5) }
    var commentText by remember { mutableStateOf("") }
    val primaryBlue = JukoPrimary

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = {
            Text(
                text = if (isReviewingDriver) "Rate & Review Driver" else "Rate & Review Passenger",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "How was your experience on the ${ride.origin} → ${ride.destination} ride?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Star Rating Stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(5) { index ->
                        val starNumber = index + 1
                        IconButton(onClick = { selectedStars = starNumber }) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = "$starNumber stars",
                                tint = if (starNumber <= selectedStars) JukoPrimary else JukoOutlineVariant,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = { Text("Write your feedback...", color = JukoOutlineVariant) },
                    modifier = Modifier.fillMaxWidth().height(100.dp).bringIntoViewOnFocus(),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                        errorCursorColor = Color.White
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedStars, commentText) },
                colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
            ) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = JukoOutlineVariant, modifier = Modifier.size(64.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = JukoOnSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}


