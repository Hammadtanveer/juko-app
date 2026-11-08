package com.juko.app.feature.search.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.domain.repository.SearchRepository
import com.juko.app.core.model.SearchRideItem
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.feature.profile.presentation.ProfileRole
import com.juko.app.feature.profile.presentation.PublicUserProfileScreen
import org.koin.compose.koinInject

data class SearchResultsScreen(
    val origin: String = "",
    val destination: String = "",
    val date: String = "Today",
    val passengers: Int = 1,
    val originLatitude: Double? = null,
    val originLongitude: Double? = null,
    val destLatitude: Double? = null,
    val destLongitude: Double? = null
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val searchRepository = koinInject<SearchRepository>()
        var selectedSortOption by remember { mutableStateOf(SearchSortOption.EARLIEST_DEPARTURE) }
        var verifiedProfileOnly by remember { mutableStateOf(false) }
        var showFilterDialog by remember { mutableStateOf(false) }

        val primaryBlue = JukoPrimary
        var currentOrigin by remember { mutableStateOf(origin) }
        var currentDestination by remember { mutableStateOf(destination) }

        var rawResults by remember { mutableStateOf<List<SearchRideItem>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }

        LaunchedEffect(currentOrigin, currentDestination, selectedSortOption, date, passengers) {
            isLoading = true
            val sortParam = selectedSortOption.apiValue
            rawResults = searchRepository.searchRidesSync(
                origin = currentOrigin,
                destination = currentDestination,
                originLat = originLatitude,
                originLng = originLongitude,
                destLat = destLatitude,
                destLng = destLongitude,
                seats = passengers,
                date = date,
                sort = sortParam
            )
            isLoading = false
        }

        val searchResults = remember(rawResults, selectedSortOption, verifiedProfileOnly) {
            var list = rawResults
            if (verifiedProfileOnly) {
                list = list.filter { it.isDriverVerified }
            }
            when (selectedSortOption) {
                SearchSortOption.EARLIEST_DEPARTURE -> list.sortedBy { parseTimeToMinutes(it.departureTime) }
                SearchSortOption.LOWEST_PRICE -> list.sortedBy { it.price }
                SearchSortOption.NEARBY_DEPARTURE -> list.sortedBy { it.departureDistanceKm }
                SearchSortOption.NEARBY_ARRIVAL -> list.sortedBy { it.arrivalDistanceKm }
            }
        }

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
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Search Results",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(contentAlignment = Alignment.TopEnd) {
                                IconButton(onClick = {
                                    navigator.push(com.juko.app.feature.notifications.presentation.NotificationsScreen())
                                }) {
                                    Icon(
                                        Icons.Outlined.Notifications,
                                        contentDescription = "Alerts",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(JukoSurface)
                                        .padding(1.dp)
                                        .clip(CircleShape)
                                        .background(JukoError)
                                )
                            }
                        }

                        // Route Summary Box
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.xs),
                            color = JukoBrandTint,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Text(
                                            text = currentOrigin.ifBlank { "All Origins" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            Icons.AutoMirrored.Outlined.ArrowForward,
                                            contentDescription = "to",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = currentDestination.ifBlank { "All Destinations" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "$date • $passengers ${if (passengers == 1) "Passenger" else "Passengers"} • ${searchResults.size} rides",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = { navigator.pop() },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(JukoSurfaceContainerLow)
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "Edit Search",
                                        tint = primaryBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Filter / Sort Bar: Strictly SORT BY + TRUST AND SAFETY
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            // 1. Sort By Trigger (opens dialog)
                            item {
                                FilterChipPill(
                                    label = "Sort: ${selectedSortOption.title}",
                                    icon = Icons.AutoMirrored.Outlined.Sort,
                                    hasDropdown = true,
                                    isSelected = true,
                                    onClick = { showFilterDialog = true }
                                )
                            }

                            // 2. Trust & Safety: Verified profile
                            item {
                                FilterChipPill(
                                    label = "Verified Profile",
                                    icon = if (verifiedProfileOnly) Icons.Outlined.CheckCircle else Icons.Outlined.VerifiedUser,
                                    isSelected = verifiedProfileOnly,
                                    onClick = { verifiedProfileOnly = !verifiedProfileOnly }
                                )
                            }

                            // 3. Quick Sort: Earliest departure
                            item {
                                FilterChipPill(
                                    label = "Earliest departure",
                                    isSelected = selectedSortOption == SearchSortOption.EARLIEST_DEPARTURE,
                                    onClick = { selectedSortOption = SearchSortOption.EARLIEST_DEPARTURE }
                                )
                            }

                            // 4. Quick Sort: Lowest price
                            item {
                                FilterChipPill(
                                    label = "Lowest price",
                                    isSelected = selectedSortOption == SearchSortOption.LOWEST_PRICE,
                                    onClick = { selectedSortOption = SearchSortOption.LOWEST_PRICE }
                                )
                            }

                            // 5. Quick Sort: Nearby departure
                            item {
                                FilterChipPill(
                                    label = "Nearby departure",
                                    isSelected = selectedSortOption == SearchSortOption.NEARBY_DEPARTURE,
                                    onClick = { selectedSortOption = SearchSortOption.NEARBY_DEPARTURE }
                                )
                            }

                            // 6. Quick Sort: Nearby arrival
                            item {
                                FilterChipPill(
                                    label = "Nearby arrival",
                                    isSelected = selectedSortOption == SearchSortOption.NEARBY_ARRIVAL,
                                    onClick = { selectedSortOption = SearchSortOption.NEARBY_ARRIVAL }
                                )
                            }
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            val shimmer = searchResultsShimmerBrush()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = spacing.edgeMargin),
                contentPadding = PaddingValues(top = spacing.md, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                if (isLoading) {
                    items(3) {
                        SearchResultSkeletonCard(shimmerBrush = shimmer)
                    }
                } else if (searchResults.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.xl),
                            shape = RoundedCornerShape(16.dp),
                            color = JukoSurface,
                            shadowElevation = 1.dp,
                            border = androidx.compose.foundation.BorderStroke(1.dp, JukoBrandTint)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(JukoBrandTint),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.SearchOff,
                                        contentDescription = null,
                                        tint = primaryBlue,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = "No rides found",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (verifiedProfileOnly)
                                        "No rides match your criteria with verified profiles. Try unchecking 'Verified Profile' to see more drivers."
                                    else
                                        "No available rides matched '${currentOrigin.ifBlank { "Any" }} → ${currentDestination.ifBlank { "Any" }}'. Try searching from a nearby stop or view all available rides.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = JukoOnSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Button(
                                    onClick = {
                                        currentOrigin = ""
                                        currentDestination = ""
                                        verifiedProfileOnly = false
                                        selectedSortOption = SearchSortOption.EARLIEST_DEPARTURE
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Reset Filters & View All Rides", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    items(searchResults) { ride ->
                        SearchResultCard(
                            ride = ride,
                            onClick = {
                                navigator.push(RideDetailsScreen(ride = ride))
                            },
                            onDriverClick = {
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
                            }
                        )
                    }
                }
                item {
                    Text(
                        text = "POWERED BY JUKO TECHNOLOGIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.lg),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        letterSpacing = 2.sp
                    )
                }
            }
        }

        // Filter & Sort Bottom Sheet / Modal
        if (showFilterDialog) {
            FilterSortDialog(
                currentSort = selectedSortOption,
                verifiedOnly = verifiedProfileOnly,
                onApply = { newSort, newVerified ->
                    selectedSortOption = newSort
                    verifiedProfileOnly = newVerified
                },
                onDismiss = { showFilterDialog = false }
            )
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    hasDropdown: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    val primaryBlue = JukoPrimary
    Surface(
        color = if (isSelected) JukoBrandTint else JukoSurfaceContainerLow,
        shape = RoundedCornerShape(percent = 50),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isSelected) primaryBlue else JukoOutlineVariant
        ),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected) primaryBlue else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            )
            if (hasDropdown) {
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    ride: SearchRideItem,
    onClick: () -> Unit,
    onDriverClick: () -> Unit = {}
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = JukoSurfaceContainerLow,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, JukoOutlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            // Top Section: Route (Pickups One by One Vertically) & Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Route details column takes available space
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 1. Departure Point
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .border(2.dp, primaryBlue, CircleShape)
                        )
                        Text(
                            text = ride.departureTime,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ride.departureLocation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 2. Intermediate Pickup Stops (Rendered one by one vertically)
                    val intermediateStops = ride.routeLocations
                        .filter { !it.isSource && !it.isDestination }
                        .map { it.name.trim() }
                        .filter { it.isNotBlank() }
                        .ifEmpty {
                            if (ride.viaStops.isNotBlank() && ride.viaStops != "Direct") {
                                ride.viaStops.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            } else {
                                emptyList()
                            }
                        }

                    if (intermediateStops.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(start = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            intermediateStops.forEach { stopName ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(14.dp)
                                            .background(JukoOutlineVariant)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .background(primaryBlue, CircleShape)
                                    )
                                    Text(
                                        text = stopName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = JukoOnSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.padding(start = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(14.dp)
                                    .background(JukoOutlineVariant)
                            )
                            Text(
                                text = "Direct route",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = JukoOnSurfaceVariant
                            )
                        }
                    }

                    // 3. Arrival Point
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(MaterialTheme.colorScheme.onSurface, CircleShape)
                        )
                        Text(
                            text = ride.arrivalTime,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ride.arrivalLocation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Trip Duration
                    Text(
                        text = "Trip duration: ${ride.duration}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = primaryBlue,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 18.dp, top = 2.dp)
                    )
                }

                // Price (Fixed right, never wrapped across lines)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Top
                ) {
                    Text(
                        text = "₹${ride.price}",
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                        fontWeight = FontWeight.Bold,
                        color = primaryBlue,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "per seat",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = JukoBrandTint, modifier = Modifier.padding(vertical = 4.dp))

            // Bottom Section: Driver & Seats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDriverClick() }
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    JukoAvatar(
                        imageUrl = ride.driverAvatar,
                        size = 38.dp
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = ride.driverName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (ride.isDriverVerified) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = "Verified Driver",
                                    tint = primaryBlue,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Star,
                                contentDescription = null,
                                tint = JukoSuccess,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = ride.driverRating.toString(),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Surface(
                    color = if (ride.seatsLeft <= 1) JukoSecondaryContainer else JukoSurfaceContainerHigh,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Group,
                            contentDescription = null,
                            tint = if (ride.seatsLeft <= 1) JukoSecondary else primaryBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${ride.seatsLeft} ${if (ride.seatsLeft == 1) "seat left" else "seats left"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = if (ride.seatsLeft <= 1) JukoSecondary else primaryBlue
                        )
                    }
                }
            }
        }
    }
}

