package com.example.electroroutecyl.data.model

/**
 * Vehículo disponible en el catálogo local de modelos eléctricos.
 */
data class CatalogVehicle(
    val id: String = "",
    val marca: String = "",
    val modelo: String = "",
    val nombre: String = "",
    val segmento: String = "",
    val categoria: String = "",
    val autonomiaElectricaKm: Int = 0,
    val consumoElectricoKwh100km: Double = 0.0,
    val fechaActualizacion: Long = 0L,

    // Valores por defecto porque el dataset IDAE no trae esta información
    val conectorCarga: String = "CCS",
    val potenciaCargaKw: Double = 50.0
)
