package com.example.homeease.data

import com.example.homeease.model.Availability
import com.example.homeease.model.Booking
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.BusySlot
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.Service
import com.example.homeease.model.User
import com.example.homeease.model.UserRole
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import java.util.UUID

/**
 * HomeEase Firebase Repository (Phase 2 & Phase 3)
 *
 * Centralizes Firebase Authentication and full Cloud Firestore CRUD,
 * real-time snapshot listeners, transactional conflict checking (BR-01),
 * and overdue pending-request auto-expiry (BR-07).
 *
 * Firestore Collections:
 *   users/{uid}
 *   providers/{providerId}
 *     ├── services/{serviceId}
 *     └── availability/{MON..SUN}
 *   bookings/{bookingId}
 *   scheduleDays/{providerId}_{yyyy-MM-dd}
 */
object FirebaseRepository {

    private val auth: FirebaseAuth
        get() = Firebase.auth

    private val db: FirebaseFirestore
        get() = Firebase.firestore

    /** Currently signed-in user profile loaded from Firestore users/{uid}. */
    var currentUser: User? = null
        private set

    fun currentUid(): String? = auth.currentUser?.uid

    // =========================================================================
    // 1. AUTHENTICATION & USER PROFILE (CREATE / READ / UPDATE)
    // =========================================================================

