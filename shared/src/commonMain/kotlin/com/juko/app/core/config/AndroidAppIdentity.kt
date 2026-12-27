package com.juko.app.core.config

/**
 * Android application identity sent in `X-Android-Package` and `X-Android-Cert`
 * headers when calling Google APIs restricted to Android apps.
 */
data class AndroidAppIdentity(
    val packageName: String,
    val sha1CertHex: String
)

/**
 * Returns the host app's package name and signing certificate SHA-1 (40 uppercase hex chars,
 * no colons) on Android, or `null` on non-Android platforms or if unavailable.
 */
expect fun getPlatformAndroidAppIdentity(): AndroidAppIdentity?
