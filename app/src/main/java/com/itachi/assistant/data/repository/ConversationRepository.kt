package com.itachi.assistant.data.repository

import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.common.ConversationMessage
import com.itachi.assistant.data.database.ConversationDao
import com.itachi.assistant.data.database.ConversationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConversationRepository @Inject constructor(
    private val dao: ConversationDao
) {
    fun observeMessages(limit: Int = 100): Flow<List<ConversationMessage>> {
        return dao.observeRecent(limit).map { rows ->
            rows.map { row ->
                ConversationMessage(
                    id = row.id,
                    text = row.text,
                    isUser = row.isUser,
                    language = AssistantLanguage.entries.firstOrNull { it.code == row.languageCode }
                        ?: AssistantLanguage.ENGLISH,
                    timestampMs = row.timestampMs
                )
            }
        }
    }

    suspend fun addMessage(text: String, isUser: Boolean, language: AssistantLanguage): Long {
        return dao.insert(
            ConversationEntity(
                text = text,
                isUser = isUser,
                languageCode = language.code,
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }
}
