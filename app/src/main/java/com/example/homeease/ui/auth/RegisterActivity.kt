package com.example.homeease.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityRegisterBinding
import com.example.homeease.model.UserRole
import com.example.homeease.ui.customer.ProviderListActivity
import com.example.homeease.ui.provider.ProviderDashboardActivity
import com.example.homeease.util.ValidationUtils

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private var selectedRole = UserRole.CUSTOMER

    private val categories = listOf("Cleaning", "Plumbing", "Electrical", "Aircon repair", "Carpentry", "Pest control")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, categories)
        binding.actCategory.setAdapter(categoryAdapter)
        binding.actCategory.setText(categories.first(), false)

        binding.btnBack.setOnClickListener { finish() }
        binding.tvBackToLogin.setOnClickListener { finish() }

        binding.toggleRole.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            selectedRole = if (checkedId == binding.btnRoleProvider.id) {
                UserRole.PROVIDER
            } else {
                UserRole.CUSTOMER
            }
            binding.layoutProviderFields.visibility =
                if (selectedRole == UserRole.PROVIDER) View.VISIBLE else View.GONE
        }

        binding.btnRegister.setOnClickListener { attemptRegister() }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnRegister.isEnabled = !loading
        binding.btnRegister.text = if (loading) "Creating account..." else "Create Account"
    }

    private fun attemptRegister() {
        binding.tilFullName.error = null
        binding.tilEmail.error = null
        binding.tilMobile.error = null
        binding.tilPassword.error = null
        binding.tilBusinessName.error = null
        binding.tilServiceArea.error = null
        binding.tvRegisterError.visibility = View.GONE

        val fullName = binding.etFullName.text?.toString().orEmpty()
        val email = binding.etEmail.text?.toString().orEmpty()
        val mobile = binding.etMobile.text?.toString().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        val nameErr = ValidationUtils.validateRequired(fullName, "Full name")
        val emailErr = ValidationUtils.validateEmail(email)
        val mobileErr = ValidationUtils.validateMobileNumber(mobile)
        val passErr = ValidationUtils.validatePassword(password)

        binding.tilFullName.error = nameErr
        binding.tilEmail.error = emailErr
        binding.tilMobile.error = mobileErr
        binding.tilPassword.error = passErr

        var hasError = nameErr != null || emailErr != null || mobileErr != null || passErr != null

        var businessName = ""
        var category = categories.first()
        var serviceArea = ""

        if (selectedRole == UserRole.PROVIDER) {
            businessName = binding.etBusinessName.text?.toString().orEmpty()
            category = binding.actCategory.text?.toString().orEmpty().ifBlank { categories.first() }
            serviceArea = binding.etServiceArea.text?.toString().orEmpty()

            val bizErr = ValidationUtils.validateRequired(businessName, "Business name")
            val areaErr = ValidationUtils.validateRequired(serviceArea, "Service area")
            binding.tilBusinessName.error = bizErr
            binding.tilServiceArea.error = areaErr
            if (bizErr != null || areaErr != null) hasError = true
        }

        if (hasError) return

        setLoading(true)
        FirebaseRepository.registerUser(
            fullName = fullName,
            email = email,
            mobileNumber = ValidationUtils.normalizeMobile(mobile),
            password = password,
            role = selectedRole,
            businessName = businessName,
            category = category,
            serviceArea = serviceArea
        ) { result ->
            setLoading(false)
            result.onSuccess { user ->
                Toast.makeText(
                    this,
                    "Saved to Firebase! Welcome, ${user.fullName}.",
                    Toast.LENGTH_SHORT
                ).show()
                val destination = if (user.role == UserRole.CUSTOMER) {
                    Intent(this, ProviderListActivity::class.java)
                } else {
                    Intent(this, ProviderDashboardActivity::class.java)
                }
                destination.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(destination)
                finish()
            }.onFailure { err ->
                binding.tvRegisterError.text = err.message ?: "Unable to register."
                binding.tvRegisterError.visibility = View.VISIBLE
            }
        }
    }
}
