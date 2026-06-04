package com.example.electroroutecyl.data.model

import java.io.Serializable

/**
 * Ruta guardada en el historial del usuario.
 */
data class RouteInfo(
    val id: String = "",

    val origenNombre: String = "",
    val origenLatitud: Double = 0.0,
    val origenLongitud: Double = 0.0,

    val destinoNombre: String = "",
    val destinoLatitud: Double = 0.0,
    val destinoLongitud: Double = 0.0,

    val distanciaKm: Double = 0.0,
    val duracionMin: Int = 0,
    val fechaGuardado: Long = System.currentTimeMillis(),

    val vehicleId: String? = null,

    // Datos técnicos del vehículo usado
    val vehicleName: String? = null,
    val vehicleBrand: String? = null,
    val vehicleModel: String? = null,
    val vehicleBatteryCapacityKwh: Double? = null,
    val vehicleBaseConsumptionKwh100km: Double? = null,
    val vehicleConnector: String? = null,

    // Datos de batería y consumo
    val initialBatteryPercent: Int? = null,
    val estimatedArrivalBatteryPercent: Int? = null,
    val reserveBatteryPercent: Int? = null,
    val adjustedConsumptionKwh100km: Double? = null,
    val estimatedRangeKm: Double? = null,
    val estimatedRouteConsumptionKwh: Double? = null,

    // Datos meteorológicos usados en el cálculo
    val originTemperature: Double? = null,
    val destinationTemperature: Double? = null,
    val averageTemperature: Double? = null,

    // Tipo de ruta y resultado
    val routeType: String? = null,
    val routeResultMode: String? = null,

    // Datos de estación de carga, si se ha usado una
    val chargingStationId: String? = null,
    val chargingStationName: String? = null,
    val batteryAtStationPercent: Int? = null,
    val targetBatteryAfterChargePercent: Int? = null,
    val estimatedChargingMinutes: Int? = null,
    val totalDurationWithChargingMin: Int? = null,
    val chargingPowerKw: Double? = null
) : Serializable
