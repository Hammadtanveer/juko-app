package com.juko.app.core.data

/**
 * Creates platform-specific persistent token storage:
 * - Android: Private SharedPreferences via AndroidPlatformContext
 * - iOS: Apple NSUserDefaults / Keychain
 */
expect fun createPersistentTokenManager(): TokenManager
