package com.juko.app.core.config

import android.content.pm.PackageManager
import android.os.Build
import com.juko.app.core.storage.AndroidPlatformContext
import java.security.MessageDigest

private const val HEX_CHARS = "0123456789ABCDEF"

@Volatile
private var cachedIdentity: AndroidAppIdentity? = null

internal fun computeCertSha1Hex(certBytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
    val chars = CharArray(digest.size * 2)
    for (i in digest.indices) {
        val value = digest[i].toInt() and 0xFF
        chars[i * 2] = HEX_CHARS[value ushr 4]
        chars[i * 2 + 1] = HEX_CHARS[value and 0x0F]
    }
    return String(chars)
}

actual fun getPlatformAndroidAppIdentity(): AndroidAppIdentity? {
    val context = AndroidPlatformContext.context ?: return null
    val packageName = context.packageName?.takeIf { it.isNotBlank() } ?: return null
    cachedIdentity?.takeIf { it.packageName == packageName }?.let { return it }

    return try {
        val packageManager = context.packageManager
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val packageInfo = packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signingInfo = packageInfo.signingInfo ?: return null
            val signer = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners?.firstOrNull()
            } else {
                signingInfo.signingCertificateHistory?.lastOrNull()
                    ?: signingInfo.apkContentsSigners?.firstOrNull()
            }
            signer?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val packageInfo = packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_SIGNATURES
            )
            @Suppress("DEPRECATION")
            packageInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return null

        AndroidAppIdentity(
            packageName = packageName,
            sha1CertHex = computeCertSha1Hex(certBytes)
        ).also {
            cachedIdentity = it
        }
    } catch (_: Exception) {
        null
    }
}
