package com.juko.app.feature.profile.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.core.network.dto.toDomain
import com.juko.app.core.presentation.components.JukoButton
import com.juko.app.core.presentation.components.JukoTextField
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import com.juko.app.core.util.ProfileImageData
import com.juko.app.core.util.rememberPhotoPickerLauncher
import com.juko.app.core.util.sanitizeErrorMessage
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.auth.domain.usecase.LogoutUseCase
import com.juko.app.feature.profile.domain.repository.ProfileRepository
import com.juko.app.feature.profile.domain.usecase.CreateDriverDetailsUseCase
import com.juko.app.feature.profile.domain.usecase.UpdateDriverDetailsUseCase
import com.juko.app.core.config.AppConfig
import com.juko.app.feature.profile.domain.DriverProfileManager
import com.juko.app.feature.profile.domain.usecase.DeleteDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.GetDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.DeleteAccountUseCase
import com.juko.app.feature.profile.domain.usecase.GetProfileUseCase
import com.juko.app.feature.profile.domain.usecase.UpdateProfileUseCase
import com.juko.app.feature.sidebar.presentation.LocalDrawerController
import kotlinx.coroutines.launch
import org.koin.compose.koinInject


data class VehicleItem(
    val id: String,
    val brand: String = "",
    val model: String,
    val plateNumber: String,
    val seatingCapacity: Int = 5,
    val photos: List<String> = emptyList(),
    val imageUrl: String? = photos.firstOrNull()
)

