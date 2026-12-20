package com.juko.app.feature.inbox.presentation
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.presentation.components.JukoAvatar
import com.juko.app.core.util.JukoLogger
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.inbox.domain.usecase.GetChatHistoryUseCase
import com.juko.app.feature.inbox.domain.usecase.MarkChatThreadReadUseCase
import com.juko.app.feature.inbox.domain.usecase.SendMessageUseCase
import com.juko.app.feature.profile.presentation.ProfileRole
import com.juko.app.feature.profile.presentation.PublicUserProfileScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

data class ChatMessage(
    val id: String,
    val text: String,
    val timestamp: String,
    val isFromMe: Boolean,
    val isFailed: Boolean = false
)

data class ChatScreen(
    val conversationId: String,
    val participantName: String,
    val participantAvatar: String? = null,
    val routeInfo: String = "",
    val participantRole: ProfileRole = ProfileRole.PASSENGER,
    val rideId: Int = 0,
    val receiverId: Int = 0,
    val isReadOnly: Boolean = false
) : Screen {

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val spacing = LocalSpacing.current
        val coroutineScope = rememberCoroutineScope()
        val listState = rememberLazyListState()
        val sendMessageUseCase = koinInject<SendMessageUseCase>()
        val getChatHistoryUseCase = koinInject<GetChatHistoryUseCase>()
        val markChatThreadReadUseCase = koinInject<MarkChatThreadReadUseCase>()

        val snackbarHostState = remember { SnackbarHostState() }
        var messageText by remember { mutableStateOf("") }
        var messages by remember {
            mutableStateOf<List<ChatMessage>>(emptyList())
        }

        // Only IDs supplied by the selected ride/conversation may identify this chat.
        val finalRideId = rideId
        val finalReceiverId = receiverId
        val myUserId by com.juko.app.core.data.AuthStateManager.currentUserId.collectAsState()
        val hasValidTarget = finalRideId > 0 && finalReceiverId > 0 && finalReceiverId != myUserId

        LaunchedEffect(hasValidTarget) {
            if (!hasValidTarget) snackbarHostState.showSnackbar(
                "We couldn't load this conversation. Please try again."
            )
        }

        LifecycleResumeEffect(finalRideId, finalReceiverId, myUserId) {
            if (!hasValidTarget) {
                JukoLogger.w("ChatScreen", "Cannot load chat history: finalRideId=$finalRideId, finalReceiverId=$finalReceiverId (conversationId=$conversationId)")
                return@LifecycleResumeEffect onPauseOrDispose {}
            }

            val pollingJob = coroutineScope.launch {
                markChatThreadReadUseCase(rideId = finalRideId, otherUserId = finalReceiverId)
                while (isActive) {
                    getChatHistoryUseCase(rideId = finalRideId, otherUserId = finalReceiverId).onSuccess { remoteMessages ->
                        if (remoteMessages.isNotEmpty()) {
                            val wasAtBottom = messages.isEmpty() || (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= (messages.size - 2).coerceAtLeast(0)
                            // Keep any pending (temp_*) or failed local messages; identify pending by unique temp ID rather than text
                            val confirmedIds = remoteMessages.map { it.id }.toSet()
                            val pendingOrFailed = messages.filter { local ->
                                local.id.startsWith("temp_") && local.id !in confirmedIds
                            }
                            messages = (remoteMessages + pendingOrFailed).distinctBy { it.id }
                            if (wasAtBottom) {
                                listState.scrollToItem((messages.size - 1).coerceAtLeast(0))
                            }
                        }
                    }.onFailure { err ->
                        JukoLogger.e("ChatScreen", "getChatHistory failed: ${err.message}")
                    }
                    delay(5000)
                }
            }

            onPauseOrDispose {
                pollingJob.cancel()
            }
        }

        LaunchedEffect(messages.size) {
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.size - 1)
            }
        }

        val primaryBlue = JukoPrimary

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            var maxHeightSeen by remember { mutableStateOf(0.dp) }
            var lastWidth by remember { mutableStateOf(0.dp) }
            if (maxWidth != lastWidth) {
                lastWidth = maxWidth
                maxHeightSeen = maxHeight
            } else if (maxHeight > maxHeightSeen) {
                maxHeightSeen = maxHeight
            }

            val density = androidx.compose.ui.platform.LocalDensity.current
            val imeBottom = WindowInsets.ime.getBottom(density)
            // Dynamic keyboard detection: accounts for both standard IME insets and OEM/adjustResize window shrinkage
            val windowShrunk = maxHeightSeen > 0.dp && (maxHeightSeen - maxHeight) > 100.dp
            val isKeyboardOpen = WindowInsets.isImeVisible || imeBottom > 0 || windowShrunk
            val bottomInsets = if (isKeyboardOpen) {
                WindowInsets.ime.exclude(WindowInsets.navigationBars)
            } else {
                WindowInsets.navigationBars
            }

            LaunchedEffect(isKeyboardOpen) {
                if (isKeyboardOpen && messages.isNotEmpty()) {
                    listState.animateScrollToItem(messages.size - 1)
                }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .height(64.dp)
                                    .padding(horizontal = spacing.edgeMargin),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    IconButton(onClick = { navigator.pop() }) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.ArrowBack,
                                            contentDescription = "Back"
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                navigator.push(
                                                    PublicUserProfileScreen(
                                                        userName = participantName,
                                                        userAvatar = participantAvatar,
                                                        role = participantRole,
                                                        userId = finalReceiverId,
                                                        rideId = finalRideId
                                                    )
                                                )
                                            }
                                            .padding(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        JukoAvatar(imageUrl = participantAvatar, size = 40.dp)
                                        Column {
                                            Text(
                                                text = participantName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            // Ride Context Banner
                            if (routeInfo.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = JukoSurfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = spacing.edgeMargin, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        Icon(
                                            Icons.Outlined.DirectionsCar,
                                            contentDescription = null,
                                            tint = primaryBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = routeInfo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = primaryBlue,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(bottomInsets),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 4.dp
                    ) {
                    if (isReadOnly) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.edgeMargin, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "This ride has ended. Chat is closed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JukoOnSurfaceVariant
                            )
                        }
                    } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.edgeMargin, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        OutlinedTextField(
                            value = messageText,
                            onValueChange = { messageText = it },
                            placeholder = {
                                Text(
                                    "Type a message...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = JukoBackground,
                                unfocusedContainerColor = JukoBackground,
                                focusedBorderColor = primaryBlue,
                                unfocusedBorderColor = JukoBrandTint,
                                cursorColor = Color.White,
                                errorCursorColor = Color.White
                            )
                        )

                        IconButton(
                            onClick = {
                                if (messageText.isNotBlank()) {
                                    val textToSend = messageText.trim()
                                    if (!hasValidTarget) {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("We couldn't send your message. Please try again.")
                                        }
                                        return@IconButton
                                    }

                                    val tempId = "temp_${kotlinx.datetime.Clock.System.now().toEpochMilliseconds()}_${(100..999).random()}"
                                    val tempMsg = ChatMessage(
                                        id = tempId,
                                        text = textToSend,
                                        timestamp = "Sending...",
                                        isFromMe = true,
                                        isFailed = false
                                    )
                                    messages = messages + tempMsg
                                    messageText = ""
                                    coroutineScope.launch {
                                        val result = sendMessageUseCase(
                                            rideId = finalRideId,
                                            receiverId = finalReceiverId,
                                            text = textToSend
                                        )
                                        result.onSuccess { remoteMsg ->
                                            JukoLogger.d("ChatDebug", "Message sent successfully: id=${remoteMsg.id}")
                                            messages = messages.map { if (it.id == tempId) remoteMsg else it }.distinctBy { it.id }
                                        }.onFailure { err ->
                                            JukoLogger.e("ChatDebug", "sendMessage failed: ${err.message}")
                                            // Keep the message with "Not sent · Tap to retry" state instead of removing silently
                                            messages = messages.map {
                                                if (it.id == tempId) it.copy(timestamp = "Not sent · Tap to retry", isFailed = true) else it
                                            }
                                            snackbarHostState.showSnackbar(err.toUserFriendlyMessage("Message not sent. Check your connection and try again."))
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (messageText.isNotBlank()) primaryBlue else JukoBrandTint)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "Send",
                                tint = if (messageText.isNotBlank()) JukoOnPrimary else JukoOnSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    }
                }
            },
            containerColor = JukoBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { padding ->
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = spacing.edgeMargin),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Icon(
                            Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = JukoOutlineVariant,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "No messages yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Send a message to start the conversation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JukoOnSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = spacing.edgeMargin),
                    contentPadding = PaddingValues(vertical = spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    items(messages) { message ->
                        ChatBubble(
                            message = message,
                            onRetry = if (message.isFailed) {
                                {
                                    messages = messages.map {
                                        if (it.id == message.id) it.copy(timestamp = "Sending...", isFailed = false) else it
                                    }
                                    coroutineScope.launch {
                                        val result = sendMessageUseCase(
                                            rideId = finalRideId,
                                            receiverId = finalReceiverId,
                                            text = message.text
                                        )
                                        result.onSuccess { remoteMsg ->
                                            JukoLogger.d("ChatDebug", "Retry succeeded: id=${remoteMsg.id}")
                                            messages = messages.map { if (it.id == message.id) remoteMsg else it }.distinctBy { it.id }
                                        }.onFailure { err ->
                                            JukoLogger.e("ChatDebug", "Retry failed: ${err.message}")
                                            messages = messages.map {
                                                if (it.id == message.id) it.copy(timestamp = "Not sent · Tap to retry", isFailed = true) else it
                                            }
                                            snackbarHostState.showSnackbar(err.toUserFriendlyMessage("Message not sent. Check your connection and try again."))
                                        }
                                    }
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onRetry: (() -> Unit)? = null
) {
    val primaryBlue = JukoPrimary

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isFromMe) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isFromMe) 16.dp else 4.dp,
                bottomEnd = if (message.isFromMe) 4.dp else 16.dp
            ),
            color = if (message.isFailed) JukoErrorContainer else if (message.isFromMe) primaryBlue else JukoSurfaceContainerHigh,
            shadowElevation = 1.dp,
            border = if (message.isFailed) androidx.compose.foundation.BorderStroke(1.dp, JukoError)
                     else if (!message.isFromMe) androidx.compose.foundation.BorderStroke(1.dp, JukoOutlineVariant) else null,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .then(if (onRetry != null) Modifier.clickable { onRetry() } else Modifier)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isFailed) JukoOnErrorContainer else if (message.isFromMe) JukoOnPrimary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message.timestamp,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (message.isFailed) JukoOnErrorContainer else if (message.isFromMe) JukoOnPrimary.copy(alpha = 0.7f) else JukoOnSurfaceVariant,
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp)
                )
            }
        }
    }
}
