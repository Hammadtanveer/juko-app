package com.juko.app.feature.profile.domain.usecase

import com.juko.app.core.network.dto.DriverDetailDto
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.profile.domain.repository.ProfileRepository

class UpdateDriverDetailsUseCase(
    private val repository: ProfileRepository
) {
    suspend operator fun invoke(
        id: Int,
        drivingLicenseNumber: String,
        frontImage: ProfileImageData? = null,
        backImage: ProfileImageData? = null,
        frontImageUri: String? = null,
        backImageUri: String? = null
    ): Result<DriverDetailDto> {
        return repository.updateDriverDetails(
            id = id,
            drivingLicenseNumber = drivingLicenseNumber,
            frontImage = frontImage,
            backImage = backImage,
            frontImageUri = frontImageUri,
            backImageUri = backImageUri
        )
    }
}
