package com.juko.app.core.data

import com.juko.app.feature.profile.domain.DriverProfileManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Global reactive manager for user authentication state (Guest vs Authenticated).
 * Enables public browsing for Search and gates protected features.
 */
object AuthStateManager {

    private var tokenManager: TokenManager? = null
    private val onLogoutListeners = LinkedHashSet<() -> Unit>()

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _currentUserId = MutableStateFlow<Int?>(null)
    val currentUserId: StateFlow<Int?> = _currentUserId.asStateFlow()

    private val _currentUserName = MutableStateFlow<String?>(null)
    val currentUserName: StateFlow<String?> = _currentUserName.asStateFlow()

    private val _currentUserEmail = MutableStateFlow<String?>(null)
    val currentUserEmail: StateFlow<String?> = _currentUserEmail.asStateFlow()

    private val _currentUserAvatar = MutableStateFlow<String?>(null)
    val currentUserAvatar: StateFlow<String?> = _currentUserAvatar.asStateFlow()

    fun initialize(tokenManager: TokenManager) {
        this.tokenManager = tokenManager
    }

    fun markInitialized() {
        _isInitialized.value = true
    }

    /**
     * Registers a listener invoked upon user logout or session clearing.
     * Deduplicates identical listeners via LinkedHashSet and returns an unregister function.
     */
    fun registerOnLogoutListener(listener: () -> Unit): () -> Unit {
        onLogoutListeners.add(listener)
        return { unregisterOnLogoutListener(listener) }
    }

    /**
     * Unregisters a specific logout listener.
     */
    fun unregisterOnLogoutListener(listener: () -> Unit) {
        onLogoutListeners.remove(listener)
    }

    fun setLoggedIn(loggedIn: Boolean, name: String? = null, email: String? = null, avatar: String? = null, userId: Int? = null) {
        val previousUserId = _currentUserId.value
        val wasLoggedIn = _isLoggedIn.value
        _isLoggedIn.value = loggedIn
        if (loggedIn) {
            if (userId != null) {
                _currentUserId.value = userId
                if (previousUserId != null && previousUserId != userId) {
                    RideStateManager.onUserChanged(userId)
                } else if (previousUserId == null) {
                    RideStateManager.restoreFromStorage(force = false)
                }
            } else if (!wasLoggedIn) {
                RideStateManager.restoreFromStorage(force = false)
            }
            if (name != null) _currentUserName.value = name
            if (email != null) _currentUserEmail.value = email
            if (avatar != null) _currentUserAvatar.value = avatar
        } else {
            if (wasLoggedIn || previousUserId != null) {
                notifyLogoutAndClearSession()
            }
        }
    }

    /**
     * Centralized session cleanup: resets in-memory managers, cached rides,
     * driver profile, and safely invokes registered logout callbacks using a defensive copy.
     */
    private fun notifyLogoutAndClearSession() {
        _isLoggedIn.value = false
        _currentUserId.value = null
        _currentUserName.value = null
        _currentUserEmail.value = null
        _currentUserAvatar.value = null
        DriverProfileManager.reset()
        RecentSearchesManager.clearAll()
        RideStateManager.reset()

        // Defensive snapshot copy prevents ConcurrentModificationException if a callback unregisters during invocation
        val listenersCopy = onLogoutListeners.toList()
        listenersCopy.forEach {
            try { it() } catch (_: Throwable) {}
        }
    }

    suspend fun clearSessionAsync() {
        notifyLogoutAndClearSession()
        try {
            tokenManager?.clear()
        } catch (_: Exception) {}
    }

    fun logout() {
        notifyLogoutAndClearSession()
        tokenManager?.let { tm ->
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    tm.clear()
                } catch (_: Exception) {}
            }
        }
    }
}
