package com.example.homeease.data

import com.example.homeease.model.Availability
import com.example.homeease.model.Booking
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.BusySlot
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.ScheduleDay
import com.example.homeease.model.Service
import com.example.homeease.model.User
import com.example.homeease.model.UserRole
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import java.util.UUID

/**
 * In-memory local data repository for Phase 1 (no Firebase).
 * Mirrors the planned Cloud Firestore collections:
 *   users, providers, services, availability, bookings, scheduleDays
 */
object SampleData {

    private var initialized = false

    val users = mutableListOf<User>()
    private val passwords = mutableMapOf<String, String>() // email -> password (mock local auth only)
    val providers = mutableListOf<ProviderProfile>()
    val services = mutableListOf<Service>()
    val availabilityMap = mutableMapOf<String, MutableList<Availability>>() // providerId -> 7 weekday records
    val bookings = mutableListOf<Booking>()
    val scheduleDays = mutableMapOf<String, ScheduleDay>() // "${providerId}_${date}" -> ScheduleDay

    var currentUser: User? = null
        private set

    init {
        ensureSeeded()
    }

    fun ensureSeeded() {
        if (initialized) return
        initialized = true

        val today = DateTimeUtils.todayIso()
        val tomorrow = DateTimeUtils.dateOffsetFromToday(1)
        val plus2Days = DateTimeUtils.dateOffsetFromToday(2)
        val plus3Days = DateTimeUtils.dateOffsetFromToday(3)
        val minus3Days = DateTimeUtils.dateOffsetFromToday(-3)
        val minus5Days = DateTimeUtils.dateOffsetFromToday(-5)
        val blockedSampleDate = DateTimeUtils.dateOffsetFromToday(10)

        // Seed Users (Customers + Service Providers)
        val maria = User("cust_maria", "Maria Santos", "maria@homeease.ph", "09171234567", UserRole.CUSTOMER)
        val pedro = User("cust_pedro", "Pedro Reyes", "pedro@homeease.ph", "09182345678", UserRole.CUSTOMER)
        val ana = User("cust_ana", "Ana Lim", "ana@homeease.ph", "09193456789", UserRole.CUSTOMER)
        val jose = User("cust_jose", "Jose Tan", "jose@homeease.ph", "09204567890", UserRole.CUSTOMER)
        val carlo = User("cust_carlo", "Carlo Mendoza", "carlo@homeease.ph", "09215678901", UserRole.CUSTOMER)

        val cleanProUser = User("prov_cleanpro", "CleanPro Cebu", "cleanpro@homeease.ph", "09175551111", UserRole.PROVIDER)
        val plumbingUser = User("prov_plumbing", "Dela Cruz Plumbing", "plumbing@homeease.ph", "09175552222", UserRole.PROVIDER)
        val electricalUser = User("prov_electrical", "BrightSpark Electrical", "electrical@homeease.ph", "09175553333", UserRole.PROVIDER)
        val airconUser = User("prov_aircon", "CoolAir Aircon Care", "aircon@homeease.ph", "09175554444", UserRole.PROVIDER)

        users.addAll(listOf(maria, pedro, ana, jose, carlo, cleanProUser, plumbingUser, electricalUser, airconUser))
        users.forEach { passwords[it.email.lowercase()] = "123456" }

        // Seed Provider Profiles (matching proposal wireframes)
        providers.addAll(
            listOf(
                ProviderProfile(
                    providerId = cleanProUser.userId,
                    businessName = "CleanPro Cebu",
                    category = "Cleaning",
                    description = "Trusted residential cleaners for regular upkeep, deep cleaning, and move-out sanitation.",
                    serviceArea = "Lahug, Cebu City",
                    blockedDates = listOf(blockedSampleDate),
                    isActive = true
                ),
                ProviderProfile(
                    providerId = plumbingUser.userId,
                    businessName = "Dela Cruz Plumbing",
                    category = "Plumbing",
                    description = "Fast leak repair, pipe installation, faucet replacement, and drain declogging.",
                    serviceArea = "Banilad, Cebu City",
                    blockedDates = emptyList(),
                    isActive = true
                ),
                ProviderProfile(
                    providerId = electricalUser.userId,
                    businessName = "BrightSpark Electrical",
                    category = "Electrical",
                    description = "Licensed electricians handling outlets, breakers, ceiling lights, and safety checks.",
                    serviceArea = "Mabolo, Cebu City",
                    blockedDates = emptyList(),
                    isActive = true
                ),
                ProviderProfile(
                    providerId = airconUser.userId,
                    businessName = "CoolAir Aircon Care",
                    category = "Aircon repair",
                    description = "Split and window-type aircon cleaning, freon charging, and diagnostics.",
                    serviceArea = "Talamban, Cebu City",
                    blockedDates = emptyList(),
                    isActive = true
                )
            )
        )

        // Seed Services
        services.addAll(
            listOf(
                // CleanPro Cebu
                Service("svc_cp_1", cleanProUser.userId, "Home Cleaning", "General sweeping, mopping, dusting, and bathroom refresh.", 800.0, 2, true),
                Service("svc_cp_2", cleanProUser.userId, "Deep Cleaning", "Intensive kitchen, bath, upholstery, and corner-to-corner clean.", 1800.0, 4, true),
                Service("svc_cp_3", cleanProUser.userId, "Move-out Cleaning", "Full unit sanitation before handover or move-in.", 2600.0, 6, true),
                // Dela Cruz Plumbing
                Service("svc_dp_1", plumbingUser.userId, "Leak Inspection & Fix", "Find and seal sink, pipe, or toilet leaks.", 500.0, 1, true),
                Service("svc_dp_2", plumbingUser.userId, "Drain Declogging", "Clear kitchen sink, floor drain, or toilet blockage.", 900.0, 2, true),
                Service("svc_dp_3", plumbingUser.userId, "Fixture Installation", "Install faucet, bidet, shower set, or heater piping.", 1400.0, 3, true),
                // BrightSpark Electrical
                Service("svc_be_1", electricalUser.userId, "Outlet & Switch Repair", "Replace faulty switches, sockets, or loose wiring.", 600.0, 1, true),
                Service("svc_be_2", electricalUser.userId, "Light Fixture Install", "Mount chandeliers, LED panels, or outdoor lamps.", 1100.0, 2, true),
                Service("svc_be_3", electricalUser.userId, "Electrical Safety Audit", "Breaker panel load check and full home wiring inspection.", 2000.0, 4, true),
                // CoolAir Aircon Care
                Service("svc_ca_1", airconUser.userId, "Window AC Cleaning", "Full wash, filter clean, and coil inspection.", 900.0, 2, true),
                Service("svc_ca_2", airconUser.userId, "Split-Type AC Cleaning", "Indoor & outdoor unit chemical wash and drain flush.", 1500.0, 3, true),
                Service("svc_ca_3", airconUser.userId, "AC Troubleshooting", "Diagnose cooling issues, leaks, or abnormal noise.", 1200.0, 2, true)
            )
        )

        // Seed Weekly Availability (CleanPro: 8 AM - 8 PM daily, matching Wireframe 2)
        availabilityMap[cleanProUser.userId] = createDefaultWeek(cleanProUser.userId, "08:00", "20:00", sundayOpen = true)
        availabilityMap[plumbingUser.userId] = createDefaultWeek(plumbingUser.userId, "08:00", "18:00", sundayOpen = false)
        availabilityMap[electricalUser.userId] = createDefaultWeek(electricalUser.userId, "09:00", "19:00", sundayOpen = false)
        availabilityMap[airconUser.userId] = createDefaultWeek(airconUser.userId, "08:00", "17:00", sundayOpen = true)

        // Seed Bookings
        val now = System.currentTimeMillis()
        val seededBookings = listOf(
            // Core BR-01 conflict demo: CleanPro Cebu CONFIRMED tomorrow 1:00 PM - 4:00 PM (Ana Lim)
            // With 30-min buffer, 11:00 AM - 4:00 PM start slots are blocked for a 2-hr service (matches Wireframe 2!)
            Booking(
                bookingId = "bk_1001",
                customerId = ana.userId,
                customerName = ana.fullName,
                providerId = cleanProUser.userId,
                providerName = "CleanPro Cebu",
                serviceId = "svc_cp_2",
                serviceName = "Deep Cleaning",
                price = 1800.0,
                bookingDate = tomorrow,
                startTime = "13:00",
                endTime = "16:00",
                address = "42 Gorordo Ave, Lahug, Cebu City",
                contactNumber = ana.mobileNumber,
                notes = "Focus on kitchen grease and balcony.",
                status = BookingStatus.CONFIRMED,
                createdAt = now - 86_400_000L,
                updatedAt = now - 43_200_000L
            ),
            // Pending overlapping request for CleanPro tomorrow 2:00 PM - 4:00 PM to demonstrate BR-01 rejection on Accept!
            Booking(
                bookingId = "bk_1002",
                customerId = carlo.userId,
                customerName = carlo.fullName,
                providerId = cleanProUser.userId,
                providerName = "CleanPro Cebu",
                serviceId = "svc_cp_1",
                serviceName = "Home Cleaning",
                price = 800.0,
                bookingDate = tomorrow,
                startTime = "14:00",
                endTime = "16:00",
                address = "19 Salinas Drive, Lahug, Cebu City",
                contactNumber = carlo.mobileNumber,
                notes = "Demo overlapping request (tests BR-01 on Accept).",
                status = BookingStatus.PENDING,
                createdAt = now - 3_600_000L,
                updatedAt = now - 3_600_000L
            ),
            // Pending non-conflicting request for CleanPro +2 days (Pedro Reyes, matches Wireframe 4)
            Booking(
                bookingId = "bk_1003",
                customerId = pedro.userId,
                customerName = pedro.fullName,
                providerId = cleanProUser.userId,
                providerName = "CleanPro Cebu",
                serviceId = "svc_cp_2",
                serviceName = "Deep Cleaning",
                price = 1800.0,
                bookingDate = plus2Days,
                startTime = "09:00",
                endTime = "13:00",
                address = "88 Gov. Cuenco Ave, Banilad, Cebu City",
                contactNumber = pedro.mobileNumber,
                notes = "3-bedroom townhouse, bring vacuum.",
                status = BookingStatus.PENDING,
                createdAt = now - 7_200_000L,
                updatedAt = now - 7_200_000L
            ),
            // Confirmed job for CleanPro +3 days (Jose Tan, matches Wireframe 4)
            Booking(
                bookingId = "bk_1004",
                customerId = jose.userId,
                customerName = jose.fullName,
                providerId = cleanProUser.userId,
                providerName = "CleanPro Cebu",
                serviceId = "svc_cp_1",
                serviceName = "Home Cleaning",
                price = 800.0,
                bookingDate = plus3Days,
                startTime = "08:00",
                endTime = "10:00",
                address = "15 Rosal Street, Kamputhaw, Cebu City",
                contactNumber = jose.mobileNumber,
                notes = "Condo unit 8B.",
                status = BookingStatus.CONFIRMED,
                createdAt = now - 50_000_000L,
                updatedAt = now - 40_000_000L
            ),
            // Maria's active bookings (for My Bookings -> Upcoming)
            Booking(
                bookingId = "bk_1005",
                customerId = maria.userId,
                customerName = maria.fullName,
                providerId = plumbingUser.userId,
                providerName = "Dela Cruz Plumbing",
                serviceId = "svc_dp_2",
                serviceName = "Drain Declogging",
                price = 900.0,
                bookingDate = plus2Days,
                startTime = "10:00",
                endTime = "12:00",
                address = "12 Acacia St, Lahug, Cebu City",
                contactNumber = maria.mobileNumber,
                notes = "Kitchen sink drains slowly.",
                status = BookingStatus.CONFIRMED,
                createdAt = now - 30_000_000L,
                updatedAt = now - 20_000_000L
            ),
            Booking(
                bookingId = "bk_1006",
                customerId = maria.userId,
                customerName = maria.fullName,
                providerId = airconUser.userId,
                providerName = "CoolAir Aircon Care",
                serviceId = "svc_ca_1",
                serviceName = "Window AC Cleaning",
                price = 900.0,
                bookingDate = plus3Days,
                startTime = "14:00",
                endTime = "16:00",
                address = "12 Acacia St, Lahug, Cebu City",
                contactNumber = maria.mobileNumber,
                notes = "Master bedroom unit.",
                status = BookingStatus.PENDING,
                createdAt = now - 5_400_000L,
                updatedAt = now - 5_400_000L
            ),
            // Maria's past bookings (for My Bookings -> Past)
            Booking(
                bookingId = "bk_1007",
                customerId = maria.userId,
                customerName = maria.fullName,
                providerId = electricalUser.userId,
                providerName = "BrightSpark Electrical",
                serviceId = "svc_be_1",
                serviceName = "Outlet & Switch Repair",
                price = 600.0,
                bookingDate = minus3Days,
                startTime = "10:00",
                endTime = "11:00",
                address = "12 Acacia St, Lahug, Cebu City",
                contactNumber = maria.mobileNumber,
                notes = "Dining area outlet.",
                status = BookingStatus.COMPLETED,
                createdAt = now - 5 * 86_400_000L,
                updatedAt = now - 3 * 86_400_000L
            ),
            Booking(
                bookingId = "bk_1008",
                customerId = maria.userId,
                customerName = maria.fullName,
                providerId = cleanProUser.userId,
                providerName = "CleanPro Cebu",
                serviceId = "svc_cp_1",
                serviceName = "Home Cleaning",
                price = 800.0,
                bookingDate = minus5Days,
                startTime = "09:00",
                endTime = "11:00",
                address = "12 Acacia St, Lahug, Cebu City",
                contactNumber = maria.mobileNumber,
                notes = "",
                status = BookingStatus.CANCELLED,
                cancelReason = "Customer rescheduled trip.",
                createdAt = now - 7 * 86_400_000L,
                updatedAt = now - 6 * 86_400_000L
            ),
            // Keep date warning away if today matches nothing
            Booking(
                bookingId = "bk_1009",
                customerId = jose.userId,
                customerName = jose.fullName,
                providerId = electricalUser.userId,
                providerName = "BrightSpark Electrical",
                serviceId = "svc_be_2",
                serviceName = "Light Fixture Install",
                price = 1100.0,
                bookingDate = today,
                startTime = "16:00",
                endTime = "18:00",
                address = "15 Rosal Street, Kamputhaw, Cebu City",
                contactNumber = jose.mobileNumber,
                notes = "2 pendant lights in dining room.",
                status = BookingStatus.CONFIRMED,
                createdAt = now - 86_400_000L,
                updatedAt = now - 60_000_000L
            )
        )

        bookings.addAll(seededBookings)
        rebuildScheduleDays()
    }

