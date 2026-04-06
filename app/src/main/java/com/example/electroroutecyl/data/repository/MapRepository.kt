package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.Vehicle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MapRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun getChargingStations(
        onSuccess: (List<ChargingStation>) -> Unit,
        onError: (String) -> Unit
    ) {
        db.collection("chargingStations")
            .get()
            .addOnSuccessListener { result ->
                val stations = result.documents.mapNotNull { document ->
                    document.toObject(ChargingStation::class.java)
                }
                onSuccess(stations)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar puntos de carga.")
            }
    }

    fun getCurrentVehicle(
        onSuccess: (Vehicle?) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            onError("No hay usuario autenticado.")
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
                    onSuccess(null)
                    return@addOnSuccessListener
                }

                db.collection("users")
                    .document(uid)
                    .collection("userVehicles")
                    .document(currentVehicleId)
                    .get()
                    .addOnSuccessListener { vehicleDocument ->
                        val vehicle = vehicleDocument.toObject(Vehicle::class.java)
                        onSuccess(vehicle)
                    }
                    .addOnFailureListener {
                        onError(it.message ?: "Error al cargar el vehículo actual.")
                    }
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar las preferencias.")
            }
    }
}