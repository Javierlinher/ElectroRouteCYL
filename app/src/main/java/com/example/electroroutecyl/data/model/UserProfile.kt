package com.example.electroroutecyl.data.model

/**
 * Perfil básico del usuario autenticado en la aplicación.
 */
data class UserProfile(
    val uid: String = "",
    val nombreVisible: String = "",
    val email: String = ""
)
