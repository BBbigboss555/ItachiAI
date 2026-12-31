package com.itachi.assistant.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ConversationEntity::class],
    version = 1,
    exportSchema = true
)
abstract class ItachiDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
}
