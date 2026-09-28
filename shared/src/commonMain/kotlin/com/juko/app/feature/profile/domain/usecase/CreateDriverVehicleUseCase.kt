package com.juko.app.feature.profile.domain.usecase

import com.juko.app.core.network.dto.DriverVehicleDto
import com.juko.app.core.util.ProfileImageData
import com.juko.app.feature.profile.domain.repository.ProfileRepository

class CreateDriverVehicleUseCase(
    private val repository: ProfileRepository
) {
    suspend operator fun invoke(
        plateNumber: String,
        seatsCapacity: Int,
        name: String,
        hasRoofRack: Boolean = false,
        images: List<String> = emptyList(),
        imageFiles: List<ProfileImageData> = emptyList()
    ): Result<DriverVehicleDto> {
        return repository.createDriverVehicle(
            plateNumber = plateNumber,
            seatsCapacity = seatsCapacity,
            name = name,
            hasRoofRack = hasRoofRack,
            images = images,
            imageFiles = imageFiles
        )
    }
}
