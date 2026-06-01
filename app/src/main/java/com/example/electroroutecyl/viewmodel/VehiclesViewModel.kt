package com.example.electroroutecyl.viewmodel

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.CatalogVehicle
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.VehicleRepository
import com.google.firebase.auth.FirebaseAuth

/**
 * Gestiona catálogo, vehículos propios y vehículo seleccionado.
 */
class VehiclesViewModel : ViewModel() {

    private val repository = VehicleRepository()
    private val auth = FirebaseAuth.getInstance()

    private val _vehicles = MutableLiveData<List<Vehicle>>()
    val vehicles: LiveData<List<Vehicle>> = _vehicles

    private val _catalogVehicles = MutableLiveData<List<CatalogVehicle>>()
    val catalogVehicles: LiveData<List<CatalogVehicle>> = _catalogVehicles

    private val _currentVehicleId = MutableLiveData<String?>()
    val currentVehicleId: LiveData<String?> = _currentVehicleId

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message

    /**
     * Carga los datos necesarios para mostrar la pantalla actual.
     */
    fun loadData(context: Context) {
        loadCachedData()
        loadVehicles()
        loadCurrentVehicleId()
        loadCatalogVehicles(context)
    }

    /**
     * Rellena vehículos y catálogo con los datos ya precargados en sesión.
     */
    private fun loadCachedData() {
        val uid = auth.currentUser?.uid

        if (!AppSessionCache.hasDataForUser(uid)) {
            return
        }

        if (AppSessionCache.userVehicles.isNotEmpty()) {
            _vehicles.value = AppSessionCache.userVehicles
        }

        if (AppSessionCache.catalogVehicles.isNotEmpty()) {
            _catalogVehicles.value = AppSessionCache.catalogVehicles
        }

        _currentVehicleId.value = AppSessionCache.currentVehicleId
    }

    /**
     * Carga el catálogo de vehículos eléctricos disponible para alta.
     */
    private fun loadCatalogVehicles(context: Context) {
        repository.getCatalogVehicles(
            context = context,
            onSuccess = {
                AppSessionCache.catalogVehicles = it
                _catalogVehicles.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Carga los vehículos eléctricos guardados por el usuario.
     */
    private fun loadVehicles() {
        repository.getUserVehicles(
            onSuccess = {
                AppSessionCache.userVehicles = it
                updateCachedCurrentVehicle()
                _vehicles.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Carga el identificador del vehículo activo del usuario.
     */
    private fun loadCurrentVehicleId() {
        repository.getCurrentVehicleId(
            onSuccess = {
                AppSessionCache.currentVehicleId = it
                updateCachedCurrentVehicle()
                _currentVehicleId.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Sincroniza en caché el vehículo activo tras cambios de lista.
     */
    private fun updateCachedCurrentVehicle() {
        AppSessionCache.currentVehicle = AppSessionCache.userVehicles.firstOrNull {
            it.id == AppSessionCache.currentVehicleId
        }
    }

    /**
     * Añade un vehículo manual y refresca la lista del usuario.
     */
    fun addVehicle(vehicle: Vehicle, context: Context) {
        repository.addVehicle(
            vehicle = vehicle,
            onSuccess = {
                _message.value = "Vehículo guardado correctamente."
                loadData(context)
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Añade al usuario un vehículo seleccionado desde el catálogo.
     */
    fun addVehicleFromCatalog(catalogVehicle: CatalogVehicle, context: Context) {
        repository.addVehicleFromCatalog(
            catalogVehicle = catalogVehicle,
            onSuccess = {
                _message.value = "Vehículo añadido desde catálogo."
                loadData(context)
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Guarda cambios de un vehículo y refresca datos dependientes.
     */
    fun updateVehicle(vehicle: Vehicle, context: Context) {
        repository.updateVehicle(
            vehicle = vehicle,
            onSuccess = {
                _message.value = "Vehículo actualizado correctamente."
                loadData(context)
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Elimina un vehículo y recarga la selección activa.
     */
    fun deleteVehicle(vehicleId: String, context: Context) {
        repository.deleteVehicle(
            vehicleId = vehicleId,
            onSuccess = {
                _message.value = "Vehículo eliminado correctamente."
                loadData(context)
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Marca un vehículo como activo para cálculos de ruta.
     */
    fun selectVehicle(vehicleId: String) {
        repository.setCurrentVehicle(
            vehicleId = vehicleId,
            onSuccess = {
                AppSessionCache.currentVehicleId = vehicleId
                AppSessionCache.currentVehicle = AppSessionCache.userVehicles.firstOrNull {
                    it.id == vehicleId
                }

                _message.value = "Vehículo actual seleccionado."
                loadCurrentVehicleId()
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Limpia el mensaje temporal mostrado por el ViewModel.
     */
    fun clearMessage() {
        _message.value = null
    }
}
