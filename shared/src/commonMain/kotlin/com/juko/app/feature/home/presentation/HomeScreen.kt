package com.juko.app.feature.home.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.juko.app.core.data.RecentSearchesManager
import com.juko.app.core.model.RecentSearch
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.presentation.components.JukoButton
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import com.juko.app.feature.search.presentation.SearchResultsScreen
import kotlinx.datetime.toLocalDateTime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import com.juko.app.core.location.DefaultPlacesAutocompleteService
import com.juko.app.core.location.PlaceSuggestion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import androidx.compose.runtime.rememberCoroutineScope
import com.juko.app.feature.sidebar.presentation.LocalDrawerController

class HomeScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val rootNavigator = com.juko.app.core.presentation.components.LocalRootNavigator.current
        val spacing = LocalSpacing.current
        val drawerController = LocalDrawerController.current
        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        val currentUserName by com.juko.app.core.data.AuthStateManager.currentUserName.collectAsState()
        val recentSearches by RecentSearchesManager.recentSearches.collectAsState()
        
        Scaffold(
            topBar = {
                HomeHeader(
                    isLoggedIn = isLoggedIn,
                    onMenuClick = {
                        drawerController.open()
                    },
                    onNotificationClick = {
                        com.juko.app.core.presentation.components.openNotificationsScreen(navigator, rootNavigator)
                    },
                    onLoginClick = {
                        navigator.push(AuthScreen())
                    }
                )
            },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { padding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                        .padding(horizontal = spacing.edgeMargin)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        HeroSection(isLoggedIn = isLoggedIn, userName = currentUserName)
                    }
                    
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        SearchCard(
                            onSearch = { from, to, date, passengers, fromLat, fromLng, toLat, toLng ->
                                RecentSearchesManager.addSearch(
                                    from = from,
                                    to = to,
                                    passengers = passengers,
                                    date = date,
                                    originLatitude = fromLat,
                                    originLongitude = fromLng,
                                    destLatitude = toLat,
                                    destLongitude = toLng
                                )
                                navigator.push(
                                    SearchResultsScreen(
                                        origin = from,
                                        destination = to,
                                        date = date,
                                        passengers = passengers,
                                        originLatitude = fromLat,
                                        originLongitude = fromLng,
                                        destLatitude = toLat,
                                        destLongitude = toLng
                                    )
                                )
                            }
                        )
                    }
                    
                    val displayedSearches = recentSearches.take(3)
                    if (displayedSearches.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(spacing.lg))
                            RecentSearchesHeader(
                                onClearAll = {
                                    RecentSearchesManager.clearAll()
                                }
                            )
                        }
                        
                        items(displayedSearches, key = { "${it.from}_${it.to}_${it.timestamp}" }) { search ->
                            RecentSearchCard(
                                search = search,
                                onClick = {
                                    RecentSearchesManager.addSearch(
                                        from = search.from,
                                        to = search.to,
                                        passengers = search.passengers,
                                        date = search.date,
                                        originLatitude = search.originLatitude,
                                        originLongitude = search.originLongitude,
                                        destLatitude = search.destLatitude,
                                        destLongitude = search.destLongitude
                                    )
                                    navigator.push(
                                        SearchResultsScreen(
                                            origin = search.from,
                                            destination = search.to,
                                            date = search.date.ifBlank { "Today" },
                                            passengers = search.passengers,
                                            originLatitude = search.originLatitude,
                                            originLongitude = search.originLongitude,
                                            destLatitude = search.destLatitude,
                                            destLongitude = search.destLongitude
                                        )
                                    )
                                }
                            )
                            Spacer(modifier = Modifier.height(spacing.md))
                        }
                    }
                    
                    item {
                        Spacer(modifier = Modifier.height(spacing.xl))
                    }
                }
            }
        }
    }

