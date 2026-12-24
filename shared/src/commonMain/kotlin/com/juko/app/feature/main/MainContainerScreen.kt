package com.juko.app.feature.main
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.CurrentTab
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.Tab
import cafe.adriel.voyager.navigator.tab.TabNavigator
import androidx.compose.ui.window.Dialog
import com.juko.app.core.presentation.components.LocalRootNavigator
import com.juko.app.feature.profile.domain.DriverProfileManager
import com.juko.app.feature.profile.presentation.ProfileScreen
import com.juko.app.feature.profile.presentation.components.ProfileIncompleteDialog
import com.juko.app.feature.sidebar.presentation.DrawerController
import com.juko.app.feature.sidebar.presentation.LocalDrawerController
import com.juko.app.feature.sidebar.presentation.MainDrawerContent
import kotlinx.coroutines.launch

class MainContainerScreen : Screen {
    @Composable
    override fun Content() {
        val rootNavigator = LocalNavigator.currentOrThrow
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val coroutineScope = rememberCoroutineScope()

        val drawerController = remember {
            DrawerController(
                open = { coroutineScope.launch { drawerState.open() } },
                close = { coroutineScope.launch { drawerState.close() } }
            )
        }

        val isLoggedIn by com.juko.app.core.data.AuthStateManager.isLoggedIn.collectAsState()
        var showAuthPromptDialog by remember { mutableStateOf<String?>(null) }
        var isCheckingDriverProfile by remember { mutableStateOf(false) }
        var showDriverProfileIncompleteDialog by remember { mutableStateOf(false) }

        CompositionLocalProvider(
            LocalDrawerController provides drawerController,
            LocalRootNavigator provides rootNavigator
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    MainDrawerContent(
                        navigator = rootNavigator,
                        onCloseDrawer = {
                            coroutineScope.launch { drawerState.close() }
                        }
                    )
                }
            ) {
                TabNavigator(SearchTab) { tabNavigator ->
                    val getProfileUseCase = org.koin.compose.koinInject<com.juko.app.feature.profile.domain.usecase.GetProfileUseCase>()
                    val bookingRepository = org.koin.compose.koinInject<com.juko.app.core.domain.repository.BookingRepository>()
                    val pendingNotificationRoute by com.juko.app.core.navigation.NotificationRouter.pendingRoute.collectAsState()
                    val isRoutingPaused by com.juko.app.core.navigation.NotificationRouter.isRoutingPaused.collectAsState()
                    val bookingRefreshTick by com.juko.app.core.navigation.NotificationRouter.bookingRefreshTick.collectAsState()
                    LaunchedEffect(bookingRefreshTick, isLoggedIn) {
                        if (isLoggedIn && bookingRefreshTick > 0L) {
                            try {
                                bookingRepository.getCustomerBookings()
                            } catch (_: Exception) {
                                // Best-effort refresh; keep cached state on transient failure
                            }
                        }
                    }
                    LaunchedEffect(isLoggedIn) {
                        if (isLoggedIn) {
                            getProfileUseCase(forceRefresh = true)
                        } else {
                            if (rootNavigator.canPop) {
                                rootNavigator.popUntilRoot()
                            }
                            if (tabNavigator.current != SearchTab) {
                                tabNavigator.current = SearchTab
                            }
                        }
                    }
                    LaunchedEffect(pendingNotificationRoute, isLoggedIn, isRoutingPaused) {
                        if (isRoutingPaused) return@LaunchedEffect
                        val route = pendingNotificationRoute ?: return@LaunchedEffect
                        if (route is com.juko.app.core.navigation.NotificationRoute.SharedRide) {
                            if (tabNavigator.current != SearchTab) {
                                tabNavigator.current = SearchTab
                            }
                            return@LaunchedEffect
                        }
                        if (!isLoggedIn) return@LaunchedEffect
                        when (route) {
                            is com.juko.app.core.navigation.NotificationRoute.Chat -> {
                                if (tabNavigator.current != InboxTab) {
                                    tabNavigator.current = InboxTab
                                }
                            }
                            is com.juko.app.core.navigation.NotificationRoute.Booking,
                            is com.juko.app.core.navigation.NotificationRoute.PublishedRide -> {
                                if (tabNavigator.current != YourRidesTab) {
                                    tabNavigator.current = YourRidesTab
                                }
                            }
                            else -> {}
                        }
                    }

                    Scaffold(
                        bottomBar = {
                            JukoBottomNavigation(
                                isLoggedIn = isLoggedIn,
                                onRequireAuth = { tabTitle -> showAuthPromptDialog = tabTitle },
                                onPublishClick = {
                                    if (!isLoggedIn) {
                                        showAuthPromptDialog = "Publish"
                                    } else if (tabNavigator.current != PublishTab) {
                                        coroutineScope.launch {
                                            isCheckingDriverProfile = true
                                            try {
                                                getProfileUseCase(forceRefresh = true)
                                            } catch (e: Exception) {
                                                // ignore error and proceed with cached state
                                            } finally {
                                                isCheckingDriverProfile = false
                                            }
                                            if (!DriverProfileManager.isProfileCompleteForPublishing()) {
                                                showDriverProfileIncompleteDialog = true
                                            } else {
                                                tabNavigator.current = PublishTab
                                            }
                                        }
                                    }
                                }
                            )
                        },
                        contentWindowInsets = WindowInsets(0, 0, 0, 0)
                    ) { padding ->
                        Box(modifier = Modifier.padding(padding)) {
                            CurrentTab()
                        }
                    }
                }
            }

