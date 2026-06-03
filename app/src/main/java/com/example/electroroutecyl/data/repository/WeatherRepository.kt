package com.example.electroroutecyl.data.repository

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Repositorio que obtiene temperatura para ajustar consumos de ruta.
 */
class WeatherRepository {

    private val client = OkHttpClient()

    /**
     * Obtiene la temperatura de una coordenada para ajustar el consumo.
     */
    fun getTemperature(
        lat: Double,
        lon: Double,
        onSuccess: (Double) -> Unit,
        onError: (String) -> Unit
    ) {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
        Log.d(ROUTE_LOG_TAG, "Weather request for route consumption. lat=$lat, lon=$lon")

        val request = Request.Builder()
            .url(url)
            .build()

        Thread {
            try {
                val response = client.newCall(request).execute()
                val body = response.body?.string()
                Log.d(
                    ROUTE_LOG_TAG,
                    "Weather response for route consumption. lat=$lat, lon=$lon, code=${response.code}, bodyIsBlank=${body.isNullOrBlank()}"
                )

                if (body.isNullOrBlank()) {
                    Log.e(
                        ROUTE_LOG_TAG,
                        "Weather request failed for route consumption: empty response body. lat=$lat, lon=$lon, code=${response.code}"
                    )
                    onError("Respuesta vacía del servicio meteorológico.")
                    return@Thread
                }

                val json = JSONObject(body)
                val currentWeather = json.getJSONObject("current_weather")
                val temperature = currentWeather.getDouble("temperature")
                Log.d(
                    ROUTE_LOG_TAG,
                    "Weather temperature parsed for route consumption. lat=$lat, lon=$lon, temperature=$temperature"
                )

                onSuccess(temperature)
            } catch (e: Exception) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Weather request failed for route consumption: ${e.message ?: "unknown error"}. lat=$lat, lon=$lon",
                    e
                )
                onError(e.message ?: "Error al obtener la temperatura.")
            }
        }.start()
    }

    companion object {
        private const val ROUTE_LOG_TAG = "RouteDebug"
    }
}
