package com.example.electroroutecyl.data.model

/**
 * Vehículo eléctrico del usuario con sus datos de autonomía y carga.
 */
data class Vehicle(
    val id: String = "",
    val nombreVisible: String = "",
    val marca: String = "",
    val modelo: String = "",
    val bateriaMaximaKwh: Double = 0.0,
    val consumoMedioKwh100km: Double = 0.0,
    val esPersonalizado: Boolean = false,
    val catalogVehicleId: String? = null,

    // Datos de carga
    val conectorCarga: String = "CCS",
    val potenciaCargaKw: Double = 50.0
)
