package com.example.apk_note

import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.ArrayList

class NotesAdapter(
    private var source: List<Note>,
    private val context: Context
) : RecyclerView.Adapter<NotesAdapter.NoteViewHolder>(), Filterable {

    private val firestore = FirestoreHelper()
    private var display: List<Note> = source
    private var isSelectionMode = false
    private var selectionListener: SelectionListener? = null

    interface SelectionListener {
        fun onSelectionChanged(selectedCount: Int)
        fun onSelectionModeChanged(isSelectionMode: Boolean)
    }

    fun setSelectionListener(listener: SelectionListener) {
        this.selectionListener = listener
    }

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.FRENCH)
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.FRENCH)

    class NoteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cardView: androidx.cardview.widget.CardView = itemView.findViewById(R.id.card_view)
        val titleTextView: TextView = itemView.findViewById(R.id.titleTextView)
        val contentTextView: TextView = itemView.findViewById(R.id.contentTextView)
        val dateTextView: TextView = itemView.findViewById(R.id.dateTextView)
        val updateButton: ImageView = itemView.findViewById(R.id.updateButon)
        val deleteButton: ImageView = itemView.findViewById(R.id.deleteButon)
        val selectionCheckbox: CheckBox = itemView.findViewById(R.id.selectionCheckbox)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.note_item, parent, false)
        return NoteViewHolder(view)
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        val note = display[position]

        holder.titleTextView.text = note.title
        holder.contentTextView.text = note.content
        holder.dateTextView.text = formatDate(note.createdAt)
        holder.selectionCheckbox.isChecked = note.isSelected

        // Gérer la visibilité des éléments selon le mode
        if (isSelectionMode) {
            holder.selectionCheckbox.visibility = View.VISIBLE
            holder.updateButton.visibility = View.GONE
            holder.deleteButton.visibility = View.GONE
        } else {
            holder.selectionCheckbox.visibility = View.GONE
            holder.updateButton.visibility = View.VISIBLE
            holder.deleteButton.visibility = View.VISIBLE
        }

        // Clic sur la carte
        holder.cardView.setOnClickListener {
            if (isSelectionMode) {
                // En mode sélection, cocher/décocher
                note.isSelected = !note.isSelected
                holder.selectionCheckbox.isChecked = note.isSelected
                notifyItemChanged(position)

                val selectedCount = getSelectedNotes().size
                selectionListener?.onSelectionChanged(selectedCount)

                // Changer l'apparence de la carte sélectionnée
                if (note.isSelected) {
                    holder.cardView.setCardBackgroundColor(
                        ContextCompat.getColor(context, R.color.selected_note_color)
                    )
                } else {
                    holder.cardView.setCardBackgroundColor(
                        ContextCompat.getColor(context, android.R.color.white)
                    )
                }
            } else {
                // Mode normal : ouvrir les détails
                openNoteDetails(note)
            }
        }

        // Long clic pour entrer en mode sélection
        holder.cardView.setOnLongClickListener {
            if (!isSelectionMode) {
                enterSelectionMode()
                note.isSelected = true
                notifyItemChanged(position)
                selectionListener?.onSelectionChanged(1)
                return@setOnLongClickListener true
            }
            false
        }

        // Clic sur la checkbox
        holder.selectionCheckbox.setOnClickListener {
            note.isSelected = holder.selectionCheckbox.isChecked
            val selectedCount = getSelectedNotes().size
            selectionListener?.onSelectionChanged(selectedCount)

            // Changer l'apparence
            if (note.isSelected) {
                holder.cardView.setCardBackgroundColor(
                    ContextCompat.getColor(context, R.color.selected_note_color)
                )
            } else {
                holder.cardView.setCardBackgroundColor(
                    ContextCompat.getColor(context, android.R.color.white)
                )
            }
        }

        // Boutons normaux (seulement en mode non-sélection)
        holder.updateButton.setOnClickListener {
            if (!isSelectionMode) {
                showUpdateConfirmation(note)
            }
        }

        holder.deleteButton.setOnClickListener {
            if (!isSelectionMode) {
                showDeleteConfirmation(note)
            }
        }
    }

    override fun getItemCount(): Int = display.size

    private fun formatDate(date: Date?): String {
        return if (date != null) {
            val datePart = dateFormat.format(date)
            val timePart = timeFormat.format(date)
            "$datePart - $timePart"
        } else {
            "Date inconnue"
        }
    }

    // MODE SÉLECTION
    fun enterSelectionMode() {
        isSelectionMode = true
        notifyDataSetChanged()
        selectionListener?.onSelectionModeChanged(true)
    }

    fun exitSelectionMode() {
        isSelectionMode = false
        // Désélectionner toutes les notes
        source.forEach { it.isSelected = false }
        display.forEach { it.isSelected = false }
        notifyDataSetChanged()
        selectionListener?.onSelectionModeChanged(false)
        selectionListener?.onSelectionChanged(0)
    }

    fun getSelectedNotes(): List<Note> {
        return display.filter { it.isSelected }
    }

    fun deleteSelectedNotes(onSuccess: () -> Unit) {
        val selectedNotes = getSelectedNotes()
        if (selectedNotes.isEmpty()) {
            Toast.makeText(context, "Aucune note sélectionnée", Toast.LENGTH_SHORT).show()
            return
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle("Supprimer ${selectedNotes.size} note(s)")
            .setMessage("Êtes-vous sûr de vouloir supprimer ${selectedNotes.size} note(s) ?")
            .setPositiveButton("Supprimer") { _, _ ->
                deleteNotesInSequence(selectedNotes, onSuccess)
            }
            .setNegativeButton("Annuler", null)
            .create()

        // Bouton rouge pour suppression
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(
                ContextCompat.getColor(context, R.color.red)
            )
        }

        dialog.show()
    }

    private fun deleteNotesInSequence(notes: List<Note>, onSuccess: () -> Unit) {
        if (notes.isEmpty()) {
            onSuccess()
            return
        }

        val note = notes.first()
        val remaining = notes.drop(1)

        if (note.id != null) {
            firestore.deleteNote(note.id,
                onSuccess = {
                    // Supprimer de la liste
                    refreshData(source.filter { it.id != note.id })

                    // Continuer avec les notes restantes
                    deleteNotesInSequence(remaining, onSuccess)
                },
                onFailure = {
                    Toast.makeText(context, "Erreur: ${it.message}", Toast.LENGTH_SHORT).show()
                    deleteNotesInSequence(remaining, onSuccess)
                }
            )
        } else {
            deleteNotesInSequence(remaining, onSuccess)
        }
    }

    fun shareSelectedNotes() {
        val selectedNotes = getSelectedNotes()
        if (selectedNotes.isEmpty()) {
            Toast.makeText(context, "Aucune note sélectionnée", Toast.LENGTH_SHORT).show()
            return
        }

        // Créer le texte à partager
        val shareText = buildShareText(selectedNotes)

        val intent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }

        context.startActivity(Intent.createChooser(intent, "Partager les notes"))
    }

    private fun buildShareText(notes: List<Note>): String {
        val stringBuilder = StringBuilder()

        if (notes.size == 1) {
            val note = notes.first()
            stringBuilder.append(" NOTE\n")
            stringBuilder.append("Titre: ${note.title}\n")
            stringBuilder.append("Date: ${formatDate(note.createdAt)}\n")
            stringBuilder.append("Contenu:\n${note.content}\n")
            stringBuilder.append("\n---\nPartagé depuis VocaNote")
        } else {
            stringBuilder.append(" NOTES (${notes.size})\n")
            stringBuilder.append("====================\n\n")

            notes.forEachIndexed { index, note ->
                stringBuilder.append(" Note ${index + 1}\n")
                stringBuilder.append("Titre: ${note.title}\n")
                stringBuilder.append("Date: ${formatDate(note.createdAt)}\n")
                stringBuilder.append("Contenu: ${note.content.take(100)}${if (note.content.length > 100) "..." else ""}\n")
                stringBuilder.append("-------------------\n")
            }

            stringBuilder.append("\n---\nPartagé depuis VocaNote")
        }

        return stringBuilder.toString()
    }

    // Méthode existante pour ouvrir les détails
    private fun openNoteDetails(note: Note) {
        Log.d("NOTES_ADAPTER", " Ouverture de la note: ${note.title}")

        // Créer une vue personnalisée pour le dialog
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_note_detail, null)

        // CORRECTION : Utiliser les bons IDs
        val titleTextView = dialogView.findViewById<TextView>(R.id.detail_title)
        val contentTextView = dialogView.findViewById<TextView>(R.id.detail_content)
        val dateTextView = dialogView.findViewById<TextView>(R.id.detail_date)

        titleTextView.text = note.title
        contentTextView.text = note.content
        dateTextView.text = formatDate(note.createdAt)

        AlertDialog.Builder(context)
            .setView(dialogView)
            .setPositiveButton("Fermer") { dialog, _ ->
                dialog.dismiss()
            }
            .setNeutralButton("Modifier") { dialog, _ ->
                dialog.dismiss()
                showUpdateConfirmation(note)
            }
            .setNegativeButton("Supprimer") { dialog, _ ->
                dialog.dismiss()
                showDeleteConfirmation(note)
            }
            .show()
    }

    fun refreshData(newNotes: List<Note>) {
        Log.d("NOTES_ADAPTER", " refreshData appelé avec ${newNotes.size} notes")

        source = newNotes
        display = newNotes
        notifyDataSetChanged()

        Log.d("NOTES_ADAPTER", " Adapter mis à jour avec ${newNotes.size} notes")
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val q = constraint?.toString()?.trim()?.lowercase() ?: ""
            val filtered = if (q.isEmpty()) {
                source
            } else {
                source.filter { n ->
                    n.title.lowercase().contains(q) ||
                            n.content.lowercase().contains(q)
                }
            }
            return FilterResults().apply { values = filtered }
        }

        @Suppress("UNCHECKED_CAST")
        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            display = results?.values as? List<Note> ?: emptyList()
            notifyDataSetChanged()
        }
    }

    private fun showUpdateConfirmation(note: Note) {
        val dateStr = formatDate(note.createdAt)

        AlertDialog.Builder(context)
            .setTitle("Modifier la note")
            .setMessage("Voulez-vous modifier la note créée le $dateStr ?\n\nTitre: ${note.title}")
            .setPositiveButton("Oui, modifier") { dialog, which ->
                val intent = Intent(context, UpdateNoteActivity::class.java).apply {
                    putExtra("note_id", note.id)
                    putExtra("note_title", note.title)
                    putExtra("note_content", note.content)
                }
                context.startActivity(intent)
            }
            .setNegativeButton("Annuler", null)
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    private fun showDeleteConfirmation(note: Note) {
        val dateStr = formatDate(note.createdAt)

        AlertDialog.Builder(context)
            .setTitle("Supprimer la note")
            .setMessage("Êtes-vous sûr de vouloir supprimer la note créée le $dateStr ?\n\nTitre: ${note.title}\n\nCette action est irréversible.")
            .setPositiveButton("Oui, supprimer") { dialog, which ->
                deleteNote(note)
            }
            .setNegativeButton("Annuler", null)
            .setNeutralButton("Voir le contenu") { dialog, which ->
                openNoteDetails(note)
            }
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show()
    }

    private fun deleteNote(note: Note) {
        val id = note.id
        if (id == null) {
            Toast.makeText(context, "ID manquant", Toast.LENGTH_SHORT).show()
            return
        }

        firestore.deleteNote(id,
            onSuccess = {
                refreshData(source.filter { it.id != id })
                Toast.makeText(context, "Note supprimée avec succès", Toast.LENGTH_SHORT).show()
            },
            onFailure = {
                Toast.makeText(context, "Erreur : ${it.message}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}