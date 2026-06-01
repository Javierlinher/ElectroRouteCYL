package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.AppSettings
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.SettingsRepository
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Gestiona perfil, preferencias y cierre de sesión desde ajustes.
 */
class SettingsViewModel : ViewModel() {

    private val repository = SettingsRepository()
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val _userName = MutableLiveData<String>()
    val userName: LiveData<String> = _userName

    private val _userEmail = MutableLiveData<String>()
    val userEmail: LiveData<String> = _userEmail

    private val _usesGoogleProvider = MutableLiveData<Boolean>()
    val usesGoogleProvider: LiveData<Boolean> = _usesGoogleProvider

    private val _usesPasswordProvider = MutableLiveData<Boolean>()
    val usesPasswordProvider: LiveData<Boolean> = _usesPasswordProvider

    private val _settings = MutableLiveData<AppSettings>()
    val settings: LiveData<AppSettings> = _settings

    private val _currentVehicle = MutableLiveData<Vehicle?>()
    val currentVehicle: LiveData<Vehicle?> = _currentVehicle

    private val _logoutSuccess = MutableLiveData<Boolean>()
    val logoutSuccess: LiveData<Boolean> = _logoutSuccess

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    /**
     * Carga los datos necesarios para mostrar la pantalla actual.
     */
    fun loadData() {
        loadAuthProviderInfo()
        loadUserProfile()
        loadSettings()
        loadCurrentVehicle()
    }

    /**
     * Identifica si la cuenta usa Google o email y contraseña.
     */
    private fun loadAuthProviderInfo() {
        val user = auth.currentUser

        _usesGoogleProvider.value = user?.providerData?.any {
            it.providerId == GoogleAuthProvider.PROVIDER_ID
        } ?: false

        _usesPasswordProvider.value = user?.providerData?.any {
            it.providerId == EmailAuthProvider.PROVIDER_ID
        } ?: false
    }

    /**
     * Carga el perfil del usuario para saludo y datos personales.
     */
    private fun loadUserProfile() {
        val firebaseUser = auth.currentUser

        if (firebaseUser == null) {
            _message.value = "No hay usuario autenticado."
            return
        }

        val firebaseName = firebaseUser.displayName.orEmpty()
        val firebaseEmail = firebaseUser.email.orEmpty()

        repository.getUserProfile(
            onSuccess = { firestoreName, firestoreEmail ->
                val finalName = firestoreName.ifBlank {
                    firebaseName.ifBlank {
                        firebaseEmail.substringBefore("@")
                    }
                }

                val finalEmail = firestoreEmail.ifBlank {
                    firebaseEmail
                }

                _userName.value = finalName
                _userEmail.value = finalEmail

                if (firestoreName.isBlank() || firestoreEmail.isBlank()) {
                    updateUserDocumentSilently(
                        uid = firebaseUser.uid,
                        nombreVisible = finalName,
                        email = finalEmail
                    )
                }
            },
            onError = {
                val fallbackName = firebaseName.ifBlank {
                    firebaseEmail.substringBefore("@")
                }

                _userName.value = fallbackName
                _userEmail.value = firebaseEmail

                updateUserDocumentSilently(
                    uid = firebaseUser.uid,
                    nombreVisible = fallbackName,
                    email = firebaseEmail
                )
            }
        )
    }

