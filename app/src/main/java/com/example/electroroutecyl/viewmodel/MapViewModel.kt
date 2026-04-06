package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.*
import com.example.electroroutecyl.data.repository.MapRepository
import com.example.electroroutecyl.data.repository.RouteRepository
import com.example.electroroutecyl.data.repository.WeatherRepository
import com.example.electroroutecyl.utils.ConsumptionUtils

class MapViewModel : ViewModel() {

    private val mapRepository = MapRepository()
    private val routeRepository = RouteRepository()
    private val weatherRepository = WeatherRepository()

    private val _chargingStations = MutableLiveData<List<ChargingStation>>()
    val chargingStations: LiveData<List<ChargingStation>> = _chargingStations

    private val _routePolyline = MutableLiveData<String>()
    val routePolyline: LiveData<String> = _routePolyline

    private val _routeCalculation = MutableLiveData<RouteCalculation>()
    val routeCalculation: LiveData<RouteCalculation> = _routeCalculation

    private val _currentVehicle = MutableLiveData<Vehicle?>()
    val currentVehicle: LiveData<Vehicle?> = _currentVehicle

    private val _lastRouteData = MutableLiveData<RouteInfo>()
    val lastRouteData: LiveData<RouteInfo> = _lastRouteData

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    fun loadInitialData() {
        loadChargingStations()
        loadCurrentVehicle()
    }

    private fun loadChargingStations() {
        mapRepository.getChargingStations(
            onSuccess = { _chargingStations.value = it },
            onError = { _message.value = it }
        )
    }

    private fun loadCurrentVehicle() {
        mapRepository.getCurrentVehicle(
            onSuccess = { _currentVehicle.value = it },
            onError = { _message.value = it }
        )
    }

    fun calculateRouteWithConditions(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String,
        batteryPercent: Int,
        routeType: RouteType
    ) {
        val vehicle = _currentVehicle.value

        if (vehicle == null) {
            _message.value = "No hay vehículo seleccionado"
            return
        }

        routeRepository.getRoute(
            originLat,
            originLng,
            destLat,
            destLng,
            apiKey,
            onSuccess = { polyline, distanceKm, durationMin ->

                _routePolyline.postValue(polyline)

                weatherRepository.getTemperature(
                    originLat,
                    originLng,
                    onSuccess = { tempOrigin ->

                        weatherRepository.getTemperature(
                            destLat,
                            destLng,
                            onSuccess = { tempDest ->

                                val avgTemp = ConsumptionUtils.getAverageTemperature(tempOrigin, tempDest)

                                val tempAdjusted =
                                    ConsumptionUtils.applyTemperatureFactor(
                                        vehicle.consumoMedioKwh100km,
                                        avgTemp
                                    )

                                val finalConsumption =
                                    ConsumptionUtils.applyRouteTypeFactor(
                                        tempAdjusted,
                                        routeType
                                    )

                                val availableEnergy =
                                    ConsumptionUtils.calculateAvailableEnergy(
                                        vehicle.bateriaMaximaKwh,
                                        batteryPercent
                                    )

                                val range =
                                    ConsumptionUtils.calculateRange(
                                        availableEnergy,
                                        finalConsumption
                                    )

                                val routeConsumption =
                                    ConsumptionUtils.calculateRouteConsumption(
                                        distanceKm,
                                        finalConsumption
                                    )

                                val arrivalBattery =
                                    ConsumptionUtils.calculateArrivalBatteryPercent(
                                        vehicle.bateriaMaximaKwh,
                                        availableEnergy,
                                        routeConsumption
                                    )

                                _routeCalculation.postValue(
                                    RouteCalculation(
                                        distanceKm = distanceKm,
                                        durationMin = durationMin,
                                        originTemperature = tempOrigin,
                                        destinationTemperature = tempDest,
                                        averageTemperature = avgTemp,
                                        adjustedConsumption = finalConsumption,
                                        estimatedRangeKm = range,
                                        estimatedArrivalBatteryPercent = arrivalBattery
                                    )
                                )

                                // 🔥 GUARDADO PREPARADO
                                _lastRouteData.postValue(
                                    RouteInfo(
                                        origenNombre = "Ubicación actual",
                                        origenLatitud = originLat,
                                        origenLongitud = originLng,
                                        destinoNombre = "Destino",
                                        destinoLatitud = destLat,
                                        destinoLongitud = destLng,
                                        distanciaKm = distanceKm,
                                        duracionMin = durationMin,
                                        vehicleId = vehicle.id
                                    )
                                )

                            },
                            onError = { _message.postValue(it) }
                        )
                    },
                    onError = { _message.postValue(it) }
                )
            },
            onError = { _message.postValue(it) }
        )
    }

    fun saveCurrentRoute() {
        val route = _lastRouteData.value ?: return

        routeRepository.saveRoute(
            route,
            onSuccess = {
                _message.postValue("Ruta guardada correctamente")
            },
            onError = {
                _message.postValue(it)
            }
        )
    }
}