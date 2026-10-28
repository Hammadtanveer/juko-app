package com.juko.app.feature.inbox.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.core.presentation.theme.LocalSpacing
import com.juko.app.feature.inbox.domain.usecase.GetInboxUseCase
import com.juko.app.feature.sidebar.presentation.LocalDrawerController
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

data class ConversationItem(
    val id: String,
    val participantName: String,
    val avatarUrl: String?,
    val route: String,
    val lastMessage: String,
    val timeAgo: String,
    val isUnread: Boolean,
    val isOnline: Boolean = false,
    val rideId: Int? = null,
    val userId: Int? = null
)

class InboxScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val drawerController = LocalDrawerController.current
        val coroutineScope = rememberCoroutineScope()
        val primaryBlue = Color(0xFF0052CC)

        val getInboxUseCase = koinInject<GetInboxUseCase>()
        val snackbarHostState = remember { SnackbarHostState() }
        var conversations by remember { mutableStateOf<List<ConversationItem>>(emptyList()) }
        var isLoading by remember { mutableStateOf(false) }
        var isRefreshing by remember { mutableStateOf(false) }

        suspend fun loadInbox() {
            try {
                getInboxUseCase().onSuccess { remoteConversations ->
                    conversations = remoteConversations
                }
            } catch (_: Exception) {
            }
        }

        LaunchedEffect(Unit) {
            isLoading = true
            loadInbox()
            isLoading = false
        }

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
                            IconButton(onClick = { drawerController.open() }) {
                                Icon(
                                    Icons.Outlined.Menu,
                                    contentDescription = "Open Drawer",
                                    tint = primaryBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "Inbox",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = {
                            navigator.push(com.juko.app.feature.notifications.presentation.NotificationsScreen())
                        }) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    coroutineScope.launch {
                        isRefreshing = true
                        loadInbox()
                        isRefreshing = false
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        // Title and Search Button Row
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = spacing.edgeMargin)
                                    .padding(top = spacing.lg, bottom = spacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = "Inbox",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(
                                    onClick = { /* Search inbox */ },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f))
                                ) {
                                    Icon(
                                        Icons.Outlined.Search,
                                        contentDescription = "Search",
                                        tint = primaryBlue,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }

                        // Filter Pill: All Messages
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = spacing.edgeMargin)
                                    .padding(bottom = spacing.md)
                            ) {
                                Surface(
                                    color = Color(0xFFDFE0E0),
                                    shape = RoundedCornerShape(percent = 50),
                                    modifier = Modifier.fillMaxWidth().height(40.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(3.dp)
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "All Messages",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryBlue
                                        )
                                    }
                                }
                            }
                        }

                        if (isLoading && conversations.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = primaryBlue)
                                }
                            }
                        } else if (conversations.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp, horizontal = spacing.edgeMargin),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Icon(
                                        Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = Color(0xFFC3C6D6),
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Text(
                                        text = "No messages yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Conversations with drivers and passengers will appear here.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF737685),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            // Conversation List
                            itemsIndexed(conversations) { index, item ->
                                ConversationRow(
                                    item = item,
                                    onClick = {
                                        val myUserId = com.juko.app.core.data.AuthStateManager.currentUserId.value
                                            ?: com.juko.app.feature.profile.domain.DriverProfileManager.userId
                                            ?: 0
                                        val targetRideId = item.rideId ?: 0
                                        val targetReceiverId = item.userId ?: 0

                                        com.juko.app.core.util.JukoLogger.d("ChatDebug", "Inbox item clicked: convId=${item.id}, rideId=$targetRideId, receiverId=$targetReceiverId, myUserId=$myUserId")

                                        if (targetRideId <= 0 || targetReceiverId <= 0 || targetReceiverId == myUserId) {
                                            com.juko.app.core.util.JukoLogger.e("ChatDebug", "Invalid chat target: rideId=$targetRideId, receiverId=$targetReceiverId, myUserId=$myUserId")
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Unable to open chat: conversation details are incomplete.")
                                            }
                                            return@ConversationRow
                                        }

                                        conversations = conversations.map {
                                            if (it.id == item.id) it.copy(isUnread = false) else it
                                        }
                                        val convId = "chat_${targetRideId}_${targetReceiverId}"
                                        navigator.push(
                                            ChatScreen(
                                                conversationId = convId,
                                                participantName = item.participantName,
                                                participantAvatar = item.avatarUrl,
                                                routeInfo = item.route,
                                                rideId = targetRideId,
                                                receiverId = targetReceiverId
                                            )
                                        )
                                    },
                                    onAvatarClick = {
                                        navigator.push(
                                            com.juko.app.feature.profile.presentation.PublicUserProfileScreen(
                                                userName = item.participantName,
                                                userAvatar = item.avatarUrl,
                                                role = com.juko.app.feature.profile.presentation.ProfileRole.PASSENGER,
                                                userId = item.userId ?: 0,
                                                rideId = item.rideId ?: 0
                                            )
                                        )
                                    }
                                )
                                if (index < conversations.size - 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = spacing.edgeMargin),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                        thickness = 0.5.dp
                                    )
                                }
                            }
                        }

                        // End of Messages Footer
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = spacing.xl, bottom = spacing.lg),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Icon(
                                    Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "END OF MESSAGES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }

                    // Floating Action Button for New Message
                    FloatingActionButton(
                        onClick = { /* New Message / Compose */ },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = primaryBlue,
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = spacing.edgeMargin, bottom = spacing.edgeMargin)
                            .size(56.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.EditNote,
                            contentDescription = "New Message",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    item: ConversationItem,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit = {}
) {
    val spacing = LocalSpacing.current
    val primaryBlue = Color(0xFF0052CC)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = spacing.edgeMargin, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Avatar (clickable to view public profile)
        Box(modifier = Modifier.clickable { onAvatarClick() }) {
            JukoAvatar(
                imageUrl = item.avatarUrl,
                size = 56.dp
            )
        }

        // Message Details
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
                    text = item.participantName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.timeAgo,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.Normal,
                    color = if (item.isUnread) primaryBlue else MaterialTheme.colorScheme.outline
                )
            }

            // Route Info
            Text(
                text = item.route.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                letterSpacing = 0.5.sp
            )

            // Message text and unread dot
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.lastMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.Normal,
                    color = if (item.isUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = spacing.xs)
                )

                if (item.isUnread) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(primaryBlue)
                    )
                }
            }
        }
    }
}
