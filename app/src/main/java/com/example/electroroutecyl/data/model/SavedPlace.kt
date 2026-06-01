package com.example.electroroutecyl.data.model

/**
 * Lugar favorito guardado por el usuario para reutilizarlo en rutas.
 */
data class SavedPlace(
    val id: String = "",
    val nombre: String = "",
    val tipo: String = "",
    val direccion: String = "",
    val latitud: Double = 0.0,
    val longitud: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)
