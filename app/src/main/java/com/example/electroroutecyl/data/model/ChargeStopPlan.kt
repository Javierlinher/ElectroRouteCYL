package com.example.electroroutecyl.data.model

/**
 * Planifica una parada de carga dentro de una ruta calculada.
 */
data class ChargeStopPlan(
    val station: ChargingStation,
    val route: RouteApiResult,
    val batteryAtStationPercent: Int,
    val targetBatteryAfterChargePercent: Int,
    val estimatedChargingMinutes: Int,
    val totalDurationWithChargingMin: Int,
    val estimatedFinalBatteryPercent: Int
)
