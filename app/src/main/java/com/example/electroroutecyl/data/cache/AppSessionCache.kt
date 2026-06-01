package com.example.electroroutecyl.data.cache

import com.example.electroroutecyl.data.model.AppSettings
import com.example.electroroutecyl.data.model.CatalogVehicle
import com.example.electroroutecyl.data.model.ChargingStation
import com.example.electroroutecyl.data.model.RouteInfo
import com.example.electroroutecyl.data.model.SavedPlace
import com.example.electroroutecyl.data.model.Vehicle

/**
 * Caché en memoria con los datos de usuario reutilizados durante la sesión.
 */
object AppSessionCache {

    var isPreloaded: Boolean = false
    var userId: String = ""

    var userName: String = ""
    var userEmail: String = ""

    var appSettings: AppSettings? = null
    var currentVehicleId: String? = null
    var currentVehicle: Vehicle? = null

    var userVehicles: List<Vehicle> = emptyList()
    var catalogVehicles: List<CatalogVehicle> = emptyList()
    var savedPlaces: List<SavedPlace> = emptyList()
    var recentRoutes: List<RouteInfo> = emptyList()
    var chargingStations: List<ChargingStation> = emptyList()

    /**
     * Comprueba si la caché pertenece al usuario autenticado indicado.
     */
    fun hasDataForUser(uid: String?): Boolean {
        return !uid.isNullOrBlank() && userId == uid
    }

    /**
     * Vacía los datos de sesión al cerrar sesión o cambiar de usuario.
     */
    fun clear() {
        isPreloaded = false
        userId = ""

        userName = ""
        userEmail = ""

        appSettings = null
        currentVehicleId = null
        currentVehicle = null

        userVehicles = emptyList()
        catalogVehicles = emptyList()
        savedPlaces = emptyList()
        recentRoutes = emptyList()
        chargingStations = emptyList()
    }
}