enum class SearchSortOption(val title: String, val apiValue: String) {
    EARLIEST_DEPARTURE("Earliest departure", "earliest_departure"),
    LOWEST_PRICE("Lowest price", "lowest_price"),
    NEARBY_DEPARTURE("Nearby departure", "nearby_departure"),
    NEARBY_ARRIVAL("Nearby arrival", "nearby_arrival")
}

private fun parseTimeToMinutes(timeStr: String): Int {
    val clean = timeStr.trim().uppercase()
    val isPm = clean.contains("PM")
    val isAm = clean.contains("AM")
    val raw = clean.replace("AM", "").replace("PM", "").trim()
    val parts = raw.split(":")
    val rawHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val hour = when {
        isPm && rawHour < 12 -> rawHour + 12
        isAm && rawHour == 12 -> 0
        else -> rawHour
    }
    return hour * 60 + minute
}

@Composable
private fun FilterSortDialog(
    currentSort: SearchSortOption,
    verifiedOnly: Boolean,
    onApply: (SearchSortOption, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var tempSort by remember { mutableStateOf(currentSort) }
    var tempVerified by remember { mutableStateOf(verifiedOnly) }
    val primaryBlue = JukoPrimary

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter & Sort",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        tempSort = SearchSortOption.EARLIEST_DEPARTURE
                        tempVerified = false
                    }
                ) {
                    Text("Reset", color = primaryBlue, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Section 1: SORT BY
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SORT BY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = JukoOnSurfaceVariant
                    )
                    SearchSortOption.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { tempSort = option }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (tempSort == option) FontWeight.Bold else FontWeight.Normal,
                                color = if (tempSort == option) primaryBlue else MaterialTheme.colorScheme.onSurface
                            )
                            RadioButton(
                                selected = tempSort == option,
                                onClick = { tempSort = option },
                                colors = RadioButtonDefaults.colors(selectedColor = primaryBlue)
                            )
                        }
                    }
                }

                HorizontalDivider(color = JukoBrandTint)

                // Section 2: TRUST & SAFETY
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "TRUST AND SAFETY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = JukoOnSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { tempVerified = !tempVerified }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = if (tempVerified) primaryBlue else JukoOnSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Verified profile",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (tempVerified) FontWeight.Bold else FontWeight.Medium,
                                    color = if (tempVerified) primaryBlue else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Government ID & licence verified drivers",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = JukoOnSurfaceVariant
                                )
                            }
                        }
                        Checkbox(
                            checked = tempVerified,
                            onCheckedChange = { tempVerified = it },
                            colors = CheckboxDefaults.colors(checkedColor = primaryBlue)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(tempSort, tempVerified)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Apply", fontWeight = FontWeight.Bold)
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
fun searchResultsShimmerBrush(): Brush {
    val shimmerColors = listOf<Color>(
        JukoSurfaceContainerLow,
        JukoSurfaceContainerHigh,
        JukoSurfaceContainerLow,
    )
    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnimation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslation"
    )
    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset.Zero,
        end = Offset(x = translateAnimation.value, y = translateAnimation.value)
    )
}

@Composable
fun SearchResultSkeletonCard(
    shimmerBrush: Brush,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = JukoSurface,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, JukoBrandTint)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top section: departure, stop, arrival + price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Route column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Departure placeholder
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 110.dp, height = 14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }

                    // Connecting vertical line and waypoint placeholder
                    Row(
                        modifier = Modifier.padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(16.dp)
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 75.dp, height = 10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }

                    // Arrival placeholder
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 95.dp, height = 14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }
                }

                // Price placeholder (top-right)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 42.dp, height = 11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                }
            }

            HorizontalDivider(color = JukoOutlineVariant, modifier = Modifier.padding(vertical = 4.dp))

            // Bottom section: Driver avatar, name, and seats remaining
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 85.dp, height = 12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 50.dp, height = 10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
            }
        }
    }
}


