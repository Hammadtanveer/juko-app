package com.juko.app.core.presentation.util

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ensures that whenever a text field (or its parent form group) gains focus,
 * it is smoothly brought into view with extra bottom breathing room so the field,
 * label, cursor, and text remain fully visible above the software keyboard without
 * sudden jumps or clipping.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bringIntoViewOnFocus(
    extraBottomPadding: Dp = 32.dp
): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var hadFocus by remember { mutableStateOf(false) }
    val extraBottomPx = with(density) { extraBottomPadding.toPx() }

    this
        .onGloballyPositioned { coordinates = it }
        .bringIntoViewRequester(requester)
        .onFocusEvent { focusState ->
            val hasFocusNow = focusState.isFocused || focusState.hasFocus
            if (hasFocusNow && !hadFocus) {
                hadFocus = true
                coroutineScope.launch {
                    delay(150)
                    val coords = coordinates
                    if (coords != null && coords.isAttached) {
                        val size = coords.size
                        requester.bringIntoView(
                            Rect(
                                left = 0f,
                                top = 0f,
                                right = size.width.toFloat(),
                                bottom = size.height.toFloat() + extraBottomPx
                            )
                        )
                    } else {
                        requester.bringIntoView()
                    }
                    delay(150)
                    val coordsSecond = coordinates
                    if (coordsSecond != null && coordsSecond.isAttached) {
                        val size = coordsSecond.size
                        requester.bringIntoView(
                            Rect(
                                left = 0f,
                                top = 0f,
                                right = size.width.toFloat(),
                                bottom = size.height.toFloat() + extraBottomPx
                            )
                        )
                    }
                }
            } else if (!hasFocusNow) {
                hadFocus = false
            }
        }
}
