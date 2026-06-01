package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.repository.RouteRepository

/**
 * Gestiona la carga y eliminación del historial de rutas.
 */
class RoutesViewModel : ViewModel() {

    private val repository = RouteRepository()

    private val _routes = MutableLiveData<List<RouteInfo>>()
    val routes: LiveData<List<RouteInfo>> = _routes

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    /**
     * Carga el historial de rutas guardadas del usuario.
     */
    fun loadRoutes() {
        repository.getSavedRoutes(
            limit = 100,
            onSuccess = { _routes.value = it },
            onError = { _message.value = it }
        )
    }

    /**
     * Elimina una ruta del historial y actualiza la lista.
     */
    fun deleteRoute(routeId: String) {
        repository.deleteRoute(
            routeId,
            onSuccess = {
                _message.value = "Ruta eliminada"
                loadRoutes()
            },
            onError = { _message.value = it }
        )
    }
}
