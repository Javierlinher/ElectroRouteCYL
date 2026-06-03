package com.example.electroroutecyl.utils

import com.example.electroroutecyl.data.model.ChargingStation
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.PolyUtil
import com.google.maps.android.SphericalUtil
import kotlin.math.min

/**
 * Selecciona estaciones útiles según ruta, autonomía y conectores del vehículo.
 */
object ChargingStationSelector {

    private const val MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT = 1

    /**
     * Candidato de estación con métricas de distancia y viabilidad para la ruta.
     */
    data class StationCandidate(
        val station: ChargingStation,
        val distanceOriginStationKm: Double,
        val distanceStationDestinationKm: Double,
        val distanceToRouteMeters: Double,
        val approxDetourKm: Double,
        val ratioApprox: Double
    )

    /**
     * Busca estaciones útiles que permitan avanzar en la ruta planificada.
     */
    fun findUsefulCandidates(
        stations: List<ChargingStation>,
        origin: LatLng,
        destination: LatLng,
        routePolylinePoints: List<LatLng>,
        directDistanceKm: Double,
        batteryCapacityKwh: Double,
        batteryPercent: Int,
        adjustedConsumptionKwh100km: Double,
        reserveBatteryPercent: Int,
        vehicleConnector: String,
        maxResults: Int = 5
    ): List<StationCandidate> {
        val candidatesWithProgressRule = filterCandidates(
            stations = stations,
            origin = origin,
            destination = destination,
            routePolylinePoints = routePolylinePoints,
            directDistanceKm = directDistanceKm,
            batteryCapacityKwh = batteryCapacityKwh,
            batteryPercent = batteryPercent,
            adjustedConsumptionKwh100km = adjustedConsumptionKwh100km,
            reserveBatteryPercent = reserveBatteryPercent,
            vehicleConnector = vehicleConnector,
            applyProgressRule = true
        )

        val finalCandidates = if (candidatesWithProgressRule.isNotEmpty()) {
            candidatesWithProgressRule
        } else {
            filterCandidates(
                stations = stations,
                origin = origin,
                destination = destination,
                routePolylinePoints = routePolylinePoints,
                directDistanceKm = directDistanceKm,
                batteryCapacityKwh = batteryCapacityKwh,
                batteryPercent = batteryPercent,
                adjustedConsumptionKwh100km = adjustedConsumptionKwh100km,
                reserveBatteryPercent = reserveBatteryPercent,
                vehicleConnector = vehicleConnector,
                applyProgressRule = false
            )
        }

        return finalCandidates
            .sortedWith(
                compareBy<StationCandidate> { it.approxDetourKm }
                    .thenBy { it.distanceToRouteMeters }
            )
            .take(maxResults)
    }

    /**
     * Localiza la estación alcanzable más cercana desde la posición actual.
     */
    fun findNearestReachableStation(
        stations: List<ChargingStation>,
        origin: LatLng,
        batteryCapacityKwh: Double,
        batteryPercent: Int,
        adjustedConsumptionKwh100km: Double,
        vehicleConnector: String
    ): ChargingStation? {
        return findNearestReachableStations(
            stations = stations,
            origin = origin,
            batteryCapacityKwh = batteryCapacityKwh,
            batteryPercent = batteryPercent,
            adjustedConsumptionKwh100km = adjustedConsumptionKwh100km,
            vehicleConnector = vehicleConnector,
            maxResults = 1
        ).firstOrNull()
    }

