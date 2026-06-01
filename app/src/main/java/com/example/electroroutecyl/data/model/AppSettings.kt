package com.example.electroroutecyl.data.model

/**
 * Preferencias de configuración asociadas al usuario actual.
 */
data class AppSettings(
    val margenSeguridadBateria: Int = 15,
    val conectorPreferido: String = "",
    val potenciaCargaDefectoKw: Double = 0.0,
    val ultimoVehiculoSeleccionadoId: String = "",
    val ultimaBateriaIntroducida: Int? = null
)
