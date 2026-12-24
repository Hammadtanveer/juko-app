package com.juko.app.feature.profile.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import com.juko.app.core.config.AppConfig
import com.juko.app.core.network.dto.toDomain
import com.juko.app.core.presentation.components.JukoButton
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import com.juko.app.core.util.ProfileImageData
import com.juko.app.core.util.rememberPhotoPickerLauncher
import com.juko.app.core.util.sanitizeErrorMessage
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.notifications.presentation.NotificationsScreen
import com.juko.app.feature.profile.domain.usecase.CreateDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.GetDriverVehicleUseCase
import com.juko.app.feature.profile.domain.usecase.UpdateDriverVehicleUseCase
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

data class AddVehicleScreen(
    val existingVehicle: VehicleItem? = null,
    val onVehicleSaved: (VehicleItem) -> Unit
) : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val rootNavigator = com.juko.app.core.presentation.components.LocalRootNavigator.current
        val spacing = LocalSpacing.current
        val primaryBlue = JukoPrimary

        val createDriverVehicleUseCase = koinInject<CreateDriverVehicleUseCase>()
        val getDriverVehicleUseCase = koinInject<GetDriverVehicleUseCase>()
        val updateDriverVehicleUseCase = koinInject<UpdateDriverVehicleUseCase>()
        val coroutineScope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        var isSaving by remember { mutableStateOf(false) }

        val isEditMode = existingVehicle != null

        // Initial values extracted from existingVehicle if in Edit mode
        val brands = listOf("Toyota", "Honda", "Maruti Suzuki", "Hyundai", "Tata", "Mahindra", "Kia", "MG", "Tesla", "Ford", "Other")
        
        var selectedBrand by remember {
            mutableStateOf(
                if (existingVehicle != null && existingVehicle.brand.isNotBlank()) {
                    existingVehicle.brand
                } else if (existingVehicle != null) {
                    brands.firstOrNull { existingVehicle.model.startsWith(it, ignoreCase = true) } ?: "Toyota"
                } else {
                    "Toyota"
                }
            )
        }
        var brandExpanded by remember { mutableStateOf(false) }

        var model by remember {
            mutableStateOf(
                if (existingVehicle != null) {
                    existingVehicle.model.removePrefix(selectedBrand).trim()
                } else {
                    ""
                }
            )
        }
        var plateNumber by remember { mutableStateOf(existingVehicle?.plateNumber ?: "") }
        var seatingCapacity by remember {
            mutableStateOf(existingVehicle?.seatingCapacity?.takeIf { it == 4 || it == 7 } ?: 4)
        }
        var hasRoofRack by remember { mutableStateOf(false) }

        // Photos list (up to 3 photos)
        var photos by remember {
            mutableStateOf(
                if (existingVehicle != null && existingVehicle.photos.isNotEmpty()) {
                    existingVehicle.photos
                } else if (existingVehicle?.imageUrl != null) {
                    listOf(existingVehicle.imageUrl)
                } else {
                    emptyList()
                }
            )
        }
        var pickedPhotosData by remember { mutableStateOf<List<ProfileImageData?>>(emptyList()) }

        LaunchedEffect(existingVehicle?.id) {
            val vehicleId = existingVehicle?.id?.toIntOrNull()
            if (vehicleId != null) {
                val result = getDriverVehicleUseCase(vehicleId)
                result.onSuccess { fetchedVehicle ->
                    val domain = fetchedVehicle.toDomain(AppConfig.baseUrl)
                    if (domain.photos.isNotEmpty()) {
                        photos = domain.photos
                    }
                    if (domain.brand.isNotBlank()) {
                        selectedBrand = domain.brand
                    }
                    if (domain.model.isNotBlank()) {
                        model = domain.model
                    }
                    if (domain.plateNumber.isNotBlank()) {
                        plateNumber = domain.plateNumber
                    }
                    seatingCapacity = domain.seatingCapacity
                    hasRoofRack = fetchedVehicle.hasRoofRack
                }
            }
        }

        val photoPickerLauncher = rememberPhotoPickerLauncher(
            onImagePicked = { picked ->
                if (photos.size < 3) {
                    photos = photos + picked.displayUri
                    pickedPhotosData = pickedPhotosData + picked.imageData
                }
            },
            onError = { errorMsg ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(sanitizeErrorMessage(errorMsg, "We couldn't load this photo. Please try again."))
                }
            }
        )

        var validationError by remember { mutableStateOf<String?>(null) }
        val scrollState = rememberScrollState()

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp
                ) {
                    Column {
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
                                Text(
                                    text = "Juko",
                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = primaryBlue
                                )
                            }

                            com.juko.app.core.presentation.components.NotificationBellButton(
                                onClick = {
                                    com.juko.app.core.presentation.components.openNotificationsScreen(navigator, rootNavigator)
                                },
                                tint = primaryBlue
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.navigationBars
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(horizontal = spacing.edgeMargin)
                    .padding(top = spacing.md, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                // Header Row with Back Button and Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    modifier = Modifier.padding(bottom = spacing.xs)
                ) {
                    IconButton(onClick = { navigator.pop() }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (isEditMode) "Edit Vehicle" else "Add Vehicle",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Form Canvas Card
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
                        // Vehicle Photos Section (Max 3 Photos)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "VEHICLE PHOTOS (MAX 3)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${photos.size}/3 uploaded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (photos.size == 3) JukoSuccess else primaryBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Photos Row with Thumbnails & Add Slot
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                // Existing / Added Photos Thumbnails
                                itemsIndexed(photos) { index, photoUrl ->
                                    Box(
                                        modifier = Modifier
                                            .size(width = 110.dp, height = 90.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.fillMaxSize(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = JukoBrandTint,
                                            border = BorderStroke(1.dp, primaryBlue.copy(alpha = 0.3f))
                                        ) {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (photoUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = photoUrl,
                                                        contentDescription = "Vehicle Photo ${index + 1}",
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(RoundedCornerShape(10.dp)),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Icon(
                                                            Icons.Outlined.DirectionsCar,
                                                            contentDescription = null,
                                                            tint = primaryBlue,
                                                            modifier = Modifier.size(32.dp)
                                                        )
                                                        Text(
                                                            text = "Photo ${index + 1}",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            color = primaryBlue,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Delete Badge
                                        IconButton(
                                            onClick = {
                                                photos = photos.filterIndexed { i, _ -> i != index }
                                                if (index < pickedPhotosData.size) {
                                                    pickedPhotosData = pickedPhotosData.filterIndexed { i, _ -> i != index }
                                                }
                                            },
                                            modifier = Modifier
                                                .size(24.dp)
                                                .align(Alignment.TopEnd)
                                                .offset(x = 4.dp, y = (-4).dp)
                                                .clip(CircleShape)
                                                .background(JukoError)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Remove photo",
                                                tint = JukoOnError,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                // Add Photo Slot (if less than 3)
                                if (photos.size < 3) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 110.dp, height = 90.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(JukoSurfaceContainerLow)
                                                .drawBehind {
                                                    val stroke = Stroke(
                                                        width = 2.dp.toPx(),
                                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                                                    )
                                                    drawRoundRect(color = JukoOutlineVariant, style = stroke)
                                                }
                                                .clickable {
                                                    photoPickerLauncher()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.AddAPhoto,
                                                    contentDescription = null,
                                                    tint = primaryBlue,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                                Text(
                                                    text = "Add Photo",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = primaryBlue
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Brand Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "BRAND",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ExposedDropdownMenuBox(
                                expanded = brandExpanded,
                                onExpandedChange = { brandExpanded = !brandExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedBrand,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brandExpanded) },
                                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = JukoSurfaceContainerHigh,
                                        unfocusedContainerColor = JukoSurfaceContainerHigh,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        focusedBorderColor = primaryBlue,
                                        unfocusedBorderColor = JukoOutlineVariant
                                    )
                                )
                                ExposedDropdownMenu(
                                    expanded = brandExpanded,
                                    onDismissRequest = { brandExpanded = false }
                                ) {
                                    brands.forEach { brandOption ->
                                        DropdownMenuItem(
                                            text = { Text(brandOption) },
                                            onClick = {
                                                selectedBrand = brandOption
                                                brandExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Model Input
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "MODEL",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = model,
                                onValueChange = { model = it },
                                placeholder = { Text("e.g. Camry / City / Dzire / Creta") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(),
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = JukoSurfaceContainerHigh,
                                    unfocusedContainerColor = JukoSurfaceContainerHigh,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = primaryBlue,
                                    unfocusedBorderColor = JukoOutlineVariant,
                                    cursorColor = Color.White,
                                    errorCursorColor = Color.White
                                )
                            )
                        }

                        // Registration Plate
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "REGISTRATION PLATE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = plateNumber,
                                onValueChange = { plateNumber = it.uppercase() },
                                placeholder = { Text("e.g. DL-01-AB-1234") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters
                                ),
                                modifier = Modifier.fillMaxWidth().bringIntoViewOnFocus(),
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = JukoSurfaceContainerHigh,
                                    unfocusedContainerColor = JukoSurfaceContainerHigh,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = primaryBlue,
                                    unfocusedBorderColor = JukoOutlineVariant,
                                    cursorColor = Color.White,
                                    errorCursorColor = Color.White
                                )
                            )
                        }

                        // Seating Capacity (Fixed 5-Seater vs 7-Seater Selector)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "SEATING CAPACITY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                // 4-Seater Option Pill
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { seatingCapacity = 4 },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (seatingCapacity == 4) primaryBlue else JukoSurfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (seatingCapacity == 4) primaryBlue else JukoOutlineVariant
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.DirectionsCar,
                                                contentDescription = null,
                                                tint = if (seatingCapacity == 4) JukoOnPrimary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "4-Seater",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (seatingCapacity == 4) JukoOnPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                // 7-Seater Option Pill
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { seatingCapacity = 7 },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (seatingCapacity == 7) primaryBlue else JukoSurfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        if (seatingCapacity == 7) primaryBlue else JukoOutlineVariant
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.AirportShuttle,
                                                contentDescription = null,
                                                tint = if (seatingCapacity == 7) JukoOnPrimary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "7-Seater",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (seatingCapacity == 7) JukoOnPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = if (seatingCapacity <= 4) "Supports up to 4 passenger seats" else "Supports up to 6 passenger seats",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = JukoOnSurfaceVariant
                            )
                        }

                        // Roof Rack Toggle
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "ROOF RACK (OPTIONAL)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = JukoSurfaceContainerLow,
                                border = BorderStroke(1.dp, JukoOutlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = spacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Has luggage roof carrier",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Switch(
                                        checked = hasRoofRack,
                                        onCheckedChange = { hasRoofRack = it }
                                    )
                                }
                            }
                        }

                        // Validation Error if any
                        if (validationError != null) {
                            Text(
                                text = validationError ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                // Save / Update Vehicle Button
                JukoButton(
                    text = if (isSaving) "Saving..." else if (isEditMode) "Update Vehicle" else "Save Car",
                    enabled = !isSaving,
                    onClick = {
                        if (model.isBlank()) {
                            validationError = "Please enter the vehicle model"
                            return@JukoButton
                        }
                        if (plateNumber.isBlank()) {
                            validationError = "Please enter the registration plate number"
                            return@JukoButton
                        }

                        // Concatenate Brand + Model
                        val finalModelName = "${selectedBrand.trim()} ${model.trim()}"
                        val finalPlate = plateNumber.trim().uppercase()

                        if (existingVehicle != null) {
                            val vehicleId = existingVehicle.id.toIntOrNull()
                            if (vehicleId != null) {
                                isSaving = true
                                validationError = null
                                coroutineScope.launch {
                                    val validImageFiles = pickedPhotosData.filterNotNull().filter { it.bytes.isNotEmpty() }
                                    val result = updateDriverVehicleUseCase(
                                        id = vehicleId,
                                        plateNumber = finalPlate,
                                        seatsCapacity = seatingCapacity,
                                        name = finalModelName,
                                        hasRoofRack = hasRoofRack,
                                        images = photos,
                                        imageFiles = validImageFiles
                                    )
                                    isSaving = false
                                    result.onSuccess { updatedDto ->
                                        val item = updatedDto.toDomain(AppConfig.baseUrl).copy(
                                            brand = selectedBrand,
                                            photos = photos,
                                            imageUrl = photos.firstOrNull() ?: existingVehicle.imageUrl
                                        )
                                        onVehicleSaved(item)
                                        navigator.pop()
                                    }.onFailure { error ->
                                        val msg = error.toUserFriendlyMessage("We couldn't update your vehicle. Please try again.")
                                        validationError = msg
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            } else {
                                val vehicleItem = VehicleItem(
                                    id = existingVehicle.id,
                                    brand = selectedBrand,
                                    model = finalModelName,
                                    plateNumber = finalPlate,
                                    seatingCapacity = seatingCapacity,
                                    photos = photos,
                                    imageUrl = photos.firstOrNull() ?: existingVehicle.imageUrl
                                )
                                onVehicleSaved(vehicleItem)
                                navigator.pop()
                            }
                        } else {
                            isSaving = true
                            validationError = null
                            coroutineScope.launch {
                                val validImageFiles = pickedPhotosData.filterNotNull().filter { it.bytes.isNotEmpty() }
                                val result = createDriverVehicleUseCase(
                                    plateNumber = finalPlate,
                                    seatsCapacity = seatingCapacity,
                                    name = finalModelName,
                                    hasRoofRack = hasRoofRack,
                                    images = photos,
                                    imageFiles = validImageFiles
                                )
                                isSaving = false
                                result.onSuccess { createdDto ->
                                    val domain = createdDto.toDomain(AppConfig.baseUrl)
                                    val item = domain.copy(
                                        brand = selectedBrand,
                                        photos = if (domain.photos.isNotEmpty()) domain.photos else photos,
                                        imageUrl = domain.imageUrl ?: photos.firstOrNull()
                                    )
                                    onVehicleSaved(item)
                                    navigator.pop()
                                }.onFailure { error ->
                                    val msg = error.toUserFriendlyMessage("We couldn't save your vehicle details. Please try again.")
                                    validationError = msg
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = spacing.sm)
                )
            }
        }
    }
}
