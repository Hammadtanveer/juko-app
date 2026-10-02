package com.juko.app.feature.profile.domain.usecase

import com.juko.app.core.network.dto.DriverVehicleDto
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.profile.domain.repository.ProfileRepository

/**
 * Use case to update an existing driver vehicle.
 * Maps to PUT /v1/drivers/vehicle-details/update/{id}/
 */
class UpdateDriverVehicleUseCase(
    private val profileRepository: ProfileRepository
) {
    suspend operator fun invoke(
        id: Int,
        plateNumber: String,
        seatsCapacity: Int,
        name: String,
        hasRoofRack: Boolean = false,
        images: List<String> = emptyList(),
        imageFiles: List<ProfileImageData> = emptyList()
    ): Result<DriverVehicleDto> {
        return profileRepository.updateDriverVehicle(
            id = id,
            plateNumber = plateNumber,
            seatsCapacity = seatsCapacity,
            name = name,
            hasRoofRack = hasRoofRack,
            images = images,
            imageFiles = imageFiles
        )
    }
}
