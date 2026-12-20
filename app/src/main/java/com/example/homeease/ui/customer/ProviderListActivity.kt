package com.example.homeease.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homeease.R
import com.example.homeease.adapter.ProviderAdapter
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityProviderListBinding
import com.example.homeease.model.ProviderProfile
import com.example.homeease.ui.auth.LoginActivity
import com.example.homeease.ui.shared.ProfileActivity
import com.example.homeease.util.IntentExtras
import com.google.firebase.firestore.ListenerRegistration

class ProviderListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProviderListBinding
    private lateinit var adapter: ProviderAdapter
    private var selectedCategory = "All"

    private var providersListener: ListenerRegistration? = null
    private var allProviders: List<ProviderProfile> = emptyList()
    private val startingPrices: MutableMap<String, Double> = mutableMapOf()
    private val serviceNamesByProvider: MutableMap<String, List<String>> = mutableMapOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val user = FirebaseRepository.currentUser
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
    }

    override fun onStart() {
        super.onStart()
        if (::binding.isInitialized && FirebaseRepository.currentUser != null) {
            startListeningProviders()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.bottomNav.selectedItemId = R.id.nav_home
            val user = FirebaseRepository.currentUser
            if (user != null) {
                binding.tvGreeting.text = "Hi, ${user.fullName.substringBefore(" ")}"
            }
        }
    }

    override fun onStop() {
        super.onStop()
        providersListener?.remove()
        providersListener = null
    }

    private fun startListeningProviders() {
        providersListener?.remove()
        binding.progressProviders.visibility = View.VISIBLE
        binding.tvEmptyProviders.visibility = View.GONE

        providersListener = FirebaseRepository.listenActiveProviders { result ->
            binding.progressProviders.visibility = View.GONE
            result.onSuccess { list ->
                allProviders = list
                startingPrices.clear()
                serviceNamesByProvider.clear()
                applyFilter()

                for (provider in list) {
                    FirebaseRepository.readServices(provider.providerId, activeOnly = true) { svcResult ->
                        svcResult.onSuccess { services ->
                            startingPrices[provider.providerId] = services.minOfOrNull { it.price } ?: 0.0
                            serviceNamesByProvider[provider.providerId] = services.map { it.name }
                            applyFilter()
                        }
                    }
                }
            }.onFailure { err ->
                allProviders = emptyList()
                applyFilter()
                binding.tvEmptyProviders.text = "Failed to load providers:\n${err.message}"
                binding.tvEmptyProviders.visibility = View.VISIBLE
            }
        }
    }

    private fun applyFilter() {
        val query = binding.etSearch.text?.toString().orEmpty().trim()
        val filtered = allProviders.filter { provider ->
            val matchesCategory = selectedCategory == "All" ||
                provider.category.contains(selectedCategory, ignoreCase = true)
            val svcNames = serviceNamesByProvider[provider.providerId].orEmpty()
            val matchesQuery = query.isEmpty() ||
                provider.businessName.contains(query, ignoreCase = true) ||
                provider.category.contains(query, ignoreCase = true) ||
                provider.serviceArea.contains(query, ignoreCase = true) ||
                svcNames.any { it.contains(query, ignoreCase = true) }
            matchesCategory && matchesQuery
        }
        adapter.submitList(filtered, startingPrices.toMap())
        if (filtered.isEmpty()) {
            binding.tvEmptyProviders.text = if (allProviders.isEmpty()) {
                "No providers registered yet.\nLog out and create a Service Provider account to add one!"
            } else {
                "No providers match your search."
            }
            binding.tvEmptyProviders.visibility = View.VISIBLE
        } else {
            binding.tvEmptyProviders.visibility = View.GONE
        }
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
