package com.example.electroroutecyl

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.electroroutecyl.databinding.ActivityAuthBinding
import com.example.electroroutecyl.ui.auth.LoginFragment
import com.example.electroroutecyl.ui.auth.RegisterFragment

/**
 * Pantalla contenedora del flujo de inicio de sesión y registro.
 */
class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding

    /**
     * Inicializa la pantalla y prepara sus datos principales.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showLogin()
        }
    }

    /**
     * Carga el fragmento de inicio de sesión en el contenedor de autenticación.
     */
    fun showLogin() {
        supportFragmentManager.beginTransaction()
            .replace(binding.authFragmentContainer.id, LoginFragment())
            .commit()
    }

    /**
     * Carga el fragmento de registro en el contenedor de autenticación.
     */
    fun showRegister() {
        supportFragmentManager.beginTransaction()
            .replace(binding.authFragmentContainer.id, RegisterFragment())
            .commit()
    }
}
