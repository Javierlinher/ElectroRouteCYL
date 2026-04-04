package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.repository.MapRepository

class MapViewModel : ViewModel() {

    private val repository = MapRepository()

    private val _chargingStations = MutableLiveData<List<ChargingStation>>()
    val chargingStations: LiveData<List<ChargingStation>> = _chargingStations

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    fun loadChargingStations() {
        repository.getChargingStations(
            onSuccess = {
                _chargingStations.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }
}