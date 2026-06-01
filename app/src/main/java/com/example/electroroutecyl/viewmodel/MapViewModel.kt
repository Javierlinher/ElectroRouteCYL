package com.example.electroroutecyl.viewmodel

import android.content.Context
import android.location.Location
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.ChargeStopPlan
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.InsufficientBatteryInfo
import com.example.electroroutecyl.data.model.RouteApiResult
import com.example.electroroutecyl.data.model.RouteCalculation
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.model.RouteResultMode
import com.example.electroroutecyl.data.model.RouteType
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.MapRepository
import com.example.electroroutecyl.data.repository.RouteRepository
import com.example.electroroutecyl.data.repository.SavedPlaceRepository
import com.example.electroroutecyl.data.repository.WeatherRepository
import com.example.electroroutecyl.utils.ChargingStationSelector
import com.example.electroroutecyl.utils.ConsumptionUtils
import com.google.android.gms.maps.model.LatLng
import com.google.firebase.auth.FirebaseAuth
import com.google.maps.android.PolyUtil
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.max

/**
 * Coordina datos, cálculo de rutas y mensajes usados por el mapa.
 */
class MapViewModel : ViewModel() {

    private val mapRepository = MapRepository()
    private val routeRepository = RouteRepository()
    private val weatherRepository = WeatherRepository()
    private val savedPlaceRepository = SavedPlaceRepository()
    private val auth = FirebaseAuth.getInstance()

    private val _chargingStations = MutableLiveData<List<ChargingStation>>()
    val chargingStations: LiveData<List<ChargingStation>> = _chargingStations

    private val _routePolyline = MutableLiveData<String>()
    val routePolyline: LiveData<String> = _routePolyline

    private val _routeCalculation = MutableLiveData<RouteCalculation>()
    val routeCalculation: LiveData<RouteCalculation> = _routeCalculation

    private val _currentVehicle = MutableLiveData<Vehicle?>()
    val currentVehicle: LiveData<Vehicle?> = _currentVehicle

    private val _currentLocationTemperature = MutableLiveData<Double?>()
    val currentLocationTemperature: LiveData<Double?> = _currentLocationTemperature

    private val _lastRouteData = MutableLiveData<RouteInfo>()
    val lastRouteData: LiveData<RouteInfo> = _lastRouteData

    private val _insufficientBatteryInfo = MutableLiveData<InsufficientBatteryInfo>()
    val insufficientBatteryInfo: LiveData<InsufficientBatteryInfo> = _insufficientBatteryInfo

    private val _message = MutableLiveData<MapUserMessage>()
    val message: LiveData<MapUserMessage> = _message

    private val _routePlanningFailed = MutableLiveData<RoutePlanningFailure>()
    val routePlanningFailed: LiveData<RoutePlanningFailure> = _routePlanningFailed

    private var pendingRouteContext: PendingRouteContext? = null
    private var savedPlacesLoadedForNameResolution = false

    /**
     * Carga vehículo, estaciones y favoritos necesarios para el mapa.
     */
    fun loadInitialData(context: Context) {
        loadCachedInitialData()
        loadChargingStations(context)
        loadCurrentVehicle()
        loadSavedPlacesForNameResolution()
    }

    /**
     * Rellena el mapa con datos ya disponibles en caché de sesión.
     */
    private fun loadCachedInitialData() {
        val uid = auth.currentUser?.uid

        if (!AppSessionCache.hasDataForUser(uid)) {
            return
        }

        if (AppSessionCache.chargingStations.isNotEmpty()) {
            _chargingStations.value = AppSessionCache.chargingStations
        }

        val cachedVehicle = AppSessionCache.currentVehicle
            ?: AppSessionCache.userVehicles.firstOrNull {
                it.id == AppSessionCache.currentVehicleId
            }

        _currentVehicle.value = cachedVehicle
    }

    /**
     * Consulta la temperatura de la ubicación actual del mapa.
     */
    fun loadCurrentLocationTemperature(lat: Double, lng: Double) {
        _currentLocationTemperature.postValue(null)

        weatherRepository.getTemperature(
            lat = lat,
            lon = lng,
            onSuccess = { temperature ->
                _currentLocationTemperature.postValue(temperature)
            },
            onError = {
                _currentLocationTemperature.postValue(null)
            }
        )
    }

    /**
     * Carga estaciones de carga para mostrarlas en el mapa.
     */
    private fun loadChargingStations(context: Context) {
        mapRepository.getChargingStations(
            context = context,
            onSuccess = {
                AppSessionCache.chargingStations = it
                _chargingStations.value = it
            },
            onError = {
                _message.value = MapUserMessage(MapUserMessageType.CHARGING_STATIONS_LOAD_ERROR)
            }
        )
    }

    /**
     * Carga el vehículo activo para mostrar autonomía en inicio o ajustes.
     */
    private fun loadCurrentVehicle() {
        mapRepository.getCurrentVehicle(
            onSuccess = {
                AppSessionCache.currentVehicle = it
                _currentVehicle.value = it
            },
            onError = {
                _message.value = MapUserMessage(MapUserMessageType.CURRENT_VEHICLE_LOAD_ERROR)
            }
        )
    }

