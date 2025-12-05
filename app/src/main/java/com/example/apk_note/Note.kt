package com.example.apk_note

import java.util.Date

data class Note(
    val id: String? = null,
    val title: String = "",
    val content: String = "",
    val createdAt: Date? = null,
    var isSelected: Boolean = false // Nouveau : pour la sélection multiple
)