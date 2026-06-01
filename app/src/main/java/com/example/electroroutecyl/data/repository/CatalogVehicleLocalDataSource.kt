package com.example.electroroutecyl.data.repository

import android.content.Context
import com.example.electroroutecyl.data.model.CatalogVehicle
import org.json.JSONArray

/**
 * Fuente local que lee el catálogo de vehículos eléctricos desde assets.
 */
class CatalogVehicleLocalDataSource {

    /**
     * Lee y convierte el catálogo local de vehículos desde JSON.
     */
    fun loadCatalogVehicles(context: Context): List<CatalogVehicle> {
        val jsonString = context.assets
            .open("catalog_vehicles.json")
            .bufferedReader()
            .use { it.readText() }

        val jsonArray = JSONArray(jsonString)
        val vehicles = mutableListOf<CatalogVehicle>()

        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.getJSONObject(i)

            val vehicle = CatalogVehicle(
                id = item.optString("id"),
                marca = item.optString("marca"),
                modelo = item.optString("modelo"),
                nombre = item.optString("nombre"),
                segmento = item.optString("segmento"),
                categoria = item.optString("categoria"),
                autonomiaElectricaKm = item.optInt("autonomiaElectricaKm", 0),
                consumoElectricoKwh100km = item.optDouble("consumoElectricoKwh100km", 0.0),
                fechaActualizacion = item.optLong("fechaActualizacion", 0L),
                conectorCarga = item.optString("conectorCarga", "CCS Combo 2"),
                potenciaCargaKw = item.optDouble("potenciaCargaKw", 50.0)
            )

            vehicles.add(vehicle)
        }

        return vehicles.sortedBy { it.nombre.lowercase() }
    }
}
