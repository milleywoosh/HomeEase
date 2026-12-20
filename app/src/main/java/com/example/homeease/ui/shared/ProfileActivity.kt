package com.example.homeease.ui.shared

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.homeease.R
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityProfileBinding
import com.example.homeease.model.BookingStatus
import com.example.homeease.model.UserRole
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.customer.MyBookingsActivity
import com.example.homeease.ui.customer.ProviderListActivity
import com.example.homeease.ui.provider.ManageServicesActivity
import com.example.homeease.ui.provider.ProviderDashboardActivity

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = FirebaseRepository.currentUser
        if (user == null) {
            goToLogin()
            return
        }

        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val initials = user.fullName.trim()
            .split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "HE" }

        binding.tvInitials.text = initials
        binding.tvUserName.text = user.fullName
        binding.tvUserRole.text = if (user.role == UserRole.CUSTOMER) "CUSTOMER" else "SERVICE PROVIDER"
        binding.tvUserEmail.text = user.email
        binding.tvUserMobile.text = user.mobileNumber
        binding.tvSummaryValue.text = "Loading from Firestore..."

        if (user.role == UserRole.CUSTOMER) {
            setupCustomerBottomNav()
            FirebaseRepository.readCustomerBookings(user.userId) { result ->
                result.onSuccess { myBookings ->
                    val upcoming = myBookings.count { it.status.occupiesSchedule }
                    val completed = myBookings.count { it.status == BookingStatus.COMPLETED }
                    binding.tvSummaryValue.text = "$upcoming upcoming \u2022 $completed completed"
                }.onFailure {
                    binding.tvSummaryValue.text = "Unable to load summary"
                }
            }
        } else {
            setupProviderBottomNav()
            FirebaseRepository.readProviderBookings(user.userId) { bookingResult ->
                val list = bookingResult.getOrDefault(emptyList())
                val pending = list.count { it.status == BookingStatus.PENDING }
                val confirmed = list.count { it.status == BookingStatus.CONFIRMED }
                FirebaseRepository.readServices(user.userId, activeOnly = true) { svcResult ->
                    val svcCount = svcResult.getOrDefault(emptyList()).size
                    binding.tvSummaryValue.text = "$pending pending \u2022 $confirmed confirmed \u2022 $svcCount active services"
                }
            }
        }

        binding.btnLogout.setOnClickListener {
            FirebaseRepository.logout()
            goToLogin()
        }
    }

    private fun setupCustomerBottomNav() {
        binding.bottomNav.inflateMenu(R.menu.menu_customer_bottom)
        binding.bottomNav.selectedItemId = R.id.nav_profile
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, ProviderListActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                R.id.nav_bookings -> {
                    startActivity(Intent(this, MyBookingsActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                R.id.nav_profile -> true
                else -> false
            }
        }
    }

    private fun setupProviderBottomNav() {
        binding.bottomNav.inflateMenu(R.menu.menu_provider_bottom)
        binding.bottomNav.selectedItemId = R.id.nav_profile
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_dashboard -> {
                    startActivity(Intent(this, ProviderDashboardActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                R.id.nav_services -> {
                    startActivity(Intent(this, ManageServicesActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                R.id.nav_profile -> true
                else -> false
            }
        }
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}
