package com.example.electroroutecyl.data.remote

import com.example.electroroutecyl.data.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestore

class FirestoreService {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()

    fun createUserProfile(
        userProfile: UserProfile,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        db.collection("users")
            .document(userProfile.uid)
            .set(userProfile)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { exception ->
                onError(exception.message ?: "Error al guardar el perfil de usuario.")
            }
    }
}