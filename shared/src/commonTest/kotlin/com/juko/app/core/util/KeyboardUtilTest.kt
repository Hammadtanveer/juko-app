package com.juko.app.core.util

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.juko.app.core.presentation.util.bringIntoViewOnFocus
import kotlin.test.Test
import kotlin.test.assertNotNull

class KeyboardUtilTest {

    @Test
    fun testBringIntoViewOnFocusModifierInstantiation() {
        val defaultModifier = Modifier.bringIntoViewOnFocus()
        assertNotNull(defaultModifier, "Default bringIntoViewOnFocus modifier should be non-null")

        val customModifier = Modifier.bringIntoViewOnFocus(extraBottomPadding = 48.dp)
        assertNotNull(customModifier, "Custom padded bringIntoViewOnFocus modifier should be non-null")
    }
}
