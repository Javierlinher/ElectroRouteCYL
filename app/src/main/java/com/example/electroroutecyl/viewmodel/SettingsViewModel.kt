package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.AppSettings
import com.example.electroroutecyl.data.model.Vehicle
import com.example.electroroutecyl.data.repository.SettingsRepository

class SettingsViewModel : ViewModel() {

    private val repository = SettingsRepository()

    private val _userName = MutableLiveData<String>()
    val userName: LiveData<String> = _userName

    private val _userEmail = MutableLiveData<String>()
    val userEmail: LiveData<String> = _userEmail

    private val _settings = MutableLiveData<AppSettings>()
    val settings: LiveData<AppSettings> = _settings

    private val _currentVehicle = MutableLiveData<Vehicle?>()
    val currentVehicle: LiveData<Vehicle?> = _currentVehicle

    private val _logoutSuccess = MutableLiveData<Boolean>()
    val logoutSuccess: LiveData<Boolean> = _logoutSuccess

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    fun loadData() {
        loadUserProfile()
        loadSettings()
        loadCurrentVehicle()
    }

    private fun loadUserProfile() {
        repository.getUserProfile(
            onSuccess = { name, email ->
                _userName.value = name
                _userEmail.value = email
            },
            onError = {
                _message.value = it
            }
        )
    }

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

    fun logout() {
        repository.logout()
        _logoutSuccess.value = true
    }
}