package com.example.electroroutecyl

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.example.electroroutecyl.databinding.ActivityMainBinding
import com.example.electroroutecyl.ui.favorites.AddEditPlaceFragment
import com.example.electroroutecyl.ui.favorites.FavoritesFragment
import com.example.electroroutecyl.ui.home.HomeFragment
import com.example.electroroutecyl.ui.map.MapFragment
import com.example.electroroutecyl.ui.settings.SettingsFragment
import com.example.electroroutecyl.ui.vehicles.AddEditVehicleFragment
import com.example.electroroutecyl.ui.vehicles.VehiclesFragment
import com.google.android.libraries.places.api.Places


/**
 * Pantalla principal que coordina la navegación inferior de ElectroRoute CYL.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val homeFragment = HomeFragment()
    private val vehiclesFragment = VehiclesFragment()
    private val mapFragment = MapFragment()
    private val favoritesFragment = FavoritesFragment()
    private val settingsFragment = SettingsFragment()

    /**
     * Inicializa la pantalla y prepara sus datos principales.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initializePlacesIfNeeded()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupBottomNavigation()

        if (savedInstanceState == null) {
            binding.bottomNavigation.selectedItemId = R.id.menu_home
            showRootFragment(homeFragment)
        }
    }

    /**
     * Inicializa Google Places si existe una clave configurada para el mapa.
     */
    private fun initializePlacesIfNeeded() {
        if (!Places.isInitialized()) {
            val apiKey = BuildConfig.PLACES_API_KEY
            if (apiKey.isNotBlank() && apiKey != "DEFAULT_API_KEY") {
                Places.initializeWithNewPlacesApiEnabled(applicationContext, apiKey)
            }
        }
    }

    /**
     * Configura la navegación inferior entre inicio, mapa, rutas, vehículos y ajustes.
     */
    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.menu_home -> {
                    showRootFragment(homeFragment)
                    true
                }

                R.id.menu_vehicles -> {
                    showRootFragment(vehiclesFragment)
                    true
                }

                R.id.menu_map -> {
                    showRootFragment(mapFragment)
                    true
                }

                R.id.menu_favorites -> {
                    showRootFragment(favoritesFragment)
                    true
                }

                R.id.menu_settings -> {
                    showRootFragment(settingsFragment)
                    true
                }

                else -> false
            }
        }
    }

    /**
     * Sustituye el contenido principal por el fragmento raíz indicado.
     */
    private fun showRootFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(binding.mainFragmentContainer.id, fragment)
            .commit()
    }

    /**
     * Abre el formulario para registrar un nuevo vehículo eléctrico.
     */
    fun openAddVehicle() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.mainFragmentContainer, AddEditVehicleFragment.newInstance())
            .addToBackStack(null)
            .commit()
    }

    /**
     * Abre el formulario con los datos del vehículo seleccionado para editarlo.
     */
    fun openEditVehicle(
        vehicleId: String,
        nombreVisible: String,
        marca: String,
        modelo: String,
        bateriaMaximaKwh: Double,
        consumoMedioKwh100km: Double,
        conectorCarga: String,
        potenciaCargaKw: Double
    ) {
        supportFragmentManager.beginTransaction()
            .replace(
                R.id.mainFragmentContainer,
                AddEditVehicleFragment.newInstance(
                    vehicleId = vehicleId,
                    nombreVisible = nombreVisible,
                    marca = marca,
                    modelo = modelo,
                    bateriaMaximaKwh = bateriaMaximaKwh,
                    consumoMedioKwh100km = consumoMedioKwh100km,
                    conectorCarga = conectorCarga,
                    potenciaCargaKw = potenciaCargaKw
                )
            )
            .addToBackStack(null)
            .commit()
    }

    /**
     * Selecciona la pestaña de vehículos desde otros flujos de la aplicación.
     */
    fun openVehiclesTab() {
        binding.bottomNavigation.selectedItemId = R.id.menu_vehicles
    }

    /**
     * Abre el formulario para guardar un nuevo lugar favorito.
     */
    fun openAddPlace() {
        supportFragmentManager.beginTransaction()
            .replace(binding.mainFragmentContainer.id, AddEditPlaceFragment.newInstance(null))
            .addToBackStack(null)
            .commit()
    }

    /**
     * Abre el formulario con los datos del lugar favorito seleccionado.
     */
    fun openEditPlace(
        placeId: String,
        nombre: String,
        tipo: String,
        latitud: Double,
        longitud: Double,
        direccion: String
    ) {
        supportFragmentManager.beginTransaction()
            .replace(
                binding.mainFragmentContainer.id,
                AddEditPlaceFragment.newInstance(
                    placeId = placeId,
                    nombre = nombre,
                    tipo = tipo,
                    latitud = latitud,
                    longitud = longitud,
                    direccion = direccion
                )
            )
            .addToBackStack(null)
            .commit()
    }

    /**
     * Abre el mapa con un destino precargado para calcular la ruta.
     */
    fun openMapWithDestination(lat: Double, lng: Double, name: String) {
        binding.bottomNavigation.selectedItemId = R.id.menu_map

        supportFragmentManager.beginTransaction()
            .replace(
                binding.mainFragmentContainer.id,
                com.example.electroroutecyl.ui.map.MapFragment.newInstance(
                    lat = lat,
                    lng = lng,
                    name = name
                )
            )
            .commit()
    }
}
