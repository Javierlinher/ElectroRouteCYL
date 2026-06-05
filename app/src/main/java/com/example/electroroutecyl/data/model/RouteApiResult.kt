package com.example.electroroutecyl.data.model

/**
 * Resultado normalizado devuelto por el servicio externo de rutas.
 */
data class RouteApiResult(
    val encodedPolyline: String,
    val distanceKm: Double,
    val durationMin: Int,
    val leg1DistanceKm: Double? = null,
    val leg1DurationMin: Int? = null,
    val leg2DistanceKm: Double? = null,
    val leg2DurationMin: Int? = null,
    val leg3DistanceKm: Double? = null,
    val leg3DurationMin: Int? = null
)
