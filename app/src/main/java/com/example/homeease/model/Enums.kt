package com.example.homeease.model

enum class UserRole {
    CUSTOMER,
    PROVIDER
}

enum class BookingStatus {
    PENDING,
    CONFIRMED,
    DECLINED,
    CANCELLED,
    EXPIRED,
    COMPLETED;

    val occupiesSchedule: Boolean
        get() = this == PENDING || this == CONFIRMED

    val isFinal: Boolean
        get() = this == DECLINED || this == CANCELLED || this == EXPIRED || this == COMPLETED

    val displayName: String
        get() = name
}
