package com.juko.app.core.config

import com.juko.app.core.storage.AndroidPlatformContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidAppIdentityTest {

    private val originalContext = AndroidPlatformContext.context

    @AfterTest
    fun tearDown() {
        AndroidPlatformContext.context = originalContext
    }

    @Test
    fun computeCertSha1HexMatchesStandardVectorsAndZeroPadsUppercase() {
        // FIPS 180-4 empty input SHA-1
        assertEquals(
            "DA39A3EE5E6B4B0D3255BFEF95601890AFD80709",
            computeCertSha1Hex(ByteArray(0))
        )
        // FIPS 180-4 "abc" SHA-1
        assertEquals(
            "A9993E364706816ABA3E25717850C26C9CD0D89D",
            computeCertSha1Hex("abc".toByteArray(Charsets.UTF_8))
        )
        // Input whose SHA-1 begins with 0x0A... to verify leading zero nibble padding
        val leadingZeroHex = computeCertSha1Hex("9".toByteArray(Charsets.UTF_8))
        assertEquals("0ADE7C2CF97F75D009975F4D720D1FA6C19F4897", leadingZeroHex)
        assertEquals(40, leadingZeroHex.length)
        assertTrue(leadingZeroHex.all { it in '0'..'9' || it in 'A'..'F' })
        assertTrue(!leadingZeroHex.contains(':'))
    }

    @Test
    fun getPlatformAndroidAppIdentityReturnsNullWhenContextMissing() {
        AndroidPlatformContext.context = null
        assertNull(getPlatformAndroidAppIdentity())
    }
}
