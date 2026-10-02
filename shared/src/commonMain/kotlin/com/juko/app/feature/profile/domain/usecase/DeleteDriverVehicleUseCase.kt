package com.juko.app.feature.profile.domain.usecase

import com.juko.app.feature.profile.domain.repository.ProfileRepository

/**
 * Use case to delete a driver vehicle.
 * Maps to DELETE /v1/drivers/vehicle-details/delete/{id}/
 */
class DeleteDriverVehicleUseCase(
    private val profileRepository: ProfileRepository
) {
    suspend operator fun invoke(vehicleId: Int): Result<Unit> {
        return profileRepository.deleteDriverVehicle(vehicleId)
    }
}