    /**
     * Carga favoritos para resolver nombres de origen y destino.
     */
    private fun loadSavedPlacesForNameResolution() {
        if (AppSessionCache.savedPlaces.isNotEmpty()) {
            savedPlacesLoadedForNameResolution = true
            return
        }

        savedPlaceRepository.getSavedPlaces(
            onSuccess = {
                savedPlacesLoadedForNameResolution = true
            },
            onError = {
                savedPlacesLoadedForNameResolution = true
            }
        )
    }

    /**
     * Calcula una ruta considerando batería, temperatura y tipo de conducción.
     */
    fun calculateRouteWithConditions(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String,
        batteryPercent: Int,
        routeType: RouteType,
        destinationName: String,
        originFallbackName: String,
        destinationFallbackName: String
    ) {
        val vehicle = _currentVehicle.value

        if (vehicle == null) {
            _message.value = MapUserMessage(MapUserMessageType.NO_VEHICLE_SELECTED)
            return
        }

        viewModelScope.launch {
            try {
                val directRoute = routeRepository.fetchRoute(
                    originLat = originLat,
                    originLng = originLng,
                    destLat = destLat,
                    destLng = destLng,
                    apiKey = apiKey
                )

                val originTemperatureResult = getTemperatureOrNeutralSuspend(originLat, originLng)
                val destinationTemperatureResult = getTemperatureOrNeutralSuspend(destLat, destLng)

                val tempOrigin = originTemperatureResult.temperature
                val tempDest = destinationTemperatureResult.temperature
                val avgTemp = ConsumptionUtils.getAverageTemperature(tempOrigin, tempDest)

                val usedNeutralTemperature =
                    originTemperatureResult.usedNeutralValue ||
                            destinationTemperatureResult.usedNeutralValue

                if (usedNeutralTemperature) {
                    _message.value = MapUserMessage(MapUserMessageType.NEUTRAL_TEMPERATURE_USED)
                }

                val adjustedConsumption = ConsumptionUtils.calculateAdjustedConsumption(
                    baseConsumption = vehicle.consumoMedioKwh100km,
                    averageTemperature = avgTemp,
                    routeType = routeType
                )

                val availableEnergy = ConsumptionUtils.calculateAvailableEnergy(
                    batteryCapacityKwh = vehicle.bateriaMaximaKwh,
                    batteryPercent = batteryPercent
                )

                val estimatedRange = ConsumptionUtils.calculateRange(
                    availableEnergyKwh = availableEnergy,
                    adjustedConsumptionKwh100km = adjustedConsumption
                )

                val routeConsumption = ConsumptionUtils.calculateRouteConsumption(
                    distanceKm = directRoute.distanceKm,
                    adjustedConsumptionKwh100km = adjustedConsumption
                )

                val arrivalBattery = ConsumptionUtils.calculateArrivalBatteryPercent(
                    batteryCapacityKwh = vehicle.bateriaMaximaKwh,
                    availableEnergyKwh = availableEnergy,
                    routeConsumptionKwh = routeConsumption
                )

                val reserve = ConsumptionUtils.getReserveBatteryPercent(avgTemp)

                val routeMode = if (arrivalBattery >= reserve) {
                    RouteResultMode.DIRECT
                } else {
                    RouteResultMode.DIRECT_LOW_BATTERY
                }

                _routePolyline.value = directRoute.encodedPolyline

                val calculation = RouteCalculation(
                    distanceKm = directRoute.distanceKm,
                    durationMin = directRoute.durationMin,
                    originTemperature = tempOrigin,
                    destinationTemperature = tempDest,
                    averageTemperature = avgTemp,
                    adjustedConsumption = adjustedConsumption,
                    estimatedRangeKm = estimatedRange,
                    estimatedArrivalBatteryPercent = arrivalBattery,
                    reserveBatteryPercent = reserve,
                    routeResultMode = routeMode
                )

                _routeCalculation.value = calculation

                val resolvedOriginName = resolveRoutePointName(
                    lat = originLat,
                    lng = originLng,
                    preferredName = "",
                    fallbackName = originFallbackName
                )

                val resolvedDestinationName = resolveRoutePointName(
                    lat = destLat,
                    lng = destLng,
                    preferredName = destinationName,
                    fallbackName = destinationFallbackName
                )

                _lastRouteData.value = buildRouteInfo(
                    originName = resolvedOriginName,
                    originLat = originLat,
                    originLng = originLng,
                    destinationName = resolvedDestinationName,
                    destinationLat = destLat,
                    destinationLng = destLng,
                    routeDistanceKm = directRoute.distanceKm,
                    routeDurationMin = directRoute.durationMin,
                    vehicle = vehicle,
                    initialBatteryPercent = batteryPercent,
                    routeType = routeType,
                    calculation = calculation
                )

                pendingRouteContext = PendingRouteContext(
                    origin = LatLng(originLat, originLng),
                    destination = LatLng(destLat, destLng),
                    destinationName = resolvedDestinationName,
                    originFallbackName = originFallbackName,
                    destinationFallbackName = destinationFallbackName,
                    apiKey = apiKey,
                    batteryPercent = batteryPercent,
                    routeType = routeType,
                    vehicle = vehicle,
                    directRoute = directRoute,
                    originTemperature = tempOrigin,
                    destinationTemperature = tempDest,
                    averageTemperature = avgTemp,
                    adjustedConsumption = adjustedConsumption,
                    estimatedRangeKm = estimatedRange,
                    arrivalBatteryPercent = arrivalBattery,
                    reserveBatteryPercent = reserve
                )

                if (arrivalBattery < reserve) {
                    _insufficientBatteryInfo.value = InsufficientBatteryInfo(
                        estimatedArrivalBatteryPercent = arrivalBattery,
                        reserveBatteryPercent = reserve,
                        distanceKm = directRoute.distanceKm,
                        estimatedRangeKm = estimatedRange
                    )
                }

            } catch (e: Exception) {
                _message.value = MapUserMessage(MapUserMessageType.ROUTE_CALCULATION_ERROR)
            }
        }
    }

