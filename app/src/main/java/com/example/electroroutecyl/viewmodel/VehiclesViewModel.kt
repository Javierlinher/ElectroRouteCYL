package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.VehicleRepository

class VehiclesViewModel : ViewModel() {

    private val repository = VehicleRepository()

    private val _vehicles = MutableLiveData<List<Vehicle>>()
    val vehicles: LiveData<List<Vehicle>> = _vehicles

    private val _currentVehicleId = MutableLiveData<String?>()
    val currentVehicleId: LiveData<String?> = _currentVehicleId

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    fun loadData() {
        loadVehicles()
        loadCurrentVehicleId()
    }

    private fun loadVehicles() {
        repository.getUserVehicles(
            onSuccess = {
                _vehicles.value = it.sortedBy { vehicle -> vehicle.nombreVisible.lowercase() }
            },
            onError = {
                _message.value = it
            }
        )
    }

    private fun loadCurrentVehicleId() {
        repository.getCurrentVehicleId(
            onSuccess = {
                _currentVehicleId.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    fun addVehicle(vehicle: Vehicle) {
        repository.addVehicle(
            vehicle = vehicle,
            onSuccess = {
                _message.value = "Vehículo guardado correctamente."
                loadData()
            },
            onError = {
                _message.value = it
            }
        )
    }

    fun updateVehicle(vehicle: Vehicle) {
        repository.updateVehicle(
            vehicle = vehicle,
            onSuccess = {
                _message.value = "Vehículo actualizado correctamente."
                loadData()
            },
            onError = {
                _message.value = it
            }
        )
    }

    fun deleteVehicle(vehicleId: String) {
        repository.deleteVehicle(
            vehicleId = vehicleId,
            onSuccess = {
                _message.value = "Vehículo eliminado correctamente."
                loadData()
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
                _message.value = "Vehículo actual seleccionado."
                loadCurrentVehicleId()
            },
            onError = {
                _message.value = it
            }
        )
    }
}