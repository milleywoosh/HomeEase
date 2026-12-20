package com.example.homeease.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.R
import com.example.homeease.adapter.ProviderAdapter
import com.example.homeease.data.SampleData
import com.example.homeease.databinding.ActivityProviderListBinding
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.shared.ProfileActivity
import com.example.homeease.util.IntentExtras

class ProviderListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProviderListBinding
    private lateinit var adapter: ProviderAdapter
    private var selectedCategory = "All"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = SampleData.currentUser
        if (user == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding = ActivityProviderListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val firstName = user.fullName.substringBefore(" ")
        binding.tvGreeting.text = "Hi, $firstName"

        adapter = ProviderAdapter(emptyList()) { provider ->
            val intent = Intent(this, ProviderDetailsActivity::class.java).apply {
                putExtra(IntentExtras.EXTRA_PROVIDER_ID, provider.providerId)
                putExtra(IntentExtras.EXTRA_PROVIDER_PROFILE, provider)
            }
            startActivity(intent)
        }

        binding.rvProviders.layoutManager = LinearLayoutManager(this)
        binding.rvProviders.adapter = adapter

        binding.etSearch.doAfterTextChanged { applyFilter() }

        binding.chipGroupCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedCategory = when (checkedIds.firstOrNull()) {
                R.id.chipCleaning -> "Cleaning"
                R.id.chipPlumbing -> "Plumbing"
                R.id.chipElectrical -> "Electrical"
                R.id.chipAircon -> "Aircon"
                else -> "All"
            }
            applyFilter()
        }

        setupBottomNav()
        applyFilter()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.bottomNav.selectedItemId = R.id.nav_home
            applyFilter()
        }
    }

    private fun applyFilter() {
        val query = binding.etSearch.text?.toString().orEmpty().trim()
        val filtered = SampleData.getActiveProviders().filter { provider ->
            val matchesCategory = selectedCategory == "All" ||
                provider.category.contains(selectedCategory, ignoreCase = true)
            val matchesQuery = query.isEmpty() ||
                provider.businessName.contains(query, ignoreCase = true) ||
                provider.category.contains(query, ignoreCase = true) ||
                provider.serviceArea.contains(query, ignoreCase = true) ||
                SampleData.getServicesForProvider(provider.providerId).any {
                    it.name.contains(query, ignoreCase = true)
                }
            matchesCategory && matchesQuery
        }
        adapter.submitList(filtered)
        binding.tvEmptyProviders.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun setupBottomNav() {
        binding.bottomNav.selectedItemId = R.id.nav_home
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_bookings -> {
                    startActivity(Intent(this, MyBookingsActivity::class.java).apply {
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