    /**
     * Calcula una ruta que pasa por el origen manual seleccionado.
     */
    fun calculateRouteThroughManualOrigin(
        currentLat: Double,
        currentLng: Double,
        manualOriginLat: Double,
        manualOriginLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String,
        batteryPercent: Int,
        routeType: RouteType,
        destinationName: String,
        currentOriginFallbackName: String,
        destinationFallbackName: String
    ) {
        val vehicle = _currentVehicle.value

        if (vehicle == null) {
            _message.value = MapUserMessage(MapUserMessageType.NO_VEHICLE_SELECTED)
            return
        }

        viewModelScope.launch {
            try {
                val route = routeRepository.fetchRoute(
                    originLat = currentLat,
                    originLng = currentLng,
                    destLat = destLat,
                    destLng = destLng,
                    intermediateLat = manualOriginLat,
                    intermediateLng = manualOriginLng,
                    apiKey = apiKey
                )

                val originTemperatureResult = getTemperatureOrNeutralSuspend(currentLat, currentLng)
                val destinationTemperatureResult = getTemperatureOrNeutralSuspend(destLat, destLng)

                val tempOrigin = originTemperatureResult.temperature
                val tempDest = destinationTemperatureResult.temperature
                val avgTemp = ConsumptionUtils.getAverageTemperature(tempOrigin, tempDest)

                val usedNeutralTemperature =
                    originTemperatureResult.usedNeutralValue ||
                            destinationTemperatureResult.usedNeutralValue

                if (usedNeutralTemperature) {
                    _message.value = MapUserMessage(MapUserMessageType.NEUTRAL_TEMPERATURE_USED)
                }

                val adjustedConsumption = ConsumptionUtils.calculateAdjustedConsumption(
                    baseConsumption = vehicle.consumoMedioKwh100km,
                    averageTemperature = avgTemp,
                    routeType = routeType
                )

                val availableEnergy = ConsumptionUtils.calculateAvailableEnergy(
                    batteryCapacityKwh = vehicle.bateriaMaximaKwh,
                    batteryPercent = batteryPercent
                )

                val estimatedRange = ConsumptionUtils.calculateRange(
                    availableEnergyKwh = availableEnergy,
                    adjustedConsumptionKwh100km = adjustedConsumption
                )

                val routeConsumption = ConsumptionUtils.calculateRouteConsumption(
                    distanceKm = route.distanceKm,
                    adjustedConsumptionKwh100km = adjustedConsumption
                )

                val arrivalBattery = ConsumptionUtils.calculateArrivalBatteryPercent(
                    batteryCapacityKwh = vehicle.bateriaMaximaKwh,
                    availableEnergyKwh = availableEnergy,
                    routeConsumptionKwh = routeConsumption
                )

                val reserve = ConsumptionUtils.getReserveBatteryPercent(avgTemp)

                val routeMode = if (arrivalBattery >= reserve) {
                    RouteResultMode.DIRECT
                } else {
                    RouteResultMode.DIRECT_LOW_BATTERY
                }

                _routePolyline.value = route.encodedPolyline

                val calculation = RouteCalculation(
                    distanceKm = route.distanceKm,
                    durationMin = route.durationMin,
                    originTemperature = tempOrigin,
                    destinationTemperature = tempDest,
                    averageTemperature = avgTemp,
                    adjustedConsumption = adjustedConsumption,
                    estimatedRangeKm = estimatedRange,
                    estimatedArrivalBatteryPercent = arrivalBattery,
                    reserveBatteryPercent = reserve,
                    routeResultMode = routeMode
                )

                _routeCalculation.value = calculation

                val resolvedOriginName = resolveRoutePointName(
                    lat = currentLat,
                    lng = currentLng,
                    preferredName = "",
                    fallbackName = currentOriginFallbackName
                )

                val resolvedDestinationName = resolveRoutePointName(
                    lat = destLat,
                    lng = destLng,
                    preferredName = destinationName,
                    fallbackName = destinationFallbackName
                )

                _lastRouteData.value = buildRouteInfo(
                    originName = resolvedOriginName,
                    originLat = currentLat,
                    originLng = currentLng,
                    destinationName = resolvedDestinationName,
                    destinationLat = destLat,
                    destinationLng = destLng,
                    routeDistanceKm = route.distanceKm,
                    routeDurationMin = route.durationMin,
                    vehicle = vehicle,
                    initialBatteryPercent = batteryPercent,
                    routeType = routeType,
                    calculation = calculation
                )

                pendingRouteContext = PendingRouteContext(
                    origin = LatLng(currentLat, currentLng),
                    destination = LatLng(destLat, destLng),
                    destinationName = resolvedDestinationName,
                    originFallbackName = currentOriginFallbackName,
                    destinationFallbackName = destinationFallbackName,
                    apiKey = apiKey,
                    batteryPercent = batteryPercent,
                    routeType = routeType,
                    vehicle = vehicle,
                    directRoute = route,
                    originTemperature = tempOrigin,
                    destinationTemperature = tempDest,
                    averageTemperature = avgTemp,
                    adjustedConsumption = adjustedConsumption,
                    estimatedRangeKm = estimatedRange,
                    arrivalBatteryPercent = arrivalBattery,
                    reserveBatteryPercent = reserve
                )

                if (arrivalBattery < reserve) {
                    _insufficientBatteryInfo.value = InsufficientBatteryInfo(
                        estimatedArrivalBatteryPercent = arrivalBattery,
                        reserveBatteryPercent = reserve,
                        distanceKm = route.distanceKm,
                        estimatedRangeKm = estimatedRange
                    )
                }

            } catch (e: Exception) {
                _message.value = MapUserMessage(MapUserMessageType.ROUTE_CALCULATION_ERROR)
            }
        }
    }

