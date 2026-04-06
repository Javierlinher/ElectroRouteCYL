package com.example.electroroutecyl.data.model

data class RouteCalculation(
    val distanceKm: Double,
    val durationMin: Int,
    val originTemperature: Double,
    val destinationTemperature: Double,
    val averageTemperature: Double,
    val adjustedConsumption: Double,
    val estimatedRangeKm: Double,
    val estimatedArrivalBatteryPercent: Int
)