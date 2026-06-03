package com.example.electroroutecyl.data.repository

import android.content.Context
import android.util.Log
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
        Log.d(ROUTE_LOG_TAG, "Loading charging stations for route planning from Firestore.")
        db.collection("chargingStations")
            .get()
            .addOnSuccessListener { result ->
                if (result.isEmpty) {
                    Log.w(
                        ROUTE_LOG_TAG,
                        "Charging stations Firestore collection is empty. Seeding from local assets."
                    )
                    seedChargingStationsFromLocal(
                        context = context,
                        onSuccess = { seededStations ->
                            AppSessionCache.chargingStations = seededStations
                            Log.d(
                                ROUTE_LOG_TAG,
                                "Charging stations seeded from local assets. count=${seededStations.size}"
                            )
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
                    Log.d(
                        ROUTE_LOG_TAG,
                        "Charging stations loaded from Firestore. count=${stations.size}"
                    )
                    onSuccess(stations)
                }
            }
            .addOnFailureListener { firestoreError ->
                Log.e(
                    ROUTE_LOG_TAG,
                    "Charging stations Firestore load failed: ${firestoreError.message ?: "unknown error"}. Trying local fallback.",
                    firestoreError
                )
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
                Log.e(
                    ROUTE_LOG_TAG,
                    "Charging stations local fallback failed: local catalog is empty. firestoreError=$firestoreErrorMessage"
                )
                onError(firestoreErrorMessage)
            } else {
                AppSessionCache.chargingStations = localStations
                Log.d(
                    ROUTE_LOG_TAG,
                    "Charging stations loaded from local fallback. count=${localStations.size}, firestoreError=$firestoreErrorMessage"
                )
                onSuccess(localStations)
            }
        } catch (e: Exception) {
            Log.e(
                ROUTE_LOG_TAG,
                "Charging stations local fallback failed with exception: ${e.message ?: "unknown error"}. firestoreError=$firestoreErrorMessage",
                e
            )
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
                Log.e(ROUTE_LOG_TAG, "Charging stations seed failed: local catalog is empty.")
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
                    Log.d(
                        ROUTE_LOG_TAG,
                        "Charging stations seed committed to Firestore. count=${localStations.size}"
                    )
                    onSuccess(localStations)
                }
                .addOnFailureListener {
                    Log.e(
                        ROUTE_LOG_TAG,
                        "Charging stations seed commit failed: ${it.message ?: "unknown error"}",
                        it
                    )
                    onError(it.message ?: "Error al sembrar estaciones en Firestore.")
                }

        } catch (e: Exception) {
            Log.e(
                ROUTE_LOG_TAG,
                "Charging stations seed failed while reading local catalog: ${e.message ?: "unknown error"}",
                e
            )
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
            Log.e(ROUTE_LOG_TAG, "Current vehicle load failed: auth.currentUser is null.")
            onError("No hay usuario autenticado.")
            return
        }

        Log.d(ROUTE_LOG_TAG, "Loading current vehicle for route calculation. uid=$uid")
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
                    Log.e(
                        ROUTE_LOG_TAG,
                        "Current vehicle load finished with no selected vehicle. uid=$uid, ultimoVehiculoSeleccionadoId is blank."
                    )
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
                        Log.d(
                            ROUTE_LOG_TAG,
                            "Current vehicle loaded. uid=$uid, vehicleId=$currentVehicleId, vehicleIsNull=${vehicle == null}, connector=${vehicle?.conectorCarga}, batteryKwh=${vehicle?.bateriaMaximaKwh}"
                        )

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

    companion object {
        private const val ROUTE_LOG_TAG = "RouteDebug"
    }
}
