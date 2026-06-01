package com.example.electroroutecyl.data.model

/**
 * Punto de carga eléctrico mostrado y usado en la planificación de rutas.
 */
data class ChargingStation(
    val id: String = "",
    val nombre: String = "",
    val direccion: String = "",
    val municipio: String = "",
    val provincia: String = "",
    val latitud: Double = 0.0,
    val longitud: Double = 0.0,
    val operador: String = "",
    val tipoConector: List<String> = emptyList(),
    val numeroPuntosCarga: Int? = null,
    val ultimaActualizacion: Long? = null
)
