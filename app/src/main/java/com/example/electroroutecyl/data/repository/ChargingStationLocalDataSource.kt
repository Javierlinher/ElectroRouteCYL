package com.example.electroroutecyl.data.repository

import android.content.Context
import com.example.electroroutecyl.data.model.ChargingStation
import org.json.JSONArray

/**
 * Fuente local que lee estaciones de carga desde assets.
 */
class ChargingStationLocalDataSource {

    /**
     * Lee y convierte las estaciones de carga locales desde JSON.
     */
    fun loadChargingStations(context: Context): List<ChargingStation> {
        val jsonString = context.assets
            .open("charging_stations.json")
            .bufferedReader()
            .use { it.readText() }

        val jsonArray = JSONArray(jsonString)
        val stations = mutableListOf<ChargingStation>()

        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.getJSONObject(i)

            val connectorList = mutableListOf<String>()
            if (item.has("tipoConector")) {
                val connectorArray = item.optJSONArray("tipoConector")
                if (connectorArray != null) {
                    for (j in 0 until connectorArray.length()) {
                        connectorList.add(connectorArray.optString(j))
                    }
                }
            }

            val station = ChargingStation(
                id = item.optString("id"),
                nombre = item.optString("nombre"),
                direccion = item.optString("direccion"),
                municipio = item.optString("municipio"),
                provincia = item.optString("provincia"),
                latitud = item.optDouble("latitud"),
                longitud = item.optDouble("longitud"),
                operador = item.optString("operador"),
                tipoConector = connectorList,
                numeroPuntosCarga = if (item.has("numeroPuntosCarga")) {
                    item.optInt("numeroPuntosCarga")
                } else {
                    null
                },
                ultimaActualizacion = if (item.has("ultimaActualizacion")) {
                    item.optLong("ultimaActualizacion")
                } else {
                    null
                }
            )

            stations.add(station)
        }

        return stations.sortedBy { it.nombre.lowercase() }
    }
}
