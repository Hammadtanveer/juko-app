package com.juko.app.feature.profile.domain

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.juko.app.feature.profile.presentation.VehicleItem

/**
 * Shared singleton managing driver profile completion state across the app.
 */
object DriverProfileManager {

    var userId by mutableStateOf<Int?>(null)
    var fullName by mutableStateOf("")
    var email by mutableStateOf("")
    var phoneCountryCode by mutableStateOf("+91")
    var phoneNumber by mutableStateOf("")
    var isPhoneVerified by mutableStateOf(false)
    var profileImage by mutableStateOf<String?>(null)

    // Driver specific info
    var isDriver by mutableStateOf(false)
    var driverDetailId by mutableStateOf<Int?>(null)
    var isVerified by mutableStateOf(false)
    var avgRating by mutableStateOf("0.0")
    var totalCompletedRides by mutableStateOf(0)

    // Licence details (null/blank by default)
    var drivingLicenseNumber by mutableStateOf<String?>("")
    var frontLicenceUri by mutableStateOf<String?>(null)
    var backLicenceUri by mutableStateOf<String?>(null)

    // Vehicles list (default empty for normal users)
    var vehicles by mutableStateOf<List<VehicleItem>>(emptyList())

    fun getMissingRequirements(): List<String> {
        val missing = mutableListOf<String>()
        if (fullName.isBlank()) {
            missing.add("Full Name")
        }
        if (phoneNumber.length != 10) {
            missing.add("10-Digit Verified Phone Number")
        }
        if (frontLicenceUri.isNullOrBlank()) {
            missing.add("Driving Licence Front Photo")
        }
        if (backLicenceUri.isNullOrBlank()) {
            missing.add("Driving Licence Back Photo")
        }
        if (vehicles.isEmpty()) {
            missing.add("At least 1 Registered Vehicle")
        }
        return missing
    }

    fun isProfileCompleteForPublishing(): Boolean {
        return (isDriver || driverDetailId != null || !frontLicenceUri.isNullOrBlank() || !backLicenceUri.isNullOrBlank()) && getMissingRequirements().isEmpty()
    }

    fun reset() {
        userId = null
        fullName = ""
        email = ""
        phoneCountryCode = "+91"
        phoneNumber = ""
        isPhoneVerified = false
        profileImage = null
        isDriver = false
        driverDetailId = null
        isVerified = false
        avgRating = "0.0"
        totalCompletedRides = 0
        drivingLicenseNumber = ""
        frontLicenceUri = null
        backLicenceUri = null
        vehicles = emptyList()
    }
}
