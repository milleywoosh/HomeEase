package com.example.homeease.ui.shared

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityBookingDetailsBinding
import com.example.homeease.model.Booking
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.UserRole
import com.example.homeease.util.ConflictChecker
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.IntentExtras
import com.example.homeease.util.StatusUiHelper
import com.google.firebase.firestore.ListenerRegistration

class BookingDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBookingDetailsBinding
    private lateinit var bookingId: String
    private var bookingListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookingDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }

        bookingId = intent.getStringExtra(IntentExtras.EXTRA_BOOKING_ID).orEmpty()
        if (bookingId.isEmpty()) {
            Toast.makeText(this, "Booking not found.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
    }

    override fun onStart() {
        super.onStart()
        if (::bookingId.isInitialized && bookingId.isNotEmpty()) {
            bookingListener?.remove()
            bookingListener = FirebaseRepository.listenBookingById(bookingId) { result ->
                result.onSuccess { booking ->
                    val user = FirebaseRepository.currentUser
                    if (user != null) {
                        FirebaseRepository.expireOverduePendingBookings(user, listOf(booking))
                    }
                    renderBooking(booking)
                }.onFailure { err ->
                    Toast.makeText(this, err.message ?: "Booking not found.", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        bookingListener?.remove()
        bookingListener = null
    }

    private fun renderBooking(booking: Booking) {
        val user = FirebaseRepository.currentUser ?: return

        with(binding) {
            tvBookingId.text = "Booking #${booking.bookingId}"
            tvServiceName.text = booking.serviceName
            tvPrice.text = "${DateTimeUtils.formatPeso(booking.price)} (cash)"
            tvProviderName.text = booking.providerName
            tvCustomerName.text = booking.customerName
            tvDateTime.text = "${DateTimeUtils.formatDisplayDate(booking.bookingDate)} \u2022 ${DateTimeUtils.formatTimeRange(booking.startTime, booking.endTime)}"
            tvAddress.text = booking.address
            tvContact.text = booking.contactNumber
            tvNotes.text = booking.notes.ifBlank { "None" }
            StatusUiHelper.styleStatusBadge(tvStatusBadge, booking.status)

            if (booking.cancelReason.isNotBlank()) {
                layoutCancelReason.visibility = View.VISIBLE
                tvCancelReason.text = booking.cancelReason
            } else {
                layoutCancelReason.visibility = View.GONE
            }

            layoutProviderPendingActions.visibility = View.GONE
            layoutProviderConfirmedActions.visibility = View.GONE
            btnCustomerCancel.visibility = View.GONE
            tvRuleHint.visibility = View.GONE

            setActionButtonsEnabled(true)

            if (user.role == UserRole.PROVIDER && booking.providerId == user.userId) {
                when (booking.status) {
                    BookingStatus.PENDING -> {
                        layoutProviderPendingActions.visibility = View.VISIBLE
                        tvRuleHint.visibility = View.VISIBLE
                        tvRuleHint.text = "Accepting re-checks schedule conflicts including the 30-min travel buffer (BR-01)."
                    }
                    BookingStatus.CONFIRMED -> {
                        layoutProviderConfirmedActions.visibility = View.VISIBLE
                    }
                    else -> showFinalStateHint(booking.status)
                }
            } else if (user.role == UserRole.CUSTOMER && booking.customerId == user.userId) {
                when (booking.status) {
                    BookingStatus.PENDING, BookingStatus.CONFIRMED -> {
                        btnCustomerCancel.visibility = View.VISIBLE
                        val canCancel = ConflictChecker.canCustomerCancel(booking)
                        btnCustomerCancel.isEnabled = canCancel
                        tvRuleHint.visibility = View.VISIBLE
                        tvRuleHint.text = if (canCancel) {
                            "You may cancel up to 2 hours before the start time. Cancelling frees the provider's slot (BR-08)."
                        } else {
                            "Cancellation cut-off passed: bookings cannot be cancelled within 2 hours of start time (BR-08)."
                        }
                    }
                    else -> showFinalStateHint(booking.status)
                }
            }

            btnAccept.setOnClickListener { performStatusUpdate(booking, BookingStatus.CONFIRMED) }
            btnDecline.setOnClickListener { confirmDecline(booking) }
            btnMarkCompleted.setOnClickListener { performStatusUpdate(booking, BookingStatus.COMPLETED) }
            btnProviderCancel.setOnClickListener { promptProviderCancelReason(booking) }
            btnCustomerCancel.setOnClickListener { confirmCustomerCancel(booking) }
        }
    }

    private fun setActionButtonsEnabled(enabled: Boolean) {
        binding.btnAccept.isEnabled = enabled
        binding.btnDecline.isEnabled = enabled
        binding.btnMarkCompleted.isEnabled = enabled
        binding.btnProviderCancel.isEnabled = enabled
        binding.btnCustomerCancel.isEnabled = enabled
    }

    private fun showFinalStateHint(status: BookingStatus) {
        binding.tvRuleHint.visibility = View.VISIBLE
        binding.tvRuleHint.text = "This booking is $status (final state, no further changes allowed \u2014 BR-05)."
    }

    private fun performStatusUpdate(booking: Booking, newStatus: BookingStatus, reason: String = "") {
        val user = FirebaseRepository.currentUser ?: return
        binding.tvActionMessage.visibility = View.GONE
        setActionButtonsEnabled(false)

        FirebaseRepository.updateBookingStatus(user, booking, newStatus, reason) { result ->
            result.onSuccess {
                Toast.makeText(this, "Booking updated to $newStatus.", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                setActionButtonsEnabled(true)
                binding.tvActionMessage.text = err.message ?: "Action not allowed."
                binding.tvActionMessage.visibility = View.VISIBLE
            }
        }
    }

    private fun confirmDecline(booking: Booking) {
        AlertDialog.Builder(this)
            .setTitle("Decline Booking")
            .setMessage("Decline ${booking.customerName}'s request for ${booking.serviceName}? This will release the time slot.")
            .setPositiveButton("Decline") { _, _ ->
                performStatusUpdate(booking, BookingStatus.DECLINED)
            }
            .setNegativeButton("Keep", null)
            .show()
    }

    private fun confirmCustomerCancel(booking: Booking) {
        AlertDialog.Builder(this)
            .setTitle("Cancel Booking")
            .setMessage("Are you sure you want to cancel this booking? The time slot will be released.")
            .setPositiveButton("Cancel Booking") { _, _ ->
                performStatusUpdate(booking, BookingStatus.CANCELLED, "Cancelled by customer")
            }
            .setNegativeButton("Keep", null)
            .show()
    }

    private fun promptProviderCancelReason(booking: Booking) {
        val input = EditText(this).apply {
            hint = "Enter reason for cancelling (required)"
            minLines = 2
        }
        val container = FrameLayout(this).apply {
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Cancel Confirmed Booking")
            .setMessage("BR-08 requires a reason when cancelling a confirmed booking.")
            .setView(container)
            .setPositiveButton("Confirm Cancel") { _, _ ->
                val reason = input.text?.toString().orEmpty().trim()
                if (reason.isEmpty()) {
                    Toast.makeText(this, "A cancellation reason is required.", Toast.LENGTH_SHORT).show()
                } else {
                    performStatusUpdate(booking, BookingStatus.CANCELLED, reason)
                }
            }
            .setNegativeButton("Back", null)
            .show()
    }
}
