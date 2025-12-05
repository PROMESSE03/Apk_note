package com.example.apk_note

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class SimpleFirestoreHelper {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun getNotesSimple(onSuccess: (List<Map<String, Any>>) -> Unit) {
        val user = auth.currentUser
        if (user == null) {
            Log.e("SIMPLE", " User null")
            onSuccess(emptyList())
            return
        }

        Log.d("SIMPLE", " Get notes for user: ${user.uid}")
        Log.d("SIMPLE", " Path: users/${user.uid}/notes")

        db.collection("users").document(user.uid).collection("notes")
            .get()
            .addOnSuccessListener { result ->
                Log.d("SIMPLE", " Firestore success - ${result.size()} documents")

                if (result.isEmpty) {
                    Log.w("SIMPLE", " No documents found in collection")
                }

                val notes = result.map { doc ->
                    mapOf(
                        "id" to doc.id,
                        "title" to (doc.getString("title") ?: "No title"),
                        "content" to (doc.getString("content") ?: "No content"),
                        "data" to doc.data // Inclure toutes les données pour debug
                    )
                }

                Log.d("SIMPLE", " Prepared ${notes.size} notes for callback")
                onSuccess(notes)
            }
            .addOnFailureListener { exception ->
                Log.e("SIMPLE", " Firestore error: ${exception.message}")
                onSuccess(emptyList())
            }
    }
}