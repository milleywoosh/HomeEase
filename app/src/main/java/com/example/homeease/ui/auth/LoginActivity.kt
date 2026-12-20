package com.example.homeease.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.example.homeease.data.SampleData
import com.example.homeease.databinding.ActivityLoginBinding
import com.example.homeease.model.UserRole
import com.example.homeease.ui.customer.ProviderListActivity
import com.example.homeease.ui.provider.ProviderDashboardActivity
import com.example.homeease.util.ValidationUtils

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SampleData.ensureSeeded()

        // Skip login if already signed in during this session
        SampleData.currentUser?.let {
            routeForRole(it.role)
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnDemoCustomer.setOnClickListener {
            binding.etEmail.setText("maria@homeease.ph")
            binding.etPassword.setText("123456")
            clearErrors()
        }

        binding.btnDemoProvider.setOnClickListener {
            binding.etEmail.setText("cleanpro@homeease.ph")
            binding.etPassword.setText("123456")
            clearErrors()
        }

        binding.btnLogin.setOnClickListener {
            attemptLogin()
        }

        binding.tvGoRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun clearErrors() {
        binding.tilEmail.error = null
        binding.tilPassword.error = null
        binding.tvLoginError.visibility = View.GONE
    }

    private fun attemptLogin() {
        clearErrors()
        val email = binding.etEmail.text?.toString().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        val emailError = ValidationUtils.validateEmail(email)
        val passwordError = ValidationUtils.validatePassword(password)

        binding.tilEmail.error = emailError
        binding.tilPassword.error = passwordError
        if (emailError != null || passwordError != null) return

        val user = SampleData.login(email, password)
        if (user == null) {
            binding.tvLoginError.text = "Invalid email or password. Try a demo account below."
            binding.tvLoginError.visibility = View.VISIBLE
            return
        }

        routeForRole(user.role)
    }

    private fun routeForRole(role: UserRole) {
        val destination = if (role == UserRole.CUSTOMER) {
            Intent(this, ProviderListActivity::class.java)
        } else {
            Intent(this, ProviderDashboardActivity::class.java)
        }
        destination.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(destination)
        finish()
    }
}
