package com.juko.app.feature.auth.presentation.forgotpassword
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.juko.app.core.network.dto.OtpPurpose
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import com.juko.app.core.network.dto.OtpType
import com.juko.app.core.util.toUserFriendlyMessage
import com.juko.app.feature.auth.domain.usecase.ForgotPasswordUseCase
import com.juko.app.feature.auth.domain.usecase.SendOtpUseCase
import com.juko.app.feature.auth.domain.usecase.VerifyOtpUseCase
import com.juko.app.feature.auth.presentation.auth.AuthScreen
import com.juko.app.feature.auth.presentation.resetpassword.ResetPasswordScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.time.Duration.Companion.seconds

class ForgotPasswordScreen(
    val initialEmail: String = ""
) : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val forgotPasswordUseCase = koinInject<ForgotPasswordUseCase>()
        val sendOtpUseCase = koinInject<SendOtpUseCase>()
        val verifyOtpUseCase = koinInject<VerifyOtpUseCase>()
        val spacing = LocalSpacing.current
        val coroutineScope = rememberCoroutineScope()
        val focusManager = LocalFocusManager.current
        val scrollState = rememberScrollState()

        var email by remember { mutableStateOf(initialEmail) }
        var otp by remember { mutableStateOf("") }
        var isSendingOtp by remember { mutableStateOf(false) }
        var isVerifyingOtp by remember { mutableStateOf(false) }
        var resendTimer by remember { mutableStateOf(0) }
        var otpSent by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var successMessage by remember { mutableStateOf<String?>(null) }
        var timerJob by remember { mutableStateOf<Job?>(null) }

        fun startTimer() {
            timerJob?.cancel()
            resendTimer = 30
            timerJob = coroutineScope.launch {
                while (resendTimer > 0) {
                    delay(1.seconds)
                    resendTimer--
                }
            }
        }

        fun sendOtp() {
            val trimmedEmail = email.trim()
            focusManager.clearFocus()
            errorMessage = null
            successMessage = null

            if (trimmedEmail.isBlank()) {
                errorMessage = "Please enter your email address"
                return
            }

            if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
                errorMessage = "Please enter a valid email address"
                return
            }

            coroutineScope.launch {
                isSendingOtp = true
                val result = if (otpSent) {
                    // When resending, call resend API with purpose 5 (FORGOT_PASSWORD) and type 1 (EMAIL)
                    sendOtpUseCase(
                        email = trimmedEmail,
                        purpose = OtpPurpose.FORGOT_PASSWORD,
                        type = OtpType.EMAIL
                    )
                } else {
                    forgotPasswordUseCase(email = trimmedEmail)
                }
                isSendingOtp = false

                result.onSuccess {
                    otpSent = true
                    successMessage = "A 4-digit verification code has been sent to your email."
                    startTimer()
                }.onFailure { error ->
                    errorMessage = error.toUserFriendlyMessage("We couldn't send the verification code. Please try again.")
                }
            }
        }

        fun verifyOtp() {
            val trimmedEmail = email.trim()
            val trimmedOtp = otp.trim()
            focusManager.clearFocus()
            errorMessage = null
            successMessage = null

            if (trimmedEmail.isBlank()) {
                errorMessage = "Please enter your email address"
                return
            }

            if (trimmedOtp.length < 4) {
                errorMessage = "Please enter the 4-digit verification code"
                return
            }

            coroutineScope.launch {
                isVerifyingOtp = true
                // Purpose 5 = FORGOT_PASSWORD, Type 1 = EMAIL
                val result = verifyOtpUseCase(
                    email = trimmedEmail,
                    otp = trimmedOtp,
                    purpose = OtpPurpose.FORGOT_PASSWORD,
                    type = OtpType.EMAIL
                )
                isVerifyingOtp = false

                result.onSuccess { user ->
                    val resetToken = user.resetToken?.takeIf { it.isNotBlank() }
                    if (resetToken == null) {
                        errorMessage = "Reset session could not be verified. Please request a new code."
                    } else {
                        navigator.push(ResetPasswordScreen(email = trimmedEmail, resetToken = resetToken))
                    }
                }.onFailure { error ->
                    errorMessage = error.toUserFriendlyMessage("The code you entered is incorrect or has expired. Please try again.")
                }
            }
        }

        fun navigateBack() {
            if (navigator.canPop) {
                navigator.pop()
            } else {
                navigator.replaceAll(AuthScreen(initialTab = 0))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Atmospheric Decorative Shapes
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 100.dp, y = (-80).dp)
                    .size(280.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), CircleShape)
                    .blur(70.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-120).dp, y = 120.dp)
                    .size(320.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), CircleShape)
                    .blur(80.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(horizontal = spacing.edgeMargin)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(spacing.xl))

                // Brand Header
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "JUKO",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp),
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

                // Main Form Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Email Address Section
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "EMAIL ADDRESS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = {
                                        email = it
                                        errorMessage = null
                                        successMessage = null
                                    },
                                    placeholder = {
                                        Text(
                                            text = "Enter your email",
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .bringIntoViewOnFocus(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { sendOtp() }),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                        cursorColor = Color.White,
                                        errorCursorColor = Color.White
                                    )
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Button(
                                    onClick = { sendOtp() },
                                    enabled = !isSendingOtp && email.isNotBlank(),
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    if (isSendingOtp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send OTP",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 4-Digit OTP Section
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "4-DIGIT OTP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )

                            ForgotPasswordOtpInputRow(
                                value = otp,
                                onValueChange = {
                                    otp = it
                                    errorMessage = null
                                }
                            )
                        }

                        // Resend Countdown / Action
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (resendTimer > 0) {
                                Text(
                                    text = "Resend in 00:${resendTimer.toString().padStart(2, '0')}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (otpSent) {
                                Text(
                                    text = "Resend OTP",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { sendOtp() }
                                )
                            }
                        }

                        // Success Message Banner
                        if (successMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = JukoSuccessContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = JukoSuccess,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = successMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = JukoSuccess,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Error Banner
                        if (errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Verify OTP Button
                        Button(
                            onClick = { verifyOtp() },
                            enabled = !isVerifyingOtp && otp.length == 4 && email.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            if (isVerifyingOtp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Text(
                                        text = "Verify OTP",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Back to Login Link
                Text(
                    text = "Back to Login",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { navigateBack() }
                )

                Spacer(modifier = Modifier.height(spacing.xl))
            }
        }
    }
}

@Composable
private fun ForgotPasswordOtpInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    length: Int = 4
) {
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
