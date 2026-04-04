package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.ChargingStation
import com.google.firebase.firestore.FirebaseFirestore

class MapRepository {

    private val db = FirebaseFirestore.getInstance()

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
}