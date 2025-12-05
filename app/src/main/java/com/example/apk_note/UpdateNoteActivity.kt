package com.example.apk_note

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.apk_note.databinding.ActivityUpdateNoteBinding

class UpdateNoteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUpdateNoteBinding
    private val firestore = FirestoreHelper()
    private var noteId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUpdateNoteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Récupère les données envoyées depuis NotesAdapter
        noteId = intent.getStringExtra("note_id")
        val noteTitle = intent.getStringExtra("note_title")
        val noteContent = intent.getStringExtra("note_content")

        // Remplis les champs
        binding.updateTitleEditText.setText(noteTitle)
        binding.UpdateContentEditText.setText(noteContent)

        // Quand on clique sur le bouton pour sauvegarder
        binding.updateSaveButton.setOnClickListener {
            val newTitle = binding.updateTitleEditText.text.toString().trim()
            val newContent = binding.UpdateContentEditText.text.toString().trim()

            if (noteId != null && newTitle.isNotEmpty() && newContent.isNotEmpty()) {
                val updatedNote = Note(id = noteId, title = newTitle, content = newContent)
                firestore.updateNote(updatedNote,
                    onSuccess = {
                        Toast.makeText(this, "Note mise à jour", Toast.LENGTH_SHORT).show()
                        finish() // ← Ce finish est correct, il retourne à MainActivity
                    },
                    onFailure = {
                        Toast.makeText(this, "Erreur : ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                )
            } else {
                Toast.makeText(this, "Champs vides ou ID manquant", Toast.LENGTH_SHORT).show()
            }
        }
    }
}