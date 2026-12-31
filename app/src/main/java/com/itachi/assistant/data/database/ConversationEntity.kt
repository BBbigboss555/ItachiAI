package com.itachi.assistant.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val text: String,
    val isUser: Boolean,
    val languageCode: String,
    val timestampMs: Long = System.currentTimeMillis()
)
