package com.example.apk_note

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.apk_note.databinding.ActivityAddNoteBinding
import java.util.*

class AddNoteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddNoteBinding
    private val firestore = FirestoreHelper()
    private var isRecording = false
    private var currentSpeechType: String = ""

    private lateinit var speechRecognizer: SpeechRecognizer
    private var lastSpokenText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddNoteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        setupClickListeners()
        setupSpeechRecognizer()
    }

    private fun setupClickListeners() {
        binding.saveButton.setOnClickListener {
            saveNote()
        }

        binding.voiceTitleButton.setOnClickListener {
            if (!isRecording) {
                startVoiceRecording("title")
            }
        }

        binding.voiceContentButton.setOnClickListener {
            if (!isRecording) {
                startVoiceRecording("content")
            }
        }

        binding.voiceFullButton.setOnClickListener {
            if (!isRecording) {
                startVoiceRecording("full")
            }
        }

        binding.stopButton.setOnClickListener {
            if (isRecording) {
                stopVoiceRecording()
            }
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                runOnUiThread {
                    binding.voiceStatusText.text = "Prêt à écouter..."
                }
            }

            override fun onBeginningOfSpeech() {
                runOnUiThread {
                    binding.voiceStatusText.text = "Écoute en cours..."
                }
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (isRecording && lastSpokenText.isNotEmpty()) {
                    runOnUiThread {
                        val needsPunctuation = shouldAddPunctuation(lastSpokenText)
                        if (needsPunctuation) {
                            addPunctuationToLastSentence(".")
                        }
                    }
                }

                if (isRecording) {
                    android.os.Handler().postDelayed({
                        if (isRecording) {
                            restartListening()
                        }
                    }, 500)
                }
            }

            override fun onError(error: Int) {
                runOnUiThread {
                    when (error) {
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            if (isRecording) {
                                binding.voiceStatusText.text = "Silence détecté"
                                restartListening()
                            }
                        }
                        SpeechRecognizer.ERROR_NO_MATCH -> {
                            if (isRecording) {
                                restartListening()
                            }
                        }
                        else -> {
                            if (isRecording) {
                                restartListening()
                            }
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { matches ->
                    if (matches.isNotEmpty()) {
                        val spokenText = matches[0]
                        lastSpokenText = spokenText

                        val processedText = addIntelligentPunctuation(spokenText)

                        runOnUiThread {
                            binding.voiceStatusText.text = "Reconnu: ${processedText.take(40)}..."
                            applyTextToField(processedText)
                        }
                    }
                }

                if (isRecording) {
                    restartListening()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {}

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startVoiceRecording(type: String) {
        currentSpeechType = type
        isRecording = true
        lastSpokenText = ""

        if (ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Microphone nécessaire", Toast.LENGTH_LONG).show()
            return
        }

        binding.voiceIndicator.visibility = android.view.View.VISIBLE
        binding.stopButton.visibility = android.view.View.VISIBLE
        binding.voiceStatusText.text = "ENREGISTREMENT ACTIF - Parlez normalement"

        binding.voiceTitleButton.visibility = android.view.View.GONE
        binding.voiceContentButton.visibility = android.view.View.GONE
        binding.voiceFullButton.visibility = android.view.View.GONE

        startListening()
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.FRENCH)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10000L)
        }

        speechRecognizer.startListening(intent)
    }

    private fun restartListening() {
        if (isRecording) {
            try {
                android.os.Handler().postDelayed({
                    if (isRecording) {
                        speechRecognizer.startListening(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.FRENCH)
                            }
                        )
                    }
                }, 300)
            } catch (e: Exception) {
                if (isRecording) {
                    restartListening()
                }
            }
        }
    }

    private fun addIntelligentPunctuation(text: String): String {
        if (text.isEmpty()) return text

        var result = text

        // Détecter les questions
        val questionWords = listOf("qui", "quoi", "où", "quand", "comment", "pourquoi", "est-ce", "quel", "quelle", "combien")
        val isQuestion = questionWords.any { word ->
            result.lowercase(Locale.FRENCH).startsWith("$word ") ||
                    result.lowercase(Locale.FRENCH).contains(" $word ")
        }

        // Détecter les exclamations
        val exclamationWords = listOf("incroyable", "formidable", "super", "génial", "attention", "stop", "wow", "bravo")
        val isExclamation = exclamationWords.any { word ->
            result.lowercase(Locale.FRENCH).contains(word)
        }

        val words = result.split(" ")
        val wordCount = words.size

        val hasPunctuation = result.endsWith(".") || result.endsWith("?") || result.endsWith("!") || result.endsWith(",")

        if (!hasPunctuation) {
            when {
                isQuestion -> result += "?"
                isExclamation -> result += "!"
                wordCount >= 8 -> result += "."
                wordCount >= 4 -> result += ","
            }
        }

        if (result.isNotEmpty()) {
            result = result.substring(0, 1).uppercase(Locale.FRENCH) + result.substring(1)
        }

        return result
    }

    private fun shouldAddPunctuation(text: String): Boolean {
        if (text.isEmpty()) return false

        val endsWithPunctuation = text.endsWith(".") || text.endsWith("?") || text.endsWith("!") || text.endsWith(",")

        return !endsWithPunctuation && text.split(" ").size >= 3
    }

    private fun addPunctuationToLastSentence(punctuation: String) {
        when (currentSpeechType) {
            "title" -> {
                val currentText = binding.titleEditText.text.toString()
                if (!currentText.endsWith(punctuation)) {
                    binding.titleEditText.setText("$currentText$punctuation")
                }
            }
            "content", "full" -> {
                val currentText = binding.contentEditText.text.toString()
                if (!currentText.endsWith(punctuation) && currentText.isNotEmpty()) {
                    binding.contentEditText.setText("$currentText$punctuation")
                }
            }
        }
    }

    private fun applyTextToField(text: String) {
        when (currentSpeechType) {
            "title" -> {
                val current = binding.titleEditText.text.toString()
                if (current.isEmpty()) {
                    binding.titleEditText.setText(text)
                } else {
                    val separator = if (current.endsWith(" ") || text.startsWith(" ")) "" else " "
                    binding.titleEditText.setText("$current$separator$text")
                }
            }
            "content" -> {
                val current = binding.contentEditText.text.toString()
                if (current.isEmpty()) {
                    binding.contentEditText.setText(text)
                } else {
                    val lastChar = current.takeLast(1)
                    val needsSpace = when (lastChar) {
                        ".", "?", "!", "\n" -> false
                        else -> true
                    }
                    val separator = if (needsSpace) " " else ""
                    binding.contentEditText.setText("$current$separator$text")
                }
            }
            "full" -> {
                if (binding.titleEditText.text.toString().isEmpty()) {
                    val firstPart = text.split(Regex("[.!?]")).firstOrNull() ?: text
                    binding.titleEditText.setText(firstPart.trim())

                    val remaining = text.substring(firstPart.length).trim()
                    if (remaining.isNotEmpty()) {
                        binding.contentEditText.setText(remaining)
                    }
                } else {
                    val current = binding.contentEditText.text.toString()
                    val separator = if (current.isEmpty()) "" else " "
                    binding.contentEditText.setText("$current$separator$text")
                }
            }
        }
    }

    private fun stopVoiceRecording() {
        if (!isRecording) return

        isRecording = false

        try {
            speechRecognizer.stopListening()
        } catch (e: Exception) {
        }

        cleanUpFinalText()

        binding.voiceIndicator.visibility = android.view.View.GONE
        binding.stopButton.visibility = android.view.View.GONE
        binding.voiceTitleButton.visibility = android.view.View.VISIBLE
        binding.voiceContentButton.visibility = android.view.View.VISIBLE
        binding.voiceFullButton.visibility = android.view.View.VISIBLE

        Toast.makeText(this, "Enregistrement terminé", Toast.LENGTH_SHORT).show()
    }

    private fun cleanUpFinalText() {
        val content = binding.contentEditText.text.toString()
        if (content.isNotEmpty()) {
            var cleaned = content

            cleaned = cleaned.replace(Regex("\\s+"), " ")
            cleaned = cleaned.replace(Regex("([.!?])([^\\s])"), "$1 $2")

            val sentences = cleaned.split(Regex("[.!?]\\s+"))
            cleaned = sentences.joinToString(". ") { sentence ->
                if (sentence.isNotEmpty()) {
                    sentence.substring(0, 1).uppercase(Locale.FRENCH) + sentence.substring(1)
                } else {
                    sentence
                }
            }

            binding.contentEditText.setText(cleaned)
        }
    }

    private fun saveNote() {
        val title = binding.titleEditText.text.toString().trim()
        val content = binding.contentEditText.text.toString().trim()

        if (title.isEmpty() || content.isEmpty()) {
            Toast.makeText(this, "Titre et contenu obligatoires", Toast.LENGTH_SHORT).show()
            return
        }

        val note = Note(
            title = title,
            content = content,
            createdAt = Date()
        )

        firestore.addNote(note,
            onSuccess = {
                Toast.makeText(this, "Note sauvegardée !", Toast.LENGTH_SHORT).show()
                finish()
            },
            onFailure = { e ->
                Toast.makeText(this, "Erreur : ${e.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer.destroy()
    }
}