    private fun createDefaultWeek(
        providerId: String,
        startTime: String,
        endTime: String,
        sundayOpen: Boolean
    ): MutableList<Availability> {
        return DateTimeUtils.orderedDays.map { day ->
            Availability(
                providerId = providerId,
                dayOfWeek = day,
                isWorkingDay = if (day == "SUN") sundayOpen else true,
                startTime = startTime,
                endTime = endTime
            )
        }.toMutableList()
    }

    /**
     * Recomputes the scheduleDays busy map from active bookings.
     * Note: bk_1002 is an intentional demo overlapping PENDING request so the Provider Dashboard
     * can demonstrate BR-01 conflict rejection when tapping Accept.
     */
    fun rebuildScheduleDays() {
        scheduleDays.clear()
        for (booking in bookings) {
            if (booking.status.occupiesSchedule) {
                addBusySlot(booking)
            }
        }
    }

    private fun scheduleKey(providerId: String, date: String) = "${providerId}_$date"

    private fun addBusySlot(booking: Booking) {
        val key = scheduleKey(booking.providerId, booking.bookingDate)
        val existing = scheduleDays[key] ?: ScheduleDay(key, booking.providerId, booking.bookingDate, emptyList())
        val updatedBusy = existing.busy.filterNot { it.bookingId == booking.bookingId } + BusySlot(
            bookingId = booking.bookingId,
            startMin = DateTimeUtils.parseTimeToMinutes(booking.startTime),
            endMin = DateTimeUtils.parseTimeToMinutes(booking.endTime)
        )
        scheduleDays[key] = existing.copy(busy = updatedBusy.sortedBy { it.startMin })
    }

