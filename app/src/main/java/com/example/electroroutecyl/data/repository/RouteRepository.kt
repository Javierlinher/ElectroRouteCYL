package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.RouteInfo
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class RouteRepository {

    private val client = OkHttpClient()
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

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

        val requestBody = jsonBody.toRequestBody("application/json".toMediaType())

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
                        onError("Error al calcular la ruta.")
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
                    val durationSeconds =
                        durationString.removeSuffix("s").toDoubleOrNull()?.toInt() ?: 0

                    val distanceKm = distanceMeters / 1000.0
                    val durationMin = durationSeconds / 60

                    onSuccess(encodedPolyline, distanceKm, durationMin)
                }
            } catch (e: Exception) {
                onError(e.message ?: "Error inesperado al calcular la ruta.")
            }
        }.start()
    }

    fun saveRoute(
        route: RouteInfo,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            onError("Usuario no autenticado.")
            return
        }

        val docRef = db.collection("users")
            .document(uid)
            .collection("savedRoutes")
            .document()

        val routeWithId = route.copy(id = docRef.id)

        docRef.set(routeWithId)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error guardando ruta.")
            }
    }

    fun getSavedRoutes(
        limit: Long = 3,
        onSuccess: (List<RouteInfo>) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            onError("Usuario no autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedRoutes")
            .orderBy("fechaGuardado")
            .limitToLast(limit)
            .get()
            .addOnSuccessListener { result ->
                val routes = result.documents
                    .mapNotNull { it.toObject(RouteInfo::class.java) }
                    .sortedByDescending { it.fechaGuardado }

                onSuccess(routes)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar rutas guardadas.")
            }
    }
}