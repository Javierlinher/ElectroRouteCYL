package com.example.electroroutecyl.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser

/**
 * Servicio que encapsula las operaciones de autenticación con Firebase.
 */
class FirebaseAuthService {

    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /**
     * Devuelve el usuario autenticado actualmente en Firebase.
     */
    fun getCurrentUser(): FirebaseUser? {
        return auth.currentUser
    }

    /**
     * Indica si Firebase mantiene una sesión de usuario activa.
     */
    fun isUserLoggedIn(): Boolean {
        return auth.currentUser != null
    }

    /**
     * Inicia sesión en Firebase con email y contraseña.
     */
    fun login(
        email: String,
        password: String,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit
    ) {
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) {
                    onSuccess(user)
                } else {
                    onError("No se pudo obtener el usuario autenticado.")
                }
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al iniciar sesión.")
            }
    }

    /**
     * Crea una cuenta en Firebase con email y contraseña.
     */
    fun register(
        email: String,
        password: String,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit
    ) {
        auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) {
                    onSuccess(user)
                } else {
                    onError("No se pudo obtener el usuario registrado.")
                }
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al registrar usuario.")
            }
    }

    /**
     * Cierra la sesión activa en Firebase Authentication.
     */
    fun logout() {
        auth.signOut()
    }
}
