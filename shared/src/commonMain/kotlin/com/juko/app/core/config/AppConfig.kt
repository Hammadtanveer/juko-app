package com.juko.app.core.config

/**
 * Supported runtime backend environments.
 */
enum class AppEnvironment(val defaultBaseUrl: String) {
    DEV("https://j6w0b5nf-8000.inc1.devtunnels.ms"),
    STAGING("https://staging-api.juko.app"),
    PROD("https://api.juko.app")
}

/**
 * Global application configuration.
 * Configures API base URLs, environments, and service keys.
 */
object AppConfig {

    // shortcut: Using DEV tunnel while server is pending setup, update to PROD or use setServerUrl() when backend is deployed.
    var environment: AppEnvironment = AppEnvironment.DEV

    /**
     * Whether the application is running in a debug build.
     * Controlled by the platform application shell (e.g. BuildConfig.DEBUG on Android).
     */
    var isDebug: Boolean = false

    /** Platform hook for the FCM registration token sent as login's nullable device_id. */
    var deviceTokenProvider: suspend () -> String? = { null }

    /**
     * Platform hook for the Android package name and signing cert SHA-1 (hex, no colons)
     * sent in `X-Android-Package` / `X-Android-Cert` headers for restricted Google APIs.
     */
    var androidAppIdentityProvider: () -> AndroidAppIdentity? = { getPlatformAndroidAppIdentity() }

    /**
     * Custom override for base URL (e.g. for switching to new server or local testing).
     */
    var customBaseUrl: String? = null

    /**
     * Active API Base URL.
     */
    val baseUrl: String
        get() = (customBaseUrl?.takeIf { it.isNotBlank() } ?: environment.defaultBaseUrl).trimEnd('/')

    /**
     * Helper to easily switch the active backend server URL when setup is ready.
     */
    fun setServerUrl(url: String) {
        customBaseUrl = url.trimEnd('/')
    }

    /**
     * Google Places API Key.
     * Initialized from BuildConfig on Android or can be set programmatically.
     * Default placeholder: "YOUR_GOOGLE_PLACES_API_KEY_HERE"
     */
    var googlePlacesApiKey: String = "YOUR_GOOGLE_PLACES_API_KEY_HERE"

    /**
     * Determines whether a real Google Places API key has been supplied.
     */
    val isGooglePlacesConfigured: Boolean
        get() = googlePlacesApiKey.isNotBlank() &&
                googlePlacesApiKey != "YOUR_GOOGLE_PLACES_API_KEY_HERE" &&
                !googlePlacesApiKey.startsWith("YOUR_")

    /**
     * When true, places autocomplete, details, and directions requests are routed through
     * the backend proxy endpoints instead of calling Google Web Services directly.
     * This protects the Google Maps API key by keeping it server-side.
     */
    var useBackendPlacesProxy: Boolean = false
}
