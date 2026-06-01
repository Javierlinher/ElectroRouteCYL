package com.example.electroroutecyl.data.repository

import android.content.Context
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.AppSettings
import com.example.electroroutecyl.data.model.CatalogVehicle
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.model.Vehicle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Precarga datos esenciales de usuario para acelerar la sesión inicial.
 */
class AppPreloadRepository {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val vehicleRepository = VehicleRepository()
    private val savedPlaceRepository = SavedPlaceRepository()
    private val routeRepository = RouteRepository()
    private val mapRepository = MapRepository()

    /**
     * Carga en caché perfil, ajustes, vehículos, favoritos, rutas y cargadores.
     */
    suspend fun preload(context: Context) {
        val user = auth.currentUser

        if (user == null) {
            AppSessionCache.clear()
            return
        }

        val uid = user.uid

        AppSessionCache.clear()
        AppSessionCache.userId = uid

        preloadUserProfile(uid)
        preloadSettings(uid)
        preloadUserVehicles()
        preloadCatalogVehicles(context)
        preloadSavedPlaces()
        preloadRecentRoutes()
        preloadChargingStations(context)

        val selectedVehicleId = AppSessionCache.currentVehicleId
        AppSessionCache.currentVehicle = if (!selectedVehicleId.isNullOrBlank()) {
            AppSessionCache.userVehicles.firstOrNull { it.id == selectedVehicleId }
        } else {
            null
        }

        AppSessionCache.isPreloaded = true
    }

    /**
     * Precarga el perfil del usuario autenticado desde Firestore.
     */
    private suspend fun preloadUserProfile(uid: String) {
        val firebaseUser = auth.currentUser ?: return

        val firebaseName = firebaseUser.displayName.orEmpty()
        val firebaseEmail = firebaseUser.email.orEmpty()

        val profile = suspendCancellableCoroutine<Pair<String, String>> { continuation ->
            db.collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener { document ->
                    val firestoreName = document.getString("nombreVisible").orEmpty()
                    val firestoreEmail = document.getString("email").orEmpty()

                    val finalName = firestoreName.ifBlank {
                        firebaseName.ifBlank {
                            firebaseEmail.substringBefore("@")
                        }
                    }

                    val finalEmail = firestoreEmail.ifBlank {
                        firebaseEmail
                    }

                    if (continuation.isActive) {
                        continuation.resume(finalName to finalEmail)
                    }

                    if (firestoreName.isBlank() || firestoreEmail.isBlank()) {
                        val data = hashMapOf<String, Any>(
                            "uid" to uid,
                            "nombreVisible" to finalName,
                            "email" to finalEmail
                        )

                        db.collection("users")
                            .document(uid)
                            .set(data, SetOptions.merge())
                    }
                }
                .addOnFailureListener {
                    val fallbackName = firebaseName.ifBlank {
                        firebaseEmail.substringBefore("@")
                    }

                    if (continuation.isActive) {
                        continuation.resume(fallbackName to firebaseEmail)
                    }
                }
        }

        AppSessionCache.userName = profile.first
        AppSessionCache.userEmail = profile.second
    }

    /**
     * Precarga las preferencias de la aplicación del usuario.
     */
    private suspend fun preloadSettings(uid: String) {
        val settings = suspendCancellableCoroutine<AppSettings> { continuation ->
            db.collection("users")
                .document(uid)
                .collection("settings")
                .document("preferences")
                .get()
                .addOnSuccessListener { document ->
                    val appSettings = document.toObject(AppSettings::class.java) ?: AppSettings()

                    if (continuation.isActive) {
                        continuation.resume(appSettings)
                    }
                }
                .addOnFailureListener {
                    if (continuation.isActive) {
                        continuation.resume(AppSettings())
                    }
                }
        }

        AppSessionCache.appSettings = settings
        AppSessionCache.currentVehicleId = settings.ultimoVehiculoSeleccionadoId.ifBlank { null }
    }

    /**
     * Precarga los vehículos asociados al usuario actual.
     */
    private suspend fun preloadUserVehicles() {
        val vehicles = suspendRepositoryCall<List<Vehicle>> { onSuccess, onError ->
            vehicleRepository.getUserVehicles(
                onSuccess = onSuccess,
                onError = onError
            )
        }.orEmpty()

        AppSessionCache.userVehicles = vehicles
    }

    /**
     * Precarga el catálogo local de vehículos eléctricos.
     */
    private suspend fun preloadCatalogVehicles(context: Context) {
        val catalog = suspendRepositoryCall<List<CatalogVehicle>> { onSuccess, onError ->
            vehicleRepository.getCatalogVehicles(
                context = context,
                onSuccess = onSuccess,
                onError = onError
            )
        }.orEmpty()

        AppSessionCache.catalogVehicles = catalog
    }

    /**
     * Precarga los lugares favoritos del usuario.
     */
    private suspend fun preloadSavedPlaces() {
        val places = suspendRepositoryCall<List<SavedPlace>> { onSuccess, onError ->
            savedPlaceRepository.getSavedPlaces(
                onSuccess = onSuccess,
                onError = onError
            )
        }.orEmpty()

        AppSessionCache.savedPlaces = places
    }

    /**
     * Precarga el historial reciente de rutas del usuario.
     */
    private suspend fun preloadRecentRoutes() {
        val routes = suspendRepositoryCall<List<RouteInfo>> { onSuccess, onError ->
            routeRepository.getSavedRoutes(
                limit = 3,
                onSuccess = onSuccess,
                onError = onError
            )
        }.orEmpty()

        AppSessionCache.recentRoutes = routes
    }

    /**
     * Precarga las estaciones de carga disponibles para el mapa.
     */
    private suspend fun preloadChargingStations(context: Context) {
        val stations = suspendRepositoryCall<List<ChargingStation>> { onSuccess, onError ->
            mapRepository.getChargingStations(
                context = context,
                onSuccess = onSuccess,
                onError = onError
            )
        }.orEmpty()

        AppSessionCache.chargingStations = stations
    }

    /**
     * Convierte callbacks de repositorio en una llamada suspendida segura.
     */
    private suspend fun <T> suspendRepositoryCall(
        call: (
            onSuccess: (T) -> Unit,
            onError: (String) -> Unit
        ) -> Unit
    ): T? {
        return suspendCancellableCoroutine { continuation ->
            call(
                { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                },
                {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            )
        }
    }
}
