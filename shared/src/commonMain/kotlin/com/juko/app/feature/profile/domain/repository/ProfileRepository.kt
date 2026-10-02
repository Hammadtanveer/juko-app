package com.juko.app.feature.profile.domain.repository

import com.juko.app.core.network.dto.DriverDetailDto
import com.juko.app.core.network.dto.DriverVehicleDto
import com.juko.app.core.network.dto.UpdatedUserProfileDto
import com.juko.app.core.network.dto.UserProfileDto
import com.juko.app.core.util.ProfileImageData

interface ProfileRepository {
    suspend fun getProfile(forceRefresh: Boolean = false): Result<UserProfileDto>
    suspend fun updateProfile(
        name: String,
        phoneNumber: String,
        dob: String? = null,
        gender: Int? = null,
        profileImage: ProfileImageData? = null
    ): Result<UpdatedUserProfileDto>
    suspend fun createDriverDetails(
        drivingLicenseNumber: String,
        frontImage: ProfileImageData? = null,
        backImage: ProfileImageData? = null,
        frontImageUri: String? = null,
        backImageUri: String? = null
    ): Result<DriverDetailDto>
    suspend fun updateDriverDetails(
        id: Int,
        drivingLicenseNumber: String,
        frontImage: ProfileImageData? = null,
        backImage: ProfileImageData? = null,
        frontImageUri: String? = null,
        backImageUri: String? = null
    ): Result<DriverDetailDto>
    suspend fun createDriverVehicle(
        plateNumber: String,
        seatsCapacity: Int,
        name: String,
        hasRoofRack: Boolean = false,
        images: List<String> = emptyList(),
        imageFiles: List<ProfileImageData> = emptyList()
    ): Result<DriverVehicleDto>
    suspend fun getDriverVehicle(vehicleId: Int): Result<DriverVehicleDto>
    suspend fun updateDriverVehicle(
        id: Int,
        plateNumber: String,
        seatsCapacity: Int,
        name: String,
        hasRoofRack: Boolean = false,
        images: List<String> = emptyList(),
        imageFiles: List<ProfileImageData> = emptyList()
    ): Result<DriverVehicleDto>
    suspend fun deleteDriverVehicle(vehicleId: Int): Result<Unit>
    suspend fun deleteAccount(): Result<Unit>
    fun clearCache()
}

