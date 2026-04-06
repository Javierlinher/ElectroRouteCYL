package com.example.electroroutecyl.utils

import com.example.electroroutecyl.data.model.RouteType
import kotlin.math.roundToInt

object ConsumptionUtils {

    fun getAverageTemperature(originTemperature: Double, destinationTemperature: Double): Double {
        return (originTemperature + destinationTemperature) / 2.0
    }

    fun applyTemperatureFactor(baseConsumption: Double, averageTemperature: Double): Double {
        val factor = when {
            averageTemperature < 5.0 -> 1.15
            averageTemperature < 15.0 -> 1.08
            averageTemperature <= 25.0 -> 1.0
            else -> 1.05
        }

        return baseConsumption * factor
    }

    fun applyRouteTypeFactor(consumptionAfterTemperature: Double, routeType: RouteType): Double {
        val factor = when (routeType) {
            RouteType.CITY -> 1.08
            RouteType.MIXED -> 1.05
            RouteType.HIGHWAY -> 1.12
        }

        return consumptionAfterTemperature * factor
    }

    fun calculateAvailableEnergy(batteryMaxKwh: Double, batteryPercent: Int): Double {
        return batteryMaxKwh * (batteryPercent / 100.0)
    }

    fun calculateRange(availableEnergyKwh: Double, adjustedConsumptionKwh100km: Double): Double {
        if (adjustedConsumptionKwh100km <= 0.0) return 0.0
        return (availableEnergyKwh / adjustedConsumptionKwh100km) * 100.0
    }

    fun calculateRouteConsumption(distanceKm: Double, adjustedConsumptionKwh100km: Double): Double {
        return (distanceKm * adjustedConsumptionKwh100km) / 100.0
    }

    fun calculateArrivalBatteryPercent(
        batteryMaxKwh: Double,
        availableEnergyKwh: Double,
        routeConsumptionKwh: Double
    ): Int {
        if (batteryMaxKwh <= 0.0) return 0

        val remainingEnergy = (availableEnergyKwh - routeConsumptionKwh).coerceAtLeast(0.0)
        val percent = (remainingEnergy / batteryMaxKwh) * 100.0

        return percent.roundToInt().coerceIn(0, 100)
    }
}