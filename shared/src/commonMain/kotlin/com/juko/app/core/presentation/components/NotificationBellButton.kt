package com.juko.app.core.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.Navigator
import com.juko.app.core.data.NotificationHistoryManager
import com.juko.app.core.presentation.theme.JukoError
import com.juko.app.core.presentation.theme.JukoPrimary
import com.juko.app.feature.notifications.presentation.NotificationsScreen

val LocalRootNavigator = compositionLocalOf<Navigator?> { null }

/** Pushes [NotificationsScreen] onto [rootNavigator] (falling back to [navigator]), without stacking duplicates. */
fun openNotificationsScreen(navigator: Navigator, rootNavigator: Navigator? = null) {
    val target = rootNavigator ?: navigator
    if (target.lastItem !is NotificationsScreen) {
        target.push(NotificationsScreen())
    }
}

/** Notification bell icon with an unread dot driven by [NotificationHistoryManager]. */
@Composable
fun NotificationBellButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    tint: Color = JukoPrimary
) {
    val unreadCount by NotificationHistoryManager.unreadCount.collectAsState()

    Box(contentAlignment = Alignment.TopEnd) {
        IconButton(onClick = onClick, modifier = modifier) {
            Icon(
                imageVector = Icons.Outlined.Notifications,
                contentDescription = "Notifications",
                tint = tint,
                modifier = iconModifier
            )
        }
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, end = 6.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(JukoError)
            )
        }
    }
}