    /**
     * Mantiene la ruta directa aunque llegue por debajo de la reserva.
     */
    fun keepDirectRouteDespiteLowBattery() {
        _message.value = MapUserMessage(MapUserMessageType.DIRECT_LOW_BATTERY_KEPT)
    }

    /**
     * Recalcula la ruta usando la estación de carga recomendada.
     */
    fun calculateRouteViaBestChargingStation() {
        val context = pendingRouteContext

        if (context == null) {
            _message.value = MapUserMessage(MapUserMessageType.NO_PENDING_ROUTE)
            return
        }

        viewModelScope.launch {
            try {
                val selectedPlan = findBestChargingPlanWithFallback(context)

                if (selectedPlan == null) {
                    _routePlanningFailed.value = RoutePlanningFailure.NO_VIABLE_CHARGING_ROUTE
                    return@launch
                }

                _routePolyline.value = selectedPlan.route.encodedPolyline

                val calculation = RouteCalculation(
                    distanceKm = selectedPlan.route.distanceKm,
                    durationMin = selectedPlan.route.durationMin,
                    originTemperature = context.originTemperature,
                    destinationTemperature = context.destinationTemperature,
                    averageTemperature = context.averageTemperature,
                    adjustedConsumption = context.adjustedConsumption,
                    estimatedRangeKm = context.estimatedRangeKm,
                    estimatedArrivalBatteryPercent = selectedPlan.estimatedFinalBatteryPercent,
                    reserveBatteryPercent = context.reserveBatteryPercent,
                    routeResultMode = RouteResultMode.VIA_CHARGING_STATION,
                    chargingStationName = selectedPlan.station.nombre,
                    batteryAtStationPercent = selectedPlan.batteryAtStationPercent,
                    targetBatteryAfterChargePercent = selectedPlan.targetBatteryAfterChargePercent,
                    estimatedChargingMinutes = selectedPlan.estimatedChargingMinutes,
                    totalDurationWithChargingMin = selectedPlan.totalDurationWithChargingMin
                )

                _routeCalculation.value = calculation

                val resolvedOriginName = resolveRoutePointName(
                    lat = context.origin.latitude,
                    lng = context.origin.longitude,
                    preferredName = "",
                    fallbackName = context.originFallbackName
                )

                val resolvedDestinationName = resolveRoutePointName(
                    lat = context.destination.latitude,
                    lng = context.destination.longitude,
                    preferredName = context.destinationName,
                    fallbackName = context.destinationFallbackName
                )

                _lastRouteData.value = buildRouteInfo(
                    originName = resolvedOriginName,
                    originLat = context.origin.latitude,
                    originLng = context.origin.longitude,
                    destinationName = resolvedDestinationName,
                    destinationLat = context.destination.latitude,
                    destinationLng = context.destination.longitude,
                    routeDistanceKm = selectedPlan.route.distanceKm,
                    routeDurationMin = selectedPlan.totalDurationWithChargingMin,
                    vehicle = context.vehicle,
                    initialBatteryPercent = context.batteryPercent,
                    routeType = context.routeType,
                    calculation = calculation,
                    chargingStationId = selectedPlan.station.id,
                    chargingPowerKw = getVehicleChargingPower(context.vehicle)
                )

                _message.value = MapUserMessage(
                    type = MapUserMessageType.ROUTE_VIA_CHARGING_STATION_CALCULATED,
                    value = selectedPlan.station.nombre
                )

            } catch (e: Exception) {
                _message.value = MapUserMessage(MapUserMessageType.CHARGING_STATION_SEARCH_ERROR)
            }
        }
    }