@Composable
private fun HomeHeader(
    isLoggedIn: Boolean,
    onMenuClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    onLoginClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Outlined.Menu, contentDescription = "Menu")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Juko",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isLoggedIn) {
                FilledTonalButton(
                    onClick = onLoginClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Login,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Log In",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                com.juko.app.core.presentation.components.NotificationBellButton(
                    onClick = onNotificationClick,
                    modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun HeroSection(
    isLoggedIn: Boolean,
    userName: String?
) {
    val spacing = LocalSpacing.current
    val firstName = userName?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.ifBlank { null }
        ?: com.juko.app.feature.profile.domain.DriverProfileManager.fullName.trim().split(Regex("\\s+")).firstOrNull()?.ifBlank { null }
        ?: "there"
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            text = if (isLoggedIn) "Hello, $firstName! \uD83D\uDC4B" else "Welcome to Juko! \uD83D\uDC4B",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            text = "Travel anywhere together. Spend smarter.",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 40.sp
        )
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCard(
    onSearch: (String, String, String, Int, Double?, Double?, Double?, Double?) -> Unit
) {
    val spacing = LocalSpacing.current
    var fromText by remember { mutableStateOf("") }
    var toText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("Today") }
    var passengers by remember { mutableStateOf(1) }
    var fromLat by remember { mutableStateOf<Double?>(null) }
    var fromLng by remember { mutableStateOf<Double?>(null) }
    var toLat by remember { mutableStateOf<Double?>(null) }
    var toLng by remember { mutableStateOf<Double?>(null) }

    val placesService = remember { DefaultPlacesAutocompleteService() }
    val coroutineScope = rememberCoroutineScope()
    var fromSearchJob by remember { mutableStateOf<Job?>(null) }
    var toSearchJob by remember { mutableStateOf<Job?>(null) }
    var fromDetailsJob by remember { mutableStateOf<Job?>(null) }
    var toDetailsJob by remember { mutableStateOf<Job?>(null) }
    var fromSuggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var toSuggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }

    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        val instant = kotlinx.datetime.Instant.fromEpochMilliseconds(millis)
                        val localDate = instant.toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault()).date
                        dateText = "${localDate.dayOfMonth} ${localDate.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${localDate.year}"
                    }
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, JukoOutlineVariant, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = JukoSurfaceContainerLow,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(spacing.md)) {
            SearchInputRow(
                label = "FROM",
                icon = Icons.Outlined.TripOrigin,
                value = fromText,
                onValueChange = { query ->
                    fromText = query
                    fromLat = null
                    fromLng = null
                    fromSearchJob?.cancel()
                    fromDetailsJob?.cancel()
                    fromSearchJob = coroutineScope.launch {
                        delay(150)
                        if (query.trim().length >= 3) {
                            fromSuggestions = placesService.searchPlaces(query)
                        } else {
                            fromSuggestions = emptyList()
                        }
                    }
                },
                suggestions = fromSuggestions,
                onSelectSuggestion = { suggestion ->
                    fromText = suggestion.primaryText
                    fromLat = suggestion.latitude
                    fromLng = suggestion.longitude
                    fromSuggestions = emptyList()
                    fromSearchJob?.cancel()
                    fromDetailsJob?.cancel()
                    if (fromLat == null && suggestion.placeId.isNotBlank()) {
                        fromDetailsJob = coroutineScope.launch {
                            val details = placesService.getPlaceDetails(suggestion.placeId)
                            if (details?.latitude != null && details.longitude != null) {
                                fromLat = details.latitude
                                fromLng = details.longitude
                            }
                        }
                    }
                },
                onClear = {
                    fromText = ""
                    fromLat = null
                    fromLng = null
                    fromSuggestions = emptyList()
                    fromSearchJob?.cancel()
                    fromDetailsJob?.cancel()
                },
                placeholder = "City, station, place"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
            SearchInputRow(
                label = "TO",
                icon = Icons.Outlined.LocationOn,
                value = toText,
                onValueChange = { query ->
                    toText = query
                    toLat = null
                    toLng = null
                    toSearchJob?.cancel()
                    toDetailsJob?.cancel()
                    toSearchJob = coroutineScope.launch {
                        delay(150)
                        if (query.trim().length >= 3) {
                            toSuggestions = placesService.searchPlaces(query)
                        } else {
                            toSuggestions = emptyList()
                        }
                    }
                },
                suggestions = toSuggestions,
                onSelectSuggestion = { suggestion ->
                    toText = suggestion.primaryText
                    toLat = suggestion.latitude
                    toLng = suggestion.longitude
                    toSuggestions = emptyList()
                    toSearchJob?.cancel()
                    toDetailsJob?.cancel()
                    if (toLat == null && suggestion.placeId.isNotBlank()) {
                        toDetailsJob = coroutineScope.launch {
                            val details = placesService.getPlaceDetails(suggestion.placeId)
                            if (details?.latitude != null && details.longitude != null) {
                                toLat = details.latitude
                                toLng = details.longitude
                            }
                        }
                    }
                },
                onClear = {
                    toText = ""
                    toLat = null
                    toLng = null
                    toSuggestions = emptyList()
                    toSearchJob?.cancel()
                    toDetailsJob?.cancel()
                },
                placeholder = "City, station, place"
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SearchClickableRow(
                        label = "DATE",
                        icon = Icons.Outlined.CalendarToday,
                        value = dateText,
                        onClick = { showDatePicker = true },
                        placeholder = "Select date"
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(44.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = spacing.sm)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "PASSENGERS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Decrease Button
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (passengers > 1) JukoSurfaceContainerLow else JukoBackground)
                                .border(
                                    1.dp,
                                    if (passengers > 1) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else JukoBrandTint,
                                    CircleShape
                                )
                                .clickable(enabled = passengers > 1) { passengers-- },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Remove,
                                contentDescription = "Decrease passengers",
                                modifier = Modifier.size(16.dp),
                                tint = if (passengers > 1) MaterialTheme.colorScheme.primary else JukoOutlineVariant
                            )
                        }

                        // Passenger Count Text
                        Text(
                            text = if (passengers == 1) "1 seat" else "$passengers seats",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Increase Button
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (passengers < 6) MaterialTheme.colorScheme.primary else JukoBackground)
                                .border(
                                    1.dp,
                                    if (passengers < 6) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else JukoBrandTint,
                                    CircleShape
                                )
                                .clickable(enabled = passengers < 6) { passengers++ },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = "Increase passengers",
                                modifier = Modifier.size(16.dp),
                                tint = if (passengers < 6) JukoOnPrimary else JukoOutlineVariant
                            )
                        }
                    }
                }
            }
            
            val isSearchValid = fromText.isNotBlank() && toText.isNotBlank()
            var isResolvingCoords by remember { mutableStateOf(false) }

            JukoButton(
                text = if (isResolvingCoords) "Searching..." else "Search",
                enabled = isSearchValid && !isResolvingCoords,
                onClick = {
                    if (isSearchValid && !isResolvingCoords) {
                        coroutineScope.launch {
                            isResolvingCoords = true
                            var resolvedFromLat = fromLat
                            var resolvedFromLng = fromLng
                            var resolvedToLat = toLat
                            var resolvedToLng = toLng

                            if ((resolvedFromLat == null || resolvedFromLng == null) && fromText.isNotBlank()) {
                                val coords = placesService.resolveCoordinatesForPlace(fromText)
                                if (coords != null) {
                                    resolvedFromLat = coords.first
                                    resolvedFromLng = coords.second
                                    fromLat = coords.first
                                    fromLng = coords.second
                                }
                            }

                            if ((resolvedToLat == null || resolvedToLng == null) && toText.isNotBlank()) {
                                val coords = placesService.resolveCoordinatesForPlace(toText)
                                if (coords != null) {
                                    resolvedToLat = coords.first
                                    resolvedToLng = coords.second
                                    toLat = coords.first
                                    toLng = coords.second
                                }
                            }

                            isResolvingCoords = false
                            onSearch(
                                fromText,
                                toText,
                                dateText,
                                passengers,
                                resolvedFromLat,
                                resolvedFromLng,
                                resolvedToLat,
                                resolvedToLng
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(8.dp),
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null)
                }
            )
        }
    }
}

