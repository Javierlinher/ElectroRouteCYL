package com.example.electroroutecyl.data.model

import java.io.Serializable

/**
 * Indica si la ruta calculada es directa o requiere una parada de carga.
 */
enum class RouteResultMode {
    DIRECT,
    DIRECT_LOW_BATTERY,
    VIA_CHARGING_STATION,
    TO_CHARGING_STATION
}

/**
 * Resumen técnico de una ruta calculada para un vehículo eléctrico.
 */
data class RouteCalculation(
    val distanceKm: Double = 0.0,
    val durationMin: Int = 0,
    val originTemperature: Double = 0.0,
    val destinationTemperature: Double = 0.0,
    val averageTemperature: Double = 0.0,
    val adjustedConsumption: Double = 0.0,
    val estimatedRangeKm: Double = 0.0,
    val estimatedArrivalBatteryPercent: Int = 0,
    val reserveBatteryPercent: Int = 15,
    val routeResultMode: RouteResultMode = RouteResultMode.DIRECT,
    val chargingStationName: String? = null,
    val activeDestinationLat: Double? = null,
    val activeDestinationLng: Double? = null,
    val activeDestinationTitle: String? = null,
    val batteryAtStationPercent: Int? = null,
    val targetBatteryAfterChargePercent: Int? = null,
    val estimatedChargingMinutes: Int? = null,
    val totalDurationWithChargingMin: Int? = null
) : Serializable
