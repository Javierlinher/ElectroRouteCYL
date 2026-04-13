package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.AppSettings
import com.example.electroroutecyl.data.model.Vehicle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class SettingsRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun getUserId(): String? {
        return auth.currentUser?.uid
    }

    fun getUserProfile(
        onSuccess: (String, String) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .get()
            .addOnSuccessListener { document ->
                val nombreVisible = document.getString("nombreVisible").orEmpty()
                val email = document.getString("email").orEmpty()
                onSuccess(nombreVisible, email)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar el perfil.")
            }
    }

    fun getSettings(
        onSuccess: (AppSettings) -> Unit,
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
                val settings = document.toObject(AppSettings::class.java) ?: AppSettings()
                onSuccess(settings)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar ajustes.")
            }
    }

    fun saveSettings(
        settings: AppSettings,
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
            .collection("settings")
            .document("preferences")
            .set(settings, SetOptions.merge())
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al guardar ajustes.")
            }
    }

    fun getCurrentVehicle(
        onSuccess: (Vehicle?) -> Unit,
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
            .addOnSuccessListener { preferencesDocument ->
                val currentVehicleId =
                    preferencesDocument.getString("ultimoVehiculoSeleccionadoId").orEmpty()

                if (currentVehicleId.isBlank()) {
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
                onError(it.message ?: "Error al cargar ajustes.")
            }
    }

    fun logout() {
        auth.signOut()
    }
}