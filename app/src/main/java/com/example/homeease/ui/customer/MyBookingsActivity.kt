package com.example.homeease.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.R
import com.example.homeease.adapter.BookingAdapter
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityMyBookingsBinding
import com.example.homeease.model.Booking
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.shared.BookingDetailsActivity
import com.example.homeease.ui.shared.ProfileActivity
import com.example.homeease.util.IntentExtras
import com.google.android.material.tabs.TabLayout

class MyBookingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMyBookingsBinding
    private lateinit var adapter: BookingAdapter
    private var showUpcoming = true
    private var cachedBookings: List<Booking> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseRepository.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding = ActivityMyBookingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = BookingAdapter(emptyList(), showCustomerName = false) { booking ->
            startActivity(Intent(this, BookingDetailsActivity::class.java).apply {
                putExtra(IntentExtras.EXTRA_BOOKING_ID, booking.bookingId)
            })
        }

        binding.rvBookings.layoutManager = LinearLayoutManager(this)
        binding.rvBookings.adapter = adapter

        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                showUpcoming = tab.position == 0
                renderBookings()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        setupBottomNav()
        loadBookingsFromFirebase()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.bottomNav.selectedItemId = R.id.nav_bookings
            loadBookingsFromFirebase()
        }
    }

    private fun loadBookingsFromFirebase() {
        val user = FirebaseRepository.currentUser ?: return
        binding.tvEmptyBookings.text = "Loading bookings from Firestore..."
        binding.tvEmptyBookings.visibility = View.VISIBLE

        FirebaseRepository.readCustomerBookings(user.userId) { result ->
            result.onSuccess { list ->
                cachedBookings = list
                renderBookings()
            }.onFailure { err ->
                cachedBookings = emptyList()
                adapter.submitList(emptyList())
                binding.tvEmptyBookings.text = "Failed to load bookings:\n${err.message}"
                binding.tvEmptyBookings.visibility = View.VISIBLE
            }
        }
    }

    private fun renderBookings() {
        val filtered = if (showUpcoming) {
            cachedBookings.filter { it.status.occupiesSchedule }
        } else {
            cachedBookings.filter { it.status.isFinal }
        }
        adapter.submitList(filtered)
        binding.tvEmptyBookings.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.tvEmptyBookings.text = if (showUpcoming) {
            "No upcoming bookings yet.\nBrowse providers on Home to book a service."
        } else {
            "No past bookings yet."
        }
    }

    private fun setupBottomNav() {
        binding.bottomNav.selectedItemId = R.id.nav_bookings
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, ProviderListActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                    true
                }
                R.id.nav_bookings -> true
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
