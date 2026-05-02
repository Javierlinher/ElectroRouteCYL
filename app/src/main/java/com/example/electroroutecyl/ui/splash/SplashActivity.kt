package com.example.electroroutecyl.ui.splash

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.electroroutecyl.AuthActivity
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.databinding.ActivitySplashBinding
import com.example.electroroutecyl.viewmodel.AuthState
import com.example.electroroutecyl.viewmodel.AuthViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val authViewModel: AuthViewModel by viewModels()

    private var minimumTimeFinished = false
    private var pendingIntent: Intent? = null
    private var hasNavigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        observeAuthState()
        startMinimumSplashTime()

        authViewModel.checkSession()
    }

    private fun startMinimumSplashTime() {
        lifecycleScope.launch {
            delay(SPLASH_MINIMUM_TIME_MS)
            minimumTimeFinished = true
            navigateIfReady()
        }
    }

    private fun observeAuthState() {
        authViewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.Authenticated -> {
                    pendingIntent = Intent(this, MainActivity::class.java)
                    navigateIfReady()
                }

                is AuthState.Unauthenticated -> {
                    pendingIntent = Intent(this, AuthActivity::class.java)
                    navigateIfReady()
                }

                is AuthState.Loading -> {
                    // No hacemos nada. Se mantiene la pantalla de carga.
                }

                is AuthState.Error -> {
                    pendingIntent = Intent(this, AuthActivity::class.java)
                    navigateIfReady()
                }
            }
        }
    }

    private fun navigateIfReady() {
        val intent = pendingIntent ?: return

        if (!minimumTimeFinished || hasNavigated) {
            return
        }

        hasNavigated = true
        startActivity(intent)
        finish()
    }

    companion object {
        private const val SPLASH_MINIMUM_TIME_MS = 1000L
    }
}