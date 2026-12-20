package com.example.homeease.util

import com.example.homeease.model.Availability
import com.example.homeease.model.Booking
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.BusySlot
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.SlotState
import com.example.homeease.model.TimeSlotOption

/**
 * Local implementation of HomeEase scheduling and business rules:
 * - BR-01: Overlap detection with 30-minute travel buffer
 * - BR-02: Working hours and blocked dates check
 * - BR-03: End time = start time + service duration
 * - BR-04: Start at least 3 hrs from now, max 30 days ahead, on the hour
 * - BR-05: Allowed booking status transitions
 * - BR-08: Customer 2-hour cancellation cut-off
 * - BR-09: Cannot block dates or shorten hours affecting CONFIRMED bookings
 */
object ConflictChecker {

    const val TRAVEL_BUFFER_MINUTES = 30
    const val MIN_LEAD_HOURS = 3L
    const val MAX_ADVANCE_DAYS = 30
    const val CANCEL_CUTOFF_HOURS = 2L
    const val PENDING_EXPIRY_HOURS = 12L

    data class ConflictResult(
        val hasConflict: Boolean,
        val state: SlotState = SlotState.AVAILABLE,
        val message: String = ""
    )

    /**
     * BR-01 exact formula:
     * conflict exists when newStart < existingEnd + 30 min AND newEnd + 30 min > existingStart.
     */
    fun hasTimeOverlap(
        newStartMin: Int,
        newEndMin: Int,
        existingStartMin: Int,
        existingEndMin: Int
    ): Boolean {
        return newStartMin < existingEndMin + TRAVEL_BUFFER_MINUTES &&
            newEndMin + TRAVEL_BUFFER_MINUTES > existingStartMin
    }

    /**
     * Distinguishes whether a conflict is a direct job overlap vs. a 30-min travel buffer overlap.
     */
    private fun overlapState(
        newStartMin: Int,
        newEndMin: Int,
        existingStartMin: Int,
        existingEndMin: Int
    ): SlotState {
        val directOverlap = newStartMin < existingEndMin && newEndMin > existingStartMin
        return if (directOverlap) SlotState.BOOKED else SlotState.BUFFER
    }

    fun checkBookingConflict(
        provider: ProviderProfile,
        availability: Availability?,
        bookingDate: String,
        startMin: Int,
        durationHours: Int,
        busySlots: List<BusySlot>,
        excludeBookingId: String? = null,
        skipLeadTimeCheck: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): ConflictResult {
        val endMin = startMin + durationHours * 60

        // BR-02: Blocked date
        if (provider.blockedDates.contains(bookingDate)) {
            return ConflictResult(
                hasConflict = true,
                state = SlotState.OUTSIDE_HOURS,
                message = "Provider is unavailable on ${DateTimeUtils.formatDisplayDate(bookingDate)} (blocked date)."
            )
        }

        // BR-02: Weekly working hours
        if (availability == null || !availability.isWorkingDay) {
            return ConflictResult(
                hasConflict = true,
                state = SlotState.OUTSIDE_HOURS,
                message = "Provider does not operate on ${DateTimeUtils.dayDisplayNames[DateTimeUtils.dayOfWeekKey(bookingDate)] ?: "this day"}."
            )
        }

        val workStartMin = DateTimeUtils.parseTimeToMinutes(availability.startTime)
        val workEndMin = DateTimeUtils.parseTimeToMinutes(availability.endTime)
        if (startMin < workStartMin || endMin > workEndMin) {
            return ConflictResult(
                hasConflict = true,
                state = SlotState.OUTSIDE_HOURS,
                message = "Selected time falls outside working hours (${DateTimeUtils.formatTimeRange(availability.startTime, availability.endTime)})."
            )
        }

        // BR-04: On the hour, >= 3 hrs from now, <= 30 days ahead
        if (startMin % 60 != 0) {
            return ConflictResult(
                hasConflict = true,
                state = SlotState.TOO_SOON,
                message = "Bookings must start on the hour."
            )
        }

        val advanceDays = DateTimeUtils.daysFromToday(bookingDate)
        if (advanceDays < 0 || advanceDays > MAX_ADVANCE_DAYS) {
            return ConflictResult(
                hasConflict = true,
                state = SlotState.TOO_SOON,
                message = "Booking date must be within the next $MAX_ADVANCE_DAYS days."
            )
        }

        if (!skipLeadTimeCheck) {
            val startMillis = DateTimeUtils.dateTimeToEpochMillis(
                bookingDate,
                DateTimeUtils.formatMinutesToTime24(startMin)
            )
            val minLeadMillis = nowMillis + MIN_LEAD_HOURS * 60L * 60L * 1000L
            if (startMillis < minLeadMillis) {
                return ConflictResult(
                    hasConflict = true,
                    state = SlotState.TOO_SOON,
                    message = "Start time must be at least $MIN_LEAD_HOURS hours from now."
                )
            }
        }

        // BR-01: Check against all active (PENDING/CONFIRMED) busy slots with 30-min travel buffer
        for (slot in busySlots) {
            if (excludeBookingId != null && slot.bookingId == excludeBookingId) continue
            if (hasTimeOverlap(startMin, endMin, slot.startMin, slot.endMin)) {
                val state = overlapState(startMin, endMin, slot.startMin, slot.endMin)
                val range = "${DateTimeUtils.formatMinutesToDisplay(slot.startMin)} - ${DateTimeUtils.formatMinutesToDisplay(slot.endMin)}"
                val reason = if (state == SlotState.BUFFER) {
                    "Conflicts with the 30-minute travel buffer around an existing booking ($range)."
                } else {
                    "Overlaps an existing booking ($range)."
                }
                return ConflictResult(hasConflict = true, state = state, message = reason)
            }
        }

        return ConflictResult(hasConflict = false, state = SlotState.AVAILABLE)
    }

