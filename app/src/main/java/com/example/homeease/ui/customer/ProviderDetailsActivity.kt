package com.example.homeease.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.data.SampleData
import com.example.homeease.adapter.ServiceChoiceAdapter
import com.example.homeease.adapter.TimeSlotAdapter
import com.example.homeease.databinding.ActivityProviderDetailsBinding
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.Service
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.IntentExtras
import com.example.homeease.util.StatusUiHelper
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker

class ProviderDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProviderDetailsBinding
    private lateinit var provider: ProviderProfile
    private lateinit var services: List<Service>
    private lateinit var slotAdapter: TimeSlotAdapter

    private var selectedService: Service? = null
    private var selectedDate: String = DateTimeUtils.dateOffsetFromToday(1) // default tomorrow (matches Wireframe 2)
    private var selectedStartTime: String? = null

    private val bookingFormLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val conflictMsg = result.data?.getStringExtra(IntentExtras.EXTRA_CONFLICT_MESSAGE)
            if (!conflictMsg.isNullOrBlank()) {
                binding.layoutConflictBanner.visibility = View.VISIBLE
                binding.tvConflictBannerText.text = conflictMsg
                selectedStartTime = null
                refreshSlots()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProviderDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val providerId = intent.getStringExtra(IntentExtras.EXTRA_PROVIDER_ID)
        val loadedProvider = providerId?.let { SampleData.getProviderById(it) }
        if (loadedProvider == null) {
            Toast.makeText(this, "Provider not found.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        provider = loadedProvider

        binding.btnBack.setOnClickListener { finish() }

        // Bind header
        binding.tvProviderName.text = provider.businessName
        binding.tvProviderMeta.text = "${provider.category}  |  ${provider.serviceArea}"
        binding.tvWorkingHours.text = "Hours: ${SampleData.getWorkingHoursSummary(provider.providerId)}"
        binding.tvProviderDescription.text = provider.description
        StatusUiHelper.applyCategoryIcon(binding.ivProviderIcon, provider.category)

        // Setup services list
        services = SampleData.getServicesForProvider(provider.providerId, activeOnly = true)
        selectedService = services.firstOrNull()
        binding.rvServices.layoutManager = LinearLayoutManager(this)
        binding.rvServices.adapter = ServiceChoiceAdapter(
            items = services,
            selectedServiceId = selectedService?.serviceId
        ) { service ->
            selectedService = service
            selectedStartTime = null
            binding.layoutConflictBanner.visibility = View.GONE
            refreshSlots()
        }

        // Setup date picker
        binding.tvSelectedDate.text = DateTimeUtils.formatDisplayDate(selectedDate)
        binding.cardDatePicker.setOnClickListener { openDatePicker() }

        // Setup time slot grid (3 columns matching Wireframe 2)
        slotAdapter = TimeSlotAdapter(emptyList(), null) { slot ->
            if (slot.isSelectable) {
                selectedStartTime = slot.startTime
                binding.layoutConflictBanner.visibility = View.GONE
                updateSelectionSummary()
            } else {
                Toast.makeText(this, slot.reason, Toast.LENGTH_SHORT).show()
            }
        }
        binding.rvTimeSlots.layoutManager = GridLayoutManager(this, 3)
        binding.rvTimeSlots.adapter = slotAdapter

        binding.btnContinue.setOnClickListener { continueToBookingForm() }

        refreshSlots()
    }

    override fun onResume() {
        super.onResume()
        if (::provider.isInitialized) {
            // Re-fetch latest provider state (in case blocked dates or hours changed)
            SampleData.getProviderById(provider.providerId)?.let { provider = it }
            refreshSlots()
        }
    }

    private fun openDatePicker() {
        val todayMillis = MaterialDatePicker.todayInUtcMilliseconds()
        val maxMillis = todayMillis + ConflictChecker.MAX_ADVANCE_DAYS * 24L * 60L * 60L * 1000L

        val constraints = CalendarConstraints.Builder()
            .setStart(todayMillis)
            .setEnd(maxMillis)
            .setValidator(DateValidatorPointForward.from(todayMillis))
            .build()

        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Select booking date (up to 30 days ahead)")
            .setCalendarConstraints(constraints)
            .setSelection(DateTimeUtils.isoDateToMillis(selectedDate))
            .build()

        picker.addOnPositiveButtonClickListener { millis ->
            selectedDate = DateTimeUtils.millisToIsoDate(millis)
            binding.tvSelectedDate.text = DateTimeUtils.formatDisplayDate(selectedDate)
            selectedStartTime = null
            binding.layoutConflictBanner.visibility = View.GONE
            refreshSlots()
        }
        picker.show(supportFragmentManager, "DATE_PICKER")
    }

    private fun refreshSlots() {
        val service = selectedService
        if (service == null) {
            slotAdapter.submitList(emptyList(), null)
            binding.tvNoSlotsMessage.text = "This provider has no active services yet."
            binding.tvNoSlotsMessage.visibility = View.VISIBLE
            binding.btnContinue.isEnabled = false
            return
        }

        val availability = SampleData.getAvailabilityForDate(provider.providerId, selectedDate)
        val busySlots = SampleData.getBusySlots(provider.providerId, selectedDate)

        val slots = ConflictChecker.computeAvailableSlots(
            provider = provider,
            availability = availability,
            bookingDate = selectedDate,
            durationHours = service.durationHours,
            busySlots = busySlots
        )

        // Clear selected slot if it is no longer selectable
        if (selectedStartTime != null && slots.none { it.startTime == selectedStartTime && it.isSelectable }) {
            selectedStartTime = null
        }

        slotAdapter.submitList(slots, selectedStartTime)

        if (slots.isEmpty()) {
            val reason = when {
                provider.blockedDates.contains(selectedDate) ->
                    "Provider is unavailable on ${DateTimeUtils.formatDisplayDate(selectedDate)} (blocked date)."
                availability == null || !availability.isWorkingDay ->
                    "Provider is closed on ${DateTimeUtils.dayDisplayNames[DateTimeUtils.dayOfWeekKey(selectedDate)] ?: "this day"}."
                else ->
                    "No slots available for this service duration on ${DateTimeUtils.formatDisplayDate(selectedDate)}."
            }
            binding.tvNoSlotsMessage.text = reason
            binding.tvNoSlotsMessage.visibility = View.VISIBLE
        } else {
            binding.tvNoSlotsMessage.visibility = View.GONE
        }

        updateSelectionSummary()
    }

    private fun updateSelectionSummary() {
        val service = selectedService
        val start = selectedStartTime
        if (service != null && start != null) {
            val endMin = DateTimeUtils.parseTimeToMinutes(start) + service.durationHours * 60
            val endDisplay = DateTimeUtils.formatMinutesToDisplay(endMin)
            val startDisplay = DateTimeUtils.formatTime24ToDisplay(start)
            val hrLabel = if (service.durationHours == 1) "1 hr" else "${service.durationHours} hrs"
            binding.tvSelectionSummary.text = "Selected: $startDisplay. Ends $endDisplay ($hrLabel)."
            binding.btnContinue.isEnabled = true
        } else {
            binding.tvSelectionSummary.text = "Tap an available start time to continue."
            binding.btnContinue.isEnabled = false
        }
    }

    private fun continueToBookingForm() {
        val service = selectedService ?: return
        val start = selectedStartTime ?: return
        val endMin = DateTimeUtils.parseTimeToMinutes(start) + service.durationHours * 60
        val end = DateTimeUtils.formatMinutesToTime24(endMin)

        val intent = Intent(this, BookingFormActivity::class.java).apply {
            putExtra(IntentExtras.EXTRA_PROVIDER_ID, provider.providerId)
            putExtra(IntentExtras.EXTRA_SERVICE_ID, service.serviceId)
            putExtra(IntentExtras.EXTRA_SELECTED_SERVICE, service)
            putExtra(IntentExtras.EXTRA_BOOKING_DATE, selectedDate)
            putExtra(IntentExtras.EXTRA_START_TIME, start)
            putExtra(IntentExtras.EXTRA_END_TIME, end)
        }
        bookingFormLauncher.launch(intent)
    }
}