@Composable
private fun SearchInputRow(
    label: String,
    icon: ImageVector,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    suggestions: List<PlaceSuggestion> = emptyList(),
    onSelectSuggestion: (PlaceSuggestion) -> Unit = {},
    onClear: () -> Unit = {}
) {
    val spacing = LocalSpacing.current
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.Bold
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                cursorBrush = SolidColor(Color.White),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                singleLine = true,
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { isFocused = it.isFocused }
                    .bringIntoViewOnFocus()
            )
            if (value.isNotBlank()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Live Google Places Autocomplete Suggestions Dropdown
        AnimatedVisibility(visible = isFocused && suggestions.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = JukoSurface,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, JukoBrandTint)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    suggestions.take(4).forEach { suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectSuggestion(suggestion)
                                    focusManager.clearFocus()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(JukoBrandTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.primaryText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (suggestion.secondaryText.isNotBlank()) {
                                    Text(
                                        text = suggestion.secondaryText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = JukoOnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchClickableRow(
    label: String,
    icon: ImageVector,
    value: String,
    onClick: () -> Unit,
    placeholder: String
) {
    val spacing = LocalSpacing.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp), 
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = if (value.isEmpty()) placeholder else value,
                style = MaterialTheme.typography.bodyLarge,
                color = if (value.isEmpty()) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RecentSearchesHeader(onClearAll: () -> Unit) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Recent searches",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp
        )
        TextButton(onClick = onClearAll) {
            Text(
                text = "CLEAR ALL",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RecentSearchCard(search: RecentSearch, onClick: () -> Unit) {
    val spacing = LocalSpacing.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .padding(spacing.md)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${search.from} → ${search.to}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${search.passengers} passengers",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}
