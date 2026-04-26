package com.example.electroroutecyl.data.model

data class InsufficientBatteryInfo(
    val estimatedArrivalBatteryPercent: Int,
    val reserveBatteryPercent: Int,
    val distanceKm: Double,
    val estimatedRangeKm: Double
)