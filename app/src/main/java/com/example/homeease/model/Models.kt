package com.example.homeease.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class User(
    val userId: String,
    val fullName: String,
    val email: String,
    val mobileNumber: String,
    val role: UserRole,
    val createdAt: Long = System.currentTimeMillis()
) : Parcelable

@Parcelize
data class ProviderProfile(
    val providerId: String,
    val businessName: String,
    val category: String,
    val description: String,
    val serviceArea: String,
    val blockedDates: List<String> = emptyList(),
    val isActive: Boolean = true
) : Parcelable

@Parcelize
data class Service(
    val serviceId: String,
    val providerId: String,
    val name: String,
    val description: String,
    val price: Double,
    val durationHours: Int,
    val isActive: Boolean = true
) : Parcelable

@Parcelize
data class Availability(
    val providerId: String,
    val dayOfWeek: String, // "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"
    val isWorkingDay: Boolean,
    val startTime: String, // 24-hr format "HH:mm", e.g., "08:00"
    val endTime: String    // 24-hr format "HH:mm", e.g., "20:00"
) : Parcelable

@Parcelize
data class Booking(
    val bookingId: String,
    val customerId: String,
    val customerName: String,
    val providerId: String,
    val providerName: String,
    val serviceId: String,
    val serviceName: String,
    val price: Double,
    val bookingDate: String, // "yyyy-MM-dd"
    val startTime: String,   // "HH:mm"
    val endTime: String,     // "HH:mm"
    val address: String,
    val contactNumber: String,
    val notes: String = "",
    val status: BookingStatus = BookingStatus.PENDING,
    val cancelReason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) : Parcelable

@Parcelize
data class BusySlot(
    val bookingId: String,
    val startMin: Int,
    val endMin: Int
) : Parcelable

@Parcelize
data class ScheduleDay(
    val scheduleId: String, // "${providerId}_${date}"
    val providerId: String,
    val date: String,       // "yyyy-MM-dd"
    val busy: List<BusySlot> = emptyList()
) : Parcelable

enum class SlotState {
    AVAILABLE,
    BOOKED,
    BUFFER,
    OUTSIDE_HOURS,
    TOO_SOON
}

data class TimeSlotOption(
    val startMin: Int,
    val endMin: Int,
    val startTime: String, // "HH:mm"
    val displayTime: String, // "8:00 AM"
    val state: SlotState,
    val reason: String = ""
) {
    val isSelectable: Boolean
        get() = state == SlotState.AVAILABLE
}

data class ScheduleTimelineItem(
    val timeLabel: String,
    val title: String,
    val subtitle: String,
    val type: Type,
    val booking: Booking? = null
) {
    enum class Type {
        PENDING_BOOKING,
        CONFIRMED_BOOKING,
        TRAVEL_BUFFER,
        INFO
    }
}
