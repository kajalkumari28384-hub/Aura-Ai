package com.aura.ai.data.repo

import android.content.Context
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import com.aura.ai.data.db.dao.ChatDao
import com.aura.ai.data.db.entity.ChatMessageEntity
import com.aura.ai.save.DocumentSaver
import com.aura.ai.save.SavedDocument
import kotlinx.coroutines.flow.Flow

/**
 * Chat persistence + the automatic-save pipeline for completed AI answers.
 */
class ChatRepository(
    @Suppress("unused") private val context: Context,
    private val dao: ChatDao,
    private val prefs: UserPrefs,
    private val saver: DocumentSaver,
    private val documents: DocumentsRepository,
) {

    fun observeAll(): Flow<List<ChatMessageEntity>> = dao.observeAll()

    suspend fun add(role: String, content: String, provider: String? = null): Long {
        val settings = prefs.current()
        if (!settings.storeChatHistory) {
            // Privacy mode: nothing touches disk.
            return -1L
        }
        return dao.insert(ChatMessageEntity(role = role, content = content, provider = provider))
    }

    /** Adds an assistant message and, when enabled, exports it to a real file. */
    suspend fun addAssistantAndMaybeSave(content: String, provider: String?): SavedDocument? {
        add("assistant", content, provider)
        val settings = prefs.current()
        if (!settings.autoSave) return null
        return try {
            val saved = saver.save(
                content = content,
                format = settings.autoSaveFormat,
                fileName = null,
                source = "chat",
            )
            documents.record(saved, source = "chat")
            AppLogger.i(TAG, "auto-saved chat reply → ${saved.name}")
            saved
        } catch (t: Throwable) {
            AppLogger.e(TAG, "auto-save failed", t)
            null
        }
    }

    /** One-shot snapshot of the transcript (for building AI context). */
    suspend fun latest(): List<ChatMessageEntity> = dao.getAll()

    suspend fun clear() = dao.clear()

    suspend fun count(): Int = dao.count()

    companion object {
        private const val TAG = "ChatRepository"
    }
}
