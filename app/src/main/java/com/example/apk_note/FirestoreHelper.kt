package com.example.apk_note

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import android.os.Handler
import android.os.Looper

class FirestoreHelper {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun getUserNotesCollection() = db.collection("users")
        .document(auth.currentUser?.uid ?: "")
        .collection("notes")

    // LIRE toutes les notes avec MIGRATION AUTOMATIQUE
    fun getNotes(onSuccess: (List<Note>) -> Unit, onFailure: (Exception) -> Unit) {
        val user = auth.currentUser
        if (user == null) {
            onFailure(Exception("Utilisateur non connecté"))
            return
        }

        Log.d("FIRESTORE_FIX", " Recherche des notes...")

        getUserNotesCollection().get()
            .addOnSuccessListener { result ->
                Log.d("FIRESTORE_FIX", " ${result.size()} documents trouvés")

                if (result.isEmpty) {
                    Log.w("FIRESTORE_FIX", "Aucun document trouvé")
                    onSuccess(emptyList())
                    return@addOnSuccessListener
                }

                val notes = mutableListOf<Note>()
                var needsMigration = false

                for (document in result) {
                    Log.d("FIRESTORE_FIX", "Document: ${document.id}")
                    Log.d("FIRESTORE_FIX", "   Données: ${document.data}")

                    val title = document.getString("title") ?: ""
                    val content = document.getString("content") ?: ""
                    var createdAt = document.getDate("createdAt")

                    // VÉRIFIER SI createdAt MANQUE
                    if (createdAt == null) {
                        Log.w("FIRESTORE_FIX", "Champ 'createdAt' manquant pour ${document.id}")
                        needsMigration = true
                        createdAt = Date() // Date actuelle par défaut

                        // MIGRER AUTOMATIQUEMENT
                        migrateNoteWithDate(document.id, title, content)
                    }

                    val note = Note(
                        id = document.id,
                        title = title,
                        content = content,
                        createdAt = createdAt
                    )
                    notes.add(note)
                }

                if (needsMigration) {
                    Log.d("FIRESTORE_FIX", " Migration terminée - rechargement dans 2s")
                    // Recharger après migration
                    Handler(Looper.getMainLooper()).postDelayed({
                        getNotes(onSuccess, onFailure)
                    }, 2000)
                } else {
                    Log.d("FIRESTORE_FIX", "${notes.size} notes préparées")
                    onSuccess(notes)
                }
            }
            .addOnFailureListener { exception ->
                Log.e("FIRESTORE_FIX", "Erreur: ${exception.message}")
                onFailure(exception)
            }
    }

    // MIGRER une note pour ajouter le champ createdAt
    private fun migrateNoteWithDate(noteId: String, title: String, content: String) {
        val map = hashMapOf(
            "title" to title,
            "content" to content,
            "createdAt" to Date() // Ajouter la date actuelle
        )

        getUserNotesCollection().document(noteId)
            .set(map)
            .addOnSuccessListener {
                Log.d("FIRESTORE_FIX", "Note migrée: $noteId")
            }
            .addOnFailureListener { e ->
                Log.e("FIRESTORE_FIX", "Erreur migration: ${e.message}")
            }
    }

    // AJOUTER une note (garantir que createdAt est présent)
    fun addNote(note: Note, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) {
        val map = hashMapOf(
            "title" to note.title,
            "content" to note.content,
            "createdAt" to (note.createdAt ?: Date()) // Toujours inclure createdAt
        )

        Log.d("FIRESTORE_FIX", "Ajout note avec createdAt")

        getUserNotesCollection().add(map)
            .addOnSuccessListener {
                Log.d("FIRESTORE_FIX", "Note ajoutée avec createdAt")
                onSuccess()
            }
            .addOnFailureListener { e ->
                Log.e("FIRESTORE_FIX", "Erreur ajout: ${e.message}")
                onFailure(e)
            }
    }

    // MODIFIER une note
    fun updateNote(note: Note, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) {
        if (note.id == null) {
            onFailure(Exception("ID de note manquant"))
            return
        }

        val map = hashMapOf(
            "title" to note.title,
            "content" to note.content
            // On ne modifie pas createdAt pour garder la date originale
        )

        getUserNotesCollection().document(note.id)
            .set(map)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    // SUPPRIMER une note
    fun deleteNote(noteId: String, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) {
        getUserNotesCollection().document(noteId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }
}