            if (showAuthPromptDialog != null) {
                AlertDialog(
                    onDismissRequest = { showAuthPromptDialog = null },
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(JukoBrandTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                androidx.compose.material.icons.Icons.Default.Lock,
                                contentDescription = null,
                                tint = JukoOnPrimary
                            )
                        }
                    },
                    title = {
                        Text("Log In Required", fontWeight = FontWeight.Bold)
                    },
                    text = {
                        Text(
                            "Please log in or create an account to access ${showAuthPromptDialog}. You can freely search and view rides as a guest anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val target = showAuthPromptDialog
                                showAuthPromptDialog = null
                                rootNavigator.push(com.juko.app.feature.auth.presentation.auth.AuthScreen())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                        ) {
                            Text("Log In / Sign Up", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAuthPromptDialog = null }) {
                            Text("Keep Browsing")
                        }
                    }
                )
            }

            if (showDriverProfileIncompleteDialog) {
                ProfileIncompleteDialog(
                    onDismiss = { showDriverProfileIncompleteDialog = false },
                    onCompleteClick = {
                        showDriverProfileIncompleteDialog = false
                        rootNavigator.push(ProfileScreen(fromPublishRide = true))
                    }
                )
            }

            if (isCheckingDriverProfile) {
                Dialog(onDismissRequest = {}) {
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = JukoSurface,
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp
                            )
                            Text(
                                text = "Checking driver details...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JukoBottomNavigation(
    isLoggedIn: Boolean,
    onRequireAuth: (String) -> Unit,
    onPublishClick: () -> Unit
) {
    val tabNavigator = LocalTabNavigator.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = JukoOutlineVariant,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            },
        color = JukoSurfaceContainerLow,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabNavigationItem(SearchTab, isLoggedIn, onRequireAuth)
            TabNavigationItem(PublishTab, isLoggedIn, onRequireAuth, onCustomClick = onPublishClick)
            TabNavigationItem(YourRidesTab, isLoggedIn, onRequireAuth)
            TabNavigationItem(InboxTab, isLoggedIn, onRequireAuth)
            TabNavigationItem(ProfileTab, isLoggedIn, onRequireAuth)
        }
    }
}

@Composable
private fun RowScope.TabNavigationItem(
    tab: Tab,
    isLoggedIn: Boolean,
    onRequireAuth: (String) -> Unit,
    onCustomClick: (() -> Unit)? = null
) {
    val tabNavigator = LocalTabNavigator.current
    val selected = tabNavigator.current == tab
    val tabTitle = tab.options.title
    
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = JukoSecondary

    NavigationBarItem(
        selected = selected,
        onClick = {
            if (onCustomClick != null) {
                onCustomClick()
            } else if (tab != SearchTab && !isLoggedIn) {
                onRequireAuth(tabTitle)
            } else {
                tabNavigator.current = tab
            }
        },
        icon = {
            val icon = if (selected) {
                when (tab) {
                    SearchTab -> Icons.Default.Search
                    PublishTab -> Icons.Default.AddCircle
                    YourRidesTab -> Icons.Default.DirectionsCar
                    InboxTab -> Icons.Default.ChatBubble
                    ProfileTab -> Icons.Default.Person
                    else -> null
                }
            } else null

            Icon(
                painter = if (icon != null) rememberVectorPainter(icon) else tab.options.icon!!,
                contentDescription = tab.options.title,
                tint = if (selected) activeColor else inactiveColor
            )
        },
        label = {
            Text(
                text = tab.options.title,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) activeColor else inactiveColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        },
        colors = NavigationBarItemDefaults.colors(
            indicatorColor = Color.Transparent,
            selectedIconColor = activeColor,
            unselectedIconColor = inactiveColor,
            selectedTextColor = activeColor,
            unselectedTextColor = inactiveColor
        )
    )
}
