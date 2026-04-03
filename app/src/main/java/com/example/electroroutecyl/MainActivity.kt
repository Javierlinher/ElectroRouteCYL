package com.example.electroroutecyl

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.electroroutecyl.databinding.ActivityMainBinding
import com.example.electroroutecyl.ui.favorites.FavoritesFragment
import com.example.electroroutecyl.ui.home.HomeFragment
import com.example.electroroutecyl.ui.map.MapFragment
import com.example.electroroutecyl.ui.settings.SettingsFragment
import com.example.electroroutecyl.ui.vehicles.VehiclesFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val homeFragment = HomeFragment()
    private val vehiclesFragment = VehiclesFragment()
    private val mapFragment = MapFragment()
    private val favoritesFragment = FavoritesFragment()
    private val settingsFragment = SettingsFragment()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupBottomNavigation()

        if (savedInstanceState == null) {
            binding.bottomNavigation.selectedItemId = R.id.menu_home
            showFragment(homeFragment)
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.menu_home -> {
                    showFragment(homeFragment)
                    true
                }

                R.id.menu_vehicles -> {
                    showFragment(vehiclesFragment)
                    true
                }

                R.id.menu_map -> {
                    showFragment(mapFragment)
                    true
                }

                R.id.menu_favorites -> {
                    showFragment(favoritesFragment)
                    true
                }

                R.id.menu_settings -> {
                    showFragment(settingsFragment)
                    true
                }

                else -> false
            }
        }
    }

    private fun showFragment(fragment: androidx.fragment.app.Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(binding.mainFragmentContainer.id, fragment)
            .commit()
    }
}