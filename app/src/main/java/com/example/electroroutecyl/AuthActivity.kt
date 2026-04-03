package com.example.electroroutecyl

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.electroroutecyl.databinding.ActivityAuthBinding
import com.example.electroroutecyl.ui.auth.LoginFragment
import com.example.electroroutecyl.ui.auth.RegisterFragment

class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            showLogin()
        }
    }

    fun showLogin() {
        supportFragmentManager.beginTransaction()
            .replace(binding.authFragmentContainer.id, LoginFragment())
            .commit()
    }

    fun showRegister() {
        supportFragmentManager.beginTransaction()
            .replace(binding.authFragmentContainer.id, RegisterFragment())
            .commit()
    }
}