package com.juko.app.core.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Custom GetContent contract that enforces JPEG and PNG selection in system pickers.
 */
class GetJpegOrPngImageContract : ActivityResultContracts.GetContent() {
    override fun createIntent(context: Context, input: String): Intent {
        return super.createIntent(context, input).apply {
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png"))
        }
    }
}

@Composable
actual fun rememberPhotoPickerLauncher(
    onImagePicked: (PickedImage) -> Unit,
    onError: ((String) -> Unit)?
): () -> Unit {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val launcher = rememberLauncherForActivityResult(
        contract = GetJpegOrPngImageContract()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val result = validateAndProcessImage(context, uri)
                if (result.error != null) {
                    onError?.invoke(result.error)
                } else if (result.imageData != null) {
                    onImagePicked(
                        PickedImage(
                            displayUri = uri.toString(),
                            imageData = result.imageData
                        )
                    )
                }
            }
        }
    }

    return remember(launcher) {
        { launcher.launch("image/*") }
    }
}

private data class ImageValidationResult(
    val imageData: ProfileImageData? = null,
    val error: String? = null
)

private suspend fun validateAndProcessImage(context: Context, uri: Uri): ImageValidationResult = withContext(Dispatchers.IO) {
    try {
        val contentResolver = context.contentResolver
        val mimeType = contentResolver.getType(uri)?.lowercase()

        var fileName: String? = null
        try {
            val cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIdx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx != -1) {
                        fileName = it.getString(nameIdx)
                    }
                }
            }
        } catch (_: Exception) {}

        if (fileName == null) {
            fileName = uri.lastPathSegment
        }

        val extension = fileName?.substringAfterLast('.', "")?.lowercase() ?: ""

        val isJpeg = mimeType == "image/jpeg" || mimeType == "image/jpg" || extension == "jpg" || extension == "jpeg"
        val isPng = mimeType == "image/png" || extension == "png"

        if (!isJpeg && !isPng) {
            return@withContext ImageValidationResult(
                error = "Only JPEG (.jpg, .jpeg) and PNG (.png) images are allowed."
            )
        }

        val maxDim = 512
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOpened = contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
            true
        } ?: false
        if (!boundsOpened) {
            return@withContext ImageValidationResult(error = "We couldn't read this image. Please select another one.")
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return@withContext ImageValidationResult(error = "We couldn't process this image. Please try another one.")
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight, maxDim, maxDim)
        }
        val originalBitmap = contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return@withContext ImageValidationResult(error = "We couldn't process this image. Please try another one.")

        // Downscale image to max 512px dimension for optimal profile upload size
        val width = originalBitmap.width
        val height = originalBitmap.height
        val scale = if (max(width, height) > maxDim) maxDim.toFloat() / max(width, height) else 1f

        val targetWidth = (width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (height * scale).toInt().coerceAtLeast(1)

        val scaledBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(originalBitmap, targetWidth, targetHeight, true)
        } else {
            originalBitmap
        }

        val byteArray: ByteArray
        val finalMime: String
        val outFileName: String
        try {
            val outputStream = ByteArrayOutputStream()
            if (isPng) {
                scaledBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                finalMime = "image/png"
                outFileName = "profile.png"
            } else {
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream)
                finalMime = "image/jpeg"
                outFileName = "profile.jpg"
            }
            byteArray = outputStream.toByteArray()
        } finally {
            if (scaledBitmap !== originalBitmap) {
                scaledBitmap.recycle()
            }
            originalBitmap.recycle()
        }

        ImageValidationResult(
            imageData = ProfileImageData(
                bytes = byteArray,
                mimeType = finalMime,
                fileName = outFileName
            )
        )
    } catch (e: Exception) {
        JukoLogger.e("ImagePicker", "Image processing error: ${e.message}")
        ImageValidationResult(error = "We couldn't process this image. Please try another one.")
    }
}

internal fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
    var inSampleSize = 1
    if (height > reqHeight || width > reqWidth) {
        val halfHeight = height / 2
        val halfWidth = width / 2
        while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}
