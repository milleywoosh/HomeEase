package com.example.homeease.ui.customer

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityBookingFormBinding
import com.example.homeease.model.ProviderProfile
import com.example.homeease.model.Service
import com.example.homeease.util.DateTimeUtils
import com.example.homeease.util.IntentExtras
import com.example.homeease.util.ValidationUtils

class BookingFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBookingFormBinding
    private lateinit var provider: ProviderProfile
    private lateinit var service: Service
    private lateinit var bookingDate: String
    private lateinit var startTime: String
    private lateinit var endTime: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookingFormBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val user = FirebaseRepository.currentUser
        val passedProvider = readParcelable<ProviderProfile>(IntentExtras.EXTRA_PROVIDER_PROFILE)
        val passedService = readParcelable<Service>(IntentExtras.EXTRA_SELECTED_SERVICE)
        bookingDate = intent.getStringExtra(IntentExtras.EXTRA_BOOKING_DATE).orEmpty()
        startTime = intent.getStringExtra(IntentExtras.EXTRA_START_TIME).orEmpty()
        endTime = intent.getStringExtra(IntentExtras.EXTRA_END_TIME).orEmpty()

        if (user == null || passedProvider == null || passedService == null || bookingDate.isEmpty() || startTime.isEmpty()) {
            Toast.makeText(this, "Missing booking details.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        provider = passedProvider
        service = passedService

        val hrLabel = if (service.durationHours == 1) "1 hr" else "${service.durationHours} hrs"
        binding.tvSummaryService.text = "${service.name} ($hrLabel)"
        binding.tvSummaryProvider.text = provider.businessName
        binding.tvSummaryDate.text = DateTimeUtils.formatDisplayDate(bookingDate)
        binding.tvSummaryTime.text = DateTimeUtils.formatTimeRange(startTime, endTime)
        binding.tvSummaryPrice.text = "${DateTimeUtils.formatPeso(service.price)} (cash)"

        binding.etContact.setText(user.mobileNumber)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnBackToSlots.setOnClickListener { finish() }
        binding.btnConfirmBooking.setOnClickListener { submitBooking() }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnConfirmBooking.isEnabled = !loading
        binding.btnConfirmBooking.text = if (loading) "Saving to Firebase..." else "Confirm Booking"
    }

    private fun submitBooking() {
        val user = FirebaseRepository.currentUser ?: return
        binding.tilAddress.error = null
        binding.tilContact.error = null
        binding.layoutConflictAlert.visibility = View.GONE

        val address = binding.etAddress.text?.toString().orEmpty()
        val contact = binding.etContact.text?.toString().orEmpty()
        val notes = binding.etNotes.text?.toString().orEmpty()

        val addressErr = ValidationUtils.validateServiceAddress(address)
        val contactErr = ValidationUtils.validateMobileNumber(contact)

        binding.tilAddress.error = addressErr
        binding.tilContact.error = contactErr
        if (addressErr != null || contactErr != null) return

        setLoading(true)
        FirebaseRepository.readAvailability(provider.providerId) { availResult ->
            val dayKey = DateTimeUtils.dayOfWeekKey(bookingDate)
            val availability = availResult.getOrDefault(emptyList()).firstOrNull { it.dayOfWeek == dayKey }

            FirebaseRepository.createBooking(
                customer = user,
                provider = provider,
                service = service,
                availability = availability,
                bookingDate = bookingDate,
                startTime = startTime,
                address = address,
                contactNumber = ValidationUtils.normalizeMobile(contact),
                notes = notes
            ) { result ->
                setLoading(false)
                result.onSuccess { booking ->
                    Toast.makeText(
                        this,
                        "Booking #${booking.bookingId} saved to Firestore as PENDING!",
                        Toast.LENGTH_LONG
                    ).show()
                    val intent = Intent(this, MyBookingsActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                }.onFailure { err ->
                    val message = err.message ?: "This slot is no longer available. Please choose another time."
                    binding.tvConflictDetail.text = message
                    binding.layoutConflictAlert.visibility = View.VISIBLE
                    setResult(RESULT_OK, Intent().putExtra(IntentExtras.EXTRA_CONFLICT_MESSAGE, message))
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private inline fun <reified T : android.os.Parcelable> readParcelable(key: String): T? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, T::class.java)
        } else {
            intent.getParcelableExtra(key)
        }
    }
}
