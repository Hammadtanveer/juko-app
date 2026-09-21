package com.juko.app.feature.profile.domain.repository

import com.juko.app.core.network.dto.UserProfileDto

interface ProfileRepository {
    suspend fun getProfile(forceRefresh: Boolean = false): Result<UserProfileDto>
    fun clearCache()
}
