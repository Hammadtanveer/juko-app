package com.juko.app.feature.notifications.presentation
import com.juko.app.core.presentation.theme.*
import androidx.compose.ui.text.style.TextAlign
import com.juko.app.core.data.NotificationHistoryManager
import com.juko.app.core.model.StoredNotification
import com.juko.app.core.navigation.NotificationRoute
import com.juko.app.core.navigation.NotificationRouter
import kotlinx.datetime.Clock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import kotlinx.coroutines.launch

data class NotificationItem(
    val id: String,
    val title: String,
    val timeAgo: String,
    val description: String,
    val icon: ImageVector,
    val iconBgColor: Color,
    val iconTint: Color,
    val isUnread: Boolean,
    val section: String,
    val payload: Map<String, String> = emptyMap()
)

class NotificationsScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val primaryBlue = JukoPrimary
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            NotificationHistoryManager.loadInitial()
        }

        val storedNotifications by NotificationHistoryManager.notifications.collectAsState()
        val nowMillis = remember(storedNotifications) { Clock.System.now().toEpochMilliseconds() }
        val notifications = remember(storedNotifications, nowMillis) {
            storedNotifications.map { it.toNotificationItem(nowMillis) }
        }

        val hasUnread = notifications.any { it.isUnread }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = primaryBlue
                                )
                            }
                            Text(
                                text = "Notifications",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        TextButton(
                            onClick = {
                                NotificationHistoryManager.markAllAsRead()
                            },
                            enabled = hasUnread
                        ) {
                            Text(
                                text = if (hasUnread) "Mark all as read" else "All read",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (hasUnread) primaryBlue else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.navigationBars
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = spacing.edgeMargin),
                contentPadding = PaddingValues(top = spacing.md, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.lg)
            ) {
                if (notifications.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillParentMaxSize()
                                .padding(bottom = 60.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsNone,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.outline
                                )
                                Text(
                                    text = "No notifications yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "We will notify you about your ride bookings and messages here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    val sections = listOf("TODAY", "YESTERDAY", "THIS WEEK", "EARLIER")

                    sections.forEach { sectionName ->
                        val sectionItems = notifications.filter { it.section == sectionName }
                        if (sectionItems.isNotEmpty()) {
                            item(key = sectionName) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    Text(
                                        text = sectionName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.outline,
                                        letterSpacing = 1.sp,
                                        modifier = Modifier.padding(start = 2.dp)
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                        sectionItems.forEach { item ->
                                            NotificationCard(
                                                item = item,
                                                onClick = {
                                                    NotificationHistoryManager.markAsRead(item.id)
                                                    val enrichedPayload = buildMap {
                                                        putAll(item.payload)
                                                        if (item.title.isNotBlank() && item.title != "Juko") {
                                                            putIfAbsent("title", item.title)
                                                            putIfAbsent("juko_notif_title", item.title)
                                                        }
                                                        if (item.description.isNotBlank()) {
                                                            putIfAbsent("body", item.description)
                                                            putIfAbsent("juko_notif_body", item.description)
                                                        }
                                                    }
                                                    val route = NotificationRouter.resolveRoute(enrichedPayload)
                                                    if (route != null && route !is NotificationRoute.Notifications) {
                                                        NotificationRouter.handlePayload(enrichedPayload)
                                                    } else {
                                                        coroutineScope.launch {
                                                            snackbarHostState.showSnackbar("No screen linked to this notification.")
                                                        }
                                                    }
                                                }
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
    }
}

@Composable
private fun NotificationCard(
    item: NotificationItem,
    onClick: () -> Unit
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .then(
                if (item.isUnread) {
                    Modifier.drawBehind {
                        drawLine(
                            color = primaryBlue,
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 4.dp.toPx()
                        )
                    }
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (item.isUnread) JukoSurfaceContainerHigh else JukoSurfaceContainerLow,
        shadowElevation = if (item.isUnread) 2.dp else 1.dp,
        border = if (!item.isUnread) androidx.compose.foundation.BorderStroke(1.dp, JukoBrandTint) else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.Top
            ) {
                // Icon Avatar
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(item.iconBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        item.icon,
                        contentDescription = null,
                        tint = item.iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Title & Description
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.timeAgo,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Unread Dot
            if (item.isUnread) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(primaryBlue)
                        .align(Alignment.BottomEnd)
                )
            }
        }
    }
}

private fun StoredNotification.toNotificationItem(nowMillis: Long): NotificationItem {
    val (icon, bgColor, tintColor) = when {
        type in setOf("chat", "chat_message", "new_message", "message") ->
            Triple(Icons.AutoMirrored.Outlined.Chat, JukoPrimary, JukoOnPrimary)
        "cancel" in type || "declin" in type ->
            Triple(Icons.Outlined.Cancel, JukoSecondaryContainer, JukoSecondary)
        type in setOf("booking_request", "new_booking_request") ->
            Triple(Icons.Outlined.Person, JukoPrimary, JukoOnPrimary)
        type == "ride_starting_soon" ->
            Triple(Icons.Outlined.Schedule, JukoWarningContainer, JukoWarning)
        type == "ride_completed" || "confirm" in type || "accept" in type ->
            Triple(Icons.Outlined.CheckCircle, JukoSuccessContainer, JukoSuccess)
        else ->
            Triple(Icons.Outlined.DirectionsCar, JukoPrimary, JukoOnPrimary)
    }

    val diffMillis = (nowMillis - timestampMillis).coerceAtLeast(0L)
    val minutes = diffMillis / 60_000L
    val hours = diffMillis / 3_600_000L
    val days = diffMillis / 86_400_000L

    val timeAgo = when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days < 7 -> "${days}d ago"
        else -> "${days / 7}w ago"
    }

    val section = when {
        days < 1 -> "TODAY"
        days == 1L -> "YESTERDAY"
        days < 7 -> "THIS WEEK"
        else -> "EARLIER"
    }

    return NotificationItem(
        id = id,
        title = title,
        timeAgo = timeAgo,
        description = body,
        icon = icon,
        iconBgColor = bgColor,
        iconTint = tintColor,
        isUnread = isUnread,
        section = section,
        payload = payload
    )
}
