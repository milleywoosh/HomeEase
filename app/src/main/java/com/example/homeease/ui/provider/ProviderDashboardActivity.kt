package com.example.homeease.ui.provider

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.R
import com.example.homeease.adapter.ConfirmedJobAdapter
import com.example.homeease.adapter.ProviderRequestAdapter
import com.example.homeease.adapter.ScheduleTimelineAdapter
import com.example.homeease.data.SampleData
import com.example.homeease.databinding.ActivityProviderDashboardBinding
import com.example.homeease.model.Booking
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.ScheduleTimelineItem
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.shared.BookingDetailsActivity
import com.example.homeease.ui.shared.ProfileActivity
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.IntentExtras
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.tabs.TabLayout

class ProviderDashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProviderDashboardBinding
    private lateinit var requestAdapter: ProviderRequestAdapter
    private lateinit var confirmedAdapter: ConfirmedJobAdapter
    private lateinit var timelineAdapter: ScheduleTimelineAdapter

    private var selectedScheduleDate: String = DateTimeUtils.dateOffsetFromToday(1) // tomorrow has demo conflict + confirmed job

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = SampleData.currentUser
        if (user == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding = ActivityProviderDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val profile = SampleData.getProviderById(user.userId)
        binding.tvProviderSubtitle.text = profile?.businessName ?: user.fullName

        requestAdapter = ProviderRequestAdapter(
            items = emptyList(),
            onAccept = { booking -> handleAccept(booking) },
            onDecline = { booking -> confirmDecline(booking) },
            onCardClick = { booking -> openBookingDetails(booking) }
        )

        confirmedAdapter = ConfirmedJobAdapter(emptyList()) { booking ->
            openBookingDetails(booking)
        }

        timelineAdapter = ScheduleTimelineAdapter(emptyList()) { booking ->
            openBookingDetails(booking)
        }

        binding.rvPendingRequests.layoutManager = LinearLayoutManager(this)
        binding.rvPendingRequests.adapter = requestAdapter

        binding.rvConfirmedJobs.layoutManager = LinearLayoutManager(this)
        binding.rvConfirmedJobs.adapter = confirmedAdapter

        binding.rvScheduleTimeline.layoutManager = LinearLayoutManager(this)
        binding.rvScheduleTimeline.adapter = timelineAdapter

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val isRequests = tab.position == 0
                binding.layoutRequestsTab.visibility = if (isRequests) View.VISIBLE else View.GONE
                binding.layoutScheduleTab.visibility = if (isRequests) View.GONE else View.VISIBLE
                if (!isRequests) loadScheduleTab()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        binding.cardScheduleDate.setOnClickListener { openScheduleDatePicker() }

        setupBottomNav()
        refreshAll()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.bottomNav.selectedItemId = R.id.nav_dashboard
            SampleData.expireOverduePendingBookings()
            refreshAll()
        }
    }

    private fun refreshAll() {
        val user = SampleData.currentUser ?: return
        val allBookings = SampleData.getBookingsForProvider(user.userId)
        val pending = allBookings.filter { it.status == BookingStatus.PENDING }
        val confirmed = allBookings.filter { it.status == BookingStatus.CONFIRMED }

        binding.tabLayout.getTabAt(0)?.text = "Requests (${pending.size})"

        requestAdapter.submitList(pending)
        binding.tvEmptyPending.visibility = if (pending.isEmpty()) View.VISIBLE else View.GONE

        confirmedAdapter.submitList(confirmed)
        binding.tvEmptyConfirmed.visibility = if (confirmed.isEmpty()) View.VISIBLE else View.GONE

        loadScheduleTab()
    }

    private fun loadScheduleTab() {
        val user = SampleData.currentUser ?: return
        val profile = SampleData.getProviderById(user.userId) ?: return
        binding.tvScheduleDate.text = DateTimeUtils.formatDisplayDate(selectedScheduleDate)

        val availability = SampleData.getAvailabilityForDate(user.userId, selectedScheduleDate)
        val isBlocked = profile.blockedDates.contains(selectedScheduleDate)

        binding.tvScheduleHours.text = when {
            isBlocked -> "Blocked date (no bookings accepted)"
            availability == null || !availability.isWorkingDay -> "Closed on this weekday"
            else -> "Working hours: ${DateTimeUtils.formatTimeRange(availability.startTime, availability.endTime)}"
        }

        val items = mutableListOf<ScheduleTimelineItem>()
        if (isBlocked) {
            items.add(
                ScheduleTimelineItem(
                    timeLabel = "All day",
                    title = "Date Blocked",
                    subtitle = "Customers cannot book on this date.",
                    type = ScheduleTimelineItem.Type.INFO
                )
            )
        } else {
            val dayBookings = SampleData.getBookingsForProvider(user.userId)
                .filter { it.bookingDate == selectedScheduleDate && it.status.occupiesSchedule }
                .sortedBy { DateTimeUtils.parseTimeToMinutes(it.startTime) }

            if (dayBookings.isEmpty()) {
                items.add(
                    ScheduleTimelineItem(
                        timeLabel = "Open",
                        title = "No bookings scheduled",
                        subtitle = "All working-hour slots are free.",
                        type = ScheduleTimelineItem.Type.INFO
                    )
                )
            } else {
                for (b in dayBookings) {
                    items.add(
                        ScheduleTimelineItem(
                            timeLabel = "${DateTimeUtils.formatTime24ToDisplay(b.startTime)}\n- ${DateTimeUtils.formatTime24ToDisplay(b.endTime)}",
                            title = "${b.serviceName} — ${b.customerName}",
                            subtitle = "${b.status} \u2022 ${b.address}",
                            type = if (b.status == BookingStatus.CONFIRMED) {
                                ScheduleTimelineItem.Type.CONFIRMED_BOOKING
                            } else {
                                ScheduleTimelineItem.Type.PENDING_BOOKING
                            },
                            booking = b
                        )
                    )
                    // Visualize the 30-min travel buffer block after each confirmed booking (BR-01)
                    if (b.status == BookingStatus.CONFIRMED) {
                        val endMin = DateTimeUtils.parseTimeToMinutes(b.endTime)
                        val bufEndMin = endMin + ConflictChecker.TRAVEL_BUFFER_MINUTES
                        items.add(
                            ScheduleTimelineItem(
                                timeLabel = "${DateTimeUtils.formatMinutesToDisplay(endMin)}\n- ${DateTimeUtils.formatMinutesToDisplay(bufEndMin)}",
                                title = "30-min Travel Buffer",
                                subtitle = "Protected window to prevent back-to-back delays (BR-01)",
                                type = ScheduleTimelineItem.Type.TRAVEL_BUFFER
                            )
                        )
                    }
                }
            }
        }

        timelineAdapter.submitList(items)
    }

    private fun handleAccept(booking: Booking) {
        val user = SampleData.currentUser ?: return
        binding.tvAcceptConflictBanner.visibility = View.GONE

        val result = SampleData.updateBookingStatus(user, booking.bookingId, BookingStatus.CONFIRMED)
        result.onSuccess {
            Toast.makeText(this, "Accepted ${booking.customerName}'s booking!", Toast.LENGTH_SHORT).show()
            refreshAll()
        }.onFailure { err ->
            binding.tvAcceptConflictBanner.text = err.message ?: "Schedule conflict detected!"
            binding.tvAcceptConflictBanner.visibility = View.VISIBLE
            Toast.makeText(this, "Conflict detected — cannot accept.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDecline(booking: Booking) {
        val user = SampleData.currentUser ?: return
        AlertDialog.Builder(this)
            .setTitle("Decline Request")
            .setMessage("Decline ${booking.customerName}'s request for ${booking.serviceName}?")
            .setPositiveButton("Decline") { _, _ ->
                SampleData.updateBookingStatus(user, booking.bookingId, BookingStatus.DECLINED)
                    .onSuccess {
                        Toast.makeText(this, "Request declined. Slot released.", Toast.LENGTH_SHORT).show()
                        binding.tvAcceptConflictBanner.visibility = View.GONE
                        refreshAll()
                    }
                    .onFailure { err ->
                        Toast.makeText(this, err.message ?: "Unable to decline.", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openScheduleDatePicker() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("View daily schedule")
            .setSelection(DateTimeUtils.isoDateToMillis(selectedScheduleDate))
            .build()
        picker.addOnPositiveButtonClickListener { millis ->
            selectedScheduleDate = DateTimeUtils.millisToIsoDate(millis)
            loadScheduleTab()
        }
        picker.show(supportFragmentManager, "SCHEDULE_DATE_PICKER")
    }

    private fun openBookingDetails(booking: Booking) {
        startActivity(Intent(this, BookingDetailsActivity::class.java).apply {
            putExtra(IntentExtras.EXTRA_BOOKING_ID, booking.bookingId)
        })
    }

    private fun setupBottomNav() {
        binding.bottomNav.selectedItemId = R.id.nav_dashboard
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_dashboard -> true
                R.id.nav_services -> {
                    startActivity(Intent(this, ManageServicesActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    true
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    true
                }
                else -> false
            }
        }
    }
}