data class ProfileScreen(
    val fromPublishRide: Boolean = false
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val focusManager = LocalFocusManager.current
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        val drawerController = LocalDrawerController.current

        val primaryBlue = JukoPrimary

        val getProfileUseCase = koinInject<GetProfileUseCase>()
        val updateProfileUseCase = koinInject<UpdateProfileUseCase>()
        val createDriverDetailsUseCase = koinInject<CreateDriverDetailsUseCase>()
        val updateDriverDetailsUseCase = koinInject<UpdateDriverDetailsUseCase>()
        val deleteDriverVehicleUseCase = koinInject<DeleteDriverVehicleUseCase>()
        val getDriverVehicleUseCase = koinInject<GetDriverVehicleUseCase>()
        val deleteAccountUseCase = koinInject<DeleteAccountUseCase>()
        val logoutUseCase = koinInject<LogoutUseCase>()
        val profileRepository = koinInject<ProfileRepository>()
        var fullName by remember(DriverProfileManager.fullName) {
            mutableStateOf(DriverProfileManager.fullName)
        }
        var email by remember(DriverProfileManager.email) {
            mutableStateOf(DriverProfileManager.email)
        }
        var phoneCountryCode by remember(DriverProfileManager.phoneCountryCode) {
            mutableStateOf(DriverProfileManager.phoneCountryCode)
        }
        var phoneNumber by remember(DriverProfileManager.phoneNumber) {
            mutableStateOf(DriverProfileManager.phoneNumber)
        }
        var phoneError by remember { mutableStateOf<String?>(null) }
        var isSavingProfile by remember { mutableStateOf(false) }
        var showDeleteAccountDialog by remember { mutableStateOf(false) }
        var isDeletingAccount by remember { mutableStateOf(false) }
        var vehicleToDelete by remember { mutableStateOf<VehicleItem?>(null) }
        var isDeletingVehicle by remember { mutableStateOf(false) }

        var driverDetailId by remember(DriverProfileManager.driverDetailId) {
            mutableStateOf(DriverProfileManager.driverDetailId)
        }
        var drivingLicenseNumber by remember(DriverProfileManager.drivingLicenseNumber) {
            mutableStateOf(DriverProfileManager.drivingLicenseNumber ?: "")
        }
        var frontLicenceUri by remember(DriverProfileManager.frontLicenceUri) {
            mutableStateOf(DriverProfileManager.frontLicenceUri)
        }
        var backLicenceUri by remember(DriverProfileManager.backLicenceUri) {
            mutableStateOf(DriverProfileManager.backLicenceUri)
        }
        var selectedFrontLicenceImage by remember { mutableStateOf<ProfileImageData?>(null) }
        var selectedBackLicenceImage by remember { mutableStateOf<ProfileImageData?>(null) }
        var frontLicenceError by remember { mutableStateOf<String?>(null) }
        var backLicenceError by remember { mutableStateOf<String?>(null) }

        val frontLicencePickerLauncher = rememberPhotoPickerLauncher(
            onImagePicked = { picked ->
                frontLicenceUri = picked.displayUri
                selectedFrontLicenceImage = picked.imageData
                frontLicenceError = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Front licence photo selected")
                }
            },
            onError = { errorMsg ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(sanitizeErrorMessage(errorMsg, "Unable to load photo. Please try again."))
                }
            }
        )

        val backLicencePickerLauncher = rememberPhotoPickerLauncher(
            onImagePicked = { picked ->
                backLicenceUri = picked.displayUri
                selectedBackLicenceImage = picked.imageData
                backLicenceError = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Back licence photo selected")
                }
            },
            onError = { errorMsg ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(sanitizeErrorMessage(errorMsg, "Unable to load photo. Please try again."))
                }
            }
        )

        var vehicles by remember(DriverProfileManager.vehicles) {
            mutableStateOf(DriverProfileManager.vehicles)
        }
        var avatarUrl by remember(DriverProfileManager.profileImage) {
            mutableStateOf<String?>(DriverProfileManager.profileImage)
        }
        var selectedProfileImage by remember { mutableStateOf<ProfileImageData?>(null) }
        val photoPickerLauncher = rememberPhotoPickerLauncher(
            onImagePicked = { picked ->
                avatarUrl = picked.displayUri
                selectedProfileImage = picked.imageData
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Photo selected. Tap 'Save Changes' to update your profile.")
                }
            },
            onError = { errorMsg ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(sanitizeErrorMessage(errorMsg, "Unable to load photo. Please try again."))
                }
            }
        )
        var isDriver by remember(DriverProfileManager.isDriver) {
            mutableStateOf(DriverProfileManager.isDriver)
        }
        var avgRating by remember(DriverProfileManager.avgRating) {
            mutableStateOf(DriverProfileManager.avgRating)
        }
        var totalCompletedRides by remember(DriverProfileManager.totalCompletedRides) {
            mutableStateOf(DriverProfileManager.totalCompletedRides)
        }
        var isDriverVerified by remember(DriverProfileManager.isVerified) {
            mutableStateOf(DriverProfileManager.isVerified)
        }
        var memberSince by remember { mutableStateOf("Member since 2026") }
        var isLoadingProfile by remember { mutableStateOf(false) }
        var showLogoutDialog by remember { mutableStateOf(false) }

        val userInitials = fullName.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercase() }
            .joinToString("")
            .ifBlank { "U" }

        fun loadProfile(force: Boolean = false) {
            val hasData = DriverProfileManager.fullName.isNotBlank() ||
                    DriverProfileManager.email.isNotBlank()
            if (!hasData) {
                isLoadingProfile = true
            }
            coroutineScope.launch {
                getProfileUseCase(forceRefresh = force)
                    .onSuccess { profile ->
                        fullName = profile.name
                        email = profile.email
                        if (!profile.phoneNumber.isNullOrBlank()) {
                            phoneNumber = profile.phoneNumber.removePrefix("+91")
                            phoneCountryCode = "+91"
                        } else {
                            phoneNumber = ""
                        }
                        avatarUrl = profile.profileImage?.takeIf { it.isNotBlank() }?.let { img ->
                            if (img.startsWith("http://") || img.startsWith("https://")) img
                            else "${AppConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                        }
                        val driver = profile.driverDetail
                        if (driver != null) {
                            isDriver = true
                            driverDetailId = driver.id
                            drivingLicenseNumber = driver.drivingLicenseNumber ?: ""
                            frontLicenceUri = driver.drivingLicenseFrontImage?.takeIf { it.isNotBlank() }?.let { img ->
                                if (img.startsWith("http://") || img.startsWith("https://")) img
                                else "${AppConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                            }
                            backLicenceUri = driver.drivingLicenseBackImage?.takeIf { it.isNotBlank() }?.let { img ->
                                if (img.startsWith("http://") || img.startsWith("https://")) img
                                else "${AppConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                            }
                            isDriverVerified = driver.isVerified
                            avgRating = driver.avgRating?.takeIf { it.isNotBlank() && it != ".0" } ?: "5.0"
                            totalCompletedRides = driver.totalCompletedRides
                        } else {
                            isDriver = false
                            driverDetailId = null
                            drivingLicenseNumber = ""
                            frontLicenceUri = null
                            backLicenceUri = null
                            isDriverVerified = false
                            avgRating = "0.0"
                            totalCompletedRides = 0
                        }
                        val mappedVehicles = profile.driverVehicles.map { vDto ->
                            val existing = DriverProfileManager.vehicles.find {
                                it.id == vDto.id?.toString() || it.plateNumber == vDto.plateNumber
                            }
                            val domain = vDto.toDomain(AppConfig.baseUrl)
                            if (domain.photos.isNotEmpty() || domain.imageUrl != null) {
                                domain
                            } else if (existing != null && (existing.photos.isNotEmpty() || existing.imageUrl != null)) {
                                domain.copy(photos = existing.photos, imageUrl = existing.imageUrl)
                            } else {
                                domain
                            }
                        }
                        vehicles = mappedVehicles
                        DriverProfileManager.vehicles = mappedVehicles

                        // Auto-fetch full vehicle details including images for any vehicle lacking images
                        mappedVehicles.forEach { veh ->
                            val vId = veh.id.toIntOrNull()
                            if (vId != null && (veh.imageUrl == null || veh.photos.isEmpty())) {
                                coroutineScope.launch {
                                    getDriverVehicleUseCase(vId).onSuccess { fullVehicle ->
                                        val fullDomain = fullVehicle.toDomain(AppConfig.baseUrl)
                                        if (fullDomain.photos.isNotEmpty() || fullDomain.imageUrl != null) {
                                            vehicles = vehicles.map {
                                                if (it.id == veh.id) it.copy(
                                                    photos = fullDomain.photos,
                                                    imageUrl = fullDomain.imageUrl
                                                ) else it
                                            }
                                            DriverProfileManager.vehicles = vehicles
                                        }
                                    }
                                }
                            }
                        }
                        if (!profile.dateCreated.isNullOrBlank()) {
                            val year = profile.dateCreated.take(4)
                            memberSince = "Member since $year"
                        }
                    }
                isLoadingProfile = false
            }
        }

        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        val currentUserId by com.juko.app.core.data.AuthStateManager.currentUserId.collectAsState()

        LaunchedEffect(isLoggedIn, currentUserId) {
            if (isLoggedIn) {
                loadProfile(force = true)
            } else {
                fullName = ""
                email = ""
                phoneCountryCode = "+91"
                phoneNumber = ""
                phoneError = null
                avatarUrl = null
                selectedProfileImage = null
                driverDetailId = null
                drivingLicenseNumber = ""
                frontLicenceUri = null
                backLicenceUri = null
                selectedFrontLicenceImage = null
                selectedBackLicenceImage = null
                frontLicenceError = null
                backLicenceError = null
                vehicles = emptyList()
                isDriver = false
                avgRating = "0.0"
                totalCompletedRides = 0
                isDriverVerified = false
                memberSince = "Member since 2026"
            }
        }

        Scaffold(
            topBar = {
                Column {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = JukoSurface,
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
                                if (fromPublishRide || navigator.canPop) {
                                    IconButton(onClick = { navigator.pop() }) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.ArrowBack,
                                            contentDescription = "Back",
                                            tint = primaryBlue,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                } else {
                                    IconButton(onClick = { drawerController.open() }) {
                                        Icon(
                                            Icons.Outlined.Menu,
                                            contentDescription = "Menu",
                                            tint = primaryBlue,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "Profile",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(onClick = {
                                    navigator.push(
                                        PublicUserProfileScreen(
                                            userName = fullName.ifBlank { "User" },
                                            userAvatar = avatarUrl,
                                            role = if (isDriver) ProfileRole.DRIVER else ProfileRole.PASSENGER,
                                            rating = if (isDriver) (avgRating.toDoubleOrNull() ?: 5.0) else 5.0,
                                            ridesCount = totalCompletedRides,
                                            bio = if (isDriver) {
                                                "Daily commuter offering safe and comfortable carpooling to share travel costs and reduce traffic. Punctual departure and polite driving."
                                            } else {
                                                "Regular commuter traveling between regional stops and cities."
                                            },
                                            memberSince = memberSince,
                                            phoneVerified = phoneNumber.isNotBlank(),
                                            idVerified = if (isDriver) isDriverVerified else false,
                                            emailVerified = email.isNotBlank(),
                                            vehicleModel = if (isDriver) vehicles.firstOrNull()?.let { "${it.brand} ${it.model}".trim() } else null,
                                            vehiclePlate = if (isDriver) vehicles.firstOrNull()?.plateNumber else null,
                                            isOwnProfile = true
                                        )
                                    )
                                }) {
                                    Icon(
                                        Icons.Outlined.Visibility,
                                        contentDescription = "View Public Profile",
                                        tint = primaryBlue
                                    )
                                }

                                IconButton(onClick = {
                                    navigator.push(com.juko.app.feature.notifications.presentation.NotificationsScreen())
                                }) {
                                    Icon(
                                        Icons.Outlined.Notifications,
                                        contentDescription = "Notifications",
                                        tint = primaryBlue
                                    )
                                }
                            }
                        }
                    }
                    if (isLoadingProfile) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = primaryBlue
                        )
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
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = spacing.edgeMargin,
                    end = spacing.edgeMargin,
                    top = spacing.md,
                    bottom = spacing.md
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                // Profile Avatar with Edit Overlay
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            JukoAvatar(
                                imageUrl = avatarUrl,
                                initials = userInitials,
                                size = 120.dp,
                                modifier = Modifier
                                    .border(3.dp, JukoPrimary, CircleShape)
                                    .clip(CircleShape)
                                    .clickable {
                                        navigator.push(
                                            PublicUserProfileScreen(
                                                userName = fullName.ifBlank { "User" },
                                                userAvatar = avatarUrl,
                                                role = if (isDriver) ProfileRole.DRIVER else ProfileRole.PASSENGER,
                                                rating = if (isDriver) (avgRating.toDoubleOrNull() ?: 5.0) else 5.0,
                                                ridesCount = totalCompletedRides,
                                                bio = if (isDriver) {
                                                    "Daily commuter offering safe and comfortable carpooling to share travel costs and reduce traffic. Punctual departure and polite driving."
                                                } else {
                                                    "Regular commuter traveling between regional stops and cities."
                                                },
                                                memberSince = memberSince,
                                                phoneVerified = phoneNumber.isNotBlank(),
                                                idVerified = if (isDriver) isDriverVerified else false,
                                                emailVerified = email.isNotBlank(),
                                                vehicleModel = if (isDriver) vehicles.firstOrNull()?.let { "${it.brand} ${it.model}".trim() } else null,
                                                vehiclePlate = if (isDriver) vehicles.firstOrNull()?.plateNumber else null,
                                                isOwnProfile = true
                                            )
                                        )
                                    }
                            )
                            IconButton(
                                onClick = { photoPickerLauncher() },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(primaryBlue)
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = "Edit Photo",
                                    tint = JukoOnPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Ratings & Rides Card / Account Summary Card
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                navigator.push(
                                    PublicUserProfileScreen(
                                        userName = fullName.ifBlank { "User" },
                                        userAvatar = avatarUrl,
                                        role = if (isDriver) ProfileRole.DRIVER else ProfileRole.PASSENGER,
                                        rating = if (isDriver) (avgRating.toDoubleOrNull() ?: 5.0) else 5.0,
                                        ridesCount = totalCompletedRides,
                                        bio = if (isDriver) {
                                            "Daily commuter offering safe and comfortable carpooling to share travel costs and reduce traffic. Punctual departure and polite driving."
                                        } else {
                                            "Regular commuter traveling between regional stops and cities."
                                        },
                                        memberSince = memberSince,
                                        phoneVerified = phoneNumber.isNotBlank(),
                                        idVerified = if (isDriver) isDriverVerified else false,
                                        emailVerified = email.isNotBlank(),
                                        vehicleModel = if (isDriver) vehicles.firstOrNull()?.let { "${it.brand} ${it.model}".trim() } else null,
                                        vehiclePlate = if (isDriver) vehicles.firstOrNull()?.plateNumber else null,
                                        isOwnProfile = true
                                    )
                                )
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurfaceContainerLow,
                        shadowElevation = 0.dp,
                        border = BorderStroke(1.dp, JukoOutlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isDriver) {
                                val ratingNum = avgRating.toDoubleOrNull() ?: 0.0
                                if (ratingNum > 0.0) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(5) {
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = null,
                                                tint = JukoWarning,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${avgRating.ifBlank { "5.0" }} Â· $totalCompletedRides rides completed",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Text(
                                        text = "$totalCompletedRides rides completed",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Surface(
                                    color = JukoSuccessContainer,
                                    shape = RoundedCornerShape(percent = 50)
                                ) {
                                    Text(
                                        text = "PASSENGER",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = JukoSuccess
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = JukoBrandTint,
                                    shape = RoundedCornerShape(percent = 50)
                                ) {
                                    Text(
                                        text = memberSince,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Surface(
                                    color = JukoSurfaceContainerHigh,
                                    shape = RoundedCornerShape(percent = 50)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Visibility,
                                            contentDescription = null,
                                            tint = primaryBlue,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "View Public Profile",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = primaryBlue,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Personal Details Form
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        // Full Name
                        JukoTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = "FULL NAME",
                            placeholder = "Enter full name",
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Email (account identity, not updated via profile endpoint)
                        JukoTextField(
                            value = email,
                            onValueChange = { /* read only */ },
                            label = "EMAIL ADDRESS",
                            readOnly = true,
                            enabled = false,
                            placeholder = "name@example.com",
                            trailingIcon = {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = "Email is managed via account security",
                                    tint = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Phone with Country Code & Verified Pill
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "PHONE NUMBER",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.width(64.dp).height(56.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, JukoOutlineVariant),
                                    color = JukoSurface
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = phoneCountryCode,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = phoneNumber,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }.take(10)
                                        phoneNumber = digits
                                        phoneError = if (digits.isNotEmpty() && digits.length < 10) "Phone number must be exactly 10 digits" else null
                                    },
                                    isError = phoneError != null,
                                    modifier = Modifier.weight(1f).height(56.dp).bringIntoViewOnFocus(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Phone,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { focusManager.clearFocus() }
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = Color.White,
                                        errorCursorColor = Color.White
                                    ),
                                    trailingIcon = {
                                        Surface(
                                            color = if (phoneNumber.length == 10) JukoBrandTint else JukoSurfaceContainerLow,
                                            shape = RoundedCornerShape(percent = 50),
                                            modifier = Modifier.padding(end = 6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Verified,
                                                    contentDescription = null,
                                                    tint = if (phoneNumber.length == 10) primaryBlue else JukoOnSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = if (phoneNumber.length == 10) "Verified" else "10 digits",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = if (phoneNumber.length == 10) primaryBlue else JukoOnSurfaceVariant,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                            if (phoneError != null) {
                                Text(
                                    text = phoneError ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Driver Licence Verification Section (Shown if user is a driver or onboarding from publish ride)
                if (isDriver || fromPublishRide) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Driver Licence Verification",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isDriverVerified) {
                                    Surface(
                                        color = JukoSuccessContainer,
                                        shape = RoundedCornerShape(percent = 50)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Verified,
                                                contentDescription = null,
                                                tint = JukoSuccess,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Verified",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = JukoSuccess,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }


                            // Front Licence Card
                            LicenceUploadCard(
                                label = "Driver Licence — Front",
                                imageUri = frontLicenceUri,
                                isRequired = true,
                                errorMessage = frontLicenceError,
                                onUploadClick = { 
                                    frontLicenceError = null
                                    frontLicencePickerLauncher() 
                                },
                                onRetake = { 
                                    frontLicenceError = null
                                    frontLicencePickerLauncher() 
                                },
                                onRemove = { 
                                    frontLicenceUri = null
                                    selectedFrontLicenceImage = null
                                    DriverProfileManager.frontLicenceUri = null
                                    if (isDriver || fromPublishRide) {
                                        frontLicenceError = "Front photo of driving licence is required"
                                    }
                                }
                            )

                            // Back Licence Card
                            LicenceUploadCard(
                                label = "Driver Licence — Back",
                                imageUri = backLicenceUri,
                                isRequired = true,
                                errorMessage = backLicenceError,
                                onUploadClick = { 
                                    backLicenceError = null
                                    backLicencePickerLauncher() 
                                },
                                onRetake = { 
                                    backLicenceError = null
                                    backLicencePickerLauncher() 
                                },
                                onRemove = { 
                                    backLicenceUri = null
                                    selectedBackLicenceImage = null
                                    DriverProfileManager.backLicenceUri = null
                                    if (isDriver || fromPublishRide) {
                                        backLicenceError = "Back photo of driving licence is required"
                                    }
                                }
                            )
                        }
                    }
                }

                // My Vehicles Section (Shown only if user is a driver)
                if (isDriver) {
                    item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "My Vehicles",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Show Add Vehicle (+) button ONLY when NO vehicle is added
                            if (vehicles.isEmpty()) {
                                IconButton(
                                    onClick = {
                                        navigator.push(
                                            AddVehicleScreen(existingVehicle = null) { newVehicle ->
                                                vehicles = listOf(newVehicle)
                                                DriverProfileManager.vehicles = vehicles
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Vehicle '${newVehicle.model}' added successfully.")
                                                }
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(primaryBlue)
                                ) {
                                    Icon(
                                        Icons.Outlined.Add,
                                        contentDescription = "Add Vehicle",
                                        tint = JukoOnPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (vehicles.isEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        navigator.push(
                                            AddVehicleScreen(existingVehicle = null) { newVehicle ->
                                                vehicles = listOf(newVehicle)
                                                DriverProfileManager.vehicles = vehicles
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Vehicle '${newVehicle.model}' added successfully.")
                                                }
                                            }
                                        )
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = JukoBrandTint,
                                border = BorderStroke(1.dp, JukoOutlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, tint = primaryBlue)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Add Vehicle (No vehicle added)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryBlue
                                    )
                                }
                            }
                        } else {
                            // Horizontal list of Vehicles
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                items(vehicles) { vehicle ->
                                    VehicleCard(
                                        vehicle = vehicle,
                                        onEditClick = {
                                            navigator.push(
                                                AddVehicleScreen(existingVehicle = vehicle) { updatedVehicle ->
                                                    vehicles = vehicles.map { if (it.id == updatedVehicle.id) updatedVehicle else it }
                                                    DriverProfileManager.vehicles = vehicles
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar("Vehicle updated successfully.")
                                                    }
                                                }
                                            )
                                        },
                                        onDeleteClick = {
                                            vehicleToDelete = vehicle
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

                // Save Changes Button
                item {
                    JukoButton(
                        text = "Save Changes",
                        isLoading = isSavingProfile,
                        onClick = {
                            if (fullName.isBlank()) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Full name cannot be blank")
                                }
                                return@JukoButton
                            }
                            if (phoneNumber.length != 10) {
                                phoneError = "Phone number must be exactly 10 digits"
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Please enter a valid 10-digit phone number")
                                }
                                return@JukoButton
                            }

                            // Validate Driver Licence photos (Both Front and Back are mandatory)
                            val hasDriverDetails = isDriver || fromPublishRide ||
                                    drivingLicenseNumber.isNotBlank() ||
                                    selectedFrontLicenceImage != null ||
                                    selectedBackLicenceImage != null ||
                                    !frontLicenceUri.isNullOrBlank() ||
                                    !backLicenceUri.isNullOrBlank()

                            if (hasDriverDetails) {
                                val hasFront = selectedFrontLicenceImage != null || !frontLicenceUri.isNullOrBlank()
                                val hasBack = selectedBackLicenceImage != null || !backLicenceUri.isNullOrBlank()
                                if (!hasFront || !hasBack) {
                                    frontLicenceError = if (!hasFront) "Front photo of driving licence is required" else null
                                    backLicenceError = if (!hasBack) "Back photo of driving licence is required" else null
                                    coroutineScope.launch {
                                        val msg = when {
                                            !hasFront && !hasBack -> "Both Front and Back photos of your Driving Licence are required."
                                            !hasFront -> "Front photo of your Driving Licence is required."
                                            else -> "Back photo of your Driving Licence is required."
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                    return@JukoButton
                                }
                            }


                            val formattedPhone = "$phoneCountryCode${phoneNumber.trim()}"

                            isSavingProfile = true
                            coroutineScope.launch {
                                val userResult = updateProfileUseCase(
                                    name = fullName.trim(),
                                    phoneNumber = formattedPhone,
                                    dob = null,
                                    gender = null,
                                    profileImage = selectedProfileImage
                                )

                                if (userResult.isFailure) {
                                    isSavingProfile = false
                                    val msg = userResult.exceptionOrNull()?.message ?: "We couldn't update your profile. Please try again."
                                    snackbarHostState.showSnackbar(msg)
                                    return@launch
                                }

                                val updatedUser = userResult.getOrThrow()
                                selectedProfileImage = null
                                fullName = updatedUser.name
                                if (!updatedUser.phoneNumber.isNullOrBlank()) {
                                    phoneNumber = updatedUser.phoneNumber.removePrefix("+91")
                                }

                                val resolvedImage = updatedUser.profileImage?.takeIf { it.isNotBlank() }?.let { img ->
                                    if (img.startsWith("http://") || img.startsWith("https://")) img
                                    else "${AppConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                                }
                                if (resolvedImage != null) {
                                    avatarUrl = resolvedImage
                                }

                                val hasDriverDetailsToSave = drivingLicenseNumber.isNotBlank() ||
                                        selectedFrontLicenceImage != null ||
                                        selectedBackLicenceImage != null

                                if (hasDriverDetailsToSave) {
                                    val currentDriverId = driverDetailId
                                    val driverResult = if (currentDriverId != null) {
                                        updateDriverDetailsUseCase(
                                            id = currentDriverId,
                                            drivingLicenseNumber = drivingLicenseNumber.trim(),
                                            frontImage = selectedFrontLicenceImage,
                                            backImage = selectedBackLicenceImage,
                                            frontImageUri = if (selectedFrontLicenceImage == null) frontLicenceUri else null,
                                            backImageUri = if (selectedBackLicenceImage == null) backLicenceUri else null
                                        )
                                    } else {
                                        createDriverDetailsUseCase(
                                            drivingLicenseNumber = drivingLicenseNumber.trim(),
                                            frontImage = selectedFrontLicenceImage,
                                            backImage = selectedBackLicenceImage,
                                            frontImageUri = if (selectedFrontLicenceImage == null) frontLicenceUri else null,
                                            backImageUri = if (selectedBackLicenceImage == null) backLicenceUri else null
                                        )
                                    }

                                    isSavingProfile = false

                                    driverResult.onSuccess { driverData ->
                                        selectedFrontLicenceImage = null
                                        selectedBackLicenceImage = null
                                        isDriver = true
                                        driverDetailId = driverData.id ?: driverDetailId
                                        drivingLicenseNumber = driverData.drivingLicenseNumber ?: drivingLicenseNumber
                                        if (!driverData.drivingLicenseFrontImage.isNullOrBlank()) {
                                            frontLicenceUri = driverData.drivingLicenseFrontImage.let { img ->
                                                if (img.startsWith("http://") || img.startsWith("https://")) img
                                                else "${AppConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                                            }
                                        }
                                        if (!driverData.drivingLicenseBackImage.isNullOrBlank()) {
                                            backLicenceUri = driverData.drivingLicenseBackImage.let { img ->
                                                if (img.startsWith("http://") || img.startsWith("https://")) img
                                                else "${AppConfig.baseUrl.trimEnd('/')}/${img.trimStart('/')}"
                                            }
                                        }
                                        isDriverVerified = driverData.isVerified

                                        // Persist driver-specific local states
                                        DriverProfileManager.isDriver = true
                                        DriverProfileManager.driverDetailId = driverDetailId
                                        DriverProfileManager.drivingLicenseNumber = drivingLicenseNumber
                                        DriverProfileManager.frontLicenceUri = frontLicenceUri
                                        DriverProfileManager.backLicenceUri = backLicenceUri
                                        DriverProfileManager.vehicles = vehicles

                                        if (fromPublishRide && navigator.canPop) {
                                            navigator.pop()
                                        } else {
                                            snackbarHostState.showSnackbar("Profile and driver details saved successfully.")
                                        }
                                    }.onFailure { error ->
                                        val msg = error.toUserFriendlyMessage("We couldn't save your driving licence details. Please check your photos and try again.")
                                        snackbarHostState.showSnackbar("Your profile was updated, but some details couldn't be saved.")
                                    }
                                } else {
                                    isSavingProfile = false
                                    // Also persist driver-specific local states
                                    DriverProfileManager.frontLicenceUri = frontLicenceUri
                                    DriverProfileManager.backLicenceUri = backLicenceUri
                                    DriverProfileManager.vehicles = vehicles

                                    if (fromPublishRide && navigator.canPop) {
                                        navigator.pop()
                                    } else {
                                        snackbarHostState.showSnackbar("Profile changes saved successfully.")
                                    }
                                }
                            }
                        },
                        leadingIcon = { Icon(Icons.Outlined.CheckCircle, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Log Out Button
                if (!fromPublishRide) {
                    item {
                        OutlinedButton(
                            onClick = { showLogoutDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = JukoError
                            ),
                            border = BorderStroke(1.dp, JukoErrorContainer)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                tint = JukoError,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Log Out",
                                fontWeight = FontWeight.Bold,
                                color = JukoError,
                                fontSize = 15.sp
                            )
                        }
                    }

                    if (!fromPublishRide) {
                        item {
                            Spacer(modifier = Modifier.height(spacing.xs))
                            TextButton(
                                onClick = { showDeleteAccountDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = JukoError
                                )
                            ) {
                                Icon(
                                    Icons.Outlined.PersonOff,
                                    contentDescription = null,
                                    tint = JukoError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Delete My Account",
                                    fontWeight = FontWeight.SemiBold,
                                    color = JukoError,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showLogoutDialog) {
            AlertDialog(
                onDismissRequest = { showLogoutDialog = false },
                icon = {
                    Icon(
                        Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        tint = primaryBlue,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        "Log Out of Juko?",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                text = {
                    Text("Are you sure you want to log out? You will need to enter your credentials to sign in again.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showLogoutDialog = false
                            coroutineScope.launch {
                                logoutUseCase()
                                profileRepository.clearCache()
                                com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                    ) {
                        Text("Log Out")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogoutDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showDeleteAccountDialog) {
            AlertDialog(
                onDismissRequest = {
                    if (!isDeletingAccount) showDeleteAccountDialog = false
                },
                icon = {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = JukoError,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        "Delete Your Account?",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = JukoError
                    )
                },
                text = {
                    Text("Deactivating your account will permanently remove your ride postings, booking history, ratings, and profile details. You will be logged out immediately.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            isDeletingAccount = true
                            coroutineScope.launch {
                                val result = deleteAccountUseCase()
                                isDeletingAccount = false
                                result.onSuccess {
                                    showDeleteAccountDialog = false
                                    profileRepository.clearCache()
                                    com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                                    if (navigator.canPop) {
                                        navigator.pop()
                                    }
                                }.onFailure { error ->
                                    showDeleteAccountDialog = false
                                    snackbarHostState.showSnackbar(
                                        error.toUserFriendlyMessage("Unable to delete account. Please try again.")
                                    )
                                }
                            }
                        },
                        enabled = !isDeletingAccount,
                        colors = ButtonDefaults.buttonColors(containerColor = JukoErrorContainer, contentColor = JukoOnErrorContainer)
                    ) {
                        if (isDeletingAccount) {
                            CircularProgressIndicator(
                                color = JukoOnErrorContainer,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text("Permanently Delete Account")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDeleteAccountDialog = false },
                        enabled = !isDeletingAccount
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (vehicleToDelete != null) {
            val toDelete = vehicleToDelete!!
            AlertDialog(
                onDismissRequest = {
                    if (!isDeletingVehicle) vehicleToDelete = null
                },
                icon = {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = JukoError,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        "Delete Vehicle?",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                text = {
                    Text("Are you sure you want to remove ${toDelete.model}? This action cannot be undone.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val vehicleId = toDelete.id.toIntOrNull()
                            if (vehicleId != null) {
                                isDeletingVehicle = true
                                coroutineScope.launch {
                                    val result = deleteDriverVehicleUseCase(vehicleId)
                                    isDeletingVehicle = false
                                    vehicleToDelete = null
                                    result.onSuccess {
                                        vehicles = vehicles.filter { it.id != toDelete.id }
                                        DriverProfileManager.vehicles = vehicles
                                        snackbarHostState.showSnackbar("Vehicle deleted successfully")
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.toUserFriendlyMessage("Unable to delete vehicle. Please try again."))
                                    }
                                }
                            } else {
                                vehicles = vehicles.filter { it.id != toDelete.id }
                                DriverProfileManager.vehicles = vehicles
                                vehicleToDelete = null
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Vehicle removed")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JukoErrorContainer, contentColor = JukoOnErrorContainer),
                        enabled = !isDeletingVehicle
                    ) {
                        if (isDeletingVehicle) {
                            CircularProgressIndicator(
                                color = JukoOnErrorContainer,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text("Delete")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { vehicleToDelete = null },
                        enabled = !isDeletingVehicle
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun LicenceUploadCard(
    label: String,
    imageUri: String?,
    isRequired: Boolean = false,
    errorMessage: String? = null,
    onUploadClick: () -> Unit,
    onRetake: () -> Unit,
    onRemove: () -> Unit
) {
    val spacing = LocalSpacing.current
    val hasError = errorMessage != null && imageUri.isNullOrBlank()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = JukoSurface,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, if (hasError) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else JukoBrandTint)
    ) {
        Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasError) MaterialTheme.colorScheme.error else JukoOnSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                if (isRequired) {
                    Text(
                        text = "*",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (imageUri.isNullOrBlank()) {
                // Dashed Upload Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (hasError) JukoErrorContainer else JukoSurfaceContainerLow)
                        .drawBehind {
                            val stroke = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                            )
                            drawRoundRect(
                                color = if (hasError) JukoError else JukoOutlineVariant,
                                style = stroke
                            )
                        }
                        .clickable { onUploadClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.AddAPhoto,
                            contentDescription = null,
                            tint = if (hasError) JukoError else JukoOnSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (hasError) "Photo required — Tap to upload" else "Upload / take photo",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasError) JukoError else JukoOnSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                }
            } else {
                // Uploaded Preview with Actions
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(JukoSurfaceContainerLow),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = label,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = onRetake,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, JukoOutlineVariant)
                        ) {
                            Text("Retake", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        OutlinedButton(
                            onClick = onRemove,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        ) {
                            Text("Remove", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleCard(
    vehicle: VehicleItem,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val spacing = LocalSpacing.current
    Surface(
        modifier = Modifier
            .width(220.dp)
            .clickable { onEditClick() },
        shape = RoundedCornerShape(12.dp),
        color = JukoSurface,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, JukoBrandTint)
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(JukoSurfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                val rawPhotoUrl = vehicle.imageUrl?.takeIf { it.isNotBlank() } ?: vehicle.photos.firstOrNull()?.takeIf { it.isNotBlank() }
                val resolvedPhotoUrl = rawPhotoUrl?.let { url ->
                    val trimmed = url.trim()
                    if (trimmed.contains("localhost:8000") || trimmed.contains("127.0.0.1:8000")) {
                        val path = trimmed.substringAfter(":8000")
                        "${AppConfig.baseUrl.trimEnd('/')}/${path.trimStart('/')}"
                    } else if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("content://") || trimmed.startsWith("file://")) {
                        trimmed
                    } else {
                        "${AppConfig.baseUrl.trimEnd('/')}/${trimmed.trimStart('/')}"
                    }
                }

                if (!resolvedPhotoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = resolvedPhotoUrl,
                        contentDescription = vehicle.model,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Outlined.DirectionsCar,
                        contentDescription = null,
                        tint = JukoPrimary,
                        modifier = Modifier.size(44.dp)
                    )
                }

                // Edit Action (top-left)
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(JukoSurfaceContainerHigh)
                        .border(1.dp, JukoOutlineVariant, CircleShape)
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit Vehicle",
                        tint = JukoPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }

                // Delete Action (top-right)
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(JukoSurfaceContainerHigh)
                        .border(1.dp, JukoOutlineVariant, CircleShape)
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Remove Vehicle",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Vehicle Title
            Text(
                text = vehicle.model,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${vehicle.seatingCapacity}-Seater",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = JukoOnSurfaceVariant
                )
                Surface(
                    color = JukoBrandTint,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = vehicle.plateNumber,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}


