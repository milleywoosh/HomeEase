package com.example.homeease

import com.example.homeease.model.Availability
import com.example.homeease.model.Booking
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.BusySlot
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.SlotState
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictCheckerTest {

    private val provider = ProviderProfile(
        providerId = "prov_test",
        businessName = "CleanPro Cebu",
        category = "Cleaning",
        description = "Test provider",
        serviceArea = "Lahug, Cebu City",
        blockedDates = listOf(DateTimeUtils.dateOffsetFromToday(10))
    )

    private val fullWeekHours = Availability(
        providerId = "prov_test",
        dayOfWeek = "MON",
        isWorkingDay = true,
        startTime = "08:00",
        endTime = "20:00"
    )

    // Existing booking: 1:00 PM (780) - 4:00 PM (960)
    private val existingSlot = listOf(BusySlot("bk_1", 780, 960))

    @Test
    fun br01_exactProposalScenario_2pmConflictsWith1to4pm() {
        // 2:00 PM - 4:00 PM (840..960) vs 1:00 PM - 4:00 PM (780..960)
        assertTrue(ConflictChecker.hasTimeOverlap(840, 960, 780, 960))
    }

    @Test
    fun br01_bufferPreventsBackToBackWithout30Minutes() {
        // 11:00 AM - 1:00 PM (660..780): ends at 1:00 PM, +30m buffer overlaps 1:00 PM start
        assertTrue(ConflictChecker.hasTimeOverlap(660, 780, 780, 960))
        // 4:00 PM - 6:00 PM (960..1080): starts at 4:00 PM, inside existing 30m trailing buffer
        assertTrue(ConflictChecker.hasTimeOverlap(960, 1080, 780, 960))
    }

    @Test
    fun br01_allowsJobsWithAtLeast30MinuteGap() {
        // 10:00 AM - 12:00 PM (600..720) -> 60-min gap before 1:00 PM (780)
        assertFalse(ConflictChecker.hasTimeOverlap(600, 720, 780, 960))
        // 5:00 PM - 7:00 PM (1020..1140) -> 60-min gap after 4:00 PM (960)
        assertFalse(ConflictChecker.hasTimeOverlap(1020, 1140, 780, 960))
    }

    @Test
    fun br01_wireframe2_slotGridMatchesProposalExactly() {
        val tomorrow = DateTimeUtils.dateOffsetFromToday(1)
        val avail = fullWeekHours.copy(dayOfWeek = DateTimeUtils.dayOfWeekKey(tomorrow))
        val slots = ConflictChecker.computeAvailableSlots(
            provider = provider,
            availability = avail,
            bookingDate = tomorrow,
            durationHours = 2,
            busySlots = existingSlot
        )

        val openHours = slots.filter { it.isSelectable }.map { it.startTime }
        assertEquals(listOf("08:00", "09:00", "10:00", "17:00", "18:00"), openHours)

        val bufferHours = slots.filter { it.state == SlotState.BUFFER }.map { it.startTime }
        assertEquals(listOf("11:00", "16:00"), bufferHours)
    }

    @Test
    fun br02_blockedDateReturnsNoAvailableSlots() {
        val blockedDate = DateTimeUtils.dateOffsetFromToday(10)
        val avail = fullWeekHours.copy(dayOfWeek = DateTimeUtils.dayOfWeekKey(blockedDate))
        val slots = ConflictChecker.computeAvailableSlots(
            provider = provider,
            availability = avail,
            bookingDate = blockedDate,
            durationHours = 2,
            busySlots = emptyList()
        )
        assertTrue(slots.isEmpty())
    }

    @Test
    fun br05_statusTransitionsEnforced() {
        assertTrue(ConflictChecker.canTransition(BookingStatus.PENDING, BookingStatus.CONFIRMED))
        assertTrue(ConflictChecker.canTransition(BookingStatus.PENDING, BookingStatus.DECLINED))
        assertTrue(ConflictChecker.canTransition(BookingStatus.CONFIRMED, BookingStatus.COMPLETED))
        assertFalse(ConflictChecker.canTransition(BookingStatus.DECLINED, BookingStatus.COMPLETED))
        assertFalse(ConflictChecker.canTransition(BookingStatus.CANCELLED, BookingStatus.CONFIRMED))
        assertFalse(ConflictChecker.canTransition(BookingStatus.COMPLETED, BookingStatus.CANCELLED))
    }

    @Test
    fun br09_blocksChangingHoursWhenConfirmedBookingExists() {
        val tomorrow = DateTimeUtils.dateOffsetFromToday(1)
        val dayKey = DateTimeUtils.dayOfWeekKey(tomorrow)
        val confirmedBooking = Booking(
            bookingId = "bk_c1",
            customerId = "c1",
            customerName = "Ana Lim",
            providerId = "prov_test",
            providerName = "CleanPro Cebu",
            serviceId = "s1",
            serviceName = "Deep Cleaning",
            price = 1800.0,
            bookingDate = tomorrow,
            startTime = "13:00",
            endTime = "16:00",
            address = "Lahug, Cebu City",
            contactNumber = "09171234567",
            status = BookingStatus.CONFIRMED
        )
        assertTrue(ConflictChecker.hasConfirmedBookingOnDate(listOf(confirmedBooking), "prov_test", tomorrow))

        val shortenedHours = Availability("prov_test", dayKey, true, "08:00", "15:00")
        assertNotNull(
            ConflictChecker.findConflictingConfirmedBookingForAvailability(
                listOf(confirmedBooking),
                "prov_test",
                shortenedHours
            )
        )
    }

    @Test
    fun br04_rejectsDatesBeyond30Days() {
        val tooFar = DateTimeUtils.dateOffsetFromToday(35)
        val avail = fullWeekHours.copy(dayOfWeek = DateTimeUtils.dayOfWeekKey(tooFar))
        val result = ConflictChecker.checkBookingConflict(
            provider = provider,
            availability = avail,
            bookingDate = tooFar,
            startMin = 600,
            durationHours = 2,
            busySlots = emptyList()
        )
        assertTrue(result.hasConflict)
        assertEquals(SlotState.TOO_SOON, result.state)
    }

    @Test
    fun br08_customerCancelCutoffEnforced() {
        val tomorrow = DateTimeUtils.dateOffsetFromToday(1)
        val futureBooking = Booking(
            bookingId = "bk_f1",
            customerId = "c1",
            customerName = "Maria",
            providerId = "prov_test",
            providerName = "CleanPro Cebu",
            serviceId = "s1",
            serviceName = "Home Cleaning",
            price = 800.0,
            bookingDate = tomorrow,
            startTime = "14:00",
            endTime = "16:00",
            address = "Lahug, Cebu City",
            contactNumber = "09171234567",
            status = BookingStatus.CONFIRMED
        )
        assertTrue(ConflictChecker.canCustomerCancel(futureBooking))

        val startMillis = DateTimeUtils.dateTimeToEpochMillis(tomorrow, "14:00")
        val oneHourBefore = startMillis - 60L * 60L * 1000L
        assertFalse(ConflictChecker.canCustomerCancel(futureBooking, nowMillis = oneHourBefore))
    }

    @Test
    fun dateTimeUtils_utcPickerRoundTripIsStable() {
        val sample = DateTimeUtils.dateOffsetFromToday(5)
        val millis = DateTimeUtils.isoDateToPickerMillis(sample)
        assertEquals(sample, DateTimeUtils.pickerMillisToIsoDate(millis))
    }
}
