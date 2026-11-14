package com.juko.app.feature.sidebar.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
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
import cafe.adriel.voyager.navigator.Navigator
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.feature.auth.domain.usecase.LogoutUseCase
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import com.juko.app.feature.profile.domain.DriverProfileManager
import com.juko.app.feature.profile.domain.repository.ProfileRepository
import com.juko.app.feature.profile.domain.usecase.DeleteAccountUseCase
import com.juko.app.feature.profile.presentation.ProfileRole
import com.juko.app.feature.profile.presentation.PublicUserProfileScreen
import com.juko.app.core.util.toUserFriendlyMessage
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun MainDrawerContent(
    navigator: Navigator,
    onCloseDrawer: () -> Unit
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary

    val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
    val deleteAccountUseCase = koinInject<DeleteAccountUseCase>()
    val logoutUseCase = koinInject<LogoutUseCase>()
    val profileRepository = koinInject<ProfileRepository>()
    val coroutineScope = rememberCoroutineScope()
    var showAuthPromptDialog by remember { mutableStateOf<String?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showCloseAccountDialog by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var closeAccountError by remember { mutableStateOf<String?>(null) }

    ModalDrawerSheet(
        modifier = Modifier.width(310.dp),
        drawerContainerColor = JukoSurfaceContainerLow,
        drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = spacing.md),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                // Profile Header Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                    shape = RoundedCornerShape(12.dp),
                    color = JukoSurfaceContainerLow,
                    border = BorderStroke(1.dp, JukoOutlineVariant)
                ) {
                    if (isLoggedIn) {
                        val currentUserName by com.juko.app.core.data.AuthStateManager.currentUserName.collectAsState()
                        val currentUserEmail by com.juko.app.core.data.AuthStateManager.currentUserEmail.collectAsState()
                        val currentUserAvatar by com.juko.app.core.data.AuthStateManager.currentUserAvatar.collectAsState()

                        val displayName = DriverProfileManager.fullName.ifBlank {
                            currentUserName ?: "User"
                        }
                        val displayEmail = DriverProfileManager.email.ifBlank {
                            currentUserEmail ?: ""
                        }
                        val avatarUrl = DriverProfileManager.profileImage ?: currentUserAvatar
                        val userInitials = displayName.trim().split(Regex("\\s+"))
                            .filter { it.isNotBlank() }
                            .take(2)
                            .mapNotNull { it.firstOrNull()?.uppercase() }
                            .joinToString("")
                            .ifBlank { "U" }
                        val isDriver = DriverProfileManager.isDriver

                        Row(
                            modifier = Modifier
                                .clickable {
                                    onCloseDrawer()
                                    navigator.push(
                                        PublicUserProfileScreen(
                                            userName = displayName,
                                            userAvatar = avatarUrl,
                                            role = if (isDriver) ProfileRole.DRIVER else ProfileRole.PASSENGER,
                                            rating = if (isDriver) (DriverProfileManager.avgRating.toDoubleOrNull() ?: 5.0) else 5.0,
                                            ridesCount = DriverProfileManager.totalCompletedRides,
                                            bio = if (isDriver) {
                                                "Daily commuter offering safe and comfortable carpooling to share travel costs and reduce traffic. Punctual departure and polite driving."
                                            } else {
                                                "Regular commuter traveling between regional stops and cities."
                                            },
                                            memberSince = "Member since 2026",
                                            phoneVerified = DriverProfileManager.phoneNumber.isNotBlank(),
                                            idVerified = if (isDriver) DriverProfileManager.isVerified else false,
                                            emailVerified = displayEmail.isNotBlank(),
                                            vehicleModel = if (isDriver) DriverProfileManager.vehicles.firstOrNull()?.let { "${it.brand} ${it.model}".trim() } else null,
                                            vehiclePlate = if (isDriver) DriverProfileManager.vehicles.firstOrNull()?.plateNumber else null,
                                            isOwnProfile = true
                                        )
                                    )
                                }
                                .padding(spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            JukoAvatar(
                                imageUrl = avatarUrl,
                                initials = userInitials,
                                size = 50.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (displayEmail.isNotBlank()) {
                                    Text(
                                        text = displayEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = JukoOnSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = if (isDriver) JukoBrandTint else JukoSuccessContainer,
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Verified,
                                                contentDescription = null,
                                                tint = if (isDriver) JukoOnPrimary else JukoSuccess,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = if (isDriver) "Driver" else "Passenger",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = if (isDriver) JukoOnPrimary else JukoSuccess,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowForwardIos,
                                contentDescription = "View Profile",
                                tint = JukoOnSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(JukoBrandTint),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Person,
                                        contentDescription = null,
                                        tint = JukoOnPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Guest Traveler",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Sign in to manage rides & profile",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = JukoOnSurfaceVariant
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    onCloseDrawer()
                                    navigator.push(AuthScreen())
                                },
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Log In / Sign Up", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = JukoBrandTint,
                    modifier = Modifier.padding(vertical = spacing.xs, horizontal = spacing.md)
                )

                // Menu Items List matching specification
                DrawerNavigationItem(
                    icon = Icons.Outlined.StarRate,
                    label = "Ratings",
                    badge = if (isLoggedIn && DriverProfileManager.isDriver && DriverProfileManager.avgRating != "0.0") "${DriverProfileManager.avgRating} ★" else null,
                    onClick = {
                        if (!isLoggedIn) {
                            showAuthPromptDialog = "Ratings"
                        } else {
                            onCloseDrawer()
                            navigator.push(RatingsScreen())
                        }
                    }
                )

                DrawerNavigationItem(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    label = "Help",
                    onClick = {
                        onCloseDrawer()
                        navigator.push(HelpScreen())
                    }
                )

                DrawerNavigationItem(
                    icon = Icons.Outlined.Lock,
                    label = "Password",
                    onClick = {
                        if (!isLoggedIn) {
                            showAuthPromptDialog = "Password Management"
                        } else {
                            onCloseDrawer()
                            navigator.push(ChangePasswordScreen())
                        }
                    }
                )

                DrawerNavigationItem(
                    icon = Icons.Outlined.Description,
                    label = "Terms and Conditions",
                    onClick = {
                        onCloseDrawer()
                        navigator.push(TermsAndConditionsScreen())
                    }
                )

                DrawerNavigationItem(
                    icon = Icons.Outlined.Security,
                    label = "Data Protection",
                    onClick = {
                        onCloseDrawer()
                        navigator.push(DataProtectionScreen())
                    }
                )

                HorizontalDivider(
                    color = JukoBrandTint,
                    modifier = Modifier.padding(vertical = spacing.xs, horizontal = spacing.md)
                )

                if (isLoggedIn) {
                    DrawerNavigationItem(
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        label = "Log Out",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            showLogoutDialog = true
                        }
                    )

                    DrawerNavigationItem(
                        icon = Icons.Outlined.PersonOff,
                        label = "Close My Account",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            showCloseAccountDialog = true
                        }
                    )
                } else {
                    DrawerNavigationItem(
                        icon = Icons.AutoMirrored.Outlined.Login,
                        label = "Log In / Sign Up",
                        tint = primaryBlue,
                        onClick = {
                            onCloseDrawer()
                            navigator.push(AuthScreen())
                        }
                    )
                }
            }

            // Footer Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "JUKO App v1.0.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = JukoOnSurfaceVariant,
                    letterSpacing = 1.sp
                )
            }
        }
    }

    // Logout Confirmation Dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            icon = {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(28.dp))
            },
            title = {
                Text("Log Out of Juko?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Text("Are you sure you want to log out? You will need to enter your credentials to sign in again.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onCloseDrawer()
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

    // Close Account Warning Dialog
    if (showCloseAccountDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingAccount) {
                    showCloseAccountDialog = false
                    closeAccountError = null
                }
            },
            icon = {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp))
            },
            title = {
                Text("Close My Account?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = JukoError)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Closing your account is permanent. All your published rides, booking history, ratings, and vehicle records will be deleted immediately.")
                    if (closeAccountError != null) {
                        Text(
                            text = closeAccountError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingAccount = true
                        closeAccountError = null
                        coroutineScope.launch {
                            val result = deleteAccountUseCase()
                            isDeletingAccount = false
                            result.onSuccess {
                                showCloseAccountDialog = false
                                onCloseDrawer()
                                profileRepository.clearCache()
                                com.juko.app.core.data.AuthStateManager.clearSessionAsync()
                            }.onFailure { err ->
                                closeAccountError = err.toUserFriendlyMessage("We couldn't delete your account. Please try again.")
                            }
                        }
                    },
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = JukoError, contentColor = JukoOnError)
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(
                            color = JukoOnError,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Permanently Close Account")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCloseAccountDialog = false
                        closeAccountError = null
                    },
                    enabled = !isDeletingAccount
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Auth Prompt Dialog for Protected Menu Items
    if (showAuthPromptDialog != null) {
        AlertDialog(
            onDismissRequest = { showAuthPromptDialog = null },
            icon = {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = primaryBlue, modifier = Modifier.size(28.dp))
            },
            title = {
                Text("Log In Required", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Text("Please log in or sign up to access ${showAuthPromptDialog}. You can search and view rides freely without an account.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = showAuthPromptDialog
                        showAuthPromptDialog = null
                        onCloseDrawer()
                        navigator.push(AuthScreen())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary)
                ) {
                    Text("Log In / Sign Up")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAuthPromptDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DrawerNavigationItem(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    val spacing = LocalSpacing.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.sm, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tint
                )
            }

            if (badge != null) {
                Surface(
                    color = JukoWarningContainer,
                    shape = RoundedCornerShape(percent = 50)
                ) {
                    Text(
                        text = badge,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = JukoWarning,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = JukoOutlineVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
