package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.Vehicle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class VehicleRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun getUserId(): String? {
        return auth.currentUser?.uid
    }

    fun getUserVehicles(
        onSuccess: (List<Vehicle>) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("userVehicles")
            .get()
            .addOnSuccessListener { result ->
                val vehicles = result.documents.mapNotNull { it.toObject(Vehicle::class.java) }
                onSuccess(vehicles)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al obtener vehículos.")
            }
    }

    fun addVehicle(
        vehicle: Vehicle,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        val docRef = db.collection("users")
            .document(uid)
            .collection("userVehicles")
            .document()

        val vehicleToSave = vehicle.copy(id = docRef.id)

        docRef.set(vehicleToSave)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al guardar vehículo.")
            }
    }

    fun updateVehicle(
        vehicle: Vehicle,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        if (vehicle.id.isBlank()) {
            onError("El vehículo no tiene id válido.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("userVehicles")
            .document(vehicle.id)
            .set(vehicle)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al actualizar vehículo.")
            }
    }

    fun deleteVehicle(
        vehicleId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("userVehicles")
            .document(vehicleId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al eliminar vehículo.")
            }
    }

    fun getCurrentVehicleId(
        onSuccess: (String?) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("settings")
            .document("preferences")
            .get()
            .addOnSuccessListener { document ->
                val vehicleId = document.getString("ultimoVehiculoSeleccionadoId")
                onSuccess(vehicleId)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al obtener el vehículo actual.")
            }
    }

    fun setCurrentVehicle(
        vehicleId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        val data = mapOf(
            "ultimoVehiculoSeleccionadoId" to vehicleId
        )

        db.collection("users")
            .document(uid)
            .collection("settings")
            .document("preferences")
            .set(data, SetOptions.merge())
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al seleccionar vehículo.")
            }
    }
}