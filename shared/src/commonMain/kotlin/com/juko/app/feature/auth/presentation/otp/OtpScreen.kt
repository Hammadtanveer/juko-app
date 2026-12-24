package com.juko.app.feature.auth.presentation.otp
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.getScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.storage.PendingOtpStorage
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import com.juko.app.feature.auth.presentation.resetpassword.ResetPasswordScreen
import com.juko.app.feature.main.MainContainerScreen

class OtpScreen(
    val initialEmail: String = "",
    val flow: OtpFlow = OtpFlow.SIGNUP,
    val isRestoredSession: Boolean = false
) : Screen {
    @Composable
    override fun Content() {
        val viewModel = getScreenModel<OtpViewModel>()
        val state by viewModel.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val pendingOtpStorage = remember { PendingOtpStorage() }

        LaunchedEffect(initialEmail, flow, isRestoredSession) {
            if (initialEmail.isNotBlank() && flow != OtpFlow.PASSWORD_RESET) {
                pendingOtpStorage.savePendingOtp(initialEmail.trim(), flow.name)
            }
            viewModel.onEvent(
                OtpEvent.Init(
                    email = initialEmail,
                    flow = flow,
                    isAutoResendRequired = !isRestoredSession && flow == OtpFlow.UNVERIFIED_LOGIN
                )
            )
        }

        LaunchedEffect(Unit) {
            viewModel.effect.collect { effect ->
                when (effect) {
                    is OtpSideEffect.NavigateToNext -> {
                        pendingOtpStorage.clearPendingOtp()
                        when (effect.flow) {
                            OtpFlow.PASSWORD_RESET -> {
                                navigator.push(
                                    ResetPasswordScreen(
                                        email = state.email,
                                        resetToken = effect.resetToken ?: state.resetToken.orEmpty()
                                    )
                                )
                            }
                            else -> {
                                val hasMain = navigator.items.any { it is MainContainerScreen }
                                if (hasMain) {
                                    navigator.popUntil { it is MainContainerScreen }
                                } else if (navigator.canPop) {
                                    navigator.popUntilRoot()
                                } else {
                                    val parentPopped = navigator.parent?.pop() ?: false
                                    if (!parentPopped) {
                                        navigator.replaceAll(MainContainerScreen())
                                    }
                                }
                            }
                        }
                    }
                    OtpSideEffect.NavigateBack -> {
                        pendingOtpStorage.clearPendingOtp()
                        val popped = if (navigator.canPop) navigator.pop() else false
                        if (!popped) {
                            val parentPopped = navigator.parent?.pop() ?: false
                            if (!parentPopped) {
                                navigator.replaceAll(AuthScreen(initialTab = 0))
                            }
                        }
                    }
                    is OtpSideEffect.ShowError -> {
                        // Error message handled in UI state
                    }
                }
            }
        }

        OtpContent(
            state = state,
            onEvent = viewModel::onEvent
        )
    }
}

@Composable
private fun OtpContent(
    state: OtpState,
    onEvent: (OtpEvent) -> Unit
) {
    val spacing = LocalSpacing.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Atmospheric Background Decoration
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 100.dp, y = (-100).dp)
                .size(256.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.05f), CircleShape)
                .blur(80.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-150).dp, y = 150.dp)
                .size(384.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), CircleShape)
                .blur(100.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.edgeMargin)
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Header Section
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Text(
                    text = "JUKO",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Move forward together with Juko",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(spacing.xl))

            // Form Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium, // rounded-xl (12.dp)
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.lg)
                ) {
                    // Email Input Section
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(
                            text = "EMAIL ADDRESS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = state.email,
                                onValueChange = { onEvent(OtpEvent.EmailChanged(it)) },
                                modifier = Modifier.weight(1f).bringIntoViewOnFocus(),
                                placeholder = {
                                    Text(
                                        text = "Enter your email",
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                },
                                shape = MaterialTheme.shapes.small,
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    cursorColor = Color.White,
                                    errorCursorColor = Color.White
                                )
                            )
                            Button(
                                onClick = { onEvent(OtpEvent.SendOtpClicked) },
                                enabled = !state.isSendingOtp,
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = spacing.md),
                                modifier = Modifier.height(56.dp)
                            ) {
                                if (state.isSendingOtp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
                                }
                            }
                        }
                    }

                    // 4-Digit OTP Section
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "4-DIGIT OTP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        OtpInputRow(
                            value = state.otp,
                            onValueChange = { onEvent(OtpEvent.OtpChanged(it)) }
                        )
                    }

                    // Resend Timer & Action
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isSendingOtp || state.isAutoSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(spacing.xs))
                            Text(
                                text = if (state.isAutoSending) "Sending verification code..." else "Sending new code...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (state.canResend) {
                            Text(
                                text = "Resend Code",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { onEvent(OtpEvent.ResendClicked) }
                            )
                        } else {
                            Text(
                                text = "Resend in 00:${state.resendTimer.toString().padStart(2, '0')}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (state.successMessage != null) {
                        Text(
                            text = state.successMessage,
                            color = com.juko.app.core.presentation.theme.JukoSuccess,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (state.error != null) {
                        Text(
                            text = state.error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Verify Button
                    Button(
                        onClick = { onEvent(OtpEvent.Submit) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                        enabled = !state.isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                                Text(
                                    text = "Verify OTP",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.xl))

            // Back Footer
            Text(
                text = "Back to Login",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onEvent(OtpEvent.BackClicked) }
            )
        }
    }
}

@Composable
private fun OtpInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    length: Int = 4
) {
    val spacing = LocalSpacing.current
    
    BasicTextField(
        value = value,
        onValueChange = {
            if (it.length <= length && it.all { char -> char.isDigit() }) {
                onValueChange(it)
            }
        },
        modifier = Modifier.bringIntoViewOnFocus(),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                repeat(length) { index ->
                    val char = value.getOrNull(index)?.toString() ?: ""
                    val isFocused = value.length == index || (value.length == length && index == length - 1)
                    
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .border(
                                width = if (isFocused) 2.dp else 1.dp,
                                color = if (isFocused) MaterialTheme.colorScheme.primary 
                                        else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = char,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    )
}
