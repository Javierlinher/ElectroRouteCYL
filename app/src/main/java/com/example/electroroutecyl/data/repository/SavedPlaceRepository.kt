package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.SavedPlace
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

class SavedPlaceRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun savePlace(
        place: SavedPlace,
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
            .collection("savedPlaces")
            .document()

        val placeToSave = place.copy(
            id = docRef.id,
            createdAt = System.currentTimeMillis()
        )

        docRef.set(placeToSave)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al guardar el lugar.")
            }
    }

    fun getSavedPlaces(
        onSuccess: (List<SavedPlace>) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid

        if (uid == null) {
            onError("Usuario no autenticado.")
            return
        }

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { result ->
                val places = result.documents.mapNotNull { document ->
                    document.toObject(SavedPlace::class.java)
                }

                onSuccess(places)
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al cargar los lugares guardados.")
            }
    }

    fun deletePlace(
        placeId: String,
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
            .collection("savedPlaces")
            .document(placeId)
            .delete()
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al eliminar el lugar.")
            }
    }
}