    fun registerUser(
        fullName: String,
        email: String,
        mobileNumber: String,
        password: String,
        role: UserRole,
        businessName: String = "",
        category: String = "Cleaning",
        serviceArea: String = "Cebu City",
        onResult: (Result<User>) -> Unit
    ) {
        val cleanEmail = email.trim().lowercase()
        auth.createUserWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { authResult ->
                val uid = authResult.user?.uid
                if (uid == null) {
                    onResult(Result.failure(IllegalStateException("Missing Firebase user ID.")))
                    return@addOnSuccessListener
                }

                val now = System.currentTimeMillis()
                val user = User(
                    userId = uid,
                    fullName = fullName.trim(),
                    email = cleanEmail,
                    mobileNumber = mobileNumber,
                    role = role,
                    createdAt = now
                )

                val userMap = hashMapOf(
                    "userId" to user.userId,
                    "fullName" to user.fullName,
                    "email" to user.email,
                    "mobileNumber" to user.mobileNumber,
                    "role" to user.role.name,
                    "createdAt" to user.createdAt
                )

                db.collection("users").document(uid)
                    .set(userMap)
                    .addOnSuccessListener {
                        if (role == UserRole.PROVIDER) {
                            createInitialProviderSetup(
                                uid = uid,
                                businessName = businessName.trim().ifEmpty { fullName.trim() },
                                category = category.trim().ifEmpty { "Cleaning" },
                                serviceArea = serviceArea.trim().ifEmpty { "Cebu City" }
                            ) { setupResult ->
                                setupResult.onSuccess {
                                    currentUser = user
                                    onResult(Result.success(user))
                                }.onFailure { err ->
                                    onResult(Result.failure(err))
                                }
                            }
                        } else {
                            currentUser = user
                            onResult(Result.success(user))
                        }
                    }
                    .addOnFailureListener { err ->
                        onResult(Result.failure(err))
                    }
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    private fun createInitialProviderSetup(
        uid: String,
        businessName: String,
        category: String,
        serviceArea: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val batch = db.batch()
        val providerRef = db.collection("providers").document(uid)
        val providerMap = hashMapOf(
            "providerId" to uid,
            "businessName" to businessName,
            "category" to category,
            "description" to "Professional home service provider on HomeEase.",
            "serviceArea" to serviceArea,
            "blockedDates" to emptyList<String>(),
            "isActive" to true
        )
        batch.set(providerRef, providerMap)

        val serviceId = "svc_${UUID.randomUUID().toString().take(8)}"
        val serviceRef = providerRef.collection("services").document(serviceId)
        val serviceMap = hashMapOf(
            "serviceId" to serviceId,
            "providerId" to uid,
            "name" to "Standard $category",
            "description" to "General $category service.",
            "price" to 800.0,
            "durationHours" to 2,
            "isActive" to true
        )
        batch.set(serviceRef, serviceMap)

        for (day in DateTimeUtils.orderedDays) {
            val availRef = providerRef.collection("availability").document(day)
            val availMap = hashMapOf(
                "providerId" to uid,
                "dayOfWeek" to day,
                "isWorkingDay" to (day != "SUN"),
                "startTime" to "08:00",
                "endTime" to "17:00"
            )
            batch.set(availRef, availMap)
        }

        batch.commit()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { err -> onResult(Result.failure(err)) }
    }

    fun loginUser(email: String, password: String, onResult: (Result<User>) -> Unit) {
        val cleanEmail = email.trim().lowercase()
        auth.signInWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { authResult ->
                val uid = authResult.user?.uid
                if (uid == null) {
                    onResult(Result.failure(IllegalStateException("Missing Firebase user ID.")))
                    return@addOnSuccessListener
                }
                fetchUserProfile(uid, onResult)
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun fetchUserProfile(uid: String, onResult: (Result<User>) -> Unit) {
        db.collection("users").document(uid)
            .get()
            .addOnSuccessListener { doc ->
                val user = doc.toUser()
                if (user != null) {
                    currentUser = user
                    onResult(Result.success(user))
                } else {
                    onResult(Result.failure(IllegalStateException("User profile not found in Firestore.")))
                }
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    /**
     * UPDATE: Updates the current user's editable profile fields in users/{uid}
     * while preserving immutable fields (userId, role, createdAt).
     */
    fun updateUserProfile(
        fullName: String,
        mobileNumber: String,
        onResult: (Result<User>) -> Unit
    ) {
        val existing = currentUser
        if (existing == null) {
            onResult(Result.failure(IllegalStateException("Not signed in.")))
            return
        }
        val updated = existing.copy(
            fullName = fullName.trim(),
            mobileNumber = mobileNumber.trim()
        )
        val userMap = hashMapOf(
            "userId" to updated.userId,
            "fullName" to updated.fullName,
            "email" to updated.email,
            "mobileNumber" to updated.mobileNumber,
            "role" to updated.role.name,
            "createdAt" to updated.createdAt
        )
        db.collection("users").document(updated.userId)
            .set(userMap)
            .addOnSuccessListener {
                currentUser = updated
                onResult(Result.success(updated))
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun logout() {
        auth.signOut()
        currentUser = null
    }

    // =========================================================================
    // 2. PROVIDERS, SERVICES & AVAILABILITY (CREATE / READ / UPDATE / DELETE)
    // =========================================================================

    fun readActiveProviders(onResult: (Result<List<ProviderProfile>>) -> Unit) {
        db.collection("providers")
            .whereEqualTo("isActive", true)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.mapNotNull { it.toProviderProfile() }
                    .sortedBy { it.businessName.lowercase() }
                onResult(Result.success(list))
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    /**
     * REAL-TIME READ: Streams active providers so edits and new providers appear live.
     */
    fun listenActiveProviders(onResult: (Result<List<ProviderProfile>>) -> Unit): ListenerRegistration {
        return db.collection("providers")
            .whereEqualTo("isActive", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onResult(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { it.toProviderProfile() }
                    ?.sortedBy { it.businessName.lowercase() }
                    ?: emptyList()
                onResult(Result.success(list))
            }
    }

    fun readProviderById(providerId: String, onResult: (Result<ProviderProfile>) -> Unit) {
        db.collection("providers").document(providerId)
            .get()
            .addOnSuccessListener { doc ->
                val profile = doc.toProviderProfile()
                if (profile != null) {
                    onResult(Result.success(profile))
                } else {
                    onResult(Result.failure(IllegalStateException("Provider not found in Firestore.")))
                }
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun saveProviderProfile(profile: ProviderProfile, onResult: (Result<Unit>) -> Unit) {
        val data = hashMapOf(
            "providerId" to profile.providerId,
            "businessName" to profile.businessName,
            "category" to profile.category,
            "description" to profile.description,
            "serviceArea" to profile.serviceArea,
            "blockedDates" to profile.blockedDates,
            "isActive" to profile.isActive
        )
        db.collection("providers").document(profile.providerId)
            .set(data)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { err -> onResult(Result.failure(err)) }
    }

    fun readServices(
        providerId: String,
        activeOnly: Boolean = true,
        onResult: (Result<List<Service>>) -> Unit
    ) {
        db.collection("providers").document(providerId)
            .collection("services")
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.mapNotNull { it.toService() }
                    .filter { !activeOnly || it.isActive }
                    .sortedBy { it.price }
                onResult(Result.success(list))
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun saveService(service: Service, onResult: (Result<Unit>) -> Unit) {
        val data = hashMapOf(
            "serviceId" to service.serviceId,
            "providerId" to service.providerId,
            "name" to service.name,
            "description" to service.description,
            "price" to service.price,
            "durationHours" to service.durationHours,
            "isActive" to service.isActive
        )
        db.collection("providers").document(service.providerId)
            .collection("services").document(service.serviceId)
            .set(data)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { err -> onResult(Result.failure(err)) }
    }

    /**
     * DELETE: Permanently removes a service from providers/{providerId}/services/{serviceId}.
     */
    fun deleteService(providerId: String, serviceId: String, onResult: (Result<Unit>) -> Unit) {
        db.collection("providers").document(providerId)
            .collection("services").document(serviceId)
            .delete()
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { err -> onResult(Result.failure(err)) }
    }

    fun readAvailability(providerId: String, onResult: (Result<List<Availability>>) -> Unit) {
        db.collection("providers").document(providerId)
            .collection("availability")
            .get()
            .addOnSuccessListener { snapshot ->
                val byDay = snapshot.documents.mapNotNull { it.toAvailability() }
                    .associateBy { it.dayOfWeek }
                val ordered = DateTimeUtils.orderedDays.map { day ->
                    byDay[day] ?: Availability(providerId, day, day != "SUN", "08:00", "17:00")
                }
                onResult(Result.success(ordered))
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun saveAvailability(availability: Availability, onResult: (Result<Unit>) -> Unit) {
        val data = hashMapOf(
            "providerId" to availability.providerId,
            "dayOfWeek" to availability.dayOfWeek,
            "isWorkingDay" to availability.isWorkingDay,
            "startTime" to availability.startTime,
            "endTime" to availability.endTime
        )
        db.collection("providers").document(availability.providerId)
            .collection("availability").document(availability.dayOfWeek)
            .set(data)
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { err -> onResult(Result.failure(err)) }
    }

    // =========================================================================
    // 3. SCHEDULE DAYS & BOOKINGS (TRANSACTIONAL CRUD + REAL-TIME + BR-07)
    // =========================================================================

    private fun scheduleDocId(providerId: String, isoDate: String) = "${providerId}_$isoDate"

    fun listenBusySlots(
        providerId: String,
        isoDate: String,
        onResult: (Result<List<BusySlot>>) -> Unit
    ): ListenerRegistration {
        return db.collection("scheduleDays").document(scheduleDocId(providerId, isoDate))
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    onResult(Result.failure(error))
                    return@addSnapshotListener
                }
                onResult(Result.success(doc?.toBusySlots() ?: emptyList()))
            }
    }

    fun createBooking(
        customer: User,
        provider: ProviderProfile,
        service: Service,
        availability: Availability?,
        bookingDate: String,
        startTime: String,
        address: String,
        contactNumber: String,
        notes: String,
        onResult: (Result<Booking>) -> Unit
    ) {
        val startMin = DateTimeUtils.parseTimeToMinutes(startTime)
        val endMin = startMin + service.durationHours * 60
        val endTime = DateTimeUtils.formatMinutesToTime24(endMin)
        val bookingId = "bk_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val schedId = scheduleDocId(provider.providerId, bookingDate)

        val scheduleRef = db.collection("scheduleDays").document(schedId)
        val bookingRef = db.collection("bookings").document(bookingId)

        val booking = Booking(
            bookingId = bookingId,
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
            cancelReason = "",
            createdAt = now,
            updatedAt = now
        )

        db.runTransaction { transaction ->
            val schedSnap = transaction.get(scheduleRef)
            val existingBusy = schedSnap.toBusySlots()

            val check = ConflictChecker.checkBookingConflict(
                provider = provider,
                availability = availability,
                bookingDate = bookingDate,
                startMin = startMin,
                durationHours = service.durationHours,
                busySlots = existingBusy
            )
            if (check.hasConflict) {
                throw IllegalStateException(check.message)
            }

            val updatedBusy = (existingBusy + BusySlot(bookingId, startMin, endMin))
                .sortedBy { it.startMin }
                .map { slot ->
                    hashMapOf(
                        "bookingId" to slot.bookingId,
                        "startMin" to slot.startMin,
                        "endMin" to slot.endMin
                    )
                }

            val schedMap = hashMapOf(
                "scheduleId" to schedId,
                "providerId" to provider.providerId,
                "date" to bookingDate,
                "busy" to updatedBusy
            )

            val bookingMap = hashMapOf(
                "bookingId" to booking.bookingId,
                "customerId" to booking.customerId,
                "customerName" to booking.customerName,
                "providerId" to booking.providerId,
                "providerName" to booking.providerName,
                "serviceId" to booking.serviceId,
                "serviceName" to booking.serviceName,
                "price" to booking.price,
                "bookingDate" to booking.bookingDate,
                "startTime" to booking.startTime,
                "endTime" to booking.endTime,
                "address" to booking.address,
                "contactNumber" to booking.contactNumber,
                "notes" to booking.notes,
                "status" to booking.status.name,
                "cancelReason" to booking.cancelReason,
                "createdAt" to booking.createdAt,
                "updatedAt" to booking.updatedAt
            )

            transaction.set(scheduleRef, schedMap)
            transaction.set(bookingRef, bookingMap)
            booking
        }.addOnSuccessListener { created ->
            onResult(Result.success(created))
        }.addOnFailureListener { err ->
            onResult(Result.failure(err))
        }
    }

    fun readCustomerBookings(customerId: String, onResult: (Result<List<Booking>>) -> Unit) {
        db.collection("bookings")
            .whereEqualTo("customerId", customerId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.mapNotNull { it.toBooking() }
                    .sortedWith(compareByDescending<Booking> { it.bookingDate }.thenByDescending { it.startTime })
                onResult(Result.success(list))
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun listenCustomerBookings(
        customerId: String,
        onResult: (Result<List<Booking>>) -> Unit
    ): ListenerRegistration {
        return db.collection("bookings")
            .whereEqualTo("customerId", customerId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onResult(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { it.toBooking() }
                    ?.sortedWith(compareByDescending<Booking> { it.bookingDate }.thenByDescending { it.startTime })
                    ?: emptyList()
                onResult(Result.success(list))
            }
    }

    fun readProviderBookings(providerId: String, onResult: (Result<List<Booking>>) -> Unit) {
        db.collection("bookings")
            .whereEqualTo("providerId", providerId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.mapNotNull { it.toBooking() }
                    .sortedWith(compareBy<Booking> { it.bookingDate }.thenBy { it.startTime })
                onResult(Result.success(list))
            }
            .addOnFailureListener { err ->
                onResult(Result.failure(err))
            }
    }

    fun listenProviderBookings(
        providerId: String,
        onResult: (Result<List<Booking>>) -> Unit
    ): ListenerRegistration {
        return db.collection("bookings")
            .whereEqualTo("providerId", providerId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onResult(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { it.toBooking() }
                    ?.sortedWith(compareBy<Booking> { it.bookingDate }.thenBy { it.startTime })
                    ?: emptyList()
                onResult(Result.success(list))
            }
    }

    fun listenBookingById(
        bookingId: String,
        onResult: (Result<Booking>) -> Unit
    ): ListenerRegistration {
        return db.collection("bookings").document(bookingId)
            .addSnapshotListener { doc, error ->
                if (error != null) {
                    onResult(Result.failure(error))
                    return@addSnapshotListener
                }
                val booking = doc?.toBooking()
                if (booking != null) {
                    onResult(Result.success(booking))
                } else {
                    onResult(Result.failure(IllegalStateException("Booking not found in Firestore.")))
                }
            }
    }

    /**
     * BR-07: Automatically expires any PENDING booking older than 12 hours or past its start time,
     * freeing its occupied slot from scheduleDays inside a transaction.
     */
    fun expireOverduePendingBookings(actor: User, bookings: List<Booking>) {
        val now = System.currentTimeMillis()
        val expiryMillis = ConflictChecker.PENDING_EXPIRY_HOURS * 60L * 60L * 1000L
        for (booking in bookings) {
            if (booking.status != BookingStatus.PENDING) continue
            val startMillis = DateTimeUtils.dateTimeToEpochMillis(booking.bookingDate, booking.startTime)
            val isOverdue = (now - booking.createdAt >= expiryMillis) || (now >= startMillis)
            if (isOverdue) {
                updateBookingStatus(actor, booking, BookingStatus.EXPIRED) { }
            }
        }
    }

    fun updateBookingStatus(
        actor: User,
        booking: Booking,
        newStatus: BookingStatus,
        cancelReason: String = "",
        onResult: (Result<Booking>) -> Unit
    ) {
        val isOwnerCustomer = actor.role == UserRole.CUSTOMER && booking.customerId == actor.userId
        val isOwnerProvider = actor.role == UserRole.PROVIDER && booking.providerId == actor.userId
        if (!isOwnerCustomer && !isOwnerProvider) {
            onResult(Result.failure(SecurityException("You do not have permission to update this booking.")))
            return
        }
        if (!ConflictChecker.canTransition(booking.status, newStatus)) {
            onResult(Result.failure(IllegalStateException("Cannot change status from ${booking.status} to $newStatus.")))
            return
        }
        if (newStatus == BookingStatus.CANCELLED && isOwnerCustomer && !ConflictChecker.canCustomerCancel(booking)) {
            onResult(Result.failure(IllegalStateException("Customers can only cancel at least 2 hours before start time (BR-08).")))
            return
        }
        if (newStatus == BookingStatus.CANCELLED && isOwnerProvider && booking.status == BookingStatus.CONFIRMED && cancelReason.trim().isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Please enter a reason when cancelling a confirmed booking (BR-08).")))
            return
        }

        val bookingRef = db.collection("bookings").document(booking.bookingId)
        val schedId = scheduleDocId(booking.providerId, booking.bookingDate)
        val scheduleRef = db.collection("scheduleDays").document(schedId)
        val now = System.currentTimeMillis()
        val finalReason = if (newStatus == BookingStatus.CANCELLED) cancelReason.trim() else booking.cancelReason

        db.runTransaction { transaction ->
            val schedSnap = transaction.get(scheduleRef)
            val existingBusy = schedSnap.toBusySlots()

            if (newStatus == BookingStatus.CONFIRMED) {
                val startMin = DateTimeUtils.parseTimeToMinutes(booking.startTime)
                val endMin = DateTimeUtils.parseTimeToMinutes(booking.endTime)
                for (slot in existingBusy) {
                    if (slot.bookingId == booking.bookingId) continue
                    if (ConflictChecker.hasTimeOverlap(startMin, endMin, slot.startMin, slot.endMin)) {
                        val range = "${DateTimeUtils.formatMinutesToDisplay(slot.startMin)} - ${DateTimeUtils.formatMinutesToDisplay(slot.endMin)}"
                        throw IllegalStateException("Cannot accept \u2014 overlaps an existing booking ($range) with 30-min travel buffer.")
                    }
                }
            }

            transaction.update(
                bookingRef,
                mapOf(
                    "status" to newStatus.name,
                    "cancelReason" to finalReason,
                    "updatedAt" to now
                )
            )

            if (!newStatus.occupiesSchedule && schedSnap.exists()) {
                val updatedBusy = existingBusy
                    .filterNot { it.bookingId == booking.bookingId }
                    .map { slot ->
                        hashMapOf(
                            "bookingId" to slot.bookingId,
                            "startMin" to slot.startMin,
                            "endMin" to slot.endMin
                        )
                    }
                transaction.update(scheduleRef, "busy", updatedBusy)
            }

            booking.copy(status = newStatus, cancelReason = finalReason, updatedAt = now)
        }.addOnSuccessListener { updated ->
            onResult(Result.success(updated))
        }.addOnFailureListener { err ->
            onResult(Result.failure(err))
        }
    }

    // =========================================================================
    // DocumentSnapshot Mappers
    // =========================================================================

    private fun DocumentSnapshot.toUser(): User? {
        val roleStr = getString("role") ?: return null
        val role = try { UserRole.valueOf(roleStr) } catch (_: Exception) { return null }
        return User(
            userId = getString("userId") ?: id,
            fullName = getString("fullName").orEmpty(),
            email = getString("email").orEmpty(),
            mobileNumber = getString("mobileNumber").orEmpty(),
            role = role,
            createdAt = getLong("createdAt") ?: 0L
        )
    }

    private fun DocumentSnapshot.toProviderProfile(): ProviderProfile? {
        val name = getString("businessName") ?: return null
        return ProviderProfile(
            providerId = getString("providerId") ?: id,
            businessName = name,
            category = getString("category").orEmpty(),
            description = getString("description").orEmpty(),
            serviceArea = getString("serviceArea").orEmpty(),
            blockedDates = (get("blockedDates") as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            isActive = getBoolean("isActive") ?: true
        )
    }

    private fun DocumentSnapshot.toService(): Service? {
        val name = getString("name") ?: return null
        return Service(
            serviceId = getString("serviceId") ?: id,
            providerId = getString("providerId").orEmpty(),
            name = name,
            description = getString("description").orEmpty(),
            price = getDouble("price") ?: (getLong("price")?.toDouble() ?: 0.0),
            durationHours = (getLong("durationHours") ?: 1L).toInt(),
            isActive = getBoolean("isActive") ?: true
        )
    }

    private fun DocumentSnapshot.toAvailability(): Availability? {
        val day = getString("dayOfWeek") ?: return null
        return Availability(
            providerId = getString("providerId").orEmpty(),
            dayOfWeek = day,
            isWorkingDay = getBoolean("isWorkingDay") ?: false,
            startTime = getString("startTime") ?: "08:00",
            endTime = getString("endTime") ?: "17:00"
        )
    }

    private fun DocumentSnapshot.toBooking(): Booking? {
        val serviceName = getString("serviceName") ?: return null
        val statusStr = getString("status") ?: "PENDING"
        val status = try { BookingStatus.valueOf(statusStr) } catch (_: Exception) { BookingStatus.PENDING }
        return Booking(
            bookingId = getString("bookingId") ?: id,
            customerId = getString("customerId").orEmpty(),
            customerName = getString("customerName").orEmpty(),
            providerId = getString("providerId").orEmpty(),
            providerName = getString("providerName").orEmpty(),
            serviceId = getString("serviceId").orEmpty(),
            serviceName = serviceName,
            price = getDouble("price") ?: (getLong("price")?.toDouble() ?: 0.0),
            bookingDate = getString("bookingDate").orEmpty(),
            startTime = getString("startTime").orEmpty(),
            endTime = getString("endTime").orEmpty(),
            address = getString("address").orEmpty(),
            contactNumber = getString("contactNumber").orEmpty(),
            notes = getString("notes").orEmpty(),
            status = status,
            cancelReason = getString("cancelReason").orEmpty(),
            createdAt = getLong("createdAt") ?: 0L,
            updatedAt = getLong("updatedAt") ?: 0L
        )
    }

    private fun DocumentSnapshot.toBusySlots(): List<BusySlot> {
        val rawList = get("busy") as? List<*> ?: return emptyList()
        return rawList.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val bId = map["bookingId"] as? String ?: return@mapNotNull null
            val start = (map["startMin"] as? Number)?.toInt() ?: return@mapNotNull null
            val end = (map["endMin"] as? Number)?.toInt() ?: return@mapNotNull null
            BusySlot(bId, start, end)
        }
    }
}
