package com.juko.app.core.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage

@Composable
fun JukoAvatar(
    imageUrl: String?,
    initials: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val primaryBg = MaterialTheme.colorScheme.surfaceContainer
    val shapedModifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(primaryBg)

    if (!imageUrl.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = "Avatar",
            modifier = shapedModifier,
            contentScale = ContentScale.Crop,
            loading = {
                AvatarFallback(initials, size)
            },
            error = {
                AvatarFallback(initials, size)
            }
        )
    } else {
        Box(modifier = shapedModifier, contentAlignment = Alignment.Center) {
            AvatarFallback(initials, size)
        }
    }
}

@Composable
private fun AvatarFallback(initials: String?, size: Dp) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        if (!initials.isNullOrBlank()) {
            Text(
                text = initials.uppercase(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.38).sp
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = "Avatar",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}
