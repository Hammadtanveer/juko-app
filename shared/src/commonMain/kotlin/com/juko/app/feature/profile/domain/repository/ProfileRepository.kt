package com.juko.app.feature.profile.domain.repository

import com.juko.app.core.network.dto.UpdatedUserProfileDto
import com.juko.app.core.network.dto.UserProfileDto

interface ProfileRepository {
    suspend fun getProfile(forceRefresh: Boolean = false): Result<UserProfileDto>
    suspend fun updateProfile(
        name: String,
        phoneNumber: String,
        dob: String? = null,
        gender: Int? = null,
        profileImage: String? = null
    ): Result<UpdatedUserProfileDto>
    fun clearCache()
}