    /**
     * Localiza varias estaciones alcanzables ordenadas por cercania aproximada.
     */
    fun findNearestReachableStations(
        stations: List<ChargingStation>,
        origin: LatLng,
        batteryCapacityKwh: Double,
        batteryPercent: Int,
        adjustedConsumptionKwh100km: Double,
        vehicleConnector: String,
        maxResults: Int
    ): List<ChargingStation> {
        return stations
            .filter { hasValidCoordinates(it) }
            .filter { isCompatibleWithVehicle(it, vehicleConnector) }
            .map { station ->
                val stationPosition = LatLng(station.latitud, station.longitud)
                val distanceKm = distanceKm(origin, stationPosition)

                val batteryAtStation = ConsumptionUtils.calculateBatteryAfterDistancePercent(
                    batteryCapacityKwh = batteryCapacityKwh,
                    initialBatteryPercent = batteryPercent,
                    distanceKm = distanceKm,
                    adjustedConsumptionKwh100km = adjustedConsumptionKwh100km
                )

                Triple(station, distanceKm, batteryAtStation)
            }
            .filter { (_, _, batteryAtStation) ->
                batteryAtStation >= MIN_EMERGENCY_ARRIVAL_BATTERY_PERCENT
            }
            .sortedBy { (_, distanceKm, _) ->
                distanceKm
            }
            .take(maxResults)
            .map { (station, _, _) -> station }
    }

    /**
     * Filtra estaciones por alcance, compatibilidad, progreso y cercanía a ruta.
     */
    private fun filterCandidates(
        stations: List<ChargingStation>,
        origin: LatLng,
        destination: LatLng,
        routePolylinePoints: List<LatLng>,
        directDistanceKm: Double,
        batteryCapacityKwh: Double,
        batteryPercent: Int,
        adjustedConsumptionKwh100km: Double,
        reserveBatteryPercent: Int,
        vehicleConnector: String,
        applyProgressRule: Boolean
    ): List<StationCandidate> {
        if (directDistanceKm <= 0.0) return emptyList()

        val corridorMeters = getCorridorMeters(directDistanceKm)

        val progressMinKm = if (applyProgressRule) {
            getMinimumProgressKm(
                batteryPercent = batteryPercent,
                batteryCapacityKwh = batteryCapacityKwh,
                adjustedConsumptionKwh100km = adjustedConsumptionKwh100km,
                reserveBatteryPercent = reserveBatteryPercent
            )
        } else {
            0.0
        }

        val minimumArrivalBatteryAtStation = getMinimumArrivalBatteryForStation(
            batteryPercent = batteryPercent,
            reserveBatteryPercent = reserveBatteryPercent
        )

        val directApproxKm = distanceKm(origin, destination)

        return stations.mapNotNull { station ->
            if (!hasValidCoordinates(station)) return@mapNotNull null
            if (!isCompatibleWithVehicle(station, vehicleConnector)) return@mapNotNull null

            val stationPosition = LatLng(station.latitud, station.longitud)

            val distanceToRouteMeters = minDistanceToPolylineMeters(
                point = stationPosition,
                polyline = routePolylinePoints
            )

            if (distanceToRouteMeters > corridorMeters) return@mapNotNull null

            val originStationKm = distanceKm(origin, stationPosition)
            val stationDestinationKm = distanceKm(stationPosition, destination)

            if (applyProgressRule && originStationKm < progressMinKm) {
                return@mapNotNull null
            }

            val batteryAtStation = ConsumptionUtils.calculateBatteryAfterDistancePercent(
                batteryCapacityKwh = batteryCapacityKwh,
                initialBatteryPercent = batteryPercent,
                distanceKm = originStationKm,
                adjustedConsumptionKwh100km = adjustedConsumptionKwh100km
            )

            if (batteryAtStation < minimumArrivalBatteryAtStation) {
                return@mapNotNull null
            }

            val approxTotalKm = originStationKm + stationDestinationKm
            val approxDetourKm = approxTotalKm - directApproxKm
            val ratioApprox = approxTotalKm / directApproxKm

            if (ratioApprox > 1.25) return@mapNotNull null
            if (approxDetourKm > 50.0) return@mapNotNull null

            StationCandidate(
                station = station,
                distanceOriginStationKm = originStationKm,
                distanceStationDestinationKm = stationDestinationKm,
                distanceToRouteMeters = distanceToRouteMeters,
                approxDetourKm = approxDetourKm,
                ratioApprox = ratioApprox
            )
        }
    }

