package com.juko.app.feature.profile.domain.usecase

import com.juko.app.core.network.dto.DriverVehicleDto
import com.juko.app.feature.profile.domain.repository.ProfileRepository

/**
 * Use case to retrieve a single driver vehicle's full details by vehicle ID.
 * Directly maps to GET /v1/drivers/vehicle-details/retrieve/{id}/
 */
class GetDriverVehicleUseCase(
    private val profileRepository: ProfileRepository
) {
    suspend operator fun invoke(vehicleId: Int): Result<DriverVehicleDto> {
        return profileRepository.getDriverVehicle(vehicleId)
    }
}
