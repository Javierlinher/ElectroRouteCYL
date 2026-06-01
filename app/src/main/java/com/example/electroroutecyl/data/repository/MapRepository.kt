package com.example.electroroutecyl.data.repository

import android.content.Context
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.Vehicle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Repositorio que proporciona estaciones y vehículo activo al mapa.
 */
class MapRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val localDataSource = ChargingStationLocalDataSource()

    /**
     * Obtiene estaciones de carga desde Firestore o usa el respaldo local.
     */
    fun getChargingStations(
        context: Context,
        onSuccess: (List<ChargingStation>) -> Unit,
        onError: (String) -> Unit
    ) {
        db.collection("chargingStations")
            .get()
            .addOnSuccessListener { result ->
                if (result.isEmpty) {
                    seedChargingStationsFromLocal(
                        context = context,
                        onSuccess = { seededStations ->
                            AppSessionCache.chargingStations = seededStations
                            onSuccess(seededStations)
                        },
                        onError = { seedError ->
                            tryLocalFallback(context, onSuccess, seedError, onError)
                        }
                    )
                } else {
                    val stations = result.documents
                        .mapNotNull { it.toObject(ChargingStation::class.java) }
                        .sortedBy { it.nombre.lowercase() }

                    AppSessionCache.chargingStations = stations
                    onSuccess(stations)
                }
            }
            .addOnFailureListener { firestoreError ->
                tryLocalFallback(
                    context = context,
                    onSuccess = onSuccess,
                    firestoreErrorMessage = firestoreError.message ?: "Error al leer puntos de carga.",
                    onError = onError
                )
            }
    }

    /**
     * Carga estaciones locales si Firestore no devuelve datos válidos.
     */
    private fun tryLocalFallback(
        context: Context,
        onSuccess: (List<ChargingStation>) -> Unit,
        firestoreErrorMessage: String,
        onError: (String) -> Unit
    ) {
        try {
            val localStations = localDataSource.loadChargingStations(context)
            if (localStations.isEmpty()) {
                onError(firestoreErrorMessage)
            } else {
                AppSessionCache.chargingStations = localStations
                onSuccess(localStations)
            }
        } catch (e: Exception) {
            onError(e.message ?: firestoreErrorMessage)
        }
    }

    /**
     * Inserta en Firestore las estaciones cargadas desde assets locales.
     */
    private fun seedChargingStationsFromLocal(
        context: Context,
        onSuccess: (List<ChargingStation>) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val localStations = localDataSource.loadChargingStations(context)

            if (localStations.isEmpty()) {
                onError("El catálogo local de estaciones está vacío.")
                return
            }

            val batch = db.batch()

            localStations.forEach { station ->
                val docRef = db.collection("chargingStations").document(station.id)
                batch.set(docRef, station, SetOptions.merge())
            }

            batch.commit()
                .addOnSuccessListener {
                    AppSessionCache.chargingStations = localStations
                    onSuccess(localStations)
                }
                .addOnFailureListener {
                    onError(it.message ?: "Error al sembrar estaciones en Firestore.")
                }

        } catch (e: Exception) {
            onError(e.message ?: "Error leyendo charging_stations.json")
        }
    }

    /**
     * Obtiene el vehículo activo del usuario para calcular rutas.
     */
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

                AppSessionCache.currentVehicleId = currentVehicleId

                if (currentVehicleId.isNullOrBlank()) {
                    AppSessionCache.currentVehicle = null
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

                        AppSessionCache.currentVehicle = vehicle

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
