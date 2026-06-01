package com.example.electroroutecyl.ui.splash

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.electroroutecyl.AuthActivity
import com.example.electroroutecyl.MainActivity
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.repository.AppPreloadRepository
import com.example.electroroutecyl.databinding.ActivitySplashBinding
import com.example.electroroutecyl.viewmodel.AuthState
import com.example.electroroutecyl.viewmodel.AuthViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pantalla inicial que valida sesión y precarga datos antes de entrar.
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val authViewModel: AuthViewModel by viewModels()

    private val preloadRepository = AppPreloadRepository()

    private var minimumTimeFinished = false
    private var pendingIntent: Intent? = null
    private var hasNavigated = false
    private var preloadStarted = false

    /**
     * Inicializa la pantalla y prepara sus datos principales.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        observeAuthState()
        startMinimumSplashTime()

        authViewModel.checkSession()
    }

    /**
     * Inicia el tiempo mínimo de visualización de la pantalla inicial.
     */
    private fun startMinimumSplashTime() {
        lifecycleScope.launch {
            delay(SPLASH_MINIMUM_TIME_MS)
            minimumTimeFinished = true
            navigateIfReady()
        }
    }

    /**
     * Observa el estado de autenticación y actualiza navegación y errores.
     */
    private fun observeAuthState() {
        authViewModel.authState.observe(this) { state ->
            when (state) {
                is AuthState.Authenticated -> {
                    startPreloadAndGoToMain()
                }

                is AuthState.Unauthenticated -> {
                    AppSessionCache.clear()
                    pendingIntent = Intent(this, AuthActivity::class.java)
                    navigateIfReady()
                }

                is AuthState.Loading -> {
                    // Se mantiene la pantalla de carga.
                }

                is AuthState.Error -> {
                    AppSessionCache.clear()
                    pendingIntent = Intent(this, AuthActivity::class.java)
                    navigateIfReady()
                }
            }
        }
    }

    /**
     * Precarga datos de sesión antes de abrir la pantalla principal.
     */
    private fun startPreloadAndGoToMain() {
        if (preloadStarted) return

        preloadStarted = true

        lifecycleScope.launch {
            withTimeoutOrNull(PRELOAD_MAX_TIME_MS) {
                preloadRepository.preload(applicationContext)
            }

            pendingIntent = Intent(this@SplashActivity, MainActivity::class.java)
            navigateIfReady()
        }
    }

    /**
     * Navega cuando terminan la espera mínima y la precarga necesaria.
     */
    private fun navigateIfReady() {
        val intent = pendingIntent ?: return

        if (!minimumTimeFinished || hasNavigated) {
            return
        }

        hasNavigated = true
        startActivity(intent)
        finish()
    }

    /**
     * Agrupa claves de argumentos y métodos de creación del fragmento.
     */
    companion object {
        private const val SPLASH_MINIMUM_TIME_MS = 1000L
        private const val PRELOAD_MAX_TIME_MS = 2500L
    }
}
