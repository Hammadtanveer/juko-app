package com.juko.app.core.data

import kotlin.test.*

class AuthStateManagerTest {

    @BeforeTest
    fun setUp() {
        AuthStateManager.setLoggedIn(false)
    }

    @AfterTest
    fun tearDown() {
        AuthStateManager.setLoggedIn(false)
    }

    @Test
    fun testDuplicateRegistrationIgnored() {
        var callCount = 0
        val listener: () -> Unit = { callCount++ }

        AuthStateManager.registerOnLogoutListener(listener)
        AuthStateManager.registerOnLogoutListener(listener)

        AuthStateManager.setLoggedIn(true, userId = 101)
        AuthStateManager.logout()

        assertEquals(1, callCount)
        AuthStateManager.unregisterOnLogoutListener(listener)
    }

    @Test
    fun testUnregisterListenerWorks() {
        var callCount = 0
        val listener: () -> Unit = { callCount++ }

        AuthStateManager.registerOnLogoutListener(listener)
        AuthStateManager.unregisterOnLogoutListener(listener)

        AuthStateManager.setLoggedIn(true, userId = 101)
        AuthStateManager.logout()

        assertEquals(0, callCount)
    }

    @Test
    fun testUnregisterViaDisposer() {
        var callCount = 0
        val unsubscribe = AuthStateManager.registerOnLogoutListener { callCount++ }

        unsubscribe()

        AuthStateManager.setLoggedIn(true, userId = 101)
        AuthStateManager.logout()

        assertEquals(0, callCount)
    }

    @Test
    fun testConcurrentModificationSafeDuringLogout() {
        var listener2Called = false
        var dispose1: (() -> Unit)? = null

        val listener1: () -> Unit = {
            // Unregister during callback execution
            dispose1?.invoke()
            // Also register a new listener during callback execution
            AuthStateManager.registerOnLogoutListener { listener2Called = true }
        }

        dispose1 = AuthStateManager.registerOnLogoutListener(listener1)

        AuthStateManager.setLoggedIn(true, userId = 101)
        // Must not throw ConcurrentModificationException
        AuthStateManager.logout()

        dispose1.invoke()
    }

    @Test
    fun testSetLoggedInFalseClearsSessionAndNotifiesListeners() {
        var listenerCalled = false
        val unsubscribe = AuthStateManager.registerOnLogoutListener {
            listenerCalled = true
        }

        AuthStateManager.setLoggedIn(true, userId = 101, name = "Test User")
        assertTrue(AuthStateManager.isLoggedIn.value)
        assertEquals(101, AuthStateManager.currentUserId.value)

        AuthStateManager.setLoggedIn(false)

        assertFalse(AuthStateManager.isLoggedIn.value)
        assertNull(AuthStateManager.currentUserId.value)
        assertTrue(listenerCalled)

        unsubscribe()
    }

    @Test
    fun testLogoutIdempotencyWhenAlreadyLoggedOut() {
        var callCount = 0
        val unsubscribe = AuthStateManager.registerOnLogoutListener { callCount++ }

        // Start from logged-out state
        assertFalse(AuthStateManager.isLoggedIn.value)
        assertNull(AuthStateManager.currentUserId.value)

        // Calling setLoggedIn(false) when already logged out should not re-trigger callbacks
        AuthStateManager.setLoggedIn(false)
        assertEquals(0, callCount)

        // Log in and log out once
        AuthStateManager.setLoggedIn(true, userId = 101)
        AuthStateManager.logout()
        assertEquals(1, callCount)

        // Calling setLoggedIn(false) again while already logged out
        AuthStateManager.setLoggedIn(false)
        assertEquals(1, callCount)

        unsubscribe()
    }
}
