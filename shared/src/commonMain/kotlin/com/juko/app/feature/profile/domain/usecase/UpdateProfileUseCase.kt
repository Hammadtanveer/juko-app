package com.juko.app.feature.profile.domain.usecase

import com.juko.app.core.network.dto.UpdatedUserProfileDto
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.profile.domain.repository.ProfileRepository

class UpdateProfileUseCase(
    private val repository: ProfileRepository
) {
    suspend operator fun invoke(
        name: String,
        phoneNumber: String,
        dob: String? = null,
        gender: Int? = null,
        profileImage: ProfileImageData? = null
    ): Result<UpdatedUserProfileDto> {
        return repository.updateProfile(
            name = name,
            phoneNumber = phoneNumber,
            dob = dob,
            gender = gender,
            profileImage = profileImage
        )
    }
}
