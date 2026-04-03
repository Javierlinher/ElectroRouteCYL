package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.UserProfile
import com.example.electroroutecyl.data.remote.FirebaseAuthService
import com.example.electroroutecyl.data.remote.FirestoreService

class AuthRepository(
    private val firebaseAuthService: FirebaseAuthService = FirebaseAuthService(),
    private val firestoreService: FirestoreService = FirestoreService()
) {

    fun isUserLoggedIn(): Boolean {
        return firebaseAuthService.isUserLoggedIn()
    }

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

    fun logout() {
        firebaseAuthService.logout()
    }
}