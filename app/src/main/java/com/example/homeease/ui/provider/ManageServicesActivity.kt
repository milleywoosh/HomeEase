package com.example.homeease.ui.provider

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.R
import com.example.homeease.adapter.AvailabilityAdapter
import com.example.homeease.adapter.ManageServiceAdapter
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityManageServicesBinding
import com.example.homeease.databinding.DialogEditAvailabilityBinding
import com.example.homeease.databinding.DialogEditProviderProfileBinding
import com.example.homeease.databinding.DialogEditServiceBinding
import com.example.homeease.model.Availability
import com.example.homeease.model.Booking
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.Service
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.shared.ProfileActivity
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.ValidationUtils
import com.google.android.material.chip.Chip
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import java.util.Locale
import java.util.UUID

class ManageServicesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityManageServicesBinding
    private lateinit var serviceAdapter: ManageServiceAdapter
    private lateinit var availabilityAdapter: AvailabilityAdapter

    private var profile: ProviderProfile? = null
    private var providerBookings: List<Booking> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseRepository.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding = ActivityManageServicesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        serviceAdapter = ManageServiceAdapter(
            items = emptyList(),
            onEditClick = { service -> showEditServiceDialog(service) },
            onToggleActive = { service, isActive ->
                FirebaseRepository.saveService(service.copy(isActive = isActive)) { result ->
                    result.onSuccess { refreshFromFirebase() }
                        .onFailure { err ->
                            Toast.makeText(this, err.message ?: "Failed to update service.", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        )
        binding.rvServices.layoutManager = LinearLayoutManager(this)
        binding.rvServices.adapter = serviceAdapter

        availabilityAdapter = AvailabilityAdapter(emptyList()) { availability ->
            showEditAvailabilityDialog(availability)
        }
        binding.rvAvailability.layoutManager = LinearLayoutManager(this)
        binding.rvAvailability.adapter = availabilityAdapter

        binding.btnEditProfile.setOnClickListener { showEditProfileDialog() }
        binding.btnAddService.setOnClickListener { showEditServiceDialog(null) }
        binding.btnBlockDate.setOnClickListener { openBlockDatePicker() }

        setupBottomNav()
        refreshFromFirebase()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.bottomNav.selectedItemId = R.id.nav_services
            refreshFromFirebase()
        }
    }

    private fun refreshFromFirebase() {
        val user = FirebaseRepository.currentUser ?: return

        FirebaseRepository.readProviderById(user.userId) { result ->
            result.onSuccess { loaded ->
                profile = loaded
                binding.tvBizName.text = loaded.businessName
                binding.tvBizMeta.text = "${loaded.category} \u2022 ${loaded.serviceArea}"
                renderBlockedDates(loaded)
            }
        }

        FirebaseRepository.readServices(user.userId, activeOnly = false) { result ->
            serviceAdapter.submitList(result.getOrDefault(emptyList()))
        }

        FirebaseRepository.readAvailability(user.userId) { result ->
            availabilityAdapter.submitList(result.getOrDefault(emptyList()))
        }

        FirebaseRepository.readProviderBookings(user.userId) { result ->
            providerBookings = result.getOrDefault(emptyList())
        }
    }

    private fun renderBlockedDates(p: ProviderProfile) {
        binding.chipGroupBlockedDates.removeAllViews()
        if (p.blockedDates.isEmpty()) {
            binding.tvNoBlockedDates.visibility = View.VISIBLE
        } else {
            binding.tvNoBlockedDates.visibility = View.GONE
            for (isoDate in p.blockedDates) {
                val chip = Chip(this).apply {
                    text = DateTimeUtils.formatDisplayDate(isoDate)
                    isCloseIconVisible = true
                    setOnCloseIconClickListener {
                        val updated = p.copy(blockedDates = p.blockedDates.filterNot { it == isoDate })
                        FirebaseRepository.saveProviderProfile(updated) { res ->
                            res.onSuccess {
                                binding.tvRuleAlert.visibility = View.GONE
                                Toast.makeText(context, "Unblocked ${DateTimeUtils.formatShortDate(isoDate)}.", Toast.LENGTH_SHORT).show()
                                refreshFromFirebase()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Failed to unblock date.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                binding.chipGroupBlockedDates.addView(chip)
            }
        }
    }

    private fun showEditProfileDialog() {
        val p = profile ?: return
        val dialogBinding = DialogEditProviderProfileBinding.inflate(layoutInflater)

        dialogBinding.etBusinessName.setText(p.businessName)
        dialogBinding.etCategory.setText(p.category)
        dialogBinding.etServiceArea.setText(p.serviceArea)
        dialogBinding.etDescription.setText(p.description)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Edit Business Profile")
            .setView(dialogBinding.root)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = dialogBinding.etBusinessName.text?.toString().orEmpty().trim()
                val category = dialogBinding.etCategory.text?.toString().orEmpty().trim()
                val area = dialogBinding.etServiceArea.text?.toString().orEmpty().trim()
                val desc = dialogBinding.etDescription.text?.toString().orEmpty().trim()

                if (name.isEmpty() || category.isEmpty() || area.isEmpty()) {
                    Toast.makeText(this, "Name, category, and service area are required.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val updated = p.copy(
                    businessName = name,
                    category = category,
                    serviceArea = area,
                    description = desc
                )
                FirebaseRepository.saveProviderProfile(updated) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Profile saved.", Toast.LENGTH_SHORT).show()
                        refreshFromFirebase()
                        dialog.dismiss()
                    }.onFailure { err ->
                        Toast.makeText(this, err.message ?: "Failed to save profile.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showEditServiceDialog(existing: Service?) {
        val user = FirebaseRepository.currentUser ?: return
        val dialogBinding = DialogEditServiceBinding.inflate(layoutInflater)

        if (existing != null) {
            dialogBinding.etName.setText(existing.name)
            dialogBinding.etDescription.setText(existing.description)
            dialogBinding.etPrice.setText(
                if (existing.price % 1.0 == 0.0) existing.price.toInt().toString()
                else existing.price.toString()
            )
            dialogBinding.etDuration.setText(existing.durationHours.toString())
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Service" else "Edit Service")
            .setView(dialogBinding.root)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)

        if (existing != null) {
            builder.setNeutralButton("Delete", null)
        }

        val dialog = builder.create()
        dialog.setOnShowListener {
            // Color Delete button red and ask confirmation (full CRUD Delete)
            if (existing != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
                    setTextColor(ContextCompat.getColor(this@ManageServicesActivity, R.color.error))
                    setOnClickListener {
                        dialog.dismiss()
                        confirmDeleteService(existing)
                    }
                }
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                dialogBinding.tilName.error = null
                dialogBinding.tilPrice.error = null
                dialogBinding.tilDuration.error = null

                val name = dialogBinding.etName.text?.toString().orEmpty().trim()
                val desc = dialogBinding.etDescription.text?.toString().orEmpty().trim()
                val (price, priceErr) = ValidationUtils.validateServicePrice(
                    dialogBinding.etPrice.text?.toString().orEmpty()
                )
                val (duration, durationErr) = ValidationUtils.validateServiceDuration(
                    dialogBinding.etDuration.text?.toString().orEmpty()
                )
                val nameErr = ValidationUtils.validateRequired(name, "Service name")

                dialogBinding.tilName.error = nameErr
                dialogBinding.tilPrice.error = priceErr
                dialogBinding.tilDuration.error = durationErr

                if (nameErr != null || price == null || duration == null) return@setOnClickListener

                val service = existing?.copy(
                    name = name,
                    description = desc,
                    price = price,
                    durationHours = duration
                ) ?: Service(
                    serviceId = "svc_${UUID.randomUUID().toString().take(8)}",
                    providerId = user.userId,
                    name = name,
                    description = desc,
                    price = price,
                    durationHours = duration,
                    isActive = true
                )

                FirebaseRepository.saveService(service) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Service saved.", Toast.LENGTH_SHORT).show()
                        refreshFromFirebase()
                        dialog.dismiss()
                    }.onFailure { err ->
                        Toast.makeText(this, err.message ?: "Failed to save service.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun confirmDeleteService(service: Service) {
        val activeBookingExists = providerBookings.any {
            it.serviceId == service.serviceId && it.status.occupiesSchedule
        }
        if (activeBookingExists) {
            Toast.makeText(
                this,
                "Cannot delete '${service.name}' while it has active bookings. Toggle it inactive instead.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Delete Service")
            .setMessage("Permanently delete '${service.name}' from Firestore? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                FirebaseRepository.deleteService(service.providerId, service.serviceId) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Deleted '${service.name}'.", Toast.LENGTH_SHORT).show()
                        refreshFromFirebase()
                    }.onFailure { err ->
                        Toast.makeText(this, err.message ?: "Failed to delete service.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openBlockDatePicker() {
        val p = profile ?: return
        binding.tvRuleAlert.visibility = View.GONE

        val todayMillis = MaterialDatePicker.todayInUtcMilliseconds()
        val constraints = CalendarConstraints.Builder()
            .setStart(todayMillis)
            .setValidator(DateValidatorPointForward.from(todayMillis))
            .build()

        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Select date to block")
            .setCalendarConstraints(constraints)
            .build()

        picker.addOnPositiveButtonClickListener { millis ->
            val isoDate = DateTimeUtils.pickerMillisToIsoDate(millis)
            if (ConflictChecker.hasConfirmedBookingOnDate(providerBookings, p.providerId, isoDate)) {
                binding.tvRuleAlert.text = "Cannot block ${DateTimeUtils.formatDisplayDate(isoDate)} because there is a CONFIRMED booking on that date (BR-09)."
                binding.tvRuleAlert.visibility = View.VISIBLE
                return@addOnPositiveButtonClickListener
            }

            if (!p.blockedDates.contains(isoDate)) {
                val updated = p.copy(blockedDates = (p.blockedDates + isoDate).sorted())
                FirebaseRepository.saveProviderProfile(updated) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Blocked ${DateTimeUtils.formatDisplayDate(isoDate)}.", Toast.LENGTH_SHORT).show()
                        refreshFromFirebase()
                    }.onFailure { err ->
                        binding.tvRuleAlert.text = err.message ?: "Cannot block this date."
                        binding.tvRuleAlert.visibility = View.VISIBLE
                    }
                }
            }
        }
        picker.show(supportFragmentManager, "BLOCK_DATE_PICKER")
    }

    private fun showEditAvailabilityDialog(availability: Availability) {
        val user = FirebaseRepository.currentUser ?: return
        binding.tvRuleAlert.visibility = View.GONE

        val dialogBinding = DialogEditAvailabilityBinding.inflate(layoutInflater)
        val hours24 = (6..22).map { String.format(Locale.US, "%02d:00", it) }
        val hourLabels = hours24.map { DateTimeUtils.formatTime24ToDisplay(it) }

        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, hourLabels)
        dialogBinding.spinnerStartHour.adapter = spinnerAdapter
        dialogBinding.spinnerEndHour.adapter = spinnerAdapter

        dialogBinding.switchWorkingDay.isChecked = availability.isWorkingDay
        dialogBinding.spinnerStartHour.setSelection(hours24.indexOf(availability.startTime).coerceAtLeast(0))
        dialogBinding.spinnerEndHour.setSelection(hours24.indexOf(availability.endTime).coerceAtLeast(0))

        val dayTitle = DateTimeUtils.dayDisplayNames[availability.dayOfWeek] ?: availability.dayOfWeek
        val dialog = AlertDialog.Builder(this)
            .setTitle("Edit Hours \u2014 $dayTitle")
            .setView(dialogBinding.root)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val isOpen = dialogBinding.switchWorkingDay.isChecked
                val startIdx = dialogBinding.spinnerStartHour.selectedItemPosition
                val endIdx = dialogBinding.spinnerEndHour.selectedItemPosition

                if (isOpen && endIdx <= startIdx) {
                    Toast.makeText(this, "End hour must be after start hour.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val updated = availability.copy(
                    isWorkingDay = isOpen,
                    startTime = hours24[startIdx],
                    endTime = hours24[endIdx]
                )

                val conflicting = ConflictChecker.findConflictingConfirmedBookingForAvailability(
                    bookings = providerBookings,
                    providerId = user.userId,
                    newAvailability = updated
                )
                if (conflicting != null) {
                    val dateText = DateTimeUtils.formatShortDate(conflicting.bookingDate)
                    val timeText = DateTimeUtils.formatTimeRange(conflicting.startTime, conflicting.endTime)
                    binding.tvRuleAlert.text = "Cannot change $dayTitle hours \u2014 conflicts with confirmed booking for ${conflicting.customerName} on $dateText ($timeText). Cancel it first (BR-09)."
                    binding.tvRuleAlert.visibility = View.VISIBLE
                    dialog.dismiss()
                    return@setOnClickListener
                }

                FirebaseRepository.saveAvailability(updated) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "$dayTitle hours updated.", Toast.LENGTH_SHORT).show()
                        refreshFromFirebase()
                        dialog.dismiss()
                    }.onFailure { err ->
                        Toast.makeText(this, err.message ?: "Failed to save hours.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun setupBottomNav() {
        binding.bottomNav.selectedItemId = R.id.nav_services
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_dashboard -> {
                    startActivity(Intent(this, ProviderDashboardActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                R.id.nav_services -> true
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                else -> false
            }
        }
    }
}
