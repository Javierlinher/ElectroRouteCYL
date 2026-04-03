package com.example.electroroutecyl

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.electroroutecyl.databinding.ActivityMainBinding
import com.example.electroroutecyl.ui.home.HomeFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(binding.mainFragmentContainer.id, HomeFragment())
                .commit()
        }
    }
}