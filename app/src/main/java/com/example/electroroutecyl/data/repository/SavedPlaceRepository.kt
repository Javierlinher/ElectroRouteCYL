package com.example.electroroutecyl.data.repository

import com.example.electroroutecyl.data.model.SavedPlace
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class SavedPlaceRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun savePlace(
        place: SavedPlace,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid ?: return

        val doc = db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document()

        val placeWithId = place.copy(id = doc.id)

        doc.set(placeWithId)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it.message ?: "Error") }
    }

    fun getSavedPlaces(
        onSuccess: (List<SavedPlace>) -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .get()
            .addOnSuccessListener {
                val list = it.documents.mapNotNull { doc ->
                    doc.toObject(SavedPlace::class.java)
                }
                onSuccess(list)
            }
            .addOnFailureListener {
                onError(it.message ?: "Error al cargar")
            }
    }

    fun updatePlace(
        place: SavedPlace,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document(place.id)
            .set(place)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it.message ?: "Error") }
    }

    fun deletePlace(
        placeId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users")
            .document(uid)
            .collection("savedPlaces")
            .document(placeId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it.message ?: "Error") }
    }
}