package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.RouteRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Prepara los datos mostrados en la pantalla inicial.
 */
class HomeViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val routeRepository = RouteRepository()

    private val _userName = MutableLiveData<String>()
    val userName: LiveData<String> = _userName

    private val _currentVehicle = MutableLiveData<Vehicle?>()
    val currentVehicle: LiveData<Vehicle?> = _currentVehicle

    private val _estimatedRangeText = MutableLiveData<String>()
    val estimatedRangeText: LiveData<String> = _estimatedRangeText

    private val _recentRoutes = MutableLiveData<List<RouteInfo>>()
    val recentRoutes: LiveData<List<RouteInfo>> = _recentRoutes

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    /**
     * Carga perfil, vehículo activo y rutas recientes para inicio.
     */
    fun loadHomeData() {
        loadCachedHomeData()
        loadUserProfile()
        loadCurrentVehicle()
        loadRecentRoutes()
    }

    /**
     * Rellena inicio con datos de sesión ya precargados.
     */
    private fun loadCachedHomeData() {
        val uid = auth.currentUser?.uid

        if (!AppSessionCache.hasDataForUser(uid)) {
            return
        }

        if (AppSessionCache.userName.isNotBlank()) {
            _userName.value = AppSessionCache.userName
        }

        val cachedCurrentVehicle = AppSessionCache.currentVehicle
            ?: AppSessionCache.userVehicles.firstOrNull {
                it.id == AppSessionCache.currentVehicleId
            }

        _currentVehicle.value = cachedCurrentVehicle

        if (cachedCurrentVehicle != null) {
            val estimatedRange = calculateEstimatedRange(
                batteryCapacityKwh = cachedCurrentVehicle.bateriaMaximaKwh,
                consumptionKwh100km = cachedCurrentVehicle.consumoMedioKwh100km
            )
            _estimatedRangeText.value = "$estimatedRange km"
        } else {
            _estimatedRangeText.value = ""
        }

        if (AppSessionCache.recentRoutes.isNotEmpty()) {
            _recentRoutes.value = AppSessionCache.recentRoutes
        }
    }

    /**
     * Carga el perfil del usuario para saludo y datos personales.
     */
    private fun loadUserProfile() {
        val user = auth.currentUser

        if (user == null) {
            _message.value = "No hay usuario autenticado."
            return
        }

        val uid = user.uid
        val firebaseName = user.displayName.orEmpty()
        val firebaseEmail = user.email.orEmpty()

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

                _userName.value = finalName

                AppSessionCache.userId = uid
                AppSessionCache.userName = finalName
                AppSessionCache.userEmail = finalEmail

                if (firestoreName.isBlank() || firestoreEmail.isBlank()) {
                    updateUserDocumentSilently(
                        uid = uid,
                        nombreVisible = finalName,
                        email = finalEmail
                    )
                }
            }
            .addOnFailureListener {
                val fallbackName = firebaseName.ifBlank {
                    firebaseEmail.substringBefore("@")
                }

                _userName.value = fallbackName

                AppSessionCache.userId = uid
                AppSessionCache.userName = fallbackName
                AppSessionCache.userEmail = firebaseEmail

                updateUserDocumentSilently(
                    uid = uid,
                    nombreVisible = fallbackName,
                    email = firebaseEmail
                )
            }
    }

    /**
     * Actualiza el documento de usuario sin mostrar mensajes en pantalla.
     */
    private fun updateUserDocumentSilently(
        uid: String,
        nombreVisible: String,
        email: String
    ) {
        if (uid.isBlank()) return

        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "nombreVisible" to nombreVisible,
            "email" to email
        )

        db.collection("users")
            .document(uid)
            .set(data, SetOptions.merge())
    }

    /**
     * Carga el vehículo activo para mostrar autonomía en inicio o ajustes.
     */
    private fun loadCurrentVehicle() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            _message.value = "No hay usuario autenticado."
            return
        }

        db.collection("users")
            .document(uid)
            .collection("settings")
            .document("preferences")
            .get()
            .addOnSuccessListener { preferencesDocument ->
                val currentVehicleId = preferencesDocument.getString("ultimoVehiculoSeleccionadoId")

                AppSessionCache.currentVehicleId = currentVehicleId

                if (currentVehicleId.isNullOrBlank()) {
                    _currentVehicle.value = null
                    _estimatedRangeText.value = ""
                    AppSessionCache.currentVehicle = null
                    return@addOnSuccessListener
                }

                db.collection("users")
                    .document(uid)
                    .collection("userVehicles")
                    .document(currentVehicleId)
                    .get()
                    .addOnSuccessListener { vehicleDocument ->
                        val vehicle = vehicleDocument.toObject(Vehicle::class.java)

                        _currentVehicle.value = vehicle
                        AppSessionCache.currentVehicle = vehicle

                        if (vehicle != null) {
                            val estimatedRange = calculateEstimatedRange(
                                batteryCapacityKwh = vehicle.bateriaMaximaKwh,
                                consumptionKwh100km = vehicle.consumoMedioKwh100km
                            )
                            _estimatedRangeText.value = "$estimatedRange km"
                        } else {
                            _estimatedRangeText.value = ""
                        }
                    }
                    .addOnFailureListener {
                        _message.value = it.message ?: "Error al cargar el vehículo actual."
                    }
            }
            .addOnFailureListener {
                _message.value = it.message ?: "Error al cargar preferencias."
            }
    }

    /**
     * Carga las rutas recientes del historial del usuario.
     */
    private fun loadRecentRoutes() {
        routeRepository.getSavedRoutes(
            limit = 3,
            onSuccess = {
                AppSessionCache.recentRoutes = it
                _recentRoutes.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Calcula la autonomía visible del vehículo activo.
     */
    private fun calculateEstimatedRange(
        batteryCapacityKwh: Double,
        consumptionKwh100km: Double
    ): Int {
        if (batteryCapacityKwh <= 0.0 || consumptionKwh100km <= 0.0) return 0
        return ((batteryCapacityKwh / consumptionKwh100km) * 100).toInt()
    }
}
