package com.juko.app.core.util

import kotlin.test.Test
import kotlin.test.assertEquals

class ErrorMessageMapperTest {

    @Test
    fun mapsHostResolutionAndOfflineErrorsToNoInternet() {
        val err1 = Exception("Unable to resolve host \"j6w0b5nf-8000.inc1.devtunnels.ms\": No address associated with hostname")
        assertEquals("No internet connection. Please check your connection and try again.", err1.toUserFriendlyMessage())

        val err2 = Exception("java.net.UnknownHostException: Unable to resolve host")
        assertEquals("No internet connection. Please check your connection and try again.", err2.toUserFriendlyMessage())

        val err3 = sanitizeErrorMessage("Failed to send: Network error")
        assertEquals("No internet connection. Please check your connection and try again.", err3)
    }

    @Test
    fun mapsTimeoutsToFriendlyTimeoutMessage() {
        val err = Exception("SocketTimeoutException: Connect timed out")
        assertEquals("Connection timed out. Please check your internet connection and try again.", err.toUserFriendlyMessage())
    }

    @Test
    fun mapsServerOutageAndConnectionRefused() {
        val err1 = Exception("ConnectException: Connection refused")
        assertEquals("Unable to connect to our servers. Please try again in a few moments.", err1.toUserFriendlyMessage())

        val err2 = sanitizeErrorMessage("Request failed with status 502: Bad Gateway")
        assertEquals("Unable to connect to our servers. Please try again in a few moments.", err2)

        val err3 = sanitizeErrorMessage("Request failed with status 503")
        assertEquals("Unable to connect to our servers. Please try again in a few moments.", err3)
    }

    @Test
    fun mapsInternalServerError500() {
        val err = sanitizeErrorMessage("Request failed with status 500")
        assertEquals("Something went wrong on our end. Please try again shortly.", err)
    }

    @Test
    fun stripsDeveloperPhrasesLikeOnServer() {
        val result = sanitizeErrorMessage("Failed to cancel ride on server. Please try again.")
        assertEquals("Failed to cancel ride. Please try again.", result)
    }

    @Test
    fun preservesCleanUserFacingMessages() {
        val msg = "Invalid email or password"
        assertEquals(msg, sanitizeErrorMessage(msg))

        val msg2 = "These seats are no longer available. Please select fewer seats or choose another ride."
        assertEquals(msg2, sanitizeErrorMessage(msg2))
    }
}
