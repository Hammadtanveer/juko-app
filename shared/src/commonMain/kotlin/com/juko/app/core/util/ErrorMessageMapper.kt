package com.juko.app.core.util

/**
 * Converts exceptions and error strings into user-friendly, human-readable messages.
 * Prevents raw network, socket, DNS, server status, or developer exception messages
 * from leaking into the user interface.
 */
fun Throwable?.toUserFriendlyMessage(fallback: String = "Something went wrong. Please try again."): String {
    if (this == null) return fallback
    return sanitizeErrorMessage(this.message, fallback)
}

/**
 * Sanitizes an error message string so that technical jargon and raw network/server
 * errors are replaced with clean, actionable copy.
 */
fun sanitizeErrorMessage(raw: String?, fallback: String = "Something went wrong. Please try again."): String {
    if (raw.isNullOrBlank()) return fallback
    val trimmed = raw.trim()

    // 1. Offline, DNS, and Host Resolution Errors
    if (trimmed.contains("Unable to resolve host", ignoreCase = true) ||
        trimmed.contains("UnknownHostException", ignoreCase = true) ||
        trimmed.contains("UnresolvedAddressException", ignoreCase = true) ||
        trimmed.contains("No address associated with hostname", ignoreCase = true) ||
        trimmed.contains("No internet", ignoreCase = true) ||
        trimmed.contains("Network error", ignoreCase = true) ||
        trimmed.contains("NetworkError", ignoreCase = true) ||
        trimmed.contains("No route to host", ignoreCase = true) ||
        trimmed.contains("Network is unreachable", ignoreCase = true)
    ) {
        return "No internet connection. Please check your connection and try again."
    }

    // 2. Timeouts
    if (trimmed.contains("SocketTimeoutException", ignoreCase = true) ||
        trimmed.contains("TimeoutException", ignoreCase = true) ||
        trimmed.contains("timed out", ignoreCase = true) ||
        trimmed.contains("connection timed out", ignoreCase = true)
    ) {
        return "Connection timed out. Please check your internet connection and try again."
    }

    // 3. Server Unreachable / Bad Gateway / Service Unavailable / Gateway Timeout
    if (trimmed.contains("Connection refused", ignoreCase = true) ||
        trimmed.contains("ConnectException", ignoreCase = true) ||
        trimmed.contains("Failed to connect", ignoreCase = true) ||
        trimmed.contains("status 502", ignoreCase = true) ||
        trimmed.contains("status 503", ignoreCase = true) ||
        trimmed.contains("status 504", ignoreCase = true) ||
        trimmed.contains("Bad Gateway", ignoreCase = true) ||
        trimmed.contains("Gateway Timeout", ignoreCase = true) ||
        trimmed.contains("Service Unavailable", ignoreCase = true)
    ) {
        return "Unable to connect to our servers. Please try again in a few moments."
    }

    // 4. Server 500 Internal Error
    if (trimmed.contains("status 500", ignoreCase = true) ||
        trimmed.contains("Internal Server Error", ignoreCase = true)
    ) {
        return "Something went wrong on our end. Please try again shortly."
    }

    // 5. Generic HTTP status errors (e.g., "Request failed with status 400")
    if (trimmed.startsWith("Request failed with status", ignoreCase = true)) {
        return fallback
    }

    // 6. Developer / Technical Exception keywords and stack traces
    if (trimmed.contains("geographic coordinates", ignoreCase = true)) {
        if (trimmed.contains("departure", ignoreCase = true) || trimmed.contains("origin", ignoreCase = true)) {
            return "We couldn't find this departure location. Please select it again."
        }
        if (trimmed.contains("destination", ignoreCase = true)) {
            return "We couldn't find this destination. Please select it again."
        }
        if (trimmed.contains("stop", ignoreCase = true)) {
            return "We couldn't find this stop. Please select it again."
        }
        if (trimmed.contains("pickup", ignoreCase = true)) {
            return "We couldn't find your pickup location. Please select it again."
        }
        return "We couldn't find this location. Please select it again."
    }

    if (trimmed.contains("Exception:", ignoreCase = true) ||
        trimmed.contains("IllegalStateException", ignoreCase = true) ||
        trimmed.contains("NullPointerException", ignoreCase = true) ||
        trimmed.contains("JsonParseException", ignoreCase = true) ||
        trimmed.contains("SerializationException", ignoreCase = true) ||
        trimmed.contains("failed to parse", ignoreCase = true) ||
        trimmed.startsWith("java.", ignoreCase = true) ||
        trimmed.startsWith("kotlin.", ignoreCase = true)
    ) {
        return fallback
    }

    // 7. Developer phrases like "on server"
    var clean = trimmed
    if (clean.contains(" on server", ignoreCase = true)) {
        clean = clean.replace(" on server", "", ignoreCase = true)
    }

    // 8. Field error prefixes like "non_field_errors: ..."
    if (clean.startsWith("non_field_errors:", ignoreCase = true)) {
        clean = clean.substringAfter(":").trim()
    }

    return clean.ifBlank { fallback }
}
