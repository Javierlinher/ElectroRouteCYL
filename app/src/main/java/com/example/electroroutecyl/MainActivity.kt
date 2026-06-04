package com.example.electroroutecyl

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.example.electroroutecyl.databinding.ActivityMainBinding
import com.example.electroroutecyl.ui.favorites.AddEditPlaceFragment
import com.example.electroroutecyl.ui.favorites.FavoritesFragment
import com.example.electroroutecyl.ui.home.HomeFragment
import com.example.electroroutecyl.ui.map.MapFragment
import com.example.electroroutecyl.ui.routes.RoutesFragment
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
    private var currentRootFragment: Fragment? = null

    private val rootFragments: List<Fragment>
        get() = listOf(
            homeFragment,
            vehiclesFragment,
            mapFragment,
            favoritesFragment,
            settingsFragment
        )

    /**
     * Inicializa la pantalla y prepara sus datos principales.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initializePlacesIfNeeded()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupBottomNavigation()
        setupBackStackRestore()

        if (savedInstanceState == null) {
            showRootFragment(homeFragment)
            binding.bottomNavigation.menu.findItem(R.id.menu_home).isChecked = true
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
     * Restaura la pestaña raíz visible al cerrar una pantalla secundaria.
     */
    private fun setupBackStackRestore() {
        supportFragmentManager.addOnBackStackChangedListener {
            if (supportFragmentManager.backStackEntryCount == 0) {
                currentRootFragment?.takeIf { it.isAdded && it.isHidden }?.let { fragment ->
                    supportFragmentManager.beginTransaction()
                        .show(fragment)
                        .setPrimaryNavigationFragment(fragment)
                        .commit()
                }
            }
        }
    }

    /**
     * Sustituye el contenido principal por el fragmento raíz indicado.
     */
    private fun showRootFragment(fragment: Fragment) {
        supportFragmentManager.popBackStack(
            null,
            FragmentManager.POP_BACK_STACK_INCLUSIVE
        )

        val transaction = supportFragmentManager.beginTransaction()

        rootFragments
            .filter { it.isAdded }
            .forEach { transaction.hide(it) }

        if (!fragment.isAdded) {
            transaction.add(binding.mainFragmentContainer.id, fragment)
        }

        transaction
            .show(fragment)
            .setPrimaryNavigationFragment(fragment)
            .commitNow()

        currentRootFragment = fragment
    }

    /**
     * Abre una pantalla secundaria conservando la pestaña raíz actual.
     */
    private fun openSecondaryFragment(fragment: Fragment) {
        val transaction = supportFragmentManager.beginTransaction()

        currentRootFragment?.takeIf { it.isAdded }?.let {
            transaction.hide(it)
        }

        transaction
            .add(binding.mainFragmentContainer.id, fragment)
            .addToBackStack(null)
            .commit()
    }

    /**
     * Abre el formulario para registrar un nuevo vehículo eléctrico.
     */
    fun openAddVehicle() {
        openSecondaryFragment(AddEditVehicleFragment.newInstance())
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
        if (hasActiveMapRoute()) {
            Toast.makeText(
                this,
                getString(R.string.vehicle_change_blocked_active_route),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        openSecondaryFragment(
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
        openSecondaryFragment(AddEditPlaceFragment.newInstance(null))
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
        openSecondaryFragment(
            AddEditPlaceFragment.newInstance(
                placeId = placeId,
                nombre = nombre,
                tipo = tipo,
                latitud = latitud,
                longitud = longitud,
                direccion = direccion
            )
        )
    }

    /**
     * Abre el listado completo de rutas guardadas.
     */
    fun openRoutesList() {
        openSecondaryFragment(RoutesFragment())
    }

    /**
     * Indica si el mapa conserva una ruta activa.
     */
    fun hasActiveMapRoute(): Boolean {
        return mapFragment.hasActiveRoute()
    }

    /**
     * Abre el mapa con un destino precargado para calcular la ruta.
     */
    fun openMapWithDestination(lat: Double, lng: Double, name: String) {
        if (mapFragment.hasActiveRoute()) {
            Toast.makeText(
                this,
                getString(R.string.route_cancel_before_new_destination),
                Toast.LENGTH_SHORT
            ).show()
            binding.bottomNavigation.selectedItemId = R.id.menu_map
            return
        }

        mapFragment.setExternalDestination(lat, lng, name)
        binding.bottomNavigation.selectedItemId = R.id.menu_map
    }

    /**
     * Abre el mapa con un origen manual precargado para calcular la ruta.
     */
    fun openMapWithOrigin(lat: Double, lng: Double, name: String) {
        if (mapFragment.hasActiveRoute()) {
            Toast.makeText(
                this,
                getString(R.string.route_cancel_before_new_destination),
                Toast.LENGTH_SHORT
            ).show()
            binding.bottomNavigation.selectedItemId = R.id.menu_map
            return
        }

        mapFragment.setExternalOrigin(lat, lng, name)
        binding.bottomNavigation.selectedItemId = R.id.menu_map
    }
}
