package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.repository.MapRepository
import com.example.electroroutecyl.data.repository.RouteRepository

class MapViewModel : ViewModel() {

    private val mapRepository = MapRepository()
    private val routeRepository = RouteRepository()

    private val _chargingStations = MutableLiveData<List<ChargingStation>>()
    val chargingStations: LiveData<List<ChargingStation>> = _chargingStations

    private val _routePolyline = MutableLiveData<String>()
    val routePolyline: LiveData<String> = _routePolyline

    // Ahora pasamos datos crudos (sin hardcode)
    private val _routeInfo = MutableLiveData<Pair<Double, Int>>()
    val routeInfo: LiveData<Pair<Double, Int>> = _routeInfo

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    fun loadChargingStations() {
        mapRepository.getChargingStations(
            onSuccess = { _chargingStations.value = it },
            onError = { _message.value = it }
        )
    }

    fun calculateRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String
    ) {
        routeRepository.getRoute(
            originLat,
            originLng,
            destLat,
            destLng,
            apiKey,
            onSuccess = { polyline, distanceKm, durationMin ->
                _routePolyline.postValue(polyline)
                _routeInfo.postValue(Pair(distanceKm, durationMin))
            },
            onError = {
                _message.postValue(it)
            }
        )
    }
}