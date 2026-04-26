package com.example.electroroutecyl.utils

import com.example.electroroutecyl.data.model.RouteType
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

object ConsumptionUtils {

    fun getAverageTemperature(originTemperature: Double, destinationTemperature: Double): Double {
        return (originTemperature + destinationTemperature) / 2.0
    }

    fun getTemperatureMultiplier(temperature: Double): Double {
        return when {
            temperature < 0.0 -> 1.35
            temperature < 10.0 -> 1.18
            temperature < 20.0 -> 1.05
            temperature <= 30.0 -> 1.00
            else -> 1.08
        }
    }

    fun getRouteTypeMultiplier(routeType: RouteType): Double {
        return when (routeType) {
            RouteType.CITY -> 0.98
            RouteType.MIXED -> 1.00
            RouteType.HIGHWAY -> 1.18
        }
    }

    fun applyTemperatureFactor(baseConsumption: Double, averageTemperature: Double): Double {
        return baseConsumption * getTemperatureMultiplier(averageTemperature)
    }

    fun applyRouteTypeFactor(consumption: Double, routeType: RouteType): Double {
        return consumption * getRouteTypeMultiplier(routeType)
    }

    fun calculateAdjustedConsumption(
        baseConsumption: Double,
        averageTemperature: Double,
        routeType: RouteType
    ): Double {
        return baseConsumption *
                getTemperatureMultiplier(averageTemperature) *
                getRouteTypeMultiplier(routeType)
    }

    fun calculateAvailableEnergy(
        batteryCapacityKwh: Double,
        batteryPercent: Int
    ): Double {
        return batteryCapacityKwh * batteryPercent / 100.0
    }

    fun calculateRange(
        availableEnergyKwh: Double,
        adjustedConsumptionKwh100km: Double
    ): Double {
        if (adjustedConsumptionKwh100km <= 0.0) return 0.0
        return availableEnergyKwh / adjustedConsumptionKwh100km * 100.0
    }

    fun calculateRouteConsumption(
        distanceKm: Double,
        adjustedConsumptionKwh100km: Double
    ): Double {
        return distanceKm * adjustedConsumptionKwh100km / 100.0
    }

    fun calculateArrivalBatteryPercent(
        batteryCapacityKwh: Double,
        availableEnergyKwh: Double,
        routeConsumptionKwh: Double
    ): Int {
        if (batteryCapacityKwh <= 0.0) return 0

        val remainingEnergy = availableEnergyKwh - routeConsumptionKwh
        val percent = remainingEnergy / batteryCapacityKwh * 100.0

        return percent.roundToInt().coerceIn(0, 100)
    }

    fun calculateBatteryAfterDistancePercent(
        batteryCapacityKwh: Double,
        initialBatteryPercent: Int,
        distanceKm: Double,
        adjustedConsumptionKwh100km: Double
    ): Int {
        val availableEnergy = calculateAvailableEnergy(batteryCapacityKwh, initialBatteryPercent)
        val consumption = calculateRouteConsumption(distanceKm, adjustedConsumptionKwh100km)

        return calculateArrivalBatteryPercent(
            batteryCapacityKwh = batteryCapacityKwh,
            availableEnergyKwh = availableEnergy,
            routeConsumptionKwh = consumption
        )
    }

    fun getReserveBatteryPercent(averageTemperature: Double): Int {
        return if (averageTemperature < 5.0) {
            20
        } else {
            15
        }
    }

    fun calculateRequiredDepartureBatteryPercent(
        batteryCapacityKwh: Double,
        distanceKm: Double,
        adjustedConsumptionKwh100km: Double,
        reserveBatteryPercent: Int
    ): Int {
        if (batteryCapacityKwh <= 0.0) return 100

        val energyNeeded = calculateRouteConsumption(distanceKm, adjustedConsumptionKwh100km)
        val percentNeeded = energyNeeded / batteryCapacityKwh * 100.0

        return ceil(percentNeeded + reserveBatteryPercent + 5).toInt().coerceIn(0, 100)
    }

    fun calculateChargingTimeMinutes(
        batteryCapacityKwh: Double,
        startBatteryPercent: Int,
        targetBatteryPercent: Int,
        chargingPowerKw: Double
    ): Int {
        if (batteryCapacityKwh <= 0.0 || chargingPowerKw <= 0.0) return 0

        val start = startBatteryPercent.coerceIn(0, 100)
        val target = targetBatteryPercent.coerceIn(0, 100)

        if (target <= start) return 0

        val normalEnd = target.coerceAtMost(80)
        val slowStart = max(start, 80)

        val energyUntil80 = if (normalEnd > start) {
            batteryCapacityKwh * (normalEnd - start) / 100.0
        } else {
            0.0
        }

        val energyAfter80 = if (target > slowStart) {
            batteryCapacityKwh * (target - slowStart) / 100.0
        } else {
            0.0
        }

        val hours =
            (energyUntil80 / chargingPowerKw) +
                    (2.0 * energyAfter80 / chargingPowerKw)

        return ceil(hours * 60.0).toInt()
    }
}