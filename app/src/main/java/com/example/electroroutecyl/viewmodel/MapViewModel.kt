package com.example.electroroutecyl.viewmodel

import android.content.Context
import android.location.Location
import android.util.Log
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
import com.google.maps.android.SphericalUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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

    private val _routePolyline = MutableLiveData<Event<String>>()
    val routePolyline: LiveData<Event<String>> = _routePolyline

    private val _routeCalculation = MutableLiveData<Event<RouteCalculation>>()
    val routeCalculation: LiveData<Event<RouteCalculation>> = _routeCalculation

    private val _currentVehicle = MutableLiveData<Vehicle?>()
    val currentVehicle: LiveData<Vehicle?> = _currentVehicle

    private val _currentLocationTemperature = MutableLiveData<Double?>()
    val currentLocationTemperature: LiveData<Double?> = _currentLocationTemperature

    private val _lastRouteData = MutableLiveData<RouteInfo>()
    val lastRouteData: LiveData<RouteInfo> = _lastRouteData

    private val _insufficientBatteryInfo = MutableLiveData<Event<InsufficientBatteryInfo>>()
    val insufficientBatteryInfo: LiveData<Event<InsufficientBatteryInfo>> = _insufficientBatteryInfo

    private val _message = MutableLiveData<Event<MapUserMessage>>()
    val message: LiveData<Event<MapUserMessage>> = _message

    private val _routePlanningFailed = MutableLiveData<Event<RoutePlanningFailure>>()
    val routePlanningFailed: LiveData<Event<RoutePlanningFailure>> = _routePlanningFailed

    private var pendingRouteContext: PendingRouteContext? = null
    private var savedPlacesLoadedForNameResolution = false
    private var routeCalculationJob: Job? = null
    private var routeCalculationRequestId = 0L

    /**
     * Restaura la ultima ruta calculada tras recrear la pantalla.
     */
    fun restoreLastRouteData(routeInfo: RouteInfo) {
        _lastRouteData.value = routeInfo
    }

    private fun publishMessage(message: MapUserMessage) {
        _message.value = Event(message)
    }

    private fun postMessage(message: MapUserMessage) {
        _message.postValue(Event(message))
    }

    private fun publishRoutePolyline(encodedPolyline: String) {
        _routePolyline.value = Event(encodedPolyline)
    }

    private fun publishRouteCalculation(calculation: RouteCalculation) {
        _routeCalculation.value = Event(calculation)
    }

    private fun publishInsufficientBatteryInfo(info: InsufficientBatteryInfo) {
        _insufficientBatteryInfo.value = Event(info)
    }

    private fun publishRoutePlanningFailure(failure: RoutePlanningFailure) {
        _routePlanningFailed.value = Event(failure)
    }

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
                publishMessage(MapUserMessage(MapUserMessageType.CHARGING_STATIONS_LOAD_ERROR))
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
                publishMessage(MapUserMessage(MapUserMessageType.CURRENT_VEHICLE_LOAD_ERROR))
            }
        )
    }

    /**
     * Recarga el vehículo activo tras volver al mapa desde otros flujos.
     */
    fun refreshCurrentVehicle() {
        loadCurrentVehicle()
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
     * Cancela el cálculo de ruta activo para evitar resultados tardíos.
     */
    fun cancelRouteCalculation() {
        Log.d(
            ROUTE_LOG_TAG,
            "Route calculation cancelled. Previous requestId=$routeCalculationRequestId, hasActiveJob=${routeCalculationJob != null}"
        )
        routeCalculationRequestId++
        routeCalculationJob?.cancel()
        routeCalculationJob = null
        pendingRouteContext = null
    }

    /**
     * Lanza un cálculo de ruta y descarta cualquier cálculo anterior.
     */
    private fun launchRouteCalculation(calculation: suspend (Long) -> Unit) {
        cancelRouteCalculation()
        val requestId = routeCalculationRequestId
        Log.d(ROUTE_LOG_TAG, "Route calculation started. requestId=$requestId")

        routeCalculationJob = viewModelScope.launch {
            try {
                Log.d(
                    ROUTE_LOG_TAG,
                    "Route calculation coroutine entered. requestId=$requestId, currentRequestId=$routeCalculationRequestId"
                )
                calculation(requestId)
            } catch (_: CancellationException) {
                Log.d(
                    ROUTE_LOG_TAG,
                    "Route calculation coroutine cancelled before publishing result. requestId=$requestId, currentRequestId=$routeCalculationRequestId"
                )
            } finally {
                if (routeCalculationRequestId == requestId) {
                    Log.d(ROUTE_LOG_TAG, "Route calculation finished. requestId=$requestId")
                    routeCalculationJob = null
                }
            }
        }
    }

    /**
     * Detiene la publicación de resultados si el cálculo ya no está vigente.
     */
    private fun ensureActiveRouteCalculation(requestId: Long) {
        if (routeCalculationRequestId != requestId) {
            Log.w(
                ROUTE_LOG_TAG,
                "Discarding stale route result. requestId=$requestId, currentRequestId=$routeCalculationRequestId"
            )
            throw CancellationException()
        }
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
            Log.e(
                ROUTE_LOG_TAG,
                "Direct route failed before API call: no active vehicle. origin=($originLat,$originLng), dest=($destLat,$destLng)"
            )
            publishMessage(MapUserMessage(MapUserMessageType.NO_VEHICLE_SELECTED))
            return
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Direct route requested. origin=($originLat,$originLng), dest=($destLat,$destLng), battery=$batteryPercent, routeType=$routeType, vehicleId=${vehicle.id}"
        )

        launchRouteCalculation { requestId ->
            try {
                val directRoute = routeRepository.fetchRoute(
                    originLat = originLat,
                    originLng = originLng,
                    destLat = destLat,
                    destLng = destLng,
                    apiKey = apiKey
                )
                ensureActiveRouteCalculation(requestId)
                Log.d(
                    ROUTE_LOG_TAG,
                    "Direct route API OK. requestId=$requestId, distanceKm=${directRoute.distanceKm}, durationMin=${directRoute.durationMin}, hasPolyline=${directRoute.encodedPolyline.isNotBlank()}"
                )

                val originTemperatureResult = getTemperatureOrNeutralSuspend(originLat, originLng)
                val destinationTemperatureResult = getTemperatureOrNeutralSuspend(destLat, destLng)
                ensureActiveRouteCalculation(requestId)

                val tempOrigin = originTemperatureResult.temperature
                val tempDest = destinationTemperatureResult.temperature
                val avgTemp = ConsumptionUtils.getAverageTemperature(tempOrigin, tempDest)

                val usedNeutralTemperature =
                    originTemperatureResult.usedNeutralValue ||
                            destinationTemperatureResult.usedNeutralValue

                if (usedNeutralTemperature) {
                    Log.w(
                        ROUTE_LOG_TAG,
                        "Direct route used neutral temperature. requestId=$requestId, originUsedNeutral=${originTemperatureResult.usedNeutralValue}, destinationUsedNeutral=${destinationTemperatureResult.usedNeutralValue}, tempOrigin=$tempOrigin, tempDest=$tempDest"
                    )
                    publishMessage(MapUserMessage(MapUserMessageType.NEUTRAL_TEMPERATURE_USED))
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
                Log.d(
                    ROUTE_LOG_TAG,
                    "Direct route battery computed. requestId=$requestId, availableEnergyKwh=$availableEnergy, routeConsumptionKwh=$routeConsumption, arrivalBattery=$arrivalBattery, reserve=$reserve, mode=$routeMode"
                )

                publishRoutePolyline(directRoute.encodedPolyline)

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

                publishRouteCalculation(calculation)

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
                    manualOriginWaypoint = null,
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
                    Log.w(
                        ROUTE_LOG_TAG,
                        "Direct route insufficient battery. requestId=$requestId, arrivalBattery=$arrivalBattery, reserve=$reserve, distanceKm=${directRoute.distanceKm}, estimatedRangeKm=$estimatedRange"
                    )
                    publishInsufficientBatteryInfo(InsufficientBatteryInfo(
                        estimatedArrivalBatteryPercent = arrivalBattery,
                        reserveBatteryPercent = reserve,
                        distanceKm = directRoute.distanceKm,
                        estimatedRangeKm = estimatedRange
                    ))
                }

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Direct route failed: ${e.message ?: "unknown error"}. origin=($originLat,$originLng), dest=($destLat,$destLng), battery=$batteryPercent, routeType=$routeType",
                    e
                )
                publishMessage(MapUserMessage(MapUserMessageType.ROUTE_CALCULATION_ERROR))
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
            Log.e(
                ROUTE_LOG_TAG,
                "Manual-origin route failed before API call: no active vehicle. current=($currentLat,$currentLng), manualOrigin=($manualOriginLat,$manualOriginLng), dest=($destLat,$destLng)"
            )
            publishMessage(MapUserMessage(MapUserMessageType.NO_VEHICLE_SELECTED))
            return
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Manual-origin route requested. current=($currentLat,$currentLng), manualOrigin=($manualOriginLat,$manualOriginLng), dest=($destLat,$destLng), battery=$batteryPercent, routeType=$routeType, vehicleId=${vehicle.id}"
        )

        launchRouteCalculation { requestId ->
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
                ensureActiveRouteCalculation(requestId)
                Log.d(
                    ROUTE_LOG_TAG,
                    "Manual-origin route API OK. requestId=$requestId, distanceKm=${route.distanceKm}, durationMin=${route.durationMin}, leg1Km=${route.leg1DistanceKm}, leg2Km=${route.leg2DistanceKm}"
                )

                val originTemperatureResult = getTemperatureOrNeutralSuspend(currentLat, currentLng)
                val destinationTemperatureResult = getTemperatureOrNeutralSuspend(destLat, destLng)
                ensureActiveRouteCalculation(requestId)

                val tempOrigin = originTemperatureResult.temperature
                val tempDest = destinationTemperatureResult.temperature
                val avgTemp = ConsumptionUtils.getAverageTemperature(tempOrigin, tempDest)

                val usedNeutralTemperature =
                    originTemperatureResult.usedNeutralValue ||
                            destinationTemperatureResult.usedNeutralValue

                if (usedNeutralTemperature) {
                    Log.w(
                        ROUTE_LOG_TAG,
                        "Manual-origin route used neutral temperature. requestId=$requestId, originUsedNeutral=${originTemperatureResult.usedNeutralValue}, destinationUsedNeutral=${destinationTemperatureResult.usedNeutralValue}, tempOrigin=$tempOrigin, tempDest=$tempDest"
                    )
                    publishMessage(MapUserMessage(MapUserMessageType.NEUTRAL_TEMPERATURE_USED))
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
                Log.d(
                    ROUTE_LOG_TAG,
                    "Manual-origin route battery computed. requestId=$requestId, availableEnergyKwh=$availableEnergy, routeConsumptionKwh=$routeConsumption, arrivalBattery=$arrivalBattery, reserve=$reserve, mode=$routeMode"
                )

                publishRoutePolyline(route.encodedPolyline)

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

                publishRouteCalculation(calculation)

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
                    manualOriginWaypoint = LatLng(manualOriginLat, manualOriginLng),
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
                    Log.w(
                        ROUTE_LOG_TAG,
                        "Manual-origin route insufficient battery. requestId=$requestId, arrivalBattery=$arrivalBattery, reserve=$reserve, distanceKm=${route.distanceKm}, estimatedRangeKm=$estimatedRange"
                    )
                    publishInsufficientBatteryInfo(InsufficientBatteryInfo(
                        estimatedArrivalBatteryPercent = arrivalBattery,
                        reserveBatteryPercent = reserve,
                        distanceKm = route.distanceKm,
                        estimatedRangeKm = estimatedRange
                    ))
                }

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Manual-origin route failed: ${e.message ?: "unknown error"}. current=($currentLat,$currentLng), manualOrigin=($manualOriginLat,$manualOriginLng), dest=($destLat,$destLng), battery=$batteryPercent, routeType=$routeType",
                    e
                )
                publishMessage(MapUserMessage(MapUserMessageType.ROUTE_CALCULATION_ERROR))
            }
        }
    }

    /**
     * Mantiene la ruta directa aunque llegue por debajo de la reserva.
     */
    fun keepDirectRouteDespiteLowBattery() {
        Log.d(ROUTE_LOG_TAG, "User kept direct route despite low battery warning.")
        publishMessage(MapUserMessage(MapUserMessageType.DIRECT_LOW_BATTERY_KEPT))
    }

    /**
     * Recalcula la ruta usando la estación de carga recomendada.
     */
    fun calculateRouteViaBestChargingStation() {
        val context = pendingRouteContext

        if (context == null) {
            Log.e(
                ROUTE_LOG_TAG,
                "Route via charging station failed before planning: pendingRouteContext is null."
            )
            publishMessage(MapUserMessage(MapUserMessageType.NO_PENDING_ROUTE))
            return
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Route via charging station requested. origin=${context.origin}, dest=${context.destination}, battery=${context.batteryPercent}, routeType=${context.routeType}, directDistanceKm=${context.directRoute.distanceKm}"
        )

        launchRouteCalculation { requestId ->
            try {
                val selectedPlan = findBestChargingPlanWithFallback(context)
                ensureActiveRouteCalculation(requestId)

                if (selectedPlan == null) {
                    Log.e(
                        ROUTE_LOG_TAG,
                        "Route via charging station failed: no viable charging plan. requestId=$requestId, stationCount=${getAvailableChargingStations().size}, battery=${context.batteryPercent}, reserve=${context.reserveBatteryPercent}, adjustedConsumption=${context.adjustedConsumption}"
                    )
                    publishRoutePlanningFailure(RoutePlanningFailure.NO_VIABLE_CHARGING_ROUTE)
                    return@launchRouteCalculation
                }

                Log.d(
                    ROUTE_LOG_TAG,
                    "Route via charging station selected. requestId=$requestId, stationId=${selectedPlan.station.id}, stationName=${selectedPlan.station.nombre}, routeDistanceKm=${selectedPlan.route.distanceKm}, leg1Km=${selectedPlan.route.leg1DistanceKm}, leg2Km=${selectedPlan.route.leg2DistanceKm}, batteryAtStation=${selectedPlan.batteryAtStationPercent}, targetBattery=${selectedPlan.targetBatteryAfterChargePercent}, finalBattery=${selectedPlan.estimatedFinalBatteryPercent}, chargingMinutes=${selectedPlan.estimatedChargingMinutes}"
                )

                publishRoutePolyline(selectedPlan.route.encodedPolyline)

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

                publishRouteCalculation(calculation)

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

                publishMessage(MapUserMessage(
                    type = MapUserMessageType.ROUTE_VIA_CHARGING_STATION_CALCULATED,
                    value = selectedPlan.station.nombre
                ))

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Route via charging station failed with exception: ${e.message ?: "unknown error"}. origin=${context.origin}, dest=${context.destination}, battery=${context.batteryPercent}",
                    e
                )
                publishRoutePlanningFailure(RoutePlanningFailure.NO_VIABLE_CHARGING_ROUTE)
            }
        }
    }

    /**
     * Busca el mejor plan de carga y aplica alternativas si no hay candidato.
     */
    private suspend fun findBestChargingPlanWithFallback(
        context: PendingRouteContext
    ): ChargeStopPlan? {
        val stations = getAvailableChargingStations()
        Log.d(
            ROUTE_LOG_TAG,
            "Finding charging plan. stationCount=${stations.size}, directDistanceKm=${context.directRoute.distanceKm}, battery=${context.batteryPercent}, reserve=${context.reserveBatteryPercent}, connector=${context.vehicle.conectorCarga}"
        )

        if (stations.isEmpty()) {
            Log.e(ROUTE_LOG_TAG, "Finding charging plan failed: no charging stations are loaded in LiveData or AppSessionCache.")
            return null
        }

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
            maxResults = if (context.manualOriginWaypoint != null) 12 else 5
        )
        Log.d(
            ROUTE_LOG_TAG,
            "Charging plan candidates found. count=${candidates.size}, stationIds=${candidates.joinToString { it.station.id }}"
        )

        val planFromRouteCandidates = findBestPlanFromCandidates(
            context = context,
            candidates = candidates
        )

        if (planFromRouteCandidates != null) {
            Log.d(
                ROUTE_LOG_TAG,
                "Charging plan selected from route candidates. stationId=${planFromRouteCandidates.station.id}"
            )
            return planFromRouteCandidates
        }

        Log.w(
            ROUTE_LOG_TAG,
            "No candidate along route produced a viable plan. Trying nearest reachable fallback station."
        )

        val fallbackStation = ChargingStationSelector.findNearestReachableStation(
            stations = stations,
            origin = context.origin,
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            batteryPercent = context.batteryPercent,
            adjustedConsumptionKwh100km = context.adjustedConsumption,
            vehicleConnector = context.vehicle.conectorCarga
        ) ?: run {
            Log.e(
                ROUTE_LOG_TAG,
                "Charging plan fallback failed: no reachable compatible station from origin. stationCount=${stations.size}, battery=${context.batteryPercent}, connector=${context.vehicle.conectorCarga}"
            )
            return null
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Charging plan fallback station found. stationId=${fallbackStation.id}, stationName=${fallbackStation.nombre}"
        )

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
            Log.d(
                ROUTE_LOG_TAG,
                "Evaluating charging candidate. stationId=${candidate.station.id}, stationName=${candidate.station.nombre}, originStationKm=${candidate.distanceOriginStationKm}, stationDestinationKm=${candidate.distanceStationDestinationKm}, distanceToRouteMeters=${candidate.distanceToRouteMeters}, approxDetourKm=${candidate.approxDetourKm}"
            )
            val plan = buildChargeStopPlanForStation(
                context = context,
                station = candidate.station
            ) ?: run {
                Log.w(
                    ROUTE_LOG_TAG,
                    "Charging candidate rejected. stationId=${candidate.station.id}, stationName=${candidate.station.nombre}"
                )
                continue
            }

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
        if (!canReachDestinationFromStationApproximately(context, station)) {
            Log.w(
                ROUTE_LOG_TAG,
                "Station rejected before API call: destination cannot be reached approximately from station within max target battery. stationId=${station.id}, stationName=${station.nombre}, maxTargetBattery=$MAX_CHARGING_TARGET_BATTERY_PERCENT"
            )
            return null
        }

        val manualOrigin = context.manualOriginWaypoint
        val stationBeforeManualOrigin = if (manualOrigin != null) {
            isStationBeforeManualOrigin(context, station)
        } else {
            false
        }

        if (manualOrigin != null) {
            val shouldChargeBeforeManualOrigin = shouldChargeBeforeManualOrigin(context)
            if (shouldChargeBeforeManualOrigin != stationBeforeManualOrigin) {
                Log.w(
                    ROUTE_LOG_TAG,
                    "Station rejected: wrong segment for manual-origin route. stationId=${station.id}, stationName=${station.nombre}, shouldChargeBeforeManualOrigin=$shouldChargeBeforeManualOrigin, stationBeforeManualOrigin=$stationBeforeManualOrigin"
                )
                return null
            }
        }

        val routeViaStation = try {
            if (manualOrigin == null) {
                routeRepository.fetchRoute(
                    originLat = context.origin.latitude,
                    originLng = context.origin.longitude,
                    destLat = context.destination.latitude,
                    destLng = context.destination.longitude,
                    intermediateLat = station.latitud,
                    intermediateLng = station.longitud,
                    apiKey = context.apiKey
                )
            } else if (stationBeforeManualOrigin) {
                routeRepository.fetchRoute(
                    originLat = context.origin.latitude,
                    originLng = context.origin.longitude,
                    destLat = context.destination.latitude,
                    destLng = context.destination.longitude,
                    intermediateLat = station.latitud,
                    intermediateLng = station.longitud,
                    secondIntermediateLat = manualOrigin.latitude,
                    secondIntermediateLng = manualOrigin.longitude,
                    apiKey = context.apiKey
                )
            } else {
                routeRepository.fetchRoute(
                    originLat = context.origin.latitude,
                    originLng = context.origin.longitude,
                    destLat = context.destination.latitude,
                    destLng = context.destination.longitude,
                    intermediateLat = manualOrigin.latitude,
                    intermediateLng = manualOrigin.longitude,
                    secondIntermediateLat = station.latitud,
                    secondIntermediateLng = station.longitud,
                    apiKey = context.apiKey
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(
                ROUTE_LOG_TAG,
                "Station rejected because route via station API failed: ${e.message ?: "unknown error"}. stationId=${station.id}, stationName=${station.nombre}, origin=${context.origin}, dest=${context.destination}",
                e
            )
            return null
        }

        val leg1DistanceKm = routeViaStation.leg1DistanceKm
        val leg2DistanceKm = routeViaStation.leg2DistanceKm
        val leg3DistanceKm = routeViaStation.leg3DistanceKm

        val distanceToStationKm = when {
            manualOrigin == null -> leg1DistanceKm
            stationBeforeManualOrigin -> leg1DistanceKm
            else -> listOfNotNull(leg1DistanceKm, leg2DistanceKm).takeIf { it.size == 2 }?.sum()
        } ?: run {
            Log.e(
                ROUTE_LOG_TAG,
                "Station rejected: route via station did not return enough leg distance before station. stationId=${station.id}, routeDistanceKm=${routeViaStation.distanceKm}, hasManualOrigin=${manualOrigin != null}, stationBeforeManualOrigin=$stationBeforeManualOrigin"
            )
            return null
        }

        val distanceAfterStationKm = when {
            manualOrigin == null -> leg2DistanceKm
            stationBeforeManualOrigin -> listOfNotNull(leg2DistanceKm, leg3DistanceKm)
                .takeIf { it.size == 2 }
                ?.sum()
            else -> leg3DistanceKm
        } ?: run {
            Log.e(
                ROUTE_LOG_TAG,
                "Station rejected: route via station did not return enough leg distance after station. stationId=${station.id}, routeDistanceKm=${routeViaStation.distanceKm}, hasManualOrigin=${manualOrigin != null}, stationBeforeManualOrigin=$stationBeforeManualOrigin"
            )
            return null
        }

        val minimumArrivalBatteryAtStation = getMinimumArrivalBatteryForChargingStation(
            batteryPercent = context.batteryPercent,
            reserveBatteryPercent = context.reserveBatteryPercent
        )

        val batteryAtStation = ConsumptionUtils.calculateBatteryAfterDistancePercent(
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            initialBatteryPercent = context.batteryPercent,
            distanceKm = distanceToStationKm,
            adjustedConsumptionKwh100km = context.adjustedConsumption
        )

        if (batteryAtStation < minimumArrivalBatteryAtStation) {
            Log.w(
                ROUTE_LOG_TAG,
                "Station rejected: battery at station is below minimum. stationId=${station.id}, batteryAtStation=$batteryAtStation, minimumArrivalBatteryAtStation=$minimumArrivalBatteryAtStation, distanceToStationKm=$distanceToStationKm"
            )
            return null
        }

        val requiredDepartureBattery =
            ConsumptionUtils.calculateRequiredDepartureBatteryPercent(
                batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                distanceKm = distanceAfterStationKm,
                adjustedConsumptionKwh100km = context.adjustedConsumption,
                reserveBatteryPercent = context.reserveBatteryPercent
            )

        if (requiredDepartureBattery > MAX_CHARGING_TARGET_BATTERY_PERCENT) {
            Log.w(
                ROUTE_LOG_TAG,
                "Station rejected: required departure battery exceeds max target. stationId=${station.id}, requiredDepartureBattery=$requiredDepartureBattery, maxTargetBattery=$MAX_CHARGING_TARGET_BATTERY_PERCENT, distanceAfterStationKm=$distanceAfterStationKm"
            )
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
            distanceKm = distanceAfterStationKm,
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
        Log.d(
            ROUTE_LOG_TAG,
            "Station plan OK. stationId=${station.id}, batteryAtStation=$batteryAtStation, requiredDepartureBattery=$requiredDepartureBattery, targetBattery=$targetBattery, chargingPowerKw=$chargingPowerKw, chargingMinutes=$chargingMinutes, finalBattery=$finalBattery, totalDurationWithCharging=$totalDurationWithCharging"
        )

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
     * Descarta estaciones que ni cargando al límite previsto podrían alcanzar el destino.
     */
    /**
     * Estima si la estacion queda antes del origen manual dentro de la ruta actual.
     */
    private fun isStationBeforeManualOrigin(
        context: PendingRouteContext,
        station: ChargingStation
    ): Boolean {
        val manualOrigin = context.manualOriginWaypoint ?: return false

        val stationPosition = LatLng(station.latitud, station.longitud)
        val originManualKm = SphericalUtil.computeDistanceBetween(
            context.origin,
            manualOrigin
        ) / 1000.0
        val manualDestinationKm = SphericalUtil.computeDistanceBetween(
            manualOrigin,
            context.destination
        ) / 1000.0
        val beforeManualDetourKm =
            SphericalUtil.computeDistanceBetween(context.origin, stationPosition) / 1000.0 +
                    SphericalUtil.computeDistanceBetween(stationPosition, manualOrigin) / 1000.0 -
                    originManualKm
        val afterManualDetourKm =
            SphericalUtil.computeDistanceBetween(manualOrigin, stationPosition) / 1000.0 +
                    SphericalUtil.computeDistanceBetween(stationPosition, context.destination) / 1000.0 -
                    manualDestinationKm

        return beforeManualDetourKm <= afterManualDetourKm
    }

    /**
     * Decide si la parada debe estar antes del origen manual o despues de el.
     */
    private fun shouldChargeBeforeManualOrigin(context: PendingRouteContext): Boolean {
        val manualOriginDistanceKm = context.directRoute.leg1DistanceKm
            ?: context.manualOriginWaypoint?.let { manualOrigin ->
                SphericalUtil.computeDistanceBetween(context.origin, manualOrigin) / 1000.0
            }
            ?: return false

        val batteryAtManualOrigin = ConsumptionUtils.calculateBatteryAfterDistancePercent(
            batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
            initialBatteryPercent = context.batteryPercent,
            distanceKm = manualOriginDistanceKm,
            adjustedConsumptionKwh100km = context.adjustedConsumption
        )

        Log.d(
            ROUTE_LOG_TAG,
            "Manual-origin charging segment decision. manualOriginDistanceKm=$manualOriginDistanceKm, batteryAtManualOrigin=$batteryAtManualOrigin, reserveBatteryPercent=${context.reserveBatteryPercent}"
        )

        return batteryAtManualOrigin < context.reserveBatteryPercent
    }

    private fun canReachDestinationFromStationApproximately(
        context: PendingRouteContext,
        station: ChargingStation
    ): Boolean {
        val stationPosition = LatLng(station.latitud, station.longitud)
        val straightDistanceKm =
            SphericalUtil.computeDistanceBetween(stationPosition, context.destination) / 1000.0

        val requiredDepartureBattery =
            ConsumptionUtils.calculateRequiredDepartureBatteryPercent(
                batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                distanceKm = straightDistanceKm,
                adjustedConsumptionKwh100km = context.adjustedConsumption,
                reserveBatteryPercent = context.reserveBatteryPercent
            )

        Log.d(
            ROUTE_LOG_TAG,
            "Approx station-destination check. stationId=${station.id}, straightDistanceKm=$straightDistanceKm, requiredDepartureBattery=$requiredDepartureBattery, maxTargetBattery=$MAX_CHARGING_TARGET_BATTERY_PERCENT"
        )

        return requiredDepartureBattery <= MAX_CHARGING_TARGET_BATTERY_PERCENT
    }

    /**
     * Calcula una ruta hasta la estación alcanzable más cercana.
     */
    fun calculateRouteToNearestReachableStation() {
        val context = pendingRouteContext

        if (context == null) {
            Log.e(
                ROUTE_LOG_TAG,
                "Route to nearest reachable station failed before planning: pendingRouteContext is null."
            )
            publishMessage(MapUserMessage(MapUserMessageType.NO_PENDING_ROUTE))
            return
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Route to nearest reachable station requested. origin=${context.origin}, battery=${context.batteryPercent}, connector=${context.vehicle.conectorCarga}, stationCount=${getAvailableChargingStations().size}"
        )

        launchRouteCalculation { requestId ->
            try {
                val stationCandidates = ChargingStationSelector.findNearestReachableStations(
                    stations = getAvailableChargingStations(),
                    origin = context.origin,
                    batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                    batteryPercent = context.batteryPercent,
                    adjustedConsumptionKwh100km = context.adjustedConsumption,
                    vehicleConnector = context.vehicle.conectorCarga,
                    maxResults = MAX_NEAREST_STATION_ROUTE_ATTEMPTS
                )
                ensureActiveRouteCalculation(requestId)

                if (stationCandidates.isEmpty()) {

                    Log.e(
                        ROUTE_LOG_TAG,
                        "Route to nearest reachable station failed: no compatible reachable station. requestId=$requestId, stationCount=${getAvailableChargingStations().size}, battery=${context.batteryPercent}, adjustedConsumption=${context.adjustedConsumption}, connector=${context.vehicle.conectorCarga}"
                    )
                    publishRoutePlanningFailure(RoutePlanningFailure.NO_REACHABLE_STATION)
                    return@launchRouteCalculation
                }

                var selectedStation: ChargingStation? = null
                var selectedRoute: RouteApiResult? = null
                var selectedBatteryAtStation: Int? = null

                for ((index, station) in stationCandidates.withIndex()) {
                    Log.d(
                        ROUTE_LOG_TAG,
                        "Nearest reachable station candidate selected. requestId=$requestId, attempt=${index + 1}/$MAX_NEAREST_STATION_ROUTE_ATTEMPTS, stationId=${station.id}, stationName=${station.nombre}, stationLat=${station.latitud}, stationLng=${station.longitud}"
                    )

                    val routeToStation = try {
                        routeRepository.fetchRoute(
                            originLat = context.origin.latitude,
                            originLng = context.origin.longitude,
                            destLat = station.latitud,
                            destLng = station.longitud,
                            apiKey = context.apiKey
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(
                            ROUTE_LOG_TAG,
                            "Nearest reachable station candidate route API failed. requestId=$requestId, attempt=${index + 1}/$MAX_NEAREST_STATION_ROUTE_ATTEMPTS, stationId=${station.id}, stationName=${station.nombre}, error=${e.message ?: "unknown error"}",
                            e
                        )
                        continue
                    }
                    ensureActiveRouteCalculation(requestId)

                    val batteryAtStation = ConsumptionUtils.calculateBatteryAfterDistancePercent(
                        batteryCapacityKwh = context.vehicle.bateriaMaximaKwh,
                        initialBatteryPercent = context.batteryPercent,
                        distanceKm = routeToStation.distanceKm,
                        adjustedConsumptionKwh100km = context.adjustedConsumption
                    )

                    if (batteryAtStation < MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT) {
                        Log.e(
                            ROUTE_LOG_TAG,
                            "Nearest reachable station candidate rejected after API route: battery at station is below emergency minimum. requestId=$requestId, attempt=${index + 1}/$MAX_NEAREST_STATION_ROUTE_ATTEMPTS, stationId=${station.id}, batteryAtStation=$batteryAtStation, minimum=$MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT, routeDistanceKm=${routeToStation.distanceKm}"
                        )
                        continue
                    }

                    selectedStation = station
                    selectedRoute = routeToStation
                    selectedBatteryAtStation = batteryAtStation
                    break
                }

                val station = selectedStation
                val routeToStation = selectedRoute
                val batteryAtStation = selectedBatteryAtStation

                if (station == null || routeToStation == null || batteryAtStation == null) {
                    Log.e(
                        ROUTE_LOG_TAG,
                        "Route to nearest station failed: no candidate was confirmed by route API. requestId=$requestId, attempts=${stationCandidates.size}, maxAttempts=$MAX_NEAREST_STATION_ROUTE_ATTEMPTS"
                    )
                    publishRoutePlanningFailure(RoutePlanningFailure.NO_REACHABLE_STATION)
                    return@launchRouteCalculation
                }

                Log.d(
                    ROUTE_LOG_TAG,
                    "Route to nearest station OK. requestId=$requestId, stationId=${station.id}, distanceKm=${routeToStation.distanceKm}, durationMin=${routeToStation.durationMin}, batteryAtStation=$batteryAtStation"
                )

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
                    chargingStationName = station.nombre,
                    activeDestinationLat = station.latitud,
                    activeDestinationLng = station.longitud,
                    activeDestinationTitle = station.nombre
                )

                publishRoutePolyline(routeToStation.encodedPolyline)
                publishRouteCalculation(calculation)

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

                publishMessage(MapUserMessage(
                    type = MapUserMessageType.ROUTE_TO_CHARGING_STATION_CALCULATED,
                    value = station.nombre
                ))

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Route to nearest station failed with exception: ${e.message ?: "unknown error"}. origin=${context.origin}, battery=${context.batteryPercent}",
                    e
                )
                publishMessage(MapUserMessage(MapUserMessageType.ROUTE_TO_STATION_ERROR))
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
                postMessage(MapUserMessage(MapUserMessageType.PLACE_SAVED_SUCCESS))
            },
            onError = {
                postMessage(MapUserMessage(MapUserMessageType.PLACE_SAVE_ERROR))
            }
        )
    }

    /**
     * Guarda la ruta calculada actual en el historial.
     */
    fun saveCurrentRoute() {
        val route = _lastRouteData.value

        if (route == null) {
            Log.e(ROUTE_LOG_TAG, "Save route failed: _lastRouteData is null, there is no calculated route to save.")
            postMessage(MapUserMessage(MapUserMessageType.NO_CURRENT_ROUTE_TO_SAVE))
            return
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Saving current route. origin=${route.origenNombre}, destination=${route.destinoNombre}, distanceKm=${route.distanciaKm}, durationMin=${route.duracionMin}, mode=${route.routeResultMode}"
        )

        routeRepository.saveRoute(
            route,
            onSuccess = {
                Log.d(ROUTE_LOG_TAG, "Save route OK. destination=${route.destinoNombre}")
                postMessage(MapUserMessage(MapUserMessageType.ROUTE_SAVED_SUCCESS))
            },
            onError = {
                Log.e(ROUTE_LOG_TAG, "Save route failed in repository: $it")
                postMessage(MapUserMessage(MapUserMessageType.ROUTE_SAVE_ERROR))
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
        val stations = getAvailableChargingStations()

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

    private fun getAvailableChargingStations(): List<ChargingStation> {
        return _chargingStations.value.orEmpty()
            .ifEmpty { AppSessionCache.chargingStations }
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
                    Log.d(
                        ROUTE_LOG_TAG,
                        "Temperature fetch OK for route calculation. lat=$lat, lng=$lng, temperature=$temperature"
                    )
                    continuation.resume(
                        TemperatureFetchResult(
                            temperature = temperature,
                            usedNeutralValue = false
                        )
                    )
                },
                onError = { error ->
                    Log.w(
                        ROUTE_LOG_TAG,
                        "Temperature fetch failed for route calculation; using neutral temperature. lat=$lat, lng=$lng, neutralTemperature=$DEFAULT_NEUTRAL_TEMPERATURE, error=$error"
                    )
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
        private const val MAX_CHARGING_TARGET_BATTERY_PERCENT = 90
        private const val MAX_NEAREST_STATION_ROUTE_ATTEMPTS = 3
        private const val FAVORITE_MATCH_RADIUS_METERS = 20f
        private const val STATION_MATCH_RADIUS_METERS = 50f
        private const val ROUTE_LOG_TAG = "RouteDebug"
    }
}

/**
 * Evento consumible una sola vez para evitar que rutas, dialogos y mensajes antiguos
 * se repitan cuando se recrea el fragment.
 */
class Event<out T>(private val content: T) {
    private var hasBeenHandled = false

    fun getContentIfNotHandled(): T? {
        if (hasBeenHandled) {
            return null
        }

        hasBeenHandled = true
        return content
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
    val manualOriginWaypoint: LatLng?,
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
