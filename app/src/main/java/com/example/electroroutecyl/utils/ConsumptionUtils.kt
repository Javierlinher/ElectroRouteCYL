package com.example.electroroutecyl.utils

import com.example.electroroutecyl.data.model.RouteType
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Calcula consumo, autonomía y tiempos de carga para vehículos eléctricos.
 */
object ConsumptionUtils {

    /**
     * Calcula la temperatura media entre origen y destino de la ruta.
     */
    fun getAverageTemperature(originTemperature: Double, destinationTemperature: Double): Double {
        return (originTemperature + destinationTemperature) / 2.0
    }

    /**
     * Devuelve el factor de consumo asociado a la temperatura.
     */
    fun getTemperatureMultiplier(temperature: Double): Double {
        return when {
            temperature < 0.0 -> 1.35
            temperature < 10.0 -> 1.18
            temperature < 20.0 -> 1.05
            temperature <= 30.0 -> 1.00
            else -> 1.08
        }
    }

    /**
     * Devuelve el factor de consumo según tipo de conducción.
     */
    fun getRouteTypeMultiplier(routeType: RouteType): Double {
        return when (routeType) {
            RouteType.CITY -> 0.98
            RouteType.MIXED -> 1.00
            RouteType.HIGHWAY -> 1.18
        }
    }

    /**
     * Aplica al consumo base el ajuste por temperatura media.
     */
    fun applyTemperatureFactor(baseConsumption: Double, averageTemperature: Double): Double {
        return baseConsumption * getTemperatureMultiplier(averageTemperature)
    }

    /**
     * Aplica al consumo el ajuste por tipo de ruta.
     */
    fun applyRouteTypeFactor(consumption: Double, routeType: RouteType): Double {
        return consumption * getRouteTypeMultiplier(routeType)
    }

    /**
     * Calcula consumo final combinando temperatura y tipo de ruta.
     */
    fun calculateAdjustedConsumption(
        baseConsumption: Double,
        averageTemperature: Double,
        routeType: RouteType
    ): Double {
        return baseConsumption *
                getTemperatureMultiplier(averageTemperature) *
                getRouteTypeMultiplier(routeType)
    }

    /**
     * Calcula la energía útil disponible según batería y degradación.
     */
    fun calculateAvailableEnergy(
        batteryCapacityKwh: Double,
        batteryPercent: Int
    ): Double {
        return batteryCapacityKwh * batteryPercent / 100.0
    }

    /**
     * Calcula la autonomía estimada a partir de energía y consumo.
     */
    fun calculateRange(
        availableEnergyKwh: Double,
        adjustedConsumptionKwh100km: Double
    ): Double {
        if (adjustedConsumptionKwh100km <= 0.0) return 0.0
        return availableEnergyKwh / adjustedConsumptionKwh100km * 100.0
    }

    /**
     * Calcula la energía necesaria para cubrir la distancia de ruta.
     */
    fun calculateRouteConsumption(
        distanceKm: Double,
        adjustedConsumptionKwh100km: Double
    ): Double {
        return distanceKm * adjustedConsumptionKwh100km / 100.0
    }

    /**
     * Estima el porcentaje de batería restante al llegar al destino.
     */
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

    /**
     * Estima batería restante tras recorrer una distancia concreta.
     */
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

    /**
     * Devuelve la reserva de batería recomendada según temperatura.
     */
    fun getReserveBatteryPercent(averageTemperature: Double): Int {
        return if (averageTemperature < 5.0) {
            20
        } else {
            15
        }
    }

    /**
     * Calcula la batería mínima de salida para llegar con reserva.
     */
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

    /**
     * Estima minutos de carga necesarios entre dos porcentajes de batería.
     */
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
