package com.example.electroroutecyl.data.repository

import android.content.Context
import com.example.electroroutecyl.data.model.CatalogVehicle
import org.json.JSONArray

class CatalogVehicleLocalDataSource {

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
                autonomiaElectricaKm = item.optInt("autonomiaElectricaKm"),
                consumoElectricoKwh100km = item.optDouble("consumoElectricoKwh100km"),
                fechaActualizacion = if (item.has("fechaActualizacion")) {
                    item.optLong("fechaActualizacion")
                } else {
                    null
                }
            )

            vehicles.add(vehicle)
        }

        return vehicles.sortedBy { it.nombre.lowercase() }
    }
}