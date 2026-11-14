package `in`.co.juko

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class FcmDeviceTokenProviderTest {
    @Test
    fun cachedTokenIsAvailableImmediatelyWithoutANetworkFetch() = runTest {
        var fetched = false
        val provider = FcmDeviceTokenProvider({ "cached_fcm" }, { fetched = true; "new" }, {})
        assertEquals("cached_fcm", provider.getToken())
        assertFalse(fetched)
    }

    @Test
    fun firstLoginFetchesAndCachesTheTokenWhenStartupHasNotCachedItYet() = runTest {
        var cached: String? = null
        val provider = FcmDeviceTokenProvider({ cached }, { "fresh_fcm" }, { cached = it })
        assertEquals("fresh_fcm", provider.getToken())
        assertEquals("fresh_fcm", cached)
    }

    @Test
    fun firebaseFailureAllowsLoginWithoutAToken() = runTest {
        val provider = FcmDeviceTokenProvider({ null }, { throw IllegalStateException("Unavailable") }, {})
        assertNull(provider.getToken())
    }

    @Test
    fun slowTokenAcquisitionTimesOutInsteadOfBlockingLoginIndefinitely() = runTest {
        val provider = FcmDeviceTokenProvider({ null }, { awaitCancellation() }, {})
        assertNull(provider.getToken())
    }

    @Test
    fun cancellationIsNotTreatedAsATokenFailure() = runTest {
        val provider = FcmDeviceTokenProvider({ null }, { throw CancellationException("Cancelled") }, {})
        var cancelled = false
        try { provider.getToken() } catch (_: CancellationException) { cancelled = true }
        assertTrue(cancelled)
    }
}
