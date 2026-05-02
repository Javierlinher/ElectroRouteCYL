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

    fun loadData(context: Context) {
        loadCachedData()
        loadVehicles()
        loadCurrentVehicleId()
        loadCatalogVehicles(context)
    }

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

    private fun updateCachedCurrentVehicle() {
        AppSessionCache.currentVehicle = AppSessionCache.userVehicles.firstOrNull {
            it.id == AppSessionCache.currentVehicleId
        }
    }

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

    fun clearMessage() {
        _message.value = null
    }
}