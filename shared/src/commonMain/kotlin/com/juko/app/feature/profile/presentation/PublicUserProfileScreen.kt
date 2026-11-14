package com.juko.app.feature.profile.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.core.presentation.components.JukoButton
import com.juko.app.feature.inbox.presentation.ChatScreen

enum class ProfileRole {
    PASSENGER,
    DRIVER
}

data class PublicUserProfileScreen(
    val userName: String,
    val userAvatar: String? = null,
    val role: ProfileRole = ProfileRole.PASSENGER,
    val rating: Double = 5.0,
    val ridesCount: Int = 0,
    val bio: String? = null,
    val memberSince: String = "Active Member",
    val phoneVerified: Boolean = true,
    val idVerified: Boolean = true,
    val emailVerified: Boolean = true,
    val vehicleModel: String? = null,
    val vehiclePlate: String? = null,
    val boardingStop: String? = null,
    val seatsBooked: Int? = null,
    val isOwnProfile: Boolean = false,
    val userId: Int = 0,
    val rideId: Int = 0
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val primaryBlue = JukoPrimary

        val defaultBio = if (role == ProfileRole.DRIVER) {
            "Daily commuter offering safe and comfortable carpooling to share travel costs and reduce traffic. Punctual departure and polite driving."
        } else {
            "Regular commuter traveling between regional stops and cities. Respects driver guidelines, always punctual at pickup points."
        }

        Scaffold(
            topBar = {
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
                                text = if (isOwnProfile) "My Profile" else if (role == ProfileRole.DRIVER) "Driver Profile" else "Passenger Profile",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isOwnProfile) JukoBrandTint else if (role == ProfileRole.DRIVER) JukoBrandTint else JukoSuccessContainer
                        ) {
                            Text(
                                text = if (isOwnProfile) "MY ACCOUNT" else if (role == ProfileRole.DRIVER) "DRIVER" else "PASSENGER",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isOwnProfile || role == ProfileRole.DRIVER) primaryBlue else JukoSuccess
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = JukoSurface,
                    shadowElevation = 8.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = spacing.edgeMargin, vertical = 12.dp)
                    ) {
                        if (isOwnProfile) {
                            JukoButton(
                                text = "Edit Profile Details",
                                onClick = {
                                    val hasProfile = navigator.items.any { it is ProfileScreen }
                                    if (hasProfile) {
                                        navigator.popUntil { it is ProfileScreen }
                                    } else {
                                        navigator.push(ProfileScreen())
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                leadingIcon = {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = JukoOnPrimary)
                                }
                            )
                        } else {
                            JukoButton(
                                text = "Chat with ${userName.split(" ").firstOrNull() ?: userName}",
                                onClick = {
                                    val convId = if (rideId > 0 && userId > 0) "chat_${rideId}_${userId}" else "chat_${userName.lowercase().replace(" ", "_")}"
                                    val routeText = if (boardingStop != null) "Boarding at $boardingStop" else "Trip Discussion"
                                    navigator.push(
                                        ChatScreen(
                                            conversationId = convId,
                                            participantName = userName,
                                            participantAvatar = userAvatar,
                                            routeInfo = routeText,
                                            participantRole = role,
                                            rideId = rideId,
                                            receiverId = userId
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, tint = JukoOnPrimary)
                                }
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.edgeMargin, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Profile Header Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = JukoSurfaceContainerLow,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, JukoOutlineVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box {
                                JukoAvatar(
                                    initials = userName.take(2),
                                    imageUrl = userAvatar,
                                    size = 72.dp
                                )
                                Icon(
                                    Icons.Filled.Verified,
                                    contentDescription = "Verified",
                                    tint = JukoPrimary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .align(Alignment.BottomEnd)
                                        .background(JukoSurface, CircleShape)
                                        .border(2.dp, JukoSurface, CircleShape)
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = userName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Text(
                                    text = memberSince,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JukoOnSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 2. Active Trip / Boarding Info (if passenger with active stop)
                if (boardingStop != null || seatsBooked != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JukoSurfaceContainerLow,
                        border = BorderStroke(1.dp, JukoOutlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(JukoSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.TripOrigin,
                                    contentDescription = null,
                                    tint = primaryBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "BOOKING ON CURRENT RIDE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryBlue
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Boarding at ${boardingStop ?: "Origin"} • ${seatsBooked ?: 1} seat(s)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = JukoOnSurface
                                )
                            }
                        }
                    }
                }

                // 3. Quick Stats Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileStatBox(
                        title = "Rating",
                        value = "★ $rating",
                        subtitle = "From users",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileStatBox(
                        title = "Rides",
                        value = "$ridesCount",
                        subtitle = "Completed",
                        modifier = Modifier.weight(1f)
                    )
                }

                // 4. Vehicle Details (Driver only)
                if (role == ProfileRole.DRIVER) {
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.DirectionsCar,
                                    contentDescription = null,
                                    tint = primaryBlue
                                )
                                Text(
                                    text = "Vehicle Details",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            HorizontalDivider(color = JukoSurfaceContainerLow)

                            val cleanModelName = vehicleModel
                                ?.substringBefore(" (")
                                ?.substringBefore(" -")
                                ?.trim()
                                ?.ifBlank { null }
                                ?: "Vehicle"

                            val cleanPlateNumber = if (!vehiclePlate.isNullOrBlank()) {
                                vehiclePlate
                            } else if (vehicleModel != null && vehicleModel.contains("(") && vehicleModel.contains(")")) {
                                vehicleModel.substringAfter("(").substringBefore(")").trim()
                            } else {
                                ""
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = cleanModelName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Registered Vehicle",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = JukoOnSurfaceVariant
                                    )
                                }

                                if (cleanPlateNumber.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = JukoSurfaceContainerHigh,
                                        border = BorderStroke(1.dp, JukoOutlineVariant)
                                    ) {
                                        Text(
                                            text = cleanPlateNumber,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = JukoOnSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. About / Bio Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = JukoSurfaceContainerLow,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, JukoOutlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "About",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = bio ?: defaultBio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = JukoOnSurfaceVariant,
                            lineHeight = 22.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ProfileStatBox(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = JukoSurfaceContainerLow,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, JukoOutlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = JukoOnSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = JukoOnSurfaceVariant,
                fontSize = 11.sp
            )
        }
    }
}