    private fun removeBusySlot(booking: Booking) {
        val key = scheduleKey(booking.providerId, booking.bookingDate)
        val existing = scheduleDays[key] ?: return
        scheduleDays[key] = existing.copy(busy = existing.busy.filterNot { it.bookingId == booking.bookingId })
    }

    fun getBusySlots(providerId: String, date: String): List<BusySlot> {
        return scheduleDays[scheduleKey(providerId, date)]?.busy ?: emptyList()
    }

    /**
     * BR-07: Automatically mark overdue PENDING bookings as EXPIRED and release their slots.
     */
    fun expireOverduePendingBookings(nowMillis: Long = System.currentTimeMillis()) {
        val expiryMillis = ConflictChecker.PENDING_EXPIRY_HOURS * 60L * 60L * 1000L
        for (i in bookings.indices) {
            val b = bookings[i]
            if (b.status == BookingStatus.PENDING) {
                val startMillis = DateTimeUtils.dateTimeToEpochMillis(b.bookingDate, b.startTime)
                val isOverdue = (nowMillis - b.createdAt >= expiryMillis) || (nowMillis >= startMillis)
                if (isOverdue) {
                    val expired = b.copy(status = BookingStatus.EXPIRED, updatedAt = nowMillis)
                    bookings[i] = expired
                    removeBusySlot(expired)
                }
            }
        }
    }

