package com.example.electroroutecyl.data.model

data class SavedPlace(
    val id: String = "",
    val nombre: String = "",
    val tipo: String = "",
    val latitud: Double = 0.0,
    val longitud: Double = 0.0,
    val direccion: String = ""
)