package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.UserProfile
import com.example.electroroutecyl.data.remote.FirebaseAuthService
import com.example.electroroutecyl.data.remote.FirestoreService

/**
 * Repositorio que centraliza el acceso a autenticación y perfil de usuario.
 */
class AuthRepository(
    private val firebaseAuthService: FirebaseAuthService = FirebaseAuthService(),
    private val firestoreService: FirestoreService = FirestoreService()
) {

    /**
     * Comprueba si existe una sesión activa en Firebase Authentication.
     */
    fun isUserLoggedIn(): Boolean {
        return firebaseAuthService.isUserLoggedIn()
    }

    /**
     * Solicita el inicio de sesión al servicio de autenticación.
     */
    fun login(
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        firebaseAuthService.login(
            email = email,
            password = password,
            onSuccess = {
                onSuccess()
            },
            onError = onError
        )
    }

    /**
     * Registra el usuario y crea su perfil inicial en Firestore.
     */
    fun register(
        nombreVisible: String,
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        firebaseAuthService.register(
            email = email,
            password = password,
            onSuccess = { firebaseUser ->
                val userProfile = UserProfile(
                    uid = firebaseUser.uid,
                    nombreVisible = nombreVisible,
                    email = email
                )

                firestoreService.createUserProfile(
                    userProfile = userProfile,
                    onSuccess = {
                        onSuccess()
                    },
                    onError = onError
                )
            },
            onError = onError
        )
    }

    /**
     * Cierra sesión y limpia la caché de datos de la aplicación.
     */
    fun logout() {
        firebaseAuthService.logout()
    }
}
