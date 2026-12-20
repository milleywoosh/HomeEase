package com.example.homeease.ui.provider

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.R
import com.example.homeease.adapter.AvailabilityAdapter
import com.example.homeease.adapter.ManageServiceAdapter
import com.example.homeease.data.SampleData
import com.example.homeease.databinding.ActivityManageServicesBinding
import com.example.homeease.databinding.DialogEditAvailabilityBinding
import com.example.homeease.databinding.DialogEditProviderProfileBinding
import com.example.homeease.databinding.DialogEditServiceBinding
import com.example.homeease.model.Availability
import com.example.homeease.model.Service
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.shared.ProfileActivity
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SampleData.currentUser == null) {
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
                SampleData.upsertService(service.copy(isActive = isActive))
                refreshContent()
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
        refreshContent()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.bottomNav.selectedItemId = R.id.nav_services
            refreshContent()
        }
    }

    private fun refreshContent() {
        val user = SampleData.currentUser ?: return
        val profile = SampleData.getProviderById(user.userId) ?: return

        binding.tvBizName.text = profile.businessName
        binding.tvBizMeta.text = "${profile.category} \u2022 ${profile.serviceArea}"

        val svcList = SampleData.getServicesForProvider(user.userId, activeOnly = false)
        serviceAdapter.submitList(svcList)

        val availList = SampleData.getAvailabilityList(user.userId)
        availabilityAdapter.submitList(availList)

        // Render blocked date chips
        binding.chipGroupBlockedDates.removeAllViews()
        if (profile.blockedDates.isEmpty()) {
            binding.tvNoBlockedDates.visibility = View.VISIBLE
        } else {
            binding.tvNoBlockedDates.visibility = View.GONE
            for (isoDate in profile.blockedDates) {
                val chip = Chip(this).apply {
                    text = DateTimeUtils.formatDisplayDate(isoDate)
                    isCloseIconVisible = true
                    setOnCloseIconClickListener {
                        SampleData.removeBlockedDate(user.userId, isoDate)
                        binding.tvRuleAlert.visibility = View.GONE
                        refreshContent()
                    }
                }
                binding.chipGroupBlockedDates.addView(chip)
            }
        }
    }

    private fun showEditProfileDialog() {
        val user = SampleData.currentUser ?: return
        val profile = SampleData.getProviderById(user.userId) ?: return
        val dialogBinding = DialogEditProviderProfileBinding.inflate(layoutInflater)

        dialogBinding.etBusinessName.setText(profile.businessName)
        dialogBinding.etCategory.setText(profile.category)
        dialogBinding.etServiceArea.setText(profile.serviceArea)
        dialogBinding.etDescription.setText(profile.description)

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

                SampleData.updateProviderProfile(
                    profile.copy(
                        businessName = name,
                        category = category,
                        serviceArea = area,
                        description = desc
                    )
                )
                Toast.makeText(this, "Profile updated.", Toast.LENGTH_SHORT).show()
                refreshContent()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showEditServiceDialog(existing: Service?) {
        val user = SampleData.currentUser ?: return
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

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Service" else "Edit Service")
            .setView(dialogBinding.root)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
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
                    serviceId = "svc_${UUID.randomUUID().toString().take(6)}",
                    providerId = user.userId,
                    name = name,
                    description = desc,
                    price = price,
                    durationHours = duration,
                    isActive = true
                )

                SampleData.upsertService(service)
                Toast.makeText(this, "Service saved.", Toast.LENGTH_SHORT).show()
                refreshContent()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun openBlockDatePicker() {
        val user = SampleData.currentUser ?: return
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
            val isoDate = DateTimeUtils.millisToIsoDate(millis)
            SampleData.addBlockedDate(user.userId, isoDate)
                .onSuccess {
                    Toast.makeText(this, "Blocked ${DateTimeUtils.formatDisplayDate(isoDate)}.", Toast.LENGTH_SHORT).show()
                    refreshContent()
                }
                .onFailure { err ->
                    binding.tvRuleAlert.text = err.message ?: "Cannot block this date."
                    binding.tvRuleAlert.visibility = View.VISIBLE
                }
        }
        picker.show(supportFragmentManager, "BLOCK_DATE_PICKER")
    }

    private fun showEditAvailabilityDialog(availability: Availability) {
        val user = SampleData.currentUser ?: return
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
            .setTitle("Edit Hours — $dayTitle")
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
                SampleData.updateAvailability(user.userId, updated)
                    .onSuccess {
                        Toast.makeText(this, "$dayTitle hours updated.", Toast.LENGTH_SHORT).show()
                        refreshContent()
                        dialog.dismiss()
                    }
                    .onFailure { err ->
                        binding.tvRuleAlert.text = err.message ?: "Cannot update working hours."
                        binding.tvRuleAlert.visibility = View.VISIBLE
                        dialog.dismiss()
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
