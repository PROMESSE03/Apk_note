package com.example.apk_note

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.apk_note.databinding.ActivityMainBinding
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity(), NotesAdapter.SelectionListener {

    private lateinit var binding: ActivityMainBinding
    private val firestore = FirestoreHelper()
    private lateinit var notesAdapter: NotesAdapter
    private var isSelectionMode = false

    private val onBackPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (isSelectionMode) {
                exitSelectionMode()
            } else {
                showExitConfirmation()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        Log.d("MAIN_ACTIVITY", "=== DÉMARRAGE APPLICATION ===")

        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        // Utiliser simplement la toolbar par défaut
        setSupportActionBar(binding.toolbar)

        setupRecyclerView()
        setupClickListeners()
        loadNotes()

        Log.d("MAIN_ACTIVITY", "Configuration terminée")
    }

    private fun setupRecyclerView() {
        notesAdapter = NotesAdapter(emptyList(), this)
        notesAdapter.setSelectionListener(this)

        binding.notesRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.notesRecyclerView.adapter = notesAdapter
    }

    private fun setupClickListeners() {
        binding.addButton.setOnClickListener {
            Log.d("MAIN_ACTIVITY", " Bouton ajouter cliqué")
            val intent = Intent(this, AddNoteActivity::class.java)
            startActivity(intent)
        }

        binding.voiceFab.setOnClickListener {
            Log.d("MAIN_ACTIVITY", " Bouton vocal cliqué")
            val intent = Intent(this, AddNoteActivity::class.java)
            startActivity(intent)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        Log.d("MAIN_ACTIVITY", " Création du menu options")
        menuInflater.inflate(R.menu.menu_main, menu)

        val searchItem = menu.findItem(R.id.action_search)
        val searchView = searchItem.actionView as SearchView

        searchView.queryHint = "Rechercher une note..."
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                return false
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                notesAdapter.filter.filter(newText)
                return true
            }
        })
        return true
    }

    // CORRECTION : Cette méthode est ESSENTIELLE pour afficher/cacher les options
    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        super.onPrepareOptionsMenu(menu)

        val selectItem = menu.findItem(R.id.action_select)
        val shareItem = menu.findItem(R.id.action_share)
        val deleteItem = menu.findItem(R.id.action_delete_multiple)
        val cancelItem = menu.findItem(R.id.action_cancel_selection)
        val searchItem = menu.findItem(R.id.action_search)
        val logoutItem = menu.findItem(R.id.action_logout)

        if (isSelectionMode) {
            // Mode sélection : afficher les actions de sélection
            selectItem.isVisible = false
            shareItem.isVisible = true
            deleteItem.isVisible = true
            cancelItem.isVisible = true
            searchItem.isVisible = false
            logoutItem.isVisible = false

            // Mettre à jour le titre
            supportActionBar?.title = "$selectedCount sélectionné(s)"
        } else {
            // Mode normal : afficher les actions normales
            selectItem.isVisible = true
            shareItem.isVisible = false
            deleteItem.isVisible = false
            cancelItem.isVisible = false
            searchItem.isVisible = true
            logoutItem.isVisible = true

            // Remettre le titre normal
            supportActionBar?.title = getString(R.string.app_name)
        }

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_select -> {
                // Entrer en mode sélection
                enterSelectionMode()
                true
            }
            R.id.action_share -> {
                // Partager les notes sélectionnées
                notesAdapter.shareSelectedNotes()
                true
            }
            R.id.action_delete_multiple -> {
                // Supprimer les notes sélectionnées
                notesAdapter.deleteSelectedNotes {
                    Toast.makeText(this, "Notes supprimées", Toast.LENGTH_SHORT).show()
                    exitSelectionMode()
                }
                true
            }
            R.id.action_cancel_selection -> {
                // Annuler la sélection
                exitSelectionMode()
                true
            }
            R.id.action_logout -> {
                showRedLogoutConfirmation()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun enterSelectionMode() {
        isSelectionMode = true
        notesAdapter.enterSelectionMode()

        // Forcer la mise à jour du menu
        invalidateOptionsMenu()
    }

    private fun exitSelectionMode() {
        isSelectionMode = false
        notesAdapter.exitSelectionMode()

        // Forcer la mise à jour du menu
        invalidateOptionsMenu()
    }

    // Variable pour suivre le nombre de notes sélectionnées
    private var selectedCount = 0

    // Implémentation de l'interface SelectionListener
    override fun onSelectionChanged(selectedCount: Int) {
        this.selectedCount = selectedCount
        if (isSelectionMode) {
            // Mettre à jour le titre avec le nombre de sélectionnés
            supportActionBar?.title = "$selectedCount sélectionné(s)"
        }
    }

    override fun onSelectionModeChanged(isSelectionMode: Boolean) {
        this.isSelectionMode = isSelectionMode

        // Mettre à jour la visibilité des FABs
        if (isSelectionMode) {
            binding.addButton.hide()
            binding.voiceFab.hide()
        } else {
            binding.addButton.show()
            binding.voiceFab.show()
            selectedCount = 0 // Réinitialiser le compteur
        }

        // Forcer la mise à jour du menu
        invalidateOptionsMenu()
    }

    private fun showRedLogoutConfirmation() {
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Déconnexion")
            .setMessage("Voulez-vous vraiment vous déconnecter ?")
            .setPositiveButton("Se déconnecter") { _, _ ->
                logoutUser()
            }
            .setNegativeButton("Annuler", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(
                ContextCompat.getColor(this, R.color.red)
            )
        }

        dialog.show()
    }

    private fun logoutUser() {
        Log.d("MAIN_ACTIVITY", " Déconnexion de l'utilisateur")
        FirebaseAuth.getInstance().signOut()
        Toast.makeText(this, "Déconnexion réussie", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    override fun onResume() {
        super.onResume()
        Log.d("MAIN_ACTIVITY", "🔄 onResume appelé - Rechargement automatique")
        loadNotes()
    }

    private fun loadNotes() {
        Log.d("MAIN_ACTIVITY", " Début du chargement des notes...")

        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser == null) {
            Toast.makeText(this, "Erreur: Utilisateur déconnecté", Toast.LENGTH_LONG).show()
            return
        }

        firestore.getNotes({ notes ->
            Log.d("MAIN_ACTIVITY", "Reçu ${notes.size} notes de Firestore")

            runOnUiThread {
                notesAdapter.refreshData(notes)

                if (notes.isNotEmpty()) {
                    if (notes.size == 1) {
                        Toast.makeText(this, " 1 note chargée", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, " ${notes.size} notes chargées", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(this, " Aucune note trouvée", Toast.LENGTH_LONG).show()
                }
            }
        }, { error ->
            Log.e("MAIN_ACTIVITY", " ERREUR dans loadNotes: ${error.message}")
            runOnUiThread {
                Toast.makeText(this, " Erreur: ${error.message}", Toast.LENGTH_LONG).show()
                notesAdapter.refreshData(emptyList())
            }
        })
    }

    private fun showExitConfirmation() {
        if (isTaskRoot) {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Quitter l'application")
                .setMessage("Voulez-vous vraiment quitter VocaNote ?")
                .setPositiveButton("Oui") { _, _ ->
                    onBackPressedCallback.isEnabled = false
                    finishAffinity()
                }
                .setNegativeButton("Non", null)
                .setOnDismissListener {}
                .show()
        } else {
            onBackPressedCallback.isEnabled = false
            onBackPressedDispatcher.onBackPressed()
        }
    }
}