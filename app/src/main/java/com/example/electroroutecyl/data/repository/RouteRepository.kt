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
            .addHeader("X-Goog-FieldMask", "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline")
            .post(requestBody)
            .build()

        Thread {
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        onError("Error calculando ruta")
                        return@use
                    }

                    val body = response.body?.string() ?: return@use
                    val json = JSONObject(body)
                    val route = json.getJSONArray("routes").getJSONObject(0)

                    val polyline = route.getJSONObject("polyline").getString("encodedPolyline")
                    val distanceMeters = route.getDouble("distanceMeters")
                    val durationSeconds = route.getString("duration").removeSuffix("s").toInt()

                    val distanceKm = distanceMeters / 1000.0
                    val durationMin = durationSeconds / 60

                    onSuccess(polyline, distanceKm, durationMin)
                }
            } catch (e: Exception) {
                onError(e.message ?: "Error")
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
            onError("Usuario no autenticado")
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
                onError(it.message ?: "Error guardando ruta")
            }
    }
}