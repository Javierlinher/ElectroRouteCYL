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
                Log.e(
                    ROUTE_LOG_TAG,
                    "Legacy getRoute failed: ${e.message ?: "unknown error"}. origin=($originLat,$originLng), dest=($destLat,$destLng)",
                    e
                )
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
        intermediateLng: Double? = null,
        secondIntermediateLat: Double? = null,
        secondIntermediateLng: Double? = null
    ): RouteApiResult {
        return withContext(Dispatchers.IO) {
            val url = URL("https://routes.googleapis.com/directions/v2:computeRoutes")
            val connection = url.openConnection() as HttpURLConnection
            val hasIntermediate = intermediateLat != null && intermediateLng != null
            val hasSecondIntermediate =
                secondIntermediateLat != null && secondIntermediateLng != null

            val body = buildRequestBody(
                originLat = originLat,
                originLng = originLng,
                destLat = destLat,
                destLng = destLng,
                intermediateLat = intermediateLat,
                intermediateLng = intermediateLng,
                secondIntermediateLat = secondIntermediateLat,
                secondIntermediateLng = secondIntermediateLng
            )

            Log.d("ROUTES_API_DEBUG", "Request body: $body")
            Log.d(
                ROUTE_LOG_TAG,
                "Routes API request. origin=($originLat,$originLng), dest=($destLat,$destLng), hasIntermediate=$hasIntermediate, intermediate=($intermediateLat,$intermediateLng), hasSecondIntermediate=$hasSecondIntermediate, secondIntermediate=($secondIntermediateLat,$secondIntermediateLng)"
            )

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
            Log.d(
                ROUTE_LOG_TAG,
                "Routes API response. code=$responseCode, bodyLength=${responseText.length}, hasIntermediate=$hasIntermediate"
            )

            if (responseCode !in 200..299) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Routes API failed: HTTP $responseCode. origin=($originLat,$originLng), dest=($destLat,$destLng), hasIntermediate=$hasIntermediate, hasSecondIntermediate=$hasSecondIntermediate, response=$responseText"
                )
                throw Exception("Routes API error $responseCode: $responseText")
            }

            try {
                parseRouteResponse(responseText)
            } catch (e: Exception) {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Routes API parse failed: ${e.message ?: "unknown error"}. origin=($originLat,$originLng), dest=($destLat,$destLng), hasIntermediate=$hasIntermediate, hasSecondIntermediate=$hasSecondIntermediate, body=$responseText",
                    e
                )
                throw e
            }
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
        intermediateLng: Double?,
        secondIntermediateLat: Double?,
        secondIntermediateLng: Double?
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

            if (secondIntermediateLat != null && secondIntermediateLng != null) {
                intermediates.put(
                    JSONObject().put(
                        "location",
                        JSONObject().put(
                            "latLng",
                            JSONObject()
                                .put("latitude", secondIntermediateLat)
                                .put("longitude", secondIntermediateLng)
                        )
                    )
                )
            }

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
            Log.e(ROUTE_LOG_TAG, "Routes API parse failed: response contains no routes.")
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
            Log.e(
                ROUTE_LOG_TAG,
                "Routes API parse failed: route does not contain encoded polyline. distanceMeters=$distanceMeters, duration=$duration"
            )
            throw Exception("La ruta no contiene polyline.")
        }

        val legs = route.optJSONArray("legs")

        var leg1DistanceKm: Double? = null
        var leg1DurationMin: Int? = null
        var leg2DistanceKm: Double? = null
        var leg2DurationMin: Int? = null
        var leg3DistanceKm: Double? = null
        var leg3DurationMin: Int? = null

        if (legs != null && legs.length() > 0) {
            val leg1 = legs.getJSONObject(0)
            leg1DistanceKm = leg1.optDouble("distanceMeters", 0.0) / 1000.0
            leg1DurationMin = parseDurationMinutes(leg1.optString("duration", "0s"))

            if (legs.length() > 1) {
                val leg2 = legs.getJSONObject(1)
                leg2DistanceKm = leg2.optDouble("distanceMeters", 0.0) / 1000.0
                leg2DurationMin = parseDurationMinutes(leg2.optString("duration", "0s"))
            }

            if (legs.length() > 2) {
                val leg3 = legs.getJSONObject(2)
                leg3DistanceKm = leg3.optDouble("distanceMeters", 0.0) / 1000.0
                leg3DurationMin = parseDurationMinutes(leg3.optString("duration", "0s"))
            }
        }

        Log.d(
            ROUTE_LOG_TAG,
            "Routes API parse OK. distanceKm=${distanceMeters / 1000.0}, durationMin=${parseDurationMinutes(duration)}, leg1Km=$leg1DistanceKm, leg2Km=$leg2DistanceKm, leg3Km=$leg3DistanceKm, polylineLength=${encodedPolyline.length}"
        )

        return RouteApiResult(
            encodedPolyline = encodedPolyline,
            distanceKm = distanceMeters / 1000.0,
            durationMin = parseDurationMinutes(duration),
            leg1DistanceKm = leg1DistanceKm,
            leg1DurationMin = leg1DurationMin,
            leg2DistanceKm = leg2DistanceKm,
            leg2DurationMin = leg2DurationMin,
            leg3DistanceKm = leg3DistanceKm,
            leg3DurationMin = leg3DurationMin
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
            Log.e(ROUTE_LOG_TAG, "Saving route failed: auth.currentUser is null. destination=${route.destinoNombre}")
            onError("Usuario no autenticado.")
            return
        }

        val docRef = db.collection("users")
            .document(uid)
            .collection("savedRoutes")
            .document()

        val routeToSave = route.copy(id = docRef.id)
        Log.d(
            ROUTE_LOG_TAG,
            "Saving route in Firestore. uid=$uid, routeId=${docRef.id}, origin=${route.origenNombre}, destination=${route.destinoNombre}, distanceKm=${route.distanciaKm}, mode=${route.routeResultMode}"
        )

        docRef.set(routeToSave)
            .addOnSuccessListener {
                AppSessionCache.recentRoutes =
                    (listOf(routeToSave) + AppSessionCache.recentRoutes)
                        .distinctBy { it.id }
                        .sortedByDescending { it.fechaGuardado }
                        .take(3)

                Log.d(ROUTE_LOG_TAG, "Saving route in Firestore OK. uid=$uid, routeId=${docRef.id}")
                onSuccess()
            }
            .addOnFailureListener { exception ->
                Log.e(
                    ROUTE_LOG_TAG,
                    "Saving route in Firestore failed: ${exception.message ?: "unknown error"}. uid=$uid, routeId=${docRef.id}",
                    exception
                )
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
            Log.e(ROUTE_LOG_TAG, "Loading saved routes failed: auth.currentUser is null.")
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

                Log.d(ROUTE_LOG_TAG, "Saved routes loaded. uid=$uid, count=${routes.size}, limit=$limit")
                onSuccess(routes)
            }
            .addOnFailureListener { exception ->
                Log.e(
                    ROUTE_LOG_TAG,
                    "Loading saved routes failed: ${exception.message ?: "unknown error"}. uid=$uid, limit=$limit",
                    exception
                )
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
            Log.e(ROUTE_LOG_TAG, "Deleting route failed: auth.currentUser is null. routeId=$routeId")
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

                Log.d(ROUTE_LOG_TAG, "Route deleted. uid=$uid, routeId=$routeId")
                onSuccess()
            }
            .addOnFailureListener {
                Log.e(
                    ROUTE_LOG_TAG,
                    "Deleting route failed: ${it.message ?: "unknown error"}. uid=$uid, routeId=$routeId",
                    it
                )
                onError(it.message ?: "Error al eliminar ruta")
            }
    }

    companion object {
        private const val ROUTE_LOG_TAG = "RouteDebug"
    }
}