    /**
     * Generates hourly start-time slot options for Provider Details & Time Slots screen.
     */
    fun computeAvailableSlots(
        provider: ProviderProfile,
        availability: Availability?,
        bookingDate: String,
        durationHours: Int,
        busySlots: List<BusySlot>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TimeSlotOption> {
        if (availability == null || !availability.isWorkingDay) return emptyList()
        if (provider.blockedDates.contains(bookingDate)) return emptyList()

        val workStart = DateTimeUtils.parseTimeToMinutes(availability.startTime)
        val workEnd = DateTimeUtils.parseTimeToMinutes(availability.endTime)
        val durationMin = durationHours * 60
        val slots = mutableListOf<TimeSlotOption>()

        // Offer every hourly start time where the service fits within working hours
        var candidateStart = workStart
        while (candidateStart + durationMin <= workEnd) {
            val candidateEnd = candidateStart + durationMin
            val result = checkBookingConflict(
                provider = provider,
                availability = availability,
                bookingDate = bookingDate,
                startMin = candidateStart,
                durationHours = durationHours,
                busySlots = busySlots,
                nowMillis = nowMillis
            )
            slots.add(
                TimeSlotOption(
                    startMin = candidateStart,
                    endMin = candidateEnd,
                    startTime = DateTimeUtils.formatMinutesToTime24(candidateStart),
                    displayTime = DateTimeUtils.formatMinutesToDisplay(candidateStart),
                    state = result.state,
                    reason = result.message
                )
            )
            candidateStart += 60
        }
        return slots
    }

    /**
     * BR-05: Allowed status transitions.
     */
    fun canTransition(from: BookingStatus, to: BookingStatus): Boolean {
        return when (from) {
            BookingStatus.PENDING -> to == BookingStatus.CONFIRMED ||
                to == BookingStatus.DECLINED ||
                to == BookingStatus.CANCELLED ||
                to == BookingStatus.EXPIRED
            BookingStatus.CONFIRMED -> to == BookingStatus.COMPLETED ||
                to == BookingStatus.CANCELLED
            BookingStatus.DECLINED,
            BookingStatus.CANCELLED,
            BookingStatus.EXPIRED,
            BookingStatus.COMPLETED -> false
        }
    }

    /**
     * BR-08: Customer may cancel only up to 2 hours before start time.
     */
    fun canCustomerCancel(booking: Booking, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (booking.status != BookingStatus.PENDING && booking.status != BookingStatus.CONFIRMED) {
            return false
        }
        val startMillis = DateTimeUtils.dateTimeToEpochMillis(booking.bookingDate, booking.startTime)
        val cutoffMillis = startMillis - CANCEL_CUTOFF_HOURS * 60L * 60L * 1000L
        return nowMillis <= cutoffMillis
    }

    /**
     * BR-09: Provider cannot block a date that has any CONFIRMED booking.
     */
    fun hasConfirmedBookingOnDate(bookings: List<Booking>, providerId: String, date: String): Boolean {
        return bookings.any {
            it.providerId == providerId &&
                it.bookingDate == date &&
                it.status == BookingStatus.CONFIRMED
        }
    }

    /**
     * BR-09: Provider cannot shorten or turn off working hours if a CONFIRMED booking falls outside them.
     */
    fun findConflictingConfirmedBookingForAvailability(
        bookings: List<Booking>,
        providerId: String,
        newAvailability: Availability
    ): Booking? {
        val newStart = DateTimeUtils.parseTimeToMinutes(newAvailability.startTime)
        val newEnd = DateTimeUtils.parseTimeToMinutes(newAvailability.endTime)
        return bookings.firstOrNull { booking ->
            booking.providerId == providerId &&
                booking.status == BookingStatus.CONFIRMED &&
                DateTimeUtils.dayOfWeekKey(booking.bookingDate) == newAvailability.dayOfWeek &&
                (
                    !newAvailability.isWorkingDay ||
                        DateTimeUtils.parseTimeToMinutes(booking.startTime) < newStart ||
                        DateTimeUtils.parseTimeToMinutes(booking.endTime) > newEnd
                    )
        }
    }
}
