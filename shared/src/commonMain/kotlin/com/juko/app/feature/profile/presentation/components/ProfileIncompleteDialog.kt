package com.juko.app.feature.profile.presentation.components
import com.juko.app.core.presentation.theme.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.juko.app.feature.profile.domain.DriverProfileManager

@Composable
fun ProfileIncompleteDialog(
    onDismiss: () -> Unit,
    onCompleteClick: () -> Unit
) {
    val spacing = LocalSpacing.current
    val primaryBlue = JukoPrimary
    val manager = DriverProfileManager

    val isPhoneValid = manager.phoneNumber.length == 10
    val isFrontLicenceValid = !manager.frontLicenceUri.isNullOrBlank()
    val isBackLicenceValid = !manager.backLicenceUri.isNullOrBlank()
    val isVehicleValid = manager.vehicles.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(com.juko.app.core.presentation.theme.JukoWarningContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = com.juko.app.core.presentation.theme.JukoWarning,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = "Complete Driver Profile First",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = "To publish a ride and accept passengers, please complete your driver profile requirements:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = JukoSurfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        RequirementItem(
                            title = "10-Digit Verified Phone",
                            isComplete = isPhoneValid
                        )
                        RequirementItem(
                            title = "Driver Licence Front Photo",
                            isComplete = isFrontLicenceValid
                        )
                        RequirementItem(
                            title = "Driver Licence Back Photo",
                            isComplete = isBackLicenceValid
                        )
                        RequirementItem(
                            title = "Registered Vehicle Details",
                            isComplete = isVehicleValid
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onCompleteClick,
                colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = JukoOnPrimary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Complete Profile Now", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Not Now, Go Back")
            }
        }
    )
}

@Composable
fun RequirementItem(
    title: String,
    isComplete: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            if (isComplete) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel,
            contentDescription = null,
            tint = if (isComplete) JukoSuccess else com.juko.app.core.presentation.theme.JukoError,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isComplete) FontWeight.Medium else FontWeight.SemiBold,
            color = if (isComplete) JukoSuccess else com.juko.app.core.presentation.theme.JukoError
        )
    }
}
