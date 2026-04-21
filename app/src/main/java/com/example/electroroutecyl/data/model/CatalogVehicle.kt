package com.example.electroroutecyl.data.model

data class CatalogVehicle(
    val id: String = "",
    val marca: String = "",
    val modelo: String = "",
    val nombre: String = "",
    val segmento: String = "",
    val categoria: String = "",
    val autonomiaElectricaKm: Int = 0,
    val consumoElectricoKwh100km: Double = 0.0,
    val fechaActualizacion: Long? = null
)