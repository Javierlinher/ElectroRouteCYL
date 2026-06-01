package com.example.electroroutecyl.data.repository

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

        val request = Request.Builder()
            .url(url)
            .build()

        Thread {
            try {
                val response = client.newCall(request).execute()
                val body = response.body?.string()

                if (body.isNullOrBlank()) {
                    onError("Respuesta vacía del servicio meteorológico.")
                    return@Thread
                }

                val json = JSONObject(body)
                val currentWeather = json.getJSONObject("current_weather")
                val temperature = currentWeather.getDouble("temperature")

                onSuccess(temperature)
            } catch (e: Exception) {
                onError(e.message ?: "Error al obtener la temperatura.")
            }
        }.start()
    }
}
