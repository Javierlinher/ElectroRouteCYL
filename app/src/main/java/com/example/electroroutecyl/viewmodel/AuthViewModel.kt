package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.repository.AuthRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

class AuthViewModel(
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val firebaseAuth = FirebaseAuth.getInstance()

    private val _authState = MutableLiveData<AuthState>()
    val authState: LiveData<AuthState> = _authState

    private val _resetPasswordMessage = MutableLiveData<String>()
    val resetPasswordMessage: LiveData<String> = _resetPasswordMessage

    fun checkSession() {
        _authState.value = if (authRepository.isUserLoggedIn()) {
            AuthState.Authenticated
        } else {
            AuthState.Unauthenticated
        }
    }

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _authState.value = AuthState.Error("Debes completar el email y la contraseña.")
            return
        }

        _authState.value = AuthState.Loading

        authRepository.login(
            email = email.trim(),
            password = password.trim(),
            onSuccess = {
                _authState.postValue(AuthState.Authenticated)
            },
            onError = { errorMessage ->
                _authState.postValue(AuthState.Error(errorMessage))
            }
        )
    }

    fun register(nombreVisible: String, email: String, password: String) {
        if (nombreVisible.isBlank() || email.isBlank() || password.isBlank()) {
            _authState.value = AuthState.Error("Debes completar todos los campos.")
            return
        }

        if (password.length < 6) {
            _authState.value = AuthState.Error("La contraseña debe tener al menos 6 caracteres.")
            return
        }

        _authState.value = AuthState.Loading

        authRepository.register(
            nombreVisible = nombreVisible.trim(),
            email = email.trim(),
            password = password.trim(),
            onSuccess = {
                _authState.postValue(AuthState.Authenticated)
            },
            onError = { errorMessage ->
                _authState.postValue(AuthState.Error(errorMessage))
            }
        )
    }

    fun resetPassword(email: String) {
        if (email.isBlank()) {
            _resetPasswordMessage.value = "Introduce el email para recuperar la contraseña."
            return
        }

        firebaseAuth.sendPasswordResetEmail(email.trim())
            .addOnSuccessListener {
                _resetPasswordMessage.value =
                    "Se ha enviado un correo para restablecer la contraseña."
            }
            .addOnFailureListener { exception ->
                _resetPasswordMessage.value =
                    exception.message ?: "Error al enviar el correo de recuperación."
            }
    }

    fun loginWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)

        _authState.value = AuthState.Loading

        firebaseAuth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _authState.value = AuthState.Authenticated
                } else {
                    _authState.value = AuthState.Error(
                        task.exception?.message ?: "Error al iniciar sesión con Google."
                    )
                }
            }
    }

    fun logout() {
        authRepository.logout()
        _authState.value = AuthState.Unauthenticated
    }
}

sealed class AuthState {
    data object Authenticated : AuthState()
    data object Unauthenticated : AuthState()
    data object Loading : AuthState()
    data class Error(val message: String) : AuthState()
}