package com.juko.app.feature.rides.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.domain.repository.BookingRepository
import com.juko.app.core.domain.repository.RideRepository
import com.juko.app.core.model.RouteLocation
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.feature.inbox.presentation.ChatScreen
import com.juko.app.feature.profile.presentation.ProfileRole
import com.juko.app.feature.profile.presentation.PublicUserProfileScreen
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Dedicated Ride Details Screen for Confirmed Passenger Bookings.
 * Opened when a passenger clicks on a ride route (e.g., "Chandpur -> Delhi")
 * in Your Rides -> BOOKING tab.
 */
data class BookedRideDetailScreen(
    val bookingId: String,
    val notificationTitle: String = "",
    val notificationBody: String = "",
    val refreshKey: Long = 0L
) : Screen {

    override val key: ScreenKey
        get() = "BookedRideDetail_${bookingId}_$refreshKey"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val scrollState = rememberScrollState()
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        val bookingRepository = koinInject<BookingRepository>()
        val rideRepository = koinInject<RideRepository>()

        val bookingsList by bookingRepository.customerBookings.collectAsState()
        val publishedRides by rideRepository.publishedRides.collectAsState()
        val normalizedBookingId = bookingId.trim().removePrefix("booking_").removePrefix("bk_")
        val booking = bookingsList.find { it.id == bookingId || it.id == normalizedBookingId }
        var isLoading by remember(bookingId) { mutableStateOf(booking == null) }
        val statusUpper = booking?.status?.trim()?.uppercase().orEmpty()
        val isConfirmedStatus = statusUpper.contains("CONFIRM") || statusUpper.contains("ACCEPT")
        val isNegativeStatus = statusUpper.contains("CANCEL") ||
            statusUpper.contains("DECLIN") ||
            statusUpper.contains("REJECT")
        val isPendingStatus = statusUpper.contains("PENDING") || statusUpper.contains("REQUEST")
        val isCompletedStatus = statusUpper.contains("COMPLET")

        val refreshTick by com.juko.app.core.navigation.NotificationRouter.refreshTick.collectAsState()
        LaunchedEffect(bookingId, refreshTick) {
            isLoading = booking == null
            try {
                bookingRepository.getBookingById(bookingId)
            } finally {
                isLoading = false
            }
        }

        var showCancelDialog by remember { mutableStateOf(false) }
        var isCancelling by remember { mutableStateOf(false) }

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
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                text = "Ride Details",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (booking != null) {
                            Surface(
                                color = when {
                                    isNegativeStatus -> JukoErrorContainer
                                    isPendingStatus -> JukoWarningContainer
                                    isConfirmedStatus || isCompletedStatus -> JukoSuccessContainer
                                    else -> JukoSurfaceContainerHigh
                                },
                                shape = RoundedCornerShape(percent = 50)
                            ) {
                                Text(
                                    text = statusUpper.ifBlank { "UNKNOWN" },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isNegativeStatus -> JukoError
                                        isPendingStatus -> JukoWarning
                                        isConfirmedStatus || isCompletedStatus -> JukoSuccess
                                        else -> JukoOnSurfaceVariant
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (booking != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shadowElevation = 8.dp,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.edgeMargin, vertical = spacing.sm)
                                .navigationBarsPadding(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isConfirmedStatus || isPendingStatus) {
                                OutlinedButton(
                                    onClick = { showCancelDialog = true },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                                ) {
                                    Text(
                                        text = "Cancel Booking",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Button(
                                onClick = {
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
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.Chat,
                                    contentDescription = null,
                                    tint = JukoOnPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Chat Driver",
                                    fontWeight = FontWeight.Bold,
                                    color = JukoOnPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            if (booking == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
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
                                Icons.Outlined.Info,
                                contentDescription = null,
                                tint = JukoOnSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = notificationTitle.ifBlank { "Booking Details Unavailable" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = notificationBody.ifBlank { "This booking was not found or has already been cancelled." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = JukoOnSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Button(onClick = { navigator.pop() }) {
                                Text("Back to Rides")
                            }
                        }
                    }
                }
            } else {
                val relatedRide = publishedRides.find { it.id == booking.rideId }
                val routeLocations = remember(relatedRide, booking) {
                    if (relatedRide != null && relatedRide.routeLocations.isNotEmpty()) {
                        relatedRide.routeLocations
                    } else {
                        listOf(
                            RouteLocation(id = "start", name = booking.origin.ifBlank { booking.boardingStop }, order = 0, isSource = true, estimatedTime = booking.departureTime),
                            RouteLocation(id = "pickup", name = booking.boardingStop, order = 1, estimatedTime = booking.departureTime),
                            RouteLocation(
                                id = "end",
                                name = booking.destination,
                                order = 2,
                                isDestination = true,
                                estimatedTime = booking.arrivalTime.ifBlank {
                                    relatedRide?.routeLocations?.lastOrNull()?.estimatedTime.orEmpty()
                                }
                            )
                        ).distinctBy { it.name }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(scrollState)
                        .padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    // 1. Status Banner
                    val bannerBg = when {
                        isNegativeStatus -> JukoErrorContainer
                        isPendingStatus -> JukoWarningContainer
                        isConfirmedStatus || isCompletedStatus -> JukoSuccessContainer
                        else -> JukoSurfaceContainerHigh
                    }
                    val bannerAccent = when {
                        isNegativeStatus -> JukoError
                        isPendingStatus -> JukoWarning
                        isConfirmedStatus || isCompletedStatus -> JukoSuccess
                        else -> JukoOnSurfaceVariant
                    }
                    val bannerOnAccent = when {
                        isNegativeStatus -> JukoOnError
                        isPendingStatus -> JukoOnPrimary
                        isConfirmedStatus || isCompletedStatus -> JukoOnSuccess
                        else -> JukoSurface
                    }
                    val bannerIcon = when {
                        isNegativeStatus -> Icons.Outlined.Close
                        isPendingStatus -> Icons.Outlined.Schedule
                        isConfirmedStatus || isCompletedStatus -> Icons.Outlined.Check
                        else -> Icons.Outlined.Info
                    }
                    val hasNegativeNotificationCopy = notificationTitle.contains("cancel", ignoreCase = true) ||
                        notificationTitle.contains("declin", ignoreCase = true) ||
                        notificationTitle.contains("reject", ignoreCase = true) ||
                        notificationBody.contains("cancel", ignoreCase = true) ||
                        notificationBody.contains("declin", ignoreCase = true) ||
                        notificationBody.contains("reject", ignoreCase = true)
                    val bannerTitle = when {
                        isNegativeStatus -> notificationTitle.takeIf { it.isNotBlank() && hasNegativeNotificationCopy } ?: (
                            if (statusUpper.contains("REJECT") || statusUpper.contains("DECLIN")) "Booking Declined" else "Booking Cancelled"
                        )
                        isPendingStatus -> "Booking Request Pending"
                        isCompletedStatus -> "Ride Completed"
                        isConfirmedStatus -> "Your Booking is Confirmed!"
                        else -> "Booking Status Unavailable"
                    }
                    val bannerSubtitle = when {
                        isNegativeStatus -> notificationBody.takeIf { it.isNotBlank() && hasNegativeNotificationCopy }
                            ?: "This booking has been ${booking.status.lowercase()}."
                        isPendingStatus -> "Waiting for the driver to confirm your seat."
                        isCompletedStatus -> "Thank you for travelling with Juko."
                        isConfirmedStatus -> "Be at the boarding station 10 mins before departure."
                        else -> "Please refresh to check the latest booking status."
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = bannerBg,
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
                                    .background(bannerAccent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(bannerIcon, contentDescription = null, tint = bannerOnAccent, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = bannerTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = bannerAccent
                                )
                                Text(
                                    text = bannerSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bannerAccent.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    // 2. Booking Pass & PIN Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Icon(
                                            Icons.Outlined.NearMe,
                                            contentDescription = null,
                                            tint = primaryBlue,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "${booking.boardingStop} → ${booking.destination}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${booking.departureDate} • ${booking.departureTime}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = JukoOnSurfaceVariant
                                    )
                                }
                            }

                            HorizontalDivider(color = JukoSurfaceContainerLow)

                            // Seats & Fare Breakdown
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "SEATS BOOKED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JukoOnSurfaceVariant,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${booking.seatsBooked} ${if (booking.seatsBooked == 1) "Seat" else "Seats"}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "TOTAL FARE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JukoOnSurfaceVariant,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "₹${booking.totalFare}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryBlue
                                    )
                                }
                            }
                        }
                    }

                    // 3. Complete Route & Stops Timeline Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Route & Stops",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = JukoBrandTint,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "${routeLocations.size} STOPS",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            routeLocations.forEachIndexed { index, loc ->
                                val isBoardingStop = loc.name.equals(booking.boardingStop, ignoreCase = true)
                                val isDestination = loc.name.equals(booking.destination, ignoreCase = true) || (index == routeLocations.size - 1)

                                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(28.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isBoardingStop) 20.dp else 16.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isBoardingStop -> primaryBlue
                                                        isDestination -> JukoSuccess
                                                        loc.isSource -> JukoOnSurfaceVariant
                                                        else -> JukoOutline
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (isBoardingStop) 8.dp else 6.dp)
                                                    .clip(CircleShape)
                                                    .background(JukoSurface)
                                            )
                                        }
                                        if (index < routeLocations.size - 1) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .width(2.dp)
                                                    .background(JukoOutlineVariant)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .padding(start = 8.dp, bottom = if (index < routeLocations.size - 1) 14.dp else 0.dp)
                                            .weight(1f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    isBoardingStop -> "YOUR BOARDING STOP"
                                                    isDestination -> "FINAL DESTINATION"
                                                    loc.isSource -> "ORIGIN"
                                                    else -> "STOP ${index + 1}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isBoardingStop) primaryBlue else if (isDestination) JukoSuccess else JukoOnSurfaceVariant,
                                                fontSize = 10.sp,
                                                fontWeight = if (isBoardingStop || isDestination) FontWeight.Bold else FontWeight.Normal
                                            )
                                            if (isBoardingStop) {
                                                Surface(
                                                    color = JukoBrandTint,
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Pickup Point",
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                        color = primaryBlue,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = loc.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isBoardingStop || isDestination) FontWeight.Bold else FontWeight.Normal
                                        )
                                        if (loc.estimatedTime.isNotBlank()) {
                                            Text(
                                                text = "Estimated Time: ${loc.estimatedTime}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                                color = JukoOnSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Driver & Vehicle Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Driver & Vehicle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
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
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    JukoAvatar(imageUrl = booking.driverAvatar, size = if (spacing.isCompact) 44.dp else 50.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = booking.driverName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = booking.vehicleName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = JukoOnSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = null,
                                                tint = JukoWarning,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Verified Driver",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = JukoOnSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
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
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text(
                                        text = "View Profile",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 5. Ride Policies & Safety
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, JukoBrandTint)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Trip Information", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                            AmenityItem(icon = Icons.Outlined.VerifiedUser, label = "Verified Driver Profile & Vehicle")
                            AmenityItem(icon = Icons.Outlined.Roofing, label = "Roof Rail / Luggage Carrier Available")
                            AmenityItem(icon = Icons.Outlined.Payments, label = "Pay ₹${booking.totalFare} directly to driver via Cash or UPI")
                        }
                    }
                }
            }
        }

        // Cancel Booking Confirmation Dialog
        if (showCancelDialog && booking != null) {
            AlertDialog(
                onDismissRequest = { if (!isCancelling) showCancelDialog = false },
                icon = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(JukoErrorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                title = {
                    Text(
                        "Cancel Booking?",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                text = {
                    Text(
                        "Are you sure you want to cancel your booking from ${booking.boardingStop} to ${booking.destination}? Your ${booking.seatsBooked} seat(s) will be released back to the driver.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        enabled = !isCancelling,
                        onClick = {
                            isCancelling = true
                            coroutineScope.launch {
                                val success = bookingRepository.cancelBooking(booking.id)
                                isCancelling = false
                                if (success) {
                                    showCancelDialog = false
                                    snackbarHostState.showSnackbar("Booking cancelled successfully.")
                                    navigator.pop()
                                } else {
                                    snackbarHostState.showSnackbar("We couldn't cancel your booking. Please try again.")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        if (isCancelling) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = JukoOnError,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Yes, Cancel", color = JukoOnError)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isCancelling,
                        onClick = { showCancelDialog = false }
                    ) {
                        Text("Keep Booking")
                    }
                }
            )
        }
    }

    @Composable
    private fun AmenityItem(icon: ImageVector, label: String) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = JukoPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = JukoOnSurfaceVariant
            )
        }
    }
}
