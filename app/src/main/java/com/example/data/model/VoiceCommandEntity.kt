package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_commands")
data class VoiceCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val triggerPhrase: String,
    val actionType: String, // "SAY_FACT", "SUMMARIZE", "SEARCH", "ALERT"
    val actionPayload: String
)
