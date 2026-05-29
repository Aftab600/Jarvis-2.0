package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "learned_memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fact: String,
    val category: String = "Research",
    val timestamp: Long = System.currentTimeMillis(),
    val confidence: Float = 1.0f
)
