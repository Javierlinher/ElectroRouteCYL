package com.example.electroroutecyl.data.repository

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class RouteRepository {

    private val client = OkHttpClient()

    fun getRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String,
        onSuccess: (encodedPolyline: String, distanceKm: Double, durationMin: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val url = "https://routes.googleapis.com/directions/v2:computeRoutes"

        val jsonBody = """
            {
              "origin": {
                "location": {
                  "latLng": {
                    "latitude": $originLat,
                    "longitude": $originLng
                  }
                }
              },
              "destination": {
                "location": {
                  "latLng": {
                    "latitude": $destLat,
                    "longitude": $destLng
                  }
                }
              },
              "travelMode": "DRIVE"
            }
        """.trimIndent()

        val requestBody = jsonBody
            .toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Goog-Api-Key", apiKey)
            .addHeader(
                "X-Goog-FieldMask",
                "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline"
            )
            .post(requestBody)
            .build()

        Thread {
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        onError("Error al calcular la ruta: ${response.code}")
                        return@use
                    }

                    val responseBody = response.body?.string()
                    if (responseBody.isNullOrBlank()) {
                        onError("La respuesta de rutas está vacía.")
                        return@use
                    }

                    val json = JSONObject(responseBody)
                    val routesArray = json.optJSONArray("routes")

                    if (routesArray == null || routesArray.length() == 0) {
                        onError("No se encontró ninguna ruta.")
                        return@use
                    }

                    val route = routesArray.getJSONObject(0)

                    val encodedPolyline = route
                        .getJSONObject("polyline")
                        .getString("encodedPolyline")

                    val distanceMeters = route.getDouble("distanceMeters")

                    val durationString = route.getString("duration")
                    val durationSeconds = durationString.removeSuffix("s").toDoubleOrNull()?.toInt() ?: 0

                    val distanceKm = distanceMeters / 1000.0
                    val durationMin = durationSeconds / 60

                    onSuccess(encodedPolyline, distanceKm, durationMin)
                }
            } catch (e: IOException) {
                onError(e.message ?: "Error de red al calcular la ruta.")
            } catch (e: Exception) {
                onError(e.message ?: "Error inesperado al calcular la ruta.")
            }
        }.start()
    }
}