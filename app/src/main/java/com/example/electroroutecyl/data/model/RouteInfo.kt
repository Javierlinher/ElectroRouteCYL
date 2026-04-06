package com.example.electroroutecyl.data.model

data class RouteInfo(
    val id: String = "",
    val origenNombre: String = "",
    val origenLatitud: Double = 0.0,
    val origenLongitud: Double = 0.0,
    val destinoNombre: String = "",
    val destinoLatitud: Double = 0.0,
    val destinoLongitud: Double = 0.0,
    val distanciaKm: Double = 0.0,
    val duracionMin: Int = 0,
    val fechaGuardado: Long = System.currentTimeMillis(),
    val vehicleId: String? = null
)