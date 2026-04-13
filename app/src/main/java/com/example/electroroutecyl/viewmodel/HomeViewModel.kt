package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.RouteRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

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

    fun loadHomeData() {
        loadUserProfile()
        loadCurrentVehicle()
        loadRecentRoutes()
    }

    private fun loadUserProfile() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            _message.value = "No hay usuario autenticado."
            return
        }

        db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->
                val nombreVisible = document.getString("nombreVisible").orEmpty()
                _userName.value = nombreVisible
            }
            .addOnFailureListener {
                _message.value = it.message ?: "Error al cargar el usuario."
            }
    }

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

                if (currentVehicleId.isNullOrBlank()) {
                    _currentVehicle.value = null
                    _estimatedRangeText.value = ""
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

    private fun loadRecentRoutes() {
        routeRepository.getSavedRoutes(
            limit = 3,
            onSuccess = {
                _recentRoutes.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    private fun calculateEstimatedRange(
        batteryCapacityKwh: Double,
        consumptionKwh100km: Double
    ): Int {
        if (batteryCapacityKwh <= 0.0 || consumptionKwh100km <= 0.0) return 0
        return ((batteryCapacityKwh / consumptionKwh100km) * 100).toInt()
    }
}