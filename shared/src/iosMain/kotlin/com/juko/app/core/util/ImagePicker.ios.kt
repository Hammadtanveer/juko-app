package com.juko.app.core.util

import androidx.compose.runtime.Composable

@Composable
actual fun rememberPhotoPickerLauncher(
    onImagePicked: (PickedImage) -> Unit,
    onError: ((String) -> Unit)?
): () -> Unit {
    return {
        // iOS PhotoPicker placeholder
    }
}
