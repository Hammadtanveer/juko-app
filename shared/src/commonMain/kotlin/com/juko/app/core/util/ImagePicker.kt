package com.juko.app.core.util

import androidx.compose.runtime.Composable

/**
 * Encapsulates raw image binary data, MIME type, and filename for multipart upload.
 */
data class ProfileImageData(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg", // "image/jpeg" or "image/png"
    val fileName: String = "profile.jpg"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProfileImageData) return false
        return bytes.contentEquals(other.bytes) && mimeType == other.mimeType && fileName == other.fileName
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileName.hashCode()
        return result
    }
}

/**
 * Result of picking an image from the user's gallery:
 * @param displayUri The local URI or path to display immediately in the UI (e.g. with Coil)
 * @param imageData The validated binary image data and MIME information for upload
 */
data class PickedImage(
    val displayUri: String,
    val imageData: ProfileImageData? = null
)

/**
 * Composable that initializes and returns a platform-native photo picker launcher lambda.
 * Calling the returned lambda opens the device image picker restricted to JPEG (.jpg, .jpeg) and PNG (.png).
 */
@Composable
expect fun rememberPhotoPickerLauncher(
    onImagePicked: (PickedImage) -> Unit,
    onError: ((String) -> Unit)? = null
): () -> Unit