    /**
     * Busca el mejor plan de carga y aplica alternativas si no hay candidato.
     */
    private suspend fun findBestChargingPlanWithFallback(
        context: PendingRouteContext
    ): ChargeStopPlan? {
        val stations = _chargingStations.value.orEmpty()
        val routePoints = PolyUtil.decode(context.directRoute.encodedPolyline)

        val candidates = ChargingStationSelector.findUsefulCandidates(
            stations = stations,
            origin = context.origin,
            destination = context.destination,
            routePolylinePoints = routePoints,
            directDistanceKm = context.directRoute.distanceKm,
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            batteryPercent = context.batteryPercent,
            adjustedConsumptionKwh100km = context.adjustedConsumption,
            reserveBatteryPercent = context.reserveBatteryPercent,
            vehicleConnector = context.vehicle.conectorCarga,
            maxResults = 5
        )

        val planFromRouteCandidates = findBestPlanFromCandidates(
            context = context,
            candidates = candidates
        )

        if (planFromRouteCandidates != null) {
            return planFromRouteCandidates
        }

        val fallbackStation = ChargingStationSelector.findNearestReachableStation(
            stations = stations,
            origin = context.origin,
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            batteryPercent = context.batteryPercent,
            adjustedConsumptionKwh100km = context.adjustedConsumption,
            vehicleConnector = context.vehicle.conectorCarga
        ) ?: return null

        return buildChargeStopPlanForStation(
            context = context,
            station = fallbackStation
        )
    }

    /**
     * Evalúa estaciones candidatas y elige la más adecuada para la ruta.
     */
    private suspend fun findBestPlanFromCandidates(
        context: PendingRouteContext,
        candidates: List<ChargingStationSelector.StationCandidate>
    ): ChargeStopPlan? {
        var bestPlan: ChargeStopPlan? = null

        for (candidate in candidates) {
            val plan = buildChargeStopPlanForStation(
                context = context,
                station = candidate.station
            ) ?: continue

            if (
                bestPlan == null ||
                plan.totalDurationWithChargingMin < bestPlan.totalDurationWithChargingMin
            ) {
                bestPlan = plan
            }
        }

        return bestPlan
    }

    /**
     * Construye el plan de parada y carga para una estación concreta.
     */
    private suspend fun buildChargeStopPlanForStation(
        context: PendingRouteContext,
        station: ChargingStation
    ): ChargeStopPlan? {
        val routeViaStation = routeRepository.fetchRoute(
            originLat = context.origin.latitude,
            originLng = context.origin.longitude,
            destLat = context.destination.latitude,
            destLng = context.destination.longitude,
            intermediateLat = station.latitud,
            intermediateLng = station.longitud,
            apiKey = context.apiKey
        )

        val leg1DistanceKm = routeViaStation.leg1DistanceKm ?: return null
        val leg2DistanceKm = routeViaStation.leg2DistanceKm ?: return null

        val minimumArrivalBatteryAtStation = getMinimumArrivalBatteryForChargingStation(
            batteryPercent = context.batteryPercent,
            reserveBatteryPercent = context.reserveBatteryPercent
        )

        val batteryAtStation = ConsumptionUtils.calculateBatteryAfterDistancePercent(
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            initialBatteryPercent = context.batteryPercent,
            distanceKm = leg1DistanceKm,
            adjustedConsumptionKwh100km = context.adjustedConsumption
        )

        if (batteryAtStation < minimumArrivalBatteryAtStation) {
            return null
        }

        val requiredDepartureBattery =
            ConsumptionUtils.calculateRequiredDepartureBatteryPercent(
                batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                distanceKm = leg2DistanceKm,
                adjustedConsumptionKwh100km = context.adjustedConsumption,
                reserveBatteryPercent = context.reserveBatteryPercent
            )

        if (requiredDepartureBattery > 90) {
            return null
        }

        val targetBattery = max(requiredDepartureBattery, batteryAtStation)
        val chargingPowerKw = getVehicleChargingPower(context.vehicle)

        val chargingMinutes = ConsumptionUtils.calculateChargingTimeMinutes(
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            startBatteryPercent = batteryAtStation,
            targetBatteryPercent = targetBattery,
            chargingPowerKw = chargingPowerKw
        )

        val leg2Consumption = ConsumptionUtils.calculateRouteConsumption(
            distanceKm = leg2DistanceKm,
            adjustedConsumptionKwh100km = context.adjustedConsumption
        )

        val energyAfterCharge = ConsumptionUtils.calculateAvailableEnergy(
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            batteryPercent = targetBattery
        )

        val finalBattery = ConsumptionUtils.calculateArrivalBatteryPercent(
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            availableEnergyKwh = energyAfterCharge,
            routeConsumptionKwh = leg2Consumption
        )

        val totalDurationWithCharging = routeViaStation.durationMin + chargingMinutes

        return ChargeStopPlan(
            station = station,
            route = routeViaStation,
            batteryAtStationPercent = batteryAtStation,
            targetBatteryAfterChargePercent = targetBattery,
            estimatedChargingMinutes = chargingMinutes,
            totalDurationWithChargingMin = totalDurationWithCharging,
            estimatedFinalBatteryPercent = finalBattery
        )
    }

