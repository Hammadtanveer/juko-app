package com.juko.app.core.util

import com.juko.app.core.config.AppConfig
import com.juko.app.core.config.AppEnvironment

/**
 * Secure logging utility that suppresses debug output in production environments
 * and redacts sensitive data (passwords, JWT tokens, personal secrets) in non-production logs.
 */
object JukoLogger {

    private val SENSITIVE_KEY_REGEX = Regex(
        "\"(access_token|refresh_token|access|refresh|token|password|confirm_password|current_password|new_password)\"\\s*:\\s*\"[^\"]+\"",
        RegexOption.IGNORE_CASE
    )

    fun d(tag: String, message: String) {
        if (AppConfig.environment != AppEnvironment.PROD) {
            println("[$tag] $message")
        }
    }

    fun response(tag: String, statusCode: Int, bodyText: String) {
        if (AppConfig.environment != AppEnvironment.PROD) {
            val sanitized = sanitize(bodyText)
            println("[$tag] <-- HTTP $statusCode: $sanitized")
        }
    }

    fun w(tag: String, message: String) {
        if (AppConfig.environment != AppEnvironment.PROD) {
            println("[$tag] WARN: $message")
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (AppConfig.environment != AppEnvironment.PROD) {
            val suffix = throwable?.message?.let { " - $it" }.orEmpty()
            println("[$tag] ERROR: $message$suffix")
        }
    }

    fun sanitize(text: String): String {
        return text.replace(SENSITIVE_KEY_REGEX) { matchResult ->
            val key = matchResult.groupValues[1]
            "\"$key\":\"[REDACTED]\""
        }
    }
}
