package com.example.electroroutecyl.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.repository.RouteRepository

class RoutesViewModel : ViewModel() {

    private val repository = RouteRepository()

    private val _routes = MutableLiveData<List<RouteInfo>>()
    val routes: LiveData<List<RouteInfo>> = _routes

    private val _message = MutableLiveData<String>()
    val message: LiveData<String> = _message

    fun loadRoutes() {
        repository.getSavedRoutes(
            limit = 100,
            onSuccess = { _routes.value = it },
            onError = { _message.value = it }
        )
    }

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