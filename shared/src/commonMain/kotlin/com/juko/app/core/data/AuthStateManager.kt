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
    private val onLogoutListeners = mutableListOf<() -> Unit>()

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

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

    fun registerOnLogoutListener(listener: () -> Unit) {
        if (!onLogoutListeners.contains(listener)) {
            onLogoutListeners.add(listener)
        }
    }

    fun setLoggedIn(loggedIn: Boolean, name: String? = null, email: String? = null, avatar: String? = null, userId: Int? = null) {
        _isLoggedIn.value = loggedIn
        if (loggedIn) {
            if (userId != null) _currentUserId.value = userId
            if (name != null) _currentUserName.value = name
            if (email != null) _currentUserEmail.value = email
            if (avatar != null) _currentUserAvatar.value = avatar
        } else {
            _currentUserId.value = null
            _currentUserName.value = null
            _currentUserEmail.value = null
            _currentUserAvatar.value = null
        }
    }

    suspend fun clearSessionAsync() {
        _isLoggedIn.value = false
        _currentUserId.value = null
        _currentUserName.value = null
        _currentUserEmail.value = null
        _currentUserAvatar.value = null
        DriverProfileManager.reset()
        RecentSearchesManager.clearAll()
        RideStateManager.reset()
        onLogoutListeners.forEach {
            try { it() } catch (_: Throwable) {}
        }
        try {
            tokenManager?.clear()
        } catch (_: Exception) {}
    }

    fun logout() {
        _isLoggedIn.value = false
        _currentUserId.value = null
        _currentUserName.value = null
        _currentUserEmail.value = null
        _currentUserAvatar.value = null
        DriverProfileManager.reset()
        RecentSearchesManager.clearAll()
        RideStateManager.reset()
        onLogoutListeners.forEach {
            try { it() } catch (_: Throwable) {}
        }
        tokenManager?.let { tm ->
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    tm.clear()
                } catch (_: Exception) {}
            }
        }
    }
}
