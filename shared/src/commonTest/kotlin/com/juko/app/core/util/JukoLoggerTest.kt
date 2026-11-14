package com.juko.app.core.util

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JukoLoggerTest {
    @Test
    fun loginDeviceIdIsRedactedAsAnFcmToken() {
        val sanitized = JukoLogger.sanitize("""{"device_id":"private_fcm_registration_token"}""")
        assertFalse(sanitized.contains("private_fcm_registration_token"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun testSanitizeRedactsPasswordsTokensAndOtpsInJson() {
        val jsonPayload = """{"email":"user@example.com","password":"SecretPassword123!","token":"jwt.token.here","otp":"123456"}"""
        val sanitized = JukoLogger.sanitize(jsonPayload)

        assertFalse(sanitized.contains("SecretPassword123!"))
        assertFalse(sanitized.contains("jwt.token.here"))
        assertFalse(sanitized.contains("123456"))
        assertFalse(sanitized.contains("user@example.com"))
        assertTrue(sanitized.contains("\"password\":\"[REDACTED]\""))
        assertTrue(sanitized.contains("\"token\":\"[REDACTED]\""))
        assertTrue(sanitized.contains("\"otp\":\"[REDACTED]\""))
    }

    @Test
    fun testSanitizeRedactsCoordinates() {
        val jsonCoords = """{"pickup_latitude":28.613938,"pickup_longitude":77.209021,"destination_latitude":28.535516,"destination_longitude":77.391028}"""
        val sanitized = JukoLogger.sanitize(jsonCoords)

        assertFalse(sanitized.contains("28.613938"))
        assertFalse(sanitized.contains("77.209021"))
        assertTrue(sanitized.contains("\"pickup_latitude\":\"[REDACTED_COORD]\""))
        assertTrue(sanitized.contains("\"pickup_longitude\":\"[REDACTED_COORD]\""))
    }

    @Test
    fun testSanitizeRedactsBearerAuthAndCookies() {
        val authHeader = "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.doNotLeakThis"
        val cookieHeader = "Cookie: sessionid=xyz123abc; csrftoken=secretToken"

        val sanitizedAuth = JukoLogger.sanitize(authHeader)
        val sanitizedCookie = JukoLogger.sanitize(cookieHeader)

        assertFalse(sanitizedAuth.contains("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"))
        assertTrue(sanitizedAuth.contains("Bearer [REDACTED]"))

        assertFalse(sanitizedCookie.contains("sessionid=xyz123abc"))
        assertTrue(sanitizedCookie.contains("Cookie: [REDACTED]"))
    }

    @Test
    fun testSanitizeRedactsQueryParamsInUrls() {
        val url = "https://example.com/api/v1/auth?token=super_secret_token_123&code=998877&email=test@example.com"
        val sanitized = JukoLogger.sanitize(url)

        assertFalse(sanitized.contains("super_secret_token_123"))
        assertFalse(sanitized.contains("998877"))
        assertFalse(sanitized.contains("test@example.com"))
        assertTrue(sanitized.contains("token=[REDACTED]"))
        assertTrue(sanitized.contains("code=[REDACTED]"))
    }

    @Test
    fun testSanitizeRedactsPiiAndChatMessages() {
        val chatJson = """{"receiver":42,"ride":101,"text":"Meet me at 123 Main St, call me on 9876543210"}"""
        val sanitized = JukoLogger.sanitize(chatJson)

        assertFalse(sanitized.contains("Meet me at 123 Main St"))
        assertTrue(sanitized.contains("\"text\":\"[REDACTED]\""))

        val licenseJson = """{"driving_license_number":"DL-1420110012345"}"""
        val sanitizedLicense = JukoLogger.sanitize(licenseJson)
        assertFalse(sanitizedLicense.contains("DL-1420110012345"))
        assertTrue(sanitizedLicense.contains("\"driving_license_number\":\"[REDACTED]\""))
    }

    @Test
    fun testIsLoggingAllowedRespectsDebugAndEnvironment() {
        // Test fail-safe initial state
        AppConfig.isDebug = false
        AppConfig.environment = AppEnvironment.DEV
        assertFalse(JukoLogger.isLoggingAllowed)

        // Debug build in DEV allows logging
        AppConfig.isDebug = true
        AppConfig.environment = AppEnvironment.DEV
        assertTrue(JukoLogger.isLoggingAllowed)

        // Production environment suppresses logging even if isDebug is true
        AppConfig.isDebug = true
        AppConfig.environment = AppEnvironment.PROD
        assertFalse(JukoLogger.isLoggingAllowed)

        // Restore fail-safe default
        AppConfig.isDebug = false
        AppConfig.environment = AppEnvironment.DEV
    }

    @Test
    fun testFailSafeDefaultAndActualOutputSuppression() {
        val emittedLogs = mutableListOf<String>()
        val originalHandler = JukoLogger.outputHandler
        JukoLogger.outputHandler = { emittedLogs.add(it) }

        try {
            // Fail-safe release state: isDebug is false
            AppConfig.isDebug = false
            AppConfig.environment = AppEnvironment.DEV

            JukoLogger.d("TestTag", "Diagnostic debug message")
            JukoLogger.w("TestTag", "Diagnostic warning message")
            JukoLogger.e("TestTag", "Diagnostic error message", Exception("Sensitive err"))
            JukoLogger.response("TestTag", 200, "{\"status\":\"ok\"}")
            JukoLogger.response("TestTag", 400, "{\"detail\":\"Bad request\"}")

            // Zero logs should be emitted
            assertTrue(emittedLogs.isEmpty(), "Expected 0 logs in release mode, but got: $emittedLogs")

            // When isDebug is explicitly enabled in DEV
            AppConfig.isDebug = true
            JukoLogger.d("TestTag", "Diagnostic debug message")
            JukoLogger.response("TestTag", 200, "{\"status\":\"ok\"}")

            assertEquals(2, emittedLogs.size)
            assertTrue(emittedLogs[0].contains("Diagnostic debug message"))
            assertTrue(emittedLogs[1].contains("HTTP 200 OK"))
        } finally {
            AppConfig.isDebug = false
            AppConfig.environment = AppEnvironment.DEV
            JukoLogger.outputHandler = originalHandler
        }
    }

    @Test
    fun testSanitizeRedactsGooglePlacesApiKeyAndSessionTokenInUrls() {
        val googlePlacesUrl = "https://places.googleapis.com/v1/places/ChIJ29sg_TkXDTkRfurDr4slYkc?fields=id,displayName,formattedAddress,location&key=AIzaSyA1234567890SecretKey&sessionToken=token987"
        val sanitized = JukoLogger.sanitize(googlePlacesUrl)

        assertFalse(sanitized.contains("AIzaSyA1234567890SecretKey"))
        assertFalse(sanitized.contains("token987"))
        assertTrue(sanitized.contains("key=[REDACTED]"))
        assertTrue(sanitized.contains("sessionToken=[REDACTED]"))
        assertTrue(sanitized.contains("https://places.googleapis.com/v1/places/ChIJ29sg_TkXDTkRfurDr4slYkc"))
        assertTrue(sanitized.contains("fields=id,displayName,formattedAddress,location"))
    }

    @Test
    fun testSanitizeRedactsSessionTokenVariationsAndPreservesOtherParams() {
        val camelCaseUrl = "https://maps.googleapis.com/v1/places:autocomplete?input=New+Delhi&sessionToken=session_secret_abc123"
        val lowerCaseUrl = "https://maps.googleapis.com/maps/api/place/autocomplete/json?input=Mumbai&sessiontoken=session_secret_xyz789&components=country:in"
        val snakeCaseUrl = "https://api.example.com/v1/details?place_id=p123&session_token=session_secret_456&key=AIzaSySecret"
        val upperCaseUrl = "https://api.example.com/v1/details?SESSIONTOKEN=UPPER_SESSION_SECRET&query=delhi"

        val sanitizedCamel = JukoLogger.sanitize(camelCaseUrl)
        val sanitizedLower = JukoLogger.sanitize(lowerCaseUrl)
        val sanitizedSnake = JukoLogger.sanitize(snakeCaseUrl)
        val sanitizedUpper = JukoLogger.sanitize(upperCaseUrl)

        assertFalse(sanitizedCamel.contains("session_secret_abc123"))
        assertTrue(sanitizedCamel.contains("sessionToken=[REDACTED]"))
        assertTrue(sanitizedCamel.contains("input=New+Delhi"))

        assertFalse(sanitizedLower.contains("session_secret_xyz789"))
        assertTrue(sanitizedLower.contains("sessiontoken=[REDACTED]"))
        assertTrue(sanitizedLower.contains("input=Mumbai"))
        assertTrue(sanitizedLower.contains("components=country:in"))

        assertFalse(sanitizedSnake.contains("session_secret_456"))
        assertFalse(sanitizedSnake.contains("AIzaSySecret"))
        assertTrue(sanitizedSnake.contains("session_token=[REDACTED]"))
        assertTrue(sanitizedSnake.contains("key=[REDACTED]"))
        assertTrue(sanitizedSnake.contains("place_id=p123"))

        assertFalse(sanitizedUpper.contains("UPPER_SESSION_SECRET"))
        assertTrue(sanitizedUpper.contains("SESSIONTOKEN=[REDACTED]"))
        assertTrue(sanitizedUpper.contains("query=delhi"))
    }

    @Test
    fun testSanitizeRedactsApiKeyCaseVariationsAndFormats() {
        val legacyUrl = "https://maps.googleapis.com/maps/api/place/details/json?place_id=abc&key=AIzaSyLegacyKey123"
        val mixedCaseKey = "https://api.example.com/v1/search?ApiKey=SecretKeyVal123&query=delhi"
        val upperCaseKey = "https://api.example.com/v1/search?API_KEY=SecretKeyVal456&query=delhi"
        val lowerCaseApiKey = "https://api.example.com/v1/search?api_key=SecretKeyVal789&query=delhi"
        val upperKey = "https://api.example.com/v1/search?KEY=SecretKeyVal999"

        val sanitizedLegacy = JukoLogger.sanitize(legacyUrl)
        val sanitizedMixed = JukoLogger.sanitize(mixedCaseKey)
        val sanitizedUpper = JukoLogger.sanitize(upperCaseKey)
        val sanitizedLower = JukoLogger.sanitize(lowerCaseApiKey)
        val sanitizedUpperKey = JukoLogger.sanitize(upperKey)

        assertFalse(sanitizedLegacy.contains("AIzaSyLegacyKey123"))
        assertTrue(sanitizedLegacy.contains("key=[REDACTED]"))

        assertFalse(sanitizedMixed.contains("SecretKeyVal123"))
        assertTrue(sanitizedMixed.contains("ApiKey=[REDACTED]"))
        assertTrue(sanitizedMixed.contains("query=delhi"))

        assertFalse(sanitizedUpper.contains("SecretKeyVal456"))
        assertTrue(sanitizedUpper.contains("API_KEY=[REDACTED]"))
        assertTrue(sanitizedUpper.contains("query=delhi"))

        assertFalse(sanitizedLower.contains("SecretKeyVal789"))
        assertTrue(sanitizedLower.contains("api_key=[REDACTED]"))
        assertTrue(sanitizedLower.contains("query=delhi"))

        assertFalse(sanitizedUpperKey.contains("SecretKeyVal999"))
        assertTrue(sanitizedUpperKey.contains("KEY=[REDACTED]"))
    }

    @Test
    fun testSanitizeRedactsApiKeyInExceptionMessage() {
        val exceptionMessage = "java.io.IOException: Failed to connect to https://maps.googleapis.com/maps/api/directions/json?origin=Delhi&destination=Agra&key=AIzaSyExceptionSecretKey"
        val sanitized = JukoLogger.sanitize(exceptionMessage)

        assertFalse(sanitized.contains("AIzaSyExceptionSecretKey"))
        assertTrue(sanitized.contains("key=[REDACTED]"))
        assertTrue(sanitized.contains("origin=Delhi"))
        assertTrue(sanitized.contains("destination=Agra"))
    }

    @Test
    fun testErrorCodeAllowlistEnforcement() {
        // Verified allowlisted codes
        assertEquals("token_not_valid", JukoLogger.extractSafeErrorCode("""{"code":"token_not_valid"}"""))
        assertEquals("invalid_credentials", JukoLogger.extractSafeErrorCode("""{"code":"invalid_credentials"}"""))
        assertEquals("token_blacklisted", JukoLogger.extractSafeErrorCode("""{"code":"token_blacklisted"}"""))
        assertEquals("user_not_found", JukoLogger.extractSafeErrorCode("""{"code":"user_not_found"}"""))
        assertEquals("chat_rate_limit", JukoLogger.extractSafeErrorCode("""{"code":"chat_rate_limit"}"""))
        assertEquals("validation_error", JukoLogger.extractSafeErrorCode("""{"code":"validation_error"}"""))

        // Case normalization
        assertEquals("token_not_valid", JukoLogger.extractSafeErrorCode("""{"code":"TOKEN_NOT_VALID"}"""))
        assertEquals("invalid_credentials", JukoLogger.extractSafeErrorCode("""{"code":"Invalid_Credentials"}"""))

        // Unknown / Metadata / PII values must return null (never emitted)
        assertNull(JukoLogger.extractSafeErrorCode("""{"code":"john.doe@example.com"}"""))
        assertNull(JukoLogger.extractSafeErrorCode("""{"code":"+919876543210"}"""))
        assertNull(JukoLogger.extractSafeErrorCode("""{"code":"jwt_secret_token_12345"}"""))
        assertNull(JukoLogger.extractSafeErrorCode("""{"code":"custom_unverified_internal_error"}"""))
        assertNull(JukoLogger.extractSafeErrorCode("""{"code":""}"""))
        assertNull(JukoLogger.extractSafeErrorCode("""{"detail":"No code here"}"""))

        // Verify formatResponseLog with unallowlisted code omits the code entirely
        val unallowlistedInput = """{"code":"user_email_john@example.com"}"""
        val unallowlistedLog = JukoLogger.formatResponseLog("AuthAPI", 400, unallowlistedInput)
        assertEquals("[AuthAPI] <-- HTTP 400 BAD_REQUEST (size=${unallowlistedInput.length} bytes)", unallowlistedLog)
        assertFalse(unallowlistedLog.contains("john@example.com"))
        assertFalse(unallowlistedLog.contains("code="))
    }

    @Test
    fun testResponseLogNeverPrintsRawErrorBodyOrSensitiveData() {
        val sensitiveErrorBody = """{"error": "Login failed for password Secret123!", "phone": "+919876543210", "address": "123 Baker Street", "token": "jwt.secret.token", "code": "invalid_credentials"}"""
        val formattedLog = JukoLogger.formatResponseLog("AuthAPI", 400, sensitiveErrorBody)

        assertFalse(formattedLog.contains("Secret123!"))
        assertFalse(formattedLog.contains("+919876543210"))
        assertFalse(formattedLog.contains("123 Baker Street"))
        assertFalse(formattedLog.contains("jwt.secret.token"))
        assertFalse(formattedLog.contains("Login failed"))
        assertTrue(formattedLog.contains("[AuthAPI] <-- HTTP 400 BAD_REQUEST"))
        assertTrue(formattedLog.contains("code=invalid_credentials"))
        assertTrue(formattedLog.contains("size=${sensitiveErrorBody.length} bytes"))
    }

    @Test
    fun testResponseLogExcludesChatContentAndPreservesMetadata() {
        val chatErrorBody = """{"detail": "Message delivery failed: Meet me at terminal 3 at 6pm", "code": "chat_rate_limit"}"""
        val formattedLog = JukoLogger.formatResponseLog("MessagingAPI", 429, chatErrorBody)

        assertFalse(formattedLog.contains("Meet me at terminal 3 at 6pm"))
        assertFalse(formattedLog.contains("Message delivery failed"))
        assertTrue(formattedLog.contains("[MessagingAPI] <-- HTTP 429 RATE_LIMITED"))
        assertTrue(formattedLog.contains("code=chat_rate_limit"))
        assertTrue(formattedLog.contains("size=${chatErrorBody.length} bytes"))
    }

    @Test
    fun testResponseLogCategorizesStandardStatusCodesSafely() {
        val notFoundLog = JukoLogger.formatResponseLog("BookingAPI", 404, "{\"detail\":\"Booking 999 not found\"}")
        assertTrue(notFoundLog.contains("[BookingAPI] <-- HTTP 404 NOT_FOUND"))
        assertFalse(notFoundLog.contains("Booking 999 not found"))

        val serverErrorLog = JukoLogger.formatResponseLog("RideAPI", 500, "<html><body>Internal Crash Dump with StackTrace</body></html>")
        assertTrue(serverErrorLog.contains("[RideAPI] <-- HTTP 500 INTERNAL_SERVER_ERROR"))
        assertFalse(serverErrorLog.contains("Internal Crash Dump"))
        assertFalse(serverErrorLog.contains("StackTrace"))

        val okLog = JukoLogger.formatResponseLog("RideAPI", 200, "{\"id\":123}")
        assertEquals("[RideAPI] <-- HTTP 200 OK (size=10 bytes)", okLog)
    }

    @Test
    fun testSanitizeRedactsSensitiveCustomHeadersAndPreservesSafeHeaders() {
        val headersLog = """
            Content-Type: application/json
            Host: api.juko.com
            X-Product: ride_sharing
            X-Refresh-Token: 39a48f0b-7bb4-4c8e-a987-123456789abc
            X-Access-Token: eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0
            X-Auth-Token: custom_token_val_999
            Proxy-Authorization: Basic dXNlcjpwYXNz
            X-Api-Key: a1b2c3d4e5f6g7h8
            client_secret: mySuperSecretKey99
        """.trimIndent()

        val sanitized = JukoLogger.sanitize(headersLog)

        // Sensitive credentials must be redacted
        assertFalse(sanitized.contains("39a48f0b-7bb4-4c8e-a987-123456789abc"))
        assertFalse(sanitized.contains("eyJzdWIiOiIxMjM0NTY3ODkwIn0"))
        assertFalse(sanitized.contains("custom_token_val_999"))
        assertFalse(sanitized.contains("dXNlcjpwYXNz"))
        assertFalse(sanitized.contains("a1b2c3d4e5f6g7h8"))
        assertFalse(sanitized.contains("mySuperSecretKey99"))

        assertTrue(sanitized.contains("X-Refresh-Token: [REDACTED]"))
        assertTrue(sanitized.contains("X-Access-Token: [REDACTED]"))
        assertTrue(sanitized.contains("X-Auth-Token: [REDACTED]"))
        assertTrue(sanitized.contains("Proxy-Authorization: [REDACTED]"))
        assertTrue(sanitized.contains("X-Api-Key: [REDACTED]"))
        assertTrue(sanitized.contains("client_secret: [REDACTED]"))

        // Safe operational headers must be preserved
        assertTrue(sanitized.contains("Content-Type: application/json"))
        assertTrue(sanitized.contains("Host: api.juko.com"))
        assertTrue(sanitized.contains("X-Product: ride_sharing"))
    }

    @Test
    fun testSanitizeRedactsExpandedQueryParams() {
        val url = "https://api.juko.com/v1/resource?product=ride_sharing&auth_token=secret_auth&access=access_123&refresh=refresh_456&secret=topsecret&client_secret=client_sec_789&credential=cred_abc&filter=active"
        val sanitized = JukoLogger.sanitize(url)

        assertFalse(sanitized.contains("secret_auth"))
        assertFalse(sanitized.contains("access_123"))
        assertFalse(sanitized.contains("refresh_456"))
        assertFalse(sanitized.contains("topsecret"))
        assertFalse(sanitized.contains("client_sec_789"))
        assertFalse(sanitized.contains("cred_abc"))

        assertTrue(sanitized.contains("auth_token=[REDACTED]"))
        assertTrue(sanitized.contains("access=[REDACTED]"))
        assertTrue(sanitized.contains("refresh=[REDACTED]"))
        assertTrue(sanitized.contains("secret=[REDACTED]"))
        assertTrue(sanitized.contains("client_secret=[REDACTED]"))
        assertTrue(sanitized.contains("credential=[REDACTED]"))

        // Safe parameters preserved
        assertTrue(sanitized.contains("product=ride_sharing"))
        assertTrue(sanitized.contains("filter=active"))
    }

    @Test
    fun testSanitizeRedactsHeadersWithPrefixesAndIndentation() {
        val logWithPrefixes = """
            -> X-Refresh-Token: secret_refresh_val
               X-Access-Token: secret_access_val
        """.trimIndent()

        val sanitized = JukoLogger.sanitize(logWithPrefixes)

        assertFalse(sanitized.contains("secret_refresh_val"))
        assertFalse(sanitized.contains("secret_access_val"))
        assertTrue(sanitized.contains("-> X-Refresh-Token: [REDACTED]"))
        assertTrue(sanitized.contains("   X-Access-Token: [REDACTED]"))
    }
}