    /**
     * Calcula una ruta hasta la estación alcanzable más cercana.
     */
    fun calculateRouteToNearestReachableStation() {
        val context = pendingRouteContext

        if (context == null) {
            _message.value = MapUserMessage(MapUserMessageType.NO_PENDING_ROUTE)
            return
        }

        viewModelScope.launch {
            try {
                val station = ChargingStationSelector.findNearestReachableStation(
                    stations = _chargingStations.value.orEmpty(),
                    origin = context.origin,
                    batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                    batteryPercent = context.batteryPercent,
                    adjustedConsumptionKwh100km = context.adjustedConsumption,
                    vehicleConnector = context.vehicle.conectorCarga
                )

                if (station == null) {

                    _routePlanningFailed.value = RoutePlanningFailure.NO_REACHABLE_STATION
                    return@launch
                }

                val routeToStation = routeRepository.fetchRoute(
                    originLat = context.origin.latitude,
                    originLng = context.origin.longitude,
                    destLat = station.latitud,
                    destLng = station.longitud,
                    apiKey = context.apiKey
                )

                val batteryAtStation = ConsumptionUtils.calculateBatteryAfterDistancePercent(
                    batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                    initialBatteryPercent = context.batteryPercent,
                    distanceKm = routeToStation.distanceKm,
                    adjustedConsumptionKwh100km = context.adjustedConsumption
                )

                if (batteryAtStation < MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT) {
                    _routePlanningFailed.value = RoutePlanningFailure.NO_REACHABLE_STATION
                    return@launch
                }

                _routePolyline.value = routeToStation.encodedPolyline

                val calculation = RouteCalculation(
                    distanceKm = routeToStation.distanceKm,
                    durationMin = routeToStation.durationMin,
                    originTemperature = context.originTemperature,
                    destinationTemperature = context.originTemperature,
                    averageTemperature = context.originTemperature,
                    adjustedConsumption = context.adjustedConsumption,
                    estimatedRangeKm = context.estimatedRangeKm,
                    estimatedArrivalBatteryPercent = batteryAtStation,
                    reserveBatteryPercent = MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT,
                    routeResultMode = RouteResultMode.TO_CHARGING_STATION,
                    chargingStationName = station.nombre
                )

                _routeCalculation.value = calculation

                val resolvedOriginName = resolveRoutePointName(
                    lat = context.origin.latitude,
                    lng = context.origin.longitude,
                    preferredName = "",
                    fallbackName = context.originFallbackName
                )

                _lastRouteData.value = buildRouteInfo(
                    originName = resolvedOriginName,
                    originLat = context.origin.latitude,
                    originLng = context.origin.longitude,
                    destinationName = station.nombre,
                    destinationLat = station.latitud,
                    destinationLng = station.longitud,
                    routeDistanceKm = routeToStation.distanceKm,
                    routeDurationMin = routeToStation.durationMin,
                    vehicle = context.vehicle,
                    initialBatteryPercent = context.batteryPercent,
                    routeType = context.routeType,
                    calculation = calculation,
                    chargingStationId = station.id,
                    chargingPowerKw = getVehicleChargingPower(context.vehicle)
                )

                _message.value = MapUserMessage(
                    type = MapUserMessageType.ROUTE_TO_CHARGING_STATION_CALCULATED,
                    value = station.nombre
                )

            } catch (e: Exception) {
                _message.value = MapUserMessage(MapUserMessageType.ROUTE_TO_STATION_ERROR)
            }
        }
    }

    /**
     * Guarda como favorito una coordenada seleccionada en el mapa.
     */
    fun savePlaceFromMap(
        name: String,
        type: String,
        latitude: Double,
        longitude: Double
    ) {
        val place = SavedPlace(
            nombre = name,
            tipo = type,
            latitud = latitude,
            longitud = longitude
        )

        savedPlaceRepository.savePlace(
            place = place,
            onSuccess = {
                _message.postValue(MapUserMessage(MapUserMessageType.PLACE_SAVED_SUCCESS))
            },
            onError = {
                _message.postValue(MapUserMessage(MapUserMessageType.PLACE_SAVE_ERROR))
            }
        )
    }

    /**
     * Guarda la ruta calculada actual en el historial.
     */
    fun saveCurrentRoute() {
        val route = _lastRouteData.value

        if (route == null) {
            _message.postValue(MapUserMessage(MapUserMessageType.NO_CURRENT_ROUTE_TO_SAVE))
            return
        }

        routeRepository.saveRoute(
            route,
            onSuccess = {
                _message.postValue(MapUserMessage(MapUserMessageType.ROUTE_SAVED_SUCCESS))
            },
            onError = {
                _message.postValue(MapUserMessage(MapUserMessageType.ROUTE_SAVE_ERROR))
            }
        )
    }