    /**
     * Calcula la batería mínima de llegada exigida para una estación.
     */
    private fun getMinimumArrivalBatteryForStation(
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
     * Comprueba si la estación ofrece un conector compatible con el vehículo.
     */
    private fun isCompatibleWithVehicle(
        station: ChargingStation,
        vehicleConnector: String
    ): Boolean {
        val connector = normalizeConnector(vehicleConnector)

        if (connector.isBlank()) {
            return true
        }

        val stationConnectors = station.tipoConector.map { normalizeConnector(it) }

        return when {
            connector.contains("ccs") -> {
                stationConnectors.any {
                    it.contains("ccs") || it.contains("combo")
                }
            }

            connector.contains("chademo") -> {
                stationConnectors.any {
                    it.contains("chademo")
                }
            }

            connector.contains("type2") ||
                    connector.contains("type 2") ||
                    connector.contains("mennekes") -> {
                stationConnectors.any {
                    it.contains("type2") ||
                            it.contains("type 2") ||
                            it.contains("mennekes")
                }
            }

            else -> {
                stationConnectors.any {
                    it.contains(connector) || connector.contains(it)
                }
            }
        }
    }

    /**
     * Normaliza nombres de conectores para comparar catálogo y estaciones.
     */
    private fun normalizeConnector(value: String): String {
        return value
            .lowercase()
            .replace(" ", "")
            .replace("-", "")
            .replace("_", "")
            .replace("(", "")
            .replace(")", "")
            .replace("/", "")
            .replace(".", "")
            .trim()
    }

    /**
     * Calcula el ancho del corredor de búsqueda según distancia directa.
     */
    private fun getCorridorMeters(directDistanceKm: Double): Double {
        return when {
            directDistanceKm < 80.0 -> 5_000.0
            directDistanceKm <= 200.0 -> 10_000.0
            else -> 15_000.0
        }
    }

    /**
     * Define el avance mínimo exigido para considerar útil una estación.
     */
    private fun getMinimumProgressKm(
        batteryPercent: Int,
        batteryCapacityKwh: Double,
        adjustedConsumptionKwh100km: Double,
        reserveBatteryPercent: Int
    ): Double {
        val usableBatteryPercent = (batteryPercent - reserveBatteryPercent).coerceAtLeast(0)
        val usableEnergyKwh = batteryCapacityKwh * usableBatteryPercent / 100.0

        val usableRangeKm = if (adjustedConsumptionKwh100km > 0.0) {
            usableEnergyKwh / adjustedConsumptionKwh100km * 100.0
        } else {
            0.0
        }

        return when {
            batteryPercent < 50 -> 0.0
            batteryPercent < 80 -> min(60.0, usableRangeKm * 0.20)
            else -> min(120.0, usableRangeKm * 0.35)
        }
    }

    /**
     * Comprueba que una estación tenga coordenadas geográficas válidas.
     */
    private fun hasValidCoordinates(station: ChargingStation): Boolean {
        return station.latitud in -90.0..90.0 &&
                station.longitud in -180.0..180.0 &&
                station.latitud != 0.0 &&
                station.longitud != 0.0
    }

    /**
     * Calcula la distancia mínima entre una estación y la ruta dibujada.
     */
    private fun minDistanceToPolylineMeters(point: LatLng, polyline: List<LatLng>): Double {
        if (polyline.size < 2) return Double.MAX_VALUE

        var minDistance = Double.MAX_VALUE

        for (i in 0 until polyline.size - 1) {
            val distance = PolyUtil.distanceToLine(point, polyline[i], polyline[i + 1])
            if (distance < minDistance) {
                minDistance = distance
            }
        }

        return minDistance
    }

    /**
     * Calcula la distancia geodésica aproximada entre dos coordenadas.
     */
    private fun distanceKm(a: LatLng, b: LatLng): Double {
        return SphericalUtil.computeDistanceBetween(a, b) / 1000.0
    }
}
