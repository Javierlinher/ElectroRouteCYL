package com.example.electroroutecyl.data.model

/**
 * Detalle del cálculo cuando la batería no permite completar la ruta.
 */
data class InsufficientBatteryInfo(
    val estimatedArrivalBatteryPercent: Int,
    val reserveBatteryPercent: Int,
    val distanceKm: Double,
    val estimatedRangeKm: Double
)
