package com.example.electroroutecyl.data.repository

import android.util.Log
import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.RouteApiResult
import com.example.electroroutecyl.data.model.RouteInfo
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil

/**
 * Repositorio que calcula rutas y gestiona el historial del usuario.
 */
class RouteRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    /**
     * Solicita una ruta entre origen y destino al proveedor configurado.
     */
    fun getRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String,
        onSuccess: (String, Double, Int) -> Unit,
        onError: (String) -> Unit
    ) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = fetchRoute(
                    originLat = originLat,
                    originLng = originLng,
                    destLat = destLat,
                    destLng = destLng,
                    apiKey = apiKey
                )

                onSuccess(
                    result.encodedPolyline,
                    result.distanceKm,
                    result.durationMin
                )
            } catch (e: Exception) {
                Log.e("ROUTES_API_ERROR", "getRoute error", e)
                onError(e.message ?: "Error al calcular la ruta.")
            }
        }
    }

    /**
     * Consulta la API externa y normaliza la ruta recibida.
     */
    suspend fun fetchRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        apiKey: String,
        intermediateLat: Double? = null,
        intermediateLng: Double? = null
    ): RouteApiResult {
        return withContext(Dispatchers.IO) {
            val url = URL("https://routes.googleapis.com/directions/v2:computeRoutes")
            val connection = url.openConnection() as HttpURLConnection

            val body = buildRequestBody(
                originLat = originLat,
                originLng = originLng,
                destLat = destLat,
                destLng = destLng,
                intermediateLat = intermediateLat,
                intermediateLng = intermediateLng
            )

            Log.d("ROUTES_API_DEBUG", "Request body: $body")

            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 20000
            connection.readTimeout = 20000
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("X-Goog-Api-Key", apiKey)
            connection.setRequestProperty(
                "X-Goog-FieldMask",
                "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline,routes.legs.distanceMeters,routes.legs.duration"
            )

            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val responseCode = connection.responseCode

            val responseText = if (responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            }

            connection.disconnect()

            Log.d("ROUTES_API_DEBUG", "Response code: $responseCode")
            Log.d("ROUTES_API_DEBUG", "Response body: $responseText")

            if (responseCode !in 200..299) {
                throw Exception("Routes API error $responseCode: $responseText")
            }

            parseRouteResponse(responseText)
        }
    }

    /**
     * Construye el cuerpo JSON enviado al servicio de rutas.
     */
    private fun buildRequestBody(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        intermediateLat: Double?,
        intermediateLng: Double?
    ): JSONObject {
        val body = JSONObject()

        body.put(
            "origin",
            JSONObject().put(
                "location",
                JSONObject().put(
                    "latLng",
                    JSONObject()
                        .put("latitude", originLat)
                        .put("longitude", originLng)
                )
            )
        )

        body.put(
            "destination",
            JSONObject().put(
                "location",
                JSONObject().put(
                    "latLng",
                    JSONObject()
                        .put("latitude", destLat)
                        .put("longitude", destLng)
                )
            )
        )

        if (intermediateLat != null && intermediateLng != null) {
            val intermediates = JSONArray()

            intermediates.put(
                JSONObject().put(
                    "location",
                    JSONObject().put(
                        "latLng",
                        JSONObject()
                            .put("latitude", intermediateLat)
                            .put("longitude", intermediateLng)
                    )
                )
            )

            body.put("intermediates", intermediates)
        }

        body.put("travelMode", "DRIVE")
        body.put("routingPreference", "TRAFFIC_UNAWARE")
        body.put("computeAlternativeRoutes", false)
        body.put("polylineQuality", "OVERVIEW")

        return body
    }

    /**
     * Extrae distancia, duración y polilínea de la respuesta de rutas.
     */
    private fun parseRouteResponse(responseText: String): RouteApiResult {
        val root = JSONObject(responseText)
        val routes = root.optJSONArray("routes") ?: JSONArray()

        if (routes.length() == 0) {
            throw Exception("No se encontró ninguna ruta.")
        }

        val route = routes.getJSONObject(0)

        val distanceMeters = route.optDouble("distanceMeters", 0.0)
        val duration = route.optString("duration", "0s")

        val encodedPolyline = route
            .optJSONObject("polyline")
            ?.optString("encodedPolyline")
            .orEmpty()

        if (encodedPolyline.isBlank()) {
            throw Exception("La ruta no contiene polyline.")
        }

        val legs = route.optJSONArray("legs")

        var leg1DistanceKm: Double? = null
        var leg1DurationMin: Int? = null
        var leg2DistanceKm: Double? = null
        var leg2DurationMin: Int? = null

        if (legs != null && legs.length() > 0) {
            val leg1 = legs.getJSONObject(0)
            leg1DistanceKm = leg1.optDouble("distanceMeters", 0.0) / 1000.0
            leg1DurationMin = parseDurationMinutes(leg1.optString("duration", "0s"))

            if (legs.length() > 1) {
                val leg2 = legs.getJSONObject(1)
                leg2DistanceKm = leg2.optDouble("distanceMeters", 0.0) / 1000.0
                leg2DurationMin = parseDurationMinutes(leg2.optString("duration", "0s"))
            }
        }

        return RouteApiResult(
            encodedPolyline = encodedPolyline,
            distanceKm = distanceMeters / 1000.0,
            durationMin = parseDurationMinutes(duration),
            leg1DistanceKm = leg1DistanceKm,
            leg1DurationMin = leg1DurationMin,
            leg2DistanceKm = leg2DistanceKm,
            leg2DurationMin = leg2DurationMin
        )
    }

    /**
     * Convierte la duración textual de la API a minutos.
     */
    private fun parseDurationMinutes(duration: String): Int {
        val seconds = duration.removeSuffix("s").toDoubleOrNull() ?: 0.0
        return ceil(seconds / 60.0).toInt()
    }

    /**
     * Guarda una ruta calculada en el historial del usuario.
     */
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

        val routeToSave = route.copy(id = docRef.id)

        docRef.set(routeToSave)
            .addOnSuccessListener {
                AppSessionCache.recentRoutes =
                    (listOf(routeToSave) + AppSessionCache.recentRoutes)
                        .distinctBy { it.id }
                        .sortedByDescending { it.fechaGuardado }
                        .take(3)

                onSuccess()
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al guardar la ruta.")
            }
    }

    /**
     * Consulta el historial de rutas guardadas del usuario.
     */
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
                    .mapNotNull { document -> document.toObject(RouteInfo::class.java) }
                    .sortedByDescending { route -> route.fechaGuardado }

                if (limit <= 3) {
                    AppSessionCache.recentRoutes = routes
                }

                onSuccess(routes)
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al cargar rutas guardadas.")
            }
    }

    /**
     * Elimina una ruta guardada del historial del usuario.
     */
    fun deleteRoute(
        routeId: String,
        onSuccess: () -> Unit,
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
            .document(routeId)
            .delete()
            .addOnSuccessListener {
                AppSessionCache.recentRoutes =
                    AppSessionCache.recentRoutes.filterNot { it.id == routeId }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al eliminar ruta")
            }
    }
}