    /**
     * Resuelve un nombre legible para origen o destino de ruta.
     */
    private suspend fun resolveRoutePointName(
        lat: Double,
        lng: Double,
        preferredName: String,
        fallbackName: String
    ): String {
        ensureSavedPlacesAvailable()

        val point = LatLng(lat, lng)

        val nearbySavedPlace = findNearbySavedPlace(point)
        if (nearbySavedPlace != null) {
            return nearbySavedPlace.nombre
        }

        val nearbyStation = findNearbyChargingStation(point)
        if (nearbyStation != null) {
            return nearbyStation.nombre
        }

        val cleanPreferredName = preferredName.trim()

        if (cleanPreferredName.isNotBlank() && !isGenericRouteName(cleanPreferredName)) {
            return cleanPreferredName
        }

        return fallbackName
    }

    /**
     * Garantiza favoritos cargados para resolver nombres de rutas.
     */
    private suspend fun ensureSavedPlacesAvailable() {
        if (savedPlacesLoadedForNameResolution || AppSessionCache.savedPlaces.isNotEmpty()) {
            return
        }

        suspendCoroutine<Unit> { continuation ->
            savedPlaceRepository.getSavedPlaces(
                onSuccess = {
                    savedPlacesLoadedForNameResolution = true
                    continuation.resume(Unit)
                },
                onError = {
                    savedPlacesLoadedForNameResolution = true
                    continuation.resume(Unit)
                }
            )
        }
    }

    /**
     * Busca un favorito cercano a la coordenada indicada.
     */
    private fun findNearbySavedPlace(point: LatLng): SavedPlace? {
        return AppSessionCache.savedPlaces
            .filter { place ->
                place.nombre.isNotBlank() &&
                        place.latitud != 0.0 &&
                        place.longitud != 0.0
            }
            .map { place ->
                place to calculateDistanceMeters(
                    point.latitude,
                    point.longitude,
                    place.latitud,
                    place.longitud
                )
            }
            .filter { (_, distance) -> distance <= FAVORITE_MATCH_RADIUS_METERS }
            .minByOrNull { (_, distance) -> distance }
            ?.first
    }

    /**
     * Busca una estación de carga cercana a la coordenada indicada.
     */
    private fun findNearbyChargingStation(point: LatLng): ChargingStation? {
        val stations = _chargingStations.value.orEmpty()
            .ifEmpty { AppSessionCache.chargingStations }

        return stations
            .filter { station ->
                station.nombre.isNotBlank() &&
                        station.latitud != 0.0 &&
                        station.longitud != 0.0
            }
            .map { station ->
                station to calculateDistanceMeters(
                    point.latitude,
                    point.longitude,
                    station.latitud,
                    station.longitud
                )
            }
            .filter { (_, distance) -> distance <= STATION_MATCH_RADIUS_METERS }
            .minByOrNull { (_, distance) -> distance }
            ?.first
    }

    /**
     * Calcula distancia en metros entre dos coordenadas del mapa.
     */
    private fun calculateDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Float {
        val result = FloatArray(1)

        Location.distanceBetween(
            lat1,
            lng1,
            lat2,
            lng2,
            result
        )

        return result[0]
    }

    /**
     * Detecta nombres de ruta genéricos que deben sustituirse.
     */
    private fun isGenericRouteName(name: String): Boolean {
        val cleanName = name.trim().lowercase()

        return cleanName == "origen" ||
                cleanName == "origin" ||
                cleanName == "destino" ||
                cleanName == "destination" ||
                cleanName == "ubicación actual" ||
                cleanName == "ubicacion actual" ||
                cleanName == "current location"
    }

    /**
     * Calcula reserva mínima de llegada para paradas de carga.
     */
    private fun getMinimumArrivalBatteryForChargingStation(
        batteryPercent: Int,
        reserveBatteryPercent: Int
    ): Int {
        return if (batteryPercent <= reserveBatteryPercent) {
            MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT
        } else {
            reserveBatteryPercent
        }
    }

    /**
     * Construye la entidad de historial a partir de una ruta calculada.
     */
    private fun buildRouteInfo(
        originName: String,
        originLat: Double,
        originLng: Double,
        destinationName: String,
        destinationLat: Double,
        destinationLng: Double,
        routeDistanceKm: Double,
        routeDurationMin: Int,
        vehicle: Vehicle,
        initialBatteryPercent: Int,
        routeType: RouteType,
        calculation: RouteCalculation,
        chargingStationId: String? = null,
        chargingPowerKw: Double? = null
    ): RouteInfo {
        val routeConsumptionKwh = ConsumptionUtils.calculateRouteConsumption(
            distanceKm = routeDistanceKm,
            adjustedConsumptionKwh100km = calculation.adjustedConsumption
        )

        return RouteInfo(
            origenNombre = originName,
            origenLatitud = originLat,
            origenLongitud = originLng,

            destinoNombre = destinationName,
            destinoLatitud = destinationLat,
            destinoLongitud = destinationLng,

            distanciaKm = routeDistanceKm,
            duracionMin = routeDurationMin,

            vehicleId = vehicle.id,
            vehicleName = vehicle.nombreVisible,
            vehicleBrand = vehicle.marca,
            vehicleModel = vehicle.modelo,
            vehicleBatteryCapacityKwh = vehicle.bateriaMaximaKwh,
            vehicleBaseConsumptionKwh100km = vehicle.consumoMedioKwh100km,
            vehicleConnector = vehicle.conectorCarga,

            initialBatteryPercent = initialBatteryPercent,
            estimatedArrivalBatteryPercent = calculation.estimatedArrivalBatteryPercent,
            reserveBatteryPercent = calculation.reserveBatteryPercent,
            adjustedConsumptionKwh100km = calculation.adjustedConsumption,
            estimatedRangeKm = calculation.estimatedRangeKm,
            estimatedRouteConsumptionKwh = routeConsumptionKwh,

            originTemperature = calculation.originTemperature,
            destinationTemperature = calculation.destinationTemperature,
            averageTemperature = calculation.averageTemperature,

            routeType = routeType.name,
            routeResultMode = calculation.routeResultMode.name,

            chargingStationId = chargingStationId,
            chargingStationName = calculation.chargingStationName,
            batteryAtStationPercent = calculation.batteryAtStationPercent,
            targetBatteryAfterChargePercent = calculation.targetBatteryAfterChargePercent,
            estimatedChargingMinutes = calculation.estimatedChargingMinutes,
            totalDurationWithChargingMin = calculation.totalDurationWithChargingMin,
            chargingPowerKw = chargingPowerKw
        )
    }

    /**
     * Obtiene la potencia de carga útil del vehículo activo.
     */
    private fun getVehicleChargingPower(vehicle: Vehicle): Double {
        return if (vehicle.potenciaCargaKw > 0.0) {
            vehicle.potenciaCargaKw
        } else {
            DEFAULT_CHARGING_POWER_KW
        }
    }


    /**
     * Obtiene temperatura o devuelve valor neutro si falla la consulta.
     */
    private suspend fun getTemperatureOrNeutralSuspend(
        lat: Double,
        lng: Double
    ): TemperatureFetchResult {
        return suspendCoroutine { continuation ->
            weatherRepository.getTemperature(
                lat = lat,
                lon = lng,
                onSuccess = { temperature ->
                    continuation.resume(
                        TemperatureFetchResult(
                            temperature = temperature,
                            usedNeutralValue = false
                        )
                    )
                },
                onError = {
                    continuation.resume(
                        TemperatureFetchResult(
                            temperature = DEFAULT_NEUTRAL_TEMPERATURE,
                            usedNeutralValue = true
                        )
                    )
                }
            )
        }
    }

    /**
     * Agrupa claves de argumentos y métodos de creación del fragmento.
     */
    companion object {
        private const val DEFAULT_CHARGING_POWER_KW = 50.0
        private const val DEFAULT_NEUTRAL_TEMPERATURE = 20.0
        private const val MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT = 1
        private const val FAVORITE_MATCH_RADIUS_METERS = 20f
        private const val STATION_MATCH_RADIUS_METERS = 50f
    }
}

/**
 * Resultado interno de consulta de temperatura para origen o destino.
 */
private data class TemperatureFetchResult(
    val temperature: Double,
    val usedNeutralValue: Boolean
)

/**
 * Contexto temporal usado para reintentar una ruta con carga intermedia.
 */
private data class PendingRouteContext(
    val origin: LatLng,
    val destination: LatLng,
    val destinationName: String,
    val originFallbackName: String,
    val destinationFallbackName: String,
    val apiKey: String,
    val batteryPercent: Int,
    val routeType: RouteType,
    val vehicle: Vehicle,
    val directRoute: RouteApiResult,
    val originTemperature: Double,
    val destinationTemperature: Double,
    val averageTemperature: Double,
    val adjustedConsumption: Double,
    val estimatedRangeKm: Double,
    val arrivalBatteryPercent: Int,
    val reserveBatteryPercent: Int
)

/**
 * Mensaje de estado que el mapa muestra al usuario.
 */
data class MapUserMessage(
    val type: MapUserMessageType,
    val value: String? = null
)

/**
 * Tipo visual asignado a los mensajes del mapa.
 */
enum class MapUserMessageType {
    NO_VEHICLE_SELECTED,
    NEUTRAL_TEMPERATURE_USED,
    ROUTE_CALCULATION_ERROR,
    DIRECT_LOW_BATTERY_KEPT,
    NO_PENDING_ROUTE,
    ROUTE_VIA_CHARGING_STATION_CALCULATED,
    CHARGING_STATION_SEARCH_ERROR,
    ROUTE_TO_CHARGING_STATION_CALCULATED,
    ROUTE_TO_STATION_ERROR,
    CHARGING_STATIONS_LOAD_ERROR,
    CURRENT_VEHICLE_LOAD_ERROR,
    PLACE_SAVED_SUCCESS,
    PLACE_SAVE_ERROR,
    NO_CURRENT_ROUTE_TO_SAVE,
    ROUTE_SAVED_SUCCESS,
    ROUTE_SAVE_ERROR
}

/**
 * Motivos por los que una ruta eléctrica no puede planificarse.
 */
enum class RoutePlanningFailure {
    NO_VIABLE_CHARGING_ROUTE,
    NO_REACHABLE_STATION
}
