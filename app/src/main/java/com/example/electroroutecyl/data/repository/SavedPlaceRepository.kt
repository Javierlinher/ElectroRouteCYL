package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.cache.AppSessionCache
import com.example.electroroutecyl.data.model.SavedPlace
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Repositorio para guardar y administrar lugares favoritos en Firestore.
 */
class SavedPlaceRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    /**
     * Guarda un lugar favorito en la colección del usuario.
     */
    fun savePlace(
        place: SavedPlace,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        val doc = db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document()

        val placeWithId = place.copy(id = doc.id)

        doc.set(placeWithId)
            .addOnSuccessListener {
                AppSessionCache.savedPlaces =
                    (AppSessionCache.savedPlaces + placeWithId)
                        .sortedBy { savedPlace -> savedPlace.nombre.lowercase() }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al guardar el lugar.")
            }
    }

    /**
     * Consulta los lugares favoritos guardados del usuario.
     */
    fun getSavedPlaces(
        onSuccess: (List<SavedPlace>) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .get()
            .addOnSuccessListener {
                val list = it.documents
                    .mapNotNull { doc -> doc.toObject(SavedPlace::class.java) }
                    .sortedBy { savedPlace -> savedPlace.nombre.lowercase() }

                AppSessionCache.userId = uid
                AppSessionCache.savedPlaces = list

                onSuccess(list)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar lugares guardados.")
            }
    }

    /**
     * Actualiza nombre, dirección o coordenadas de un favorito.
     */
    fun updatePlace(
        place: SavedPlace,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document(place.id)
            .set(place)
            .addOnSuccessListener {
                AppSessionCache.savedPlaces = AppSessionCache.savedPlaces
                    .map { if (it.id == place.id) place else it }
                    .sortedBy { savedPlace -> savedPlace.nombre.lowercase() }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al actualizar el lugar.")
            }
    }

    /**
     * Elimina un lugar favorito guardado por el usuario.
     */
    fun deletePlace(
        placeId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError("No hay usuario autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document(placeId)
            .delete()
            .addOnSuccessListener {
                AppSessionCache.savedPlaces =
                    AppSessionCache.savedPlaces.filterNot { it.id == placeId }

                onSuccess()
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al eliminar el lugar.")
            }
    }
}
