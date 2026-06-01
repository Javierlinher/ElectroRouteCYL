package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.SavedPlace
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Repositorio para consultar y mantener los lugares favoritos del usuario.
 */
class FavoritesRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    /**
     * Obtiene el identificador del usuario autenticado para acceder a favoritos.
     */
    private fun getUserId(): String? {
        return auth.currentUser?.uid
    }

    /**
     * Consulta los lugares favoritos del usuario en Firestore.
     */
    fun getSavedPlaces(
        onSuccess: (List<SavedPlace>) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .get()
            .addOnSuccessListener { result ->
                val places = result.documents.mapNotNull { it.toObject(SavedPlace::class.java) }
                onSuccess(places)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar lugares guardados.")
            }
    }

    /**
     * Añade un lugar favorito al documento del usuario actual.
     */
    fun addPlace(
        place: SavedPlace,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        val docRef = db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document()

        val placeToSave = place.copy(id = docRef.id)

        docRef.set(placeToSave)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al guardar lugar.")
            }
    }

    /**
     * Actualiza los datos de un lugar favorito existente.
     */
    fun updatePlace(
        place: SavedPlace,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        if (place.id.isBlank()) {
            onError("El lugar no tiene id válido.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document(place.id)
            .set(place)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al actualizar lugar.")
            }
    }

    /**
     * Elimina un lugar favorito del usuario actual.
     */
    fun deletePlace(
        placeId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = getUserId()
        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document(placeId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                onError(it.message ?: "Error al eliminar lugar.")
            }
    }
}
