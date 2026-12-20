package com.example.homeease.util

import android.util.Patterns

/**
 * Input validation rules implementing BR-10.
 */
object ValidationUtils {

    private val mobileRegex = Regex("^09\\d{9}$")

    fun validateRequired(value: String, label: String): String? {
        return if (value.trim().isEmpty()) "$label is required" else null
    }

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) return "Email is required"
        if (!Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            return "Enter a valid email address"
        }
        return null
    }

    fun validatePassword(password: String): String? {
        if (password.isEmpty()) return "Password is required"
        if (password.length < 6) return "Password must be at least 6 characters"
        return null
    }

    fun validateMobileNumber(mobile: String): String? {
        val cleaned = mobile.trim().replace(" ", "").replace("-", "")
        if (cleaned.isEmpty()) return "Mobile number is required"
        if (!mobileRegex.matches(cleaned)) {
            return "Must be 11 digits starting with 09"
        }
        return null
    }

    fun normalizeMobile(mobile: String): String =
        mobile.trim().replace(" ", "").replace("-", "")

    fun validateServiceAddress(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return "Service address is required"
        if (trimmed.length < 10) return "Address must be at least 10 characters"
        return null
    }

    fun validateServicePrice(priceText: String): Pair<Double?, String?> {
        val trimmed = priceText.trim()
        if (trimmed.isEmpty()) return null to "Price is required"
        val value = trimmed.toDoubleOrNull()
            ?: return null to "Enter a valid number"
        if (value <= 0.0) return null to "Price must be greater than 0"
        return value to null
    }

    fun validateServiceDuration(durationText: String): Pair<Int?, String?> {
        val trimmed = durationText.trim()
        if (trimmed.isEmpty()) return null to "Duration is required"
        val value = trimmed.toIntOrNull()
            ?: return null to "Enter a whole number of hours (1-8)"
        if (value !in 1..8) return null to "Duration must be between 1 and 8 hours"
        return value to null
    }
}
