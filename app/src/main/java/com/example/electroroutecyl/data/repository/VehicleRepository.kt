package com.example.electroroutecyl.data.repository

import android.content.Context
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.CatalogVehicle
import com.example.electroroutecyl.data.model.Vehicle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Repositorio que administra vehículos propios y catálogo de modelos.
 */
class VehicleRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val localDataSource = CatalogVehicleLocalDataSource()

    /**
     * Obtiene el identificador del usuario autenticado para vehículos.
     */
    private fun getUserId(): String? {
        return auth.currentUser?.uid
    }

    /**
     * Consulta los vehículos eléctricos guardados por el usuario.
     */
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
                val vehicles = result.documents
                    .mapNotNull { it.toObject(Vehicle::class.java) }
                    .sortedBy { it.nombreVisible.lowercase() }

                AppSessionCache.userId = uid
                AppSessionCache.userVehicles = vehicles
                AppSessionCache.currentVehicle = vehicles.firstOrNull {
                    it.id == AppSessionCache.currentVehicleId
                }

                onSuccess(vehicles)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al obtener vehículos.")
            }
    }

    /**
     * Obtiene el catálogo de vehículos desde Firestore o respaldo local.
     */
    fun getCatalogVehicles(
        context: Context,
        onSuccess: (List<CatalogVehicle>) -> Unit,
        onError: (String) -> Unit
    ) {
        db.collection("catalogVehicles")
            .get()
            .addOnSuccessListener { result ->
                if (result.isEmpty) {
                    seedCatalogVehiclesFromLocal(
                        context = context,
                        onSuccess = { seededVehicles ->
                            AppSessionCache.catalogVehicles = seededVehicles
                            onSuccess(seededVehicles)
                        },
                        onError = { seedError ->
                            tryLocalFallback(context, onSuccess, seedError, onError)
                        }
                    )
                } else {
                    val vehicles = result.documents
                        .mapNotNull { it.toObject(CatalogVehicle::class.java) }
                        .sortedBy { it.nombre.lowercase() }

                    AppSessionCache.catalogVehicles = vehicles
                    onSuccess(vehicles)
                }
            }
            .addOnFailureListener { firestoreError ->
                tryLocalFallback(
                    context = context,
                    onSuccess = onSuccess,
                    firestoreErrorMessage = firestoreError.message ?: "Error al leer Firestore.",
                    onError = onError
                )
            }
    }

    /**
     * Carga el catálogo local cuando Firestore no contiene vehículos.
     */
    private fun tryLocalFallback(
        context: Context,
        onSuccess: (List<CatalogVehicle>) -> Unit,
        firestoreErrorMessage: String,
        onError: (String) -> Unit
    ) {
        try {
            val localVehicles = localDataSource.loadCatalogVehicles(context)
            if (localVehicles.isEmpty()) {
                onError(firestoreErrorMessage)
            } else {
                AppSessionCache.catalogVehicles = localVehicles
                onSuccess(localVehicles)
            }
        } catch (e: Exception) {
            onError(e.message ?: firestoreErrorMessage)
        }
    }

    /**
     * Inserta en Firestore el catálogo de vehículos leído desde assets.
     */
    private fun seedCatalogVehiclesFromLocal(
        context: Context,
        onSuccess: (List<CatalogVehicle>) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val localVehicles = localDataSource.loadCatalogVehicles(context)

            if (localVehicles.isEmpty()) {
                onError("El catálogo local está vacío.")
                return
            }

            val batch = db.batch()

            localVehicles.forEach { vehicle ->
                val docRef = db.collection("catalogVehicles").document(vehicle.id)
                batch.set(docRef, vehicle, SetOptions.merge())
            }

            batch.commit()
                .addOnSuccessListener {
                    AppSessionCache.catalogVehicles = localVehicles
                    onSuccess(localVehicles)
                }
                .addOnFailureListener {
                    onError(it.message ?: "Error al sembrar el catálogo en Firestore.")
                }

        } catch (e: Exception) {
            onError(e.message ?: "Error leyendo el catálogo local.")
        }
    }

    /**
     * Guarda un vehículo introducido manualmente por el usuario.
     */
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
            .addOnSuccessListener {
                AppSessionCache.userVehicles =
                    (AppSessionCache.userVehicles + vehicleToSave)
                        .sortedBy { it.nombreVisible.lowercase() }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al guardar vehículo.")
            }
    }

    /**
     * Crea un vehículo del usuario a partir de un modelo de catálogo.
     */
    fun addVehicleFromCatalog(
        catalogVehicle: CatalogVehicle,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val vehicle = Vehicle(
            id = "",
            nombreVisible = catalogVehicle.nombre,
            marca = catalogVehicle.marca,
            modelo = catalogVehicle.modelo,
            bateriaMaximaKwh = estimateBatteryFromCatalog(
                autonomiaKm = catalogVehicle.autonomiaElectricaKm,
                consumoKwh100km = catalogVehicle.consumoElectricoKwh100km
            ),
            consumoMedioKwh100km = catalogVehicle.consumoElectricoKwh100km,
            esPersonalizado = false,
            catalogVehicleId = catalogVehicle.id
        )

        addVehicle(
            vehicle = vehicle,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    /**
     * Estima capacidad de batería usando autonomía y consumo del catálogo.
     */
    private fun estimateBatteryFromCatalog(
        autonomiaKm: Int,
        consumoKwh100km: Double
    ): Double {
        if (autonomiaKm <= 0 || consumoKwh100km <= 0.0) return 0.0
        return (autonomiaKm * consumoKwh100km) / 100.0
    }

    /**
     * Actualiza los datos de un vehículo guardado por el usuario.
     */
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
            .addOnSuccessListener {
                AppSessionCache.userVehicles = AppSessionCache.userVehicles
                    .map { if (it.id == vehicle.id) vehicle else it }
                    .sortedBy { it.nombreVisible.lowercase() }

                if (AppSessionCache.currentVehicleId == vehicle.id) {
                    AppSessionCache.currentVehicle = vehicle
                }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al actualizar vehículo.")
            }
    }

    /**
     * Elimina un vehículo y ajusta el vehículo activo si era necesario.
     */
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
            .addOnSuccessListener {
                AppSessionCache.userVehicles =
                    AppSessionCache.userVehicles.filterNot { it.id == vehicleId }

                if (AppSessionCache.currentVehicleId == vehicleId) {
                    AppSessionCache.currentVehicle = null
                }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al eliminar vehículo.")
            }
    }

    /**
     * Consulta el identificador del vehículo activo del usuario.
     */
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

                AppSessionCache.currentVehicleId = vehicleId
                AppSessionCache.currentVehicle = AppSessionCache.userVehicles.firstOrNull {
                    it.id == vehicleId
                }

                onSuccess(vehicleId)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al obtener el vehículo actual.")
            }
    }

    /**
     * Marca un vehículo como activo para rutas y cálculos de autonomía.
     */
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
            .addOnSuccessListener {
                AppSessionCache.currentVehicleId = vehicleId
                AppSessionCache.currentVehicle = AppSessionCache.userVehicles.firstOrNull {
                    it.id == vehicleId
                }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al seleccionar vehículo.")
            }
    }
}
