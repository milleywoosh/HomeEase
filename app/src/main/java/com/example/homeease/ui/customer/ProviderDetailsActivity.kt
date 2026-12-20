package com.example.homeease.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.adapter.ServiceChoiceAdapter
import com.example.homeease.adapter.TimeSlotAdapter
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityProviderDetailsBinding
import com.example.homeease.model.Availability
import com.example.homeease.model.BusySlot
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.Service
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.IntentExtras
import com.example.homeease.util.StatusUiHelper
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.firebase.firestore.ListenerRegistration

class ProviderDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProviderDetailsBinding
    private lateinit var providerId: String
    private var provider: ProviderProfile? = null
    private var services: List<Service> = emptyList()
    private var availabilityList: List<Availability> = emptyList()
    private var busySlots: List<BusySlot> = emptyList()
    private lateinit var slotAdapter: TimeSlotAdapter
    private var busySlotsListener: ListenerRegistration? = null

    private var selectedService: Service? = null
    private var selectedDate: String = DateTimeUtils.dateOffsetFromToday(1)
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
                attachBusySlotsListener()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProviderDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        providerId = intent.getStringExtra(IntentExtras.EXTRA_PROVIDER_ID).orEmpty()
        if (providerId.isEmpty()) {
            Toast.makeText(this, "Provider not found.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.tvSelectedDate.text = DateTimeUtils.formatDisplayDate(selectedDate)
        binding.cardDatePicker.setOnClickListener { openDatePicker() }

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
        binding.rvServices.layoutManager = LinearLayoutManager(this)

        binding.btnContinue.setOnClickListener { continueToBookingForm() }

        loadProviderDataFromFirebase()
    }

    override fun onStart() {
        super.onStart()
        if (::providerId.isInitialized && provider != null) {
            attachBusySlotsListener()
        }
    }

    override fun onStop() {
        super.onStop()
        busySlotsListener?.remove()
        busySlotsListener = null
    }

    private fun loadProviderDataFromFirebase() {
        binding.tvNoSlotsMessage.text = "Loading provider schedule..."
        binding.tvNoSlotsMessage.visibility = View.VISIBLE

        FirebaseRepository.readProviderById(providerId) { provResult ->
            provResult.onSuccess { loaded ->
                provider = loaded
                bindHeader(loaded)

                FirebaseRepository.readServices(providerId, activeOnly = true) { svcResult ->
                    services = svcResult.getOrDefault(emptyList())
                    selectedService = services.firstOrNull()
                    binding.rvServices.adapter = ServiceChoiceAdapter(
                        items = services,
                        selectedServiceId = selectedService?.serviceId
                    ) { service ->
                        selectedService = service
                        selectedStartTime = null
                        binding.layoutConflictBanner.visibility = View.GONE
                        renderSlots()
                    }

                    FirebaseRepository.readAvailability(providerId) { availResult ->
                        availabilityList = availResult.getOrDefault(emptyList())
                        bindWorkingHoursSummary()
                        attachBusySlotsListener()
                    }
                }
            }.onFailure { err ->
                Toast.makeText(this, err.message ?: "Failed to load provider.", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun bindHeader(p: ProviderProfile) {
        binding.tvProviderName.text = p.businessName
        binding.tvProviderMeta.text = "${p.category}  |  ${p.serviceArea}"
        binding.tvProviderDescription.text = p.description
        StatusUiHelper.applyCategoryIcon(binding.ivProviderIcon, p.category)
    }

    private fun bindWorkingHoursSummary() {
        val openDays = availabilityList.filter { it.isWorkingDay }
        binding.tvWorkingHours.text = if (openDays.isEmpty()) {
            "Hours: Currently closed"
        } else {
            val first = openDays.first()
            val sameHours = openDays.all { it.startTime == first.startTime && it.endTime == first.endTime }
            val range = DateTimeUtils.formatTimeRange(first.startTime, first.endTime)
            if (sameHours && openDays.size == 7) {
                "Hours: $range daily"
            } else if (sameHours && openDays.size == 6 && openDays.none { it.dayOfWeek == "SUN" }) {
                "Hours: Mon-Sat, $range"
            } else {
                "Hours: ${openDays.size} days/week \u2022 $range"
            }
        }
    }

    private fun attachBusySlotsListener() {
        busySlotsListener?.remove()
        busySlotsListener = FirebaseRepository.listenBusySlots(providerId, selectedDate) { result ->
            result.onSuccess { slots ->
                busySlots = slots
                val prevSelected = selectedStartTime
                renderSlots()
                if (prevSelected != null && selectedStartTime == null) {
                    binding.layoutConflictBanner.visibility = View.VISIBLE
                    binding.tvConflictBannerText.text = "That slot was just booked. Please choose another available time."
                }
            }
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
            .setSelection(DateTimeUtils.isoDateToPickerMillis(selectedDate))
            .build()

        picker.addOnPositiveButtonClickListener { millis ->
            selectedDate = DateTimeUtils.pickerMillisToIsoDate(millis)
            binding.tvSelectedDate.text = DateTimeUtils.formatDisplayDate(selectedDate)
            selectedStartTime = null
            binding.layoutConflictBanner.visibility = View.GONE
            attachBusySlotsListener()
        }
        picker.show(supportFragmentManager, "DATE_PICKER")
    }

    private fun renderSlots() {
        val p = provider ?: return
        val service = selectedService
        if (service == null) {
            slotAdapter.submitList(emptyList(), null)
            binding.tvNoSlotsMessage.text = "This provider has no active services yet."
            binding.tvNoSlotsMessage.visibility = View.VISIBLE
            binding.btnContinue.isEnabled = false
            return
        }

        val dayKey = DateTimeUtils.dayOfWeekKey(selectedDate)
        val availability = availabilityList.firstOrNull { it.dayOfWeek == dayKey }

        val slots = ConflictChecker.computeAvailableSlots(
            provider = p,
            availability = availability,
            bookingDate = selectedDate,
            durationHours = service.durationHours,
            busySlots = busySlots
        )

        if (selectedStartTime != null && slots.none { it.startTime == selectedStartTime && it.isSelectable }) {
            selectedStartTime = null
        }

        slotAdapter.submitList(slots, selectedStartTime)

        if (slots.isEmpty()) {
            val reason = when {
                p.blockedDates.contains(selectedDate) ->
                    "Provider is unavailable on ${DateTimeUtils.formatDisplayDate(selectedDate)} (blocked date)."
                availability == null || !availability.isWorkingDay ->
                    "Provider is closed on ${DateTimeUtils.dayDisplayNames[dayKey] ?: "this day"}."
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
        val p = provider ?: return
        val service = selectedService ?: return
        val start = selectedStartTime ?: return
        val endMin = DateTimeUtils.parseTimeToMinutes(start) + service.durationHours * 60
        val end = DateTimeUtils.formatMinutesToTime24(endMin)

        val intent = Intent(this, BookingFormActivity::class.java).apply {
            putExtra(IntentExtras.EXTRA_PROVIDER_ID, p.providerId)
            putExtra(IntentExtras.EXTRA_PROVIDER_PROFILE, p)
            putExtra(IntentExtras.EXTRA_SERVICE_ID, service.serviceId)
            putExtra(IntentExtras.EXTRA_SELECTED_SERVICE, service)
            putExtra(IntentExtras.EXTRA_BOOKING_DATE, selectedDate)
            putExtra(IntentExtras.EXTRA_START_TIME, start)
            putExtra(IntentExtras.EXTRA_END_TIME, end)
        }
        bookingFormLauncher.launch(intent)
    }
}