    // --- Authentication (Local Mock for Phase 1) ---

    fun login(email: String, password: String): User? {
        expireOverduePendingBookings()
        val key = email.trim().lowercase()
        val expected = passwords[key] ?: return null
        if (expected != password) return null
        val user = users.firstOrNull { it.email.equals(key, ignoreCase = true) } ?: return null
        currentUser = user
        return user
    }

    fun register(
        fullName: String,
        email: String,
        mobileNumber: String,
        password: String,
        role: UserRole,
        businessName: String = "",
        category: String = "Cleaning",
        serviceArea: String = "Cebu City"
    ): Result<User> {
        val normalizedEmail = email.trim().lowercase()
        if (users.any { it.email.equals(normalizedEmail, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("An account with this email already exists."))
        }
        val uid = "user_${UUID.randomUUID().toString().take(8)}"
        val newUser = User(
            userId = uid,
            fullName = fullName.trim(),
            email = normalizedEmail,
            mobileNumber = mobileNumber,
            role = role
        )
        users.add(newUser)
        passwords[normalizedEmail] = password

        if (role == UserRole.PROVIDER) {
            val profile = ProviderProfile(
                providerId = uid,
                businessName = businessName.trim().ifEmpty { fullName.trim() },
                category = category,
                description = "Professional home service provider on HomeEase.",
                serviceArea = serviceArea.trim().ifEmpty { "Cebu City" },
                blockedDates = emptyList(),
                isActive = true
            )
            providers.add(profile)
            availabilityMap[uid] = createDefaultWeek(uid, "08:00", "17:00", sundayOpen = false)
            services.add(
                Service(
                    serviceId = "svc_${UUID.randomUUID().toString().take(6)}",
                    providerId = uid,
                    name = "Standard $category",
                    description = "General $category service.",
                    price = 800.0,
                    durationHours = 2,
                    isActive = true
                )
            )
        }

        currentUser = newUser
        return Result.success(newUser)
    }

    fun logout() {
        currentUser = null
    }

    // --- Queries ---

    fun getProviderById(providerId: String): ProviderProfile? =
        providers.firstOrNull { it.providerId == providerId }

    fun getActiveProviders(): List<ProviderProfile> =
        providers.filter { it.isActive }

    fun getServicesForProvider(providerId: String, activeOnly: Boolean = true): List<Service> =
        services.filter { it.providerId == providerId && (!activeOnly || it.isActive) }

    fun getStartingPrice(providerId: String): Double =
        getServicesForProvider(providerId, activeOnly = true).minOfOrNull { it.price } ?: 0.0

    fun getServiceById(serviceId: String): Service? =
        services.firstOrNull { it.serviceId == serviceId }

    fun getAvailabilityList(providerId: String): List<Availability> {
        return availabilityMap[providerId]
            ?: createDefaultWeek(providerId, "08:00", "17:00", sundayOpen = false).also {
                availabilityMap[providerId] = it
            }
    }

    fun getAvailabilityForDate(providerId: String, isoDate: String): Availability? {
        val dayKey = DateTimeUtils.dayOfWeekKey(isoDate)
        return getAvailabilityList(providerId).firstOrNull { it.dayOfWeek == dayKey }
    }

    fun getWorkingHoursSummary(providerId: String): String {
        val days = getAvailabilityList(providerId).filter { it.isWorkingDay }
        if (days.isEmpty()) return "Currently closed"
        val first = days.first()
        val sameHours = days.all { it.startTime == first.startTime && it.endTime == first.endTime }
        val range = DateTimeUtils.formatTimeRange(first.startTime, first.endTime)
        return when {
            sameHours && days.size == 7 -> "$range daily"
            sameHours && days.size == 6 && days.none { it.dayOfWeek == "SUN" } -> "Mon-Sat, $range"
            else -> "${days.size} days/week • $range"
        }
    }

    fun getBookingById(bookingId: String): Booking? =
        bookings.firstOrNull { it.bookingId == bookingId }

    fun getBookingsForCustomer(customerId: String): List<Booking> =
        bookings.filter { it.customerId == customerId }
            .sortedWith(compareByDescending<Booking> { it.bookingDate }.thenByDescending { it.startTime })

    fun getBookingsForProvider(providerId: String): List<Booking> =
        bookings.filter { it.providerId == providerId }
            .sortedWith(compareBy<Booking> { it.bookingDate }.thenBy { it.startTime })

    // --- Mutations (enforcing Business Rules) ---

    fun createBooking(
        customer: User,
        provider: ProviderProfile,
        service: Service,
        bookingDate: String,
        startTime: String,
        address: String,
        contactNumber: String,
        notes: String
    ): Result<Booking> {
        val startMin = DateTimeUtils.parseTimeToMinutes(startTime)
        val endMin = startMin + service.durationHours * 60
        val endTime = DateTimeUtils.formatMinutesToTime24(endMin)
        val availability = getAvailabilityForDate(provider.providerId, bookingDate)
        val busy = getBusySlots(provider.providerId, bookingDate)

        // Final conflict check (BR-01, BR-02, BR-04) before saving
        val check = ConflictChecker.checkBookingConflict(
            provider = provider,
            availability = availability,
            bookingDate = bookingDate,
            startMin = startMin,
            durationHours = service.durationHours,
            busySlots = busy
        )
        if (check.hasConflict) {
            return Result.failure(IllegalStateException(check.message))
        }

        val now = System.currentTimeMillis()
        val booking = Booking(
            bookingId = "bk_${(1010..9999).random()}",
            customerId = customer.userId,
            customerName = customer.fullName,
            providerId = provider.providerId,
            providerName = provider.businessName,
            serviceId = service.serviceId,
            serviceName = service.name,
            price = service.price,
            bookingDate = bookingDate,
            startTime = startTime,
            endTime = endTime,
            address = address.trim(),
            contactNumber = contactNumber.trim(),
            notes = notes.trim(),
            status = BookingStatus.PENDING,
            createdAt = now,
            updatedAt = now
        )
        bookings.add(0, booking)
        addBusySlot(booking)
        return Result.success(booking)
    }

    fun updateBookingStatus(
        actor: User,
        bookingId: String,
        newStatus: BookingStatus,
        cancelReason: String = ""
    ): Result<Booking> {
        val idx = bookings.indexOfFirst { it.bookingId == bookingId }
        if (idx == -1) return Result.failure(IllegalArgumentException("Booking not found."))

        val existing = bookings[idx]

        // BR-06: Ownership check
        val isOwnerCustomer = actor.role == UserRole.CUSTOMER && existing.customerId == actor.userId
        val isOwnerProvider = actor.role == UserRole.PROVIDER && existing.providerId == actor.userId
        if (!isOwnerCustomer && !isOwnerProvider) {
            return Result.failure(SecurityException("You do not have permission to update this booking."))
        }

        // BR-05: Allowed state transition
        if (!ConflictChecker.canTransition(existing.status, newStatus)) {
            return Result.failure(IllegalStateException("Cannot change status from ${existing.status} to $newStatus."))
        }

        when (newStatus) {
            BookingStatus.CONFIRMED, BookingStatus.DECLINED, BookingStatus.COMPLETED -> {
                if (!isOwnerProvider) {
                    return Result.failure(SecurityException("Only the assigned provider can perform this action."))
                }
            }
            BookingStatus.CANCELLED -> {
                if (isOwnerCustomer && !ConflictChecker.canCustomerCancel(existing)) {
                    return Result.failure(IllegalStateException("Customers can only cancel at least 2 hours before start time (BR-08)."))
                }
                if (isOwnerProvider && existing.status == BookingStatus.CONFIRMED && cancelReason.trim().isEmpty()) {
                    return Result.failure(IllegalArgumentException("Please enter a reason when cancelling a confirmed booking (BR-08)."))
                }
            }
            else -> Unit
        }

        // Re-validate BR-01 before confirming!
        if (newStatus == BookingStatus.CONFIRMED) {
            val provider = getProviderById(existing.providerId)
                ?: return Result.failure(IllegalStateException("Provider profile not found."))
            val availability = getAvailabilityForDate(existing.providerId, existing.bookingDate)
            val startMin = DateTimeUtils.parseTimeToMinutes(existing.startTime)
            val endMin = DateTimeUtils.parseTimeToMinutes(existing.endTime)
            val durationHours = ((endMin - startMin) / 60).coerceAtLeast(1)
            val busy = getBusySlots(existing.providerId, existing.bookingDate)

            val check = ConflictChecker.checkBookingConflict(
                provider = provider,
                availability = availability,
                bookingDate = existing.bookingDate,
                startMin = startMin,
                durationHours = durationHours,
                busySlots = busy,
                excludeBookingId = existing.bookingId,
                skipLeadTimeCheck = true
            )
            if (check.hasConflict) {
                return Result.failure(IllegalStateException("Cannot accept — ${check.message}"))
            }
        }

        val updated = existing.copy(
            status = newStatus,
            cancelReason = if (newStatus == BookingStatus.CANCELLED) cancelReason.trim() else existing.cancelReason,
            updatedAt = System.currentTimeMillis()
        )
        bookings[idx] = updated

        if (updated.status.occupiesSchedule) {
            addBusySlot(updated)
        } else {
            removeBusySlot(updated)
        }

        return Result.success(updated)
    }

    // --- Provider Management (Services, Availability, Blocked Dates, Profile) ---

    fun upsertService(service: Service) {
        val idx = services.indexOfFirst { it.serviceId == service.serviceId }
        if (idx >= 0) {
            services[idx] = service
        } else {
            services.add(service)
        }
    }

    fun updateProviderProfile(profile: ProviderProfile) {
        val idx = providers.indexOfFirst { it.providerId == profile.providerId }
        if (idx >= 0) {
            providers[idx] = profile
        }
    }

    fun addBlockedDate(providerId: String, isoDate: String): Result<Unit> {
        // BR-09 check
        if (ConflictChecker.hasConfirmedBookingOnDate(bookings, providerId, isoDate)) {
            return Result.failure(
                IllegalStateException("Cannot block ${DateTimeUtils.formatDisplayDate(isoDate)} because there is a CONFIRMED booking on that date (BR-09).")
            )
        }
        val idx = providers.indexOfFirst { it.providerId == providerId }
        if (idx == -1) return Result.failure(IllegalArgumentException("Provider not found."))
        val existing = providers[idx]
        if (!existing.blockedDates.contains(isoDate)) {
            providers[idx] = existing.copy(blockedDates = (existing.blockedDates + isoDate).sorted())
        }
        return Result.success(Unit)
    }

    fun removeBlockedDate(providerId: String, isoDate: String) {
        val idx = providers.indexOfFirst { it.providerId == providerId }
        if (idx == -1) return
        val existing = providers[idx]
        providers[idx] = existing.copy(blockedDates = existing.blockedDates.filterNot { it == isoDate })
    }

    fun updateAvailability(providerId: String, newAvailability: Availability): Result<Unit> {
        // BR-09 check
        val conflicting = ConflictChecker.findConflictingConfirmedBookingForAvailability(
            bookings = bookings,
            providerId = providerId,
            newAvailability = newAvailability
        )
        if (conflicting != null) {
            val dateText = DateTimeUtils.formatShortDate(conflicting.bookingDate)
            val timeText = DateTimeUtils.formatTimeRange(conflicting.startTime, conflicting.endTime)
            return Result.failure(
                IllegalStateException(
                    "Cannot change ${DateTimeUtils.dayDisplayNames[newAvailability.dayOfWeek]} hours — conflicts with confirmed booking for ${conflicting.customerName} on $dateText ($timeText). Cancel it first (BR-09)."
                )
            )
        }

        val list = availabilityMap.getOrPut(providerId) {
            createDefaultWeek(providerId, "08:00", "17:00", sundayOpen = false)
        }
        val idx = list.indexOfFirst { it.dayOfWeek == newAvailability.dayOfWeek }
        if (idx >= 0) {
            list[idx] = newAvailability
        } else {
            list.add(newAvailability)
        }
        return Result.success(Unit)
    }
}
