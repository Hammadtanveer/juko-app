package com.juko.app.core.presentation.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class Spacing(
    val base: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val edgeMargin: Dp = 16.dp,
    val stackGap: Dp = 12.dp,
    val isCompact: Boolean = false,
    val isExpanded: Boolean = false
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }

val CompactSpacing = Spacing(
    base = 4.dp,
    xs = 6.dp,
    sm = 10.dp,
    md = 12.dp,
    lg = 18.dp,
    xl = 24.dp,
    edgeMargin = 12.dp,
    stackGap = 10.dp,
    isCompact = true
)

val DefaultSpacing = Spacing()

val ExpandedSpacing = Spacing(
    base = 4.dp,
    xs = 10.dp,
    sm = 14.dp,
    md = 20.dp,
    lg = 28.dp,
    xl = 36.dp,
    edgeMargin = 24.dp,
    stackGap = 16.dp,
    isExpanded = true
)

fun spacingForWidth(width: Dp): Spacing = when {
    width < 360.dp -> CompactSpacing
    width >= 600.dp -> ExpandedSpacing
    else -> DefaultSpacing
}