    /**
     * Carga las preferencias guardadas del usuario.
     */
    private fun loadSettings() {
        repository.getSettings(
            onSuccess = {
                _settings.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Carga el vehículo activo para mostrar autonomía en inicio o ajustes.
     */
    private fun loadCurrentVehicle() {
        repository.getCurrentVehicle(
            onSuccess = {
                _currentVehicle.value = it
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Valida y guarda preferencias de conectores, idioma y perfil.
     */
    fun saveSettings(
        margenSeguridadBateria: Int,
        conectorPreferido: String,
        potenciaCargaDefectoKw: Double
    ) {
        val current = _settings.value ?: AppSettings()

        val updated = current.copy(
            margenSeguridadBateria = margenSeguridadBateria,
            conectorPreferido = conectorPreferido,
            potenciaCargaDefectoKw = potenciaCargaDefectoKw
        )

        repository.saveSettings(
            settings = updated,
            onSuccess = {
                _settings.value = updated
                _message.value = "Ajustes guardados correctamente."
            },
            onError = {
                _message.value = it
            }
        )
    }

    /**
     * Valida y actualiza los datos personales del perfil.
     */
    fun updateUserProfile(
        nombreVisible: String,
        email: String,
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String
    ) {
        val user = auth.currentUser

        if (user == null) {
            _message.value = "No hay usuario autenticado."
            return
        }

        val cleanName = nombreVisible.trim()
        val cleanEmail = email.trim()
        val currentEmail = user.email.orEmpty()

        if (cleanName.isBlank()) {
            _message.value = "El nombre no puede estar vacío."
            return
        }

        if (cleanEmail.isBlank()) {
            _message.value = "El correo no puede estar vacío."
            return
        }

        val hasGoogleProvider = isGoogleProviderUser(user)
        val hasPasswordProvider = isPasswordProviderUser(user)
        val isGoogleOnlyAccount = hasGoogleProvider && !hasPasswordProvider

        val emailChanged = !cleanEmail.equals(currentEmail, ignoreCase = true)
        val passwordChangeRequested =
            newPassword.isNotBlank() || confirmNewPassword.isNotBlank()

        if (isGoogleOnlyAccount && emailChanged) {
            _message.value =
                "No se puede cambiar el correo de una cuenta iniciada solo con Google."
            return
        }

        if (passwordChangeRequested) {
            if (newPassword.length < 6) {
                _message.value = "La nueva contraseña debe tener al menos 6 caracteres."
                return
            }

            if (newPassword != confirmNewPassword) {
                _message.value = "Las contraseñas no coinciden."
                return
            }
        }

        if (isGoogleOnlyAccount) {
            updateGoogleOnlyProfile(
                user = user,
                nombreVisible = cleanName,
                email = currentEmail.ifBlank { cleanEmail },
                newPassword = if (passwordChangeRequested) newPassword else ""
            )
            return
        }

        updatePasswordAccountProfile(
            user = user,
            nombreVisible = cleanName,
            email = cleanEmail,
            currentEmail = currentEmail,
            currentPassword = currentPassword,
            emailChanged = emailChanged,
            newPassword = if (passwordChangeRequested) newPassword else ""
        )
    }

    /**
     * Actualiza los datos editables de una cuenta Google.
     */
    private fun updateGoogleOnlyProfile(
        user: FirebaseUser,
        nombreVisible: String,
        email: String,
        newPassword: String
    ) {
        updateAuthDisplayName(
            user = user,
            nombreVisible = nombreVisible,
            onSuccess = {
                linkPasswordIfNeeded(
                    user = user,
                    email = email,
                    newPassword = newPassword,
                    onSuccess = {
                        updateUserDocument(
                            uid = user.uid,
                            nombreVisible = nombreVisible,
                            email = email
                        )
                    }
                )
            }
        )
    }

    /**
     * Actualiza perfil, email o contraseña de una cuenta con password.
     */
    private fun updatePasswordAccountProfile(
        user: FirebaseUser,
        nombreVisible: String,
        email: String,
        currentEmail: String,
        currentPassword: String,
        emailChanged: Boolean,
        newPassword: String
    ) {
        val passwordChangeRequested = newPassword.isNotBlank()
        val requiresReauthentication = emailChanged || passwordChangeRequested

        if (requiresReauthentication) {
            if (currentEmail.isBlank()) {
                _message.value = "No se ha podido obtener el correo actual del usuario."
                return
            }

            if (currentPassword.isBlank()) {
                _message.value = "Introduce la contraseña actual para confirmar los cambios."
                return
            }

            val credential = EmailAuthProvider.getCredential(currentEmail, currentPassword)

            user.reauthenticate(credential)
                .addOnSuccessListener {
                    applyPasswordAccountUpdates(
                        user = user,
                        nombreVisible = nombreVisible,
                        email = email,
                        emailChanged = emailChanged,
                        newPassword = newPassword
                    )
                }
                .addOnFailureListener {
                    _message.value = "La contraseña actual no es correcta."
                }
        } else {
            applyPasswordAccountUpdates(
                user = user,
                nombreVisible = nombreVisible,
                email = email,
                emailChanged = false,
                newPassword = ""
            )
        }
    }

    /**
     * Aplica cambios de nombre, email y contraseña en Firebase.
     */
    private fun applyPasswordAccountUpdates(
        user: FirebaseUser,
        nombreVisible: String,
        email: String,
        emailChanged: Boolean,
        newPassword: String
    ) {
        updateAuthDisplayName(
            user = user,
            nombreVisible = nombreVisible,
            onSuccess = {
                updatePasswordIfNeeded(
                    user = user,
                    newPassword = newPassword,
                    onSuccess = {
                        updateEmailIfNeeded(
                            user = user,
                            email = email,
                            emailChanged = emailChanged,
                            onSuccess = {
                                updateUserDocument(
                                    uid = user.uid,
                                    nombreVisible = nombreVisible,
                                    email = email
                                )
                            }
                        )
                    }
                )
            }
        )
    }

    /**
     * Actualiza el nombre visible del usuario en Firebase Auth.
     */
    private fun updateAuthDisplayName(
        user: FirebaseUser,
        nombreVisible: String,
        onSuccess: () -> Unit
    ) {
        val profileUpdates = UserProfileChangeRequest.Builder()
            .setDisplayName(nombreVisible)
            .build()

        user.updateProfile(profileUpdates)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                _message.value =
                    exception.message ?: "Error al actualizar el nombre del usuario."
            }
    }

    /**
     * Vincula una contraseña a cuentas que aún no la tienen configurada.
     */
    private fun linkPasswordIfNeeded(
        user: FirebaseUser,
        email: String,
        newPassword: String,
        onSuccess: () -> Unit
    ) {
        if (newPassword.isBlank()) {
            onSuccess()
            return
        }

        if (email.isBlank()) {
            _message.value = "No se ha podido obtener el correo de la cuenta de Google."
            return
        }

        val credential = EmailAuthProvider.getCredential(email, newPassword)

        user.linkWithCredential(credential)
            .addOnSuccessListener {
                _usesPasswordProvider.value = true
                onSuccess()
            }
            .addOnFailureListener { exception ->
                _message.value =
                    exception.message ?: "Error al crear contraseña para esta cuenta."
            }
    }

    /**
     * Cambia la contraseña si el usuario introdujo una nueva válida.
     */
    private fun updatePasswordIfNeeded(
        user: FirebaseUser,
        newPassword: String,
        onSuccess: () -> Unit
    ) {
        if (newPassword.isBlank()) {
            onSuccess()
            return
        }

        user.updatePassword(newPassword)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                _message.value =
                    exception.message ?: "Error al actualizar la contraseña."
            }
    }

    /**
     * Cambia el email de autenticación si el usuario lo modificó.
     */
    private fun updateEmailIfNeeded(
        user: FirebaseUser,
        email: String,
        emailChanged: Boolean,
        onSuccess: () -> Unit
    ) {
        if (!emailChanged) {
            onSuccess()
            return
        }

        user.updateEmail(email)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                _message.value =
                    exception.message ?: "Error al actualizar el correo electrónico."
            }
    }

    /**
     * Actualiza el documento de perfil del usuario en Firestore.
     */
    private fun updateUserDocument(
        uid: String,
        nombreVisible: String,
        email: String
    ) {
        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "nombreVisible" to nombreVisible,
            "email" to email
        )

        db.collection("users")
            .document(uid)
            .set(data, SetOptions.merge())
            .addOnSuccessListener {
                _userName.value = nombreVisible
                _userEmail.value = email
                loadAuthProviderInfo()
                _message.value = "Perfil actualizado correctamente."
            }
            .addOnFailureListener { exception ->
                _message.value =
                    exception.message ?: "Error al actualizar el perfil en la base de datos."
            }
    }

    /**
     * Actualiza el documento de usuario sin mostrar mensajes en pantalla.
     */
    private fun updateUserDocumentSilently(
        uid: String,
        nombreVisible: String,
        email: String
    ) {
        if (uid.isBlank()) return

        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "nombreVisible" to nombreVisible,
            "email" to email
        )

        db.collection("users")
            .document(uid)
            .set(data, SetOptions.merge())
    }

    /**
     * Comprueba si la cuenta usa proveedor de email y contraseña.
     */
    private fun isPasswordProviderUser(user: FirebaseUser): Boolean {
        return user.providerData.any { provider ->
            provider.providerId == EmailAuthProvider.PROVIDER_ID
        }
    }

    /**
     * Comprueba si la cuenta está vinculada a Google.
     */
    private fun isGoogleProviderUser(user: FirebaseUser): Boolean {
        return user.providerData.any { provider ->
            provider.providerId == GoogleAuthProvider.PROVIDER_ID
        }
    }

    /**
     * Cierra sesión y actualiza el estado visible de la pantalla.
     */
    fun logout() {
        repository.logout()
        _logoutSuccess.value = true
    }
}
