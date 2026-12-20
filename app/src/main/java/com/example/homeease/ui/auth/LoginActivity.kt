package com.example.homeease.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.example.homeease.data.FirebaseRepository
import com.example.homeease.databinding.ActivityLoginBinding
import com.example.homeease.model.UserRole
import com.example.homeease.ui.customer.ProviderListActivity
import com.example.homeease.ui.provider.ProviderDashboardActivity
import com.example.homeease.util.ValidationUtils

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Auto-route if already signed in with Firebase Auth
        val existingUid = FirebaseRepository.currentUid()
        if (existingUid != null) {
            val cached = FirebaseRepository.currentUser
            if (cached != null) {
                routeForRole(cached.role)
                return
            }
            setLoading(true)
            FirebaseRepository.fetchUserProfile(existingUid) { result ->
                setLoading(false)
                result.onSuccess { user ->
                    routeForRole(user.role)
                }.onFailure {
                    FirebaseRepository.logout()
                }
            }
        }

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

    private fun setLoading(loading: Boolean) {
        binding.btnLogin.isEnabled = !loading
        binding.btnLogin.text = if (loading) "Signing in..." else "Log In"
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

        setLoading(true)
        FirebaseRepository.loginUser(email, password) { result ->
            setLoading(false)
            result.onSuccess { user ->
                routeForRole(user.role)
            }.onFailure { err ->
                binding.tvLoginError.text = err.message
                    ?: "Invalid email or password. If this is a new account, tap Create Account."
                binding.tvLoginError.visibility = View.VISIBLE
            }
        }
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
