package com.example.electroroutecyl.ui.splash

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.electroroutecyl.AuthActivity
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.databinding.ActivitySplashBinding
import com.example.electroroutecyl.viewmodel.AuthState
import com.example.electroroutecyl.viewmodel.AuthViewModel

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val authViewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        observeAuthState()
        authViewModel.checkSession()
    }

    private fun observeAuthState() {
        authViewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.Authenticated -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }

                is AuthState.Unauthenticated -> {
                    startActivity(Intent(this, AuthActivity::class.java))
                    finish()
                }

                is AuthState.Loading -> {
                }

                is AuthState.Error -> {
                    startActivity(Intent(this, AuthActivity::class.java))
                    finish()
                }
            }
        }
    }
}