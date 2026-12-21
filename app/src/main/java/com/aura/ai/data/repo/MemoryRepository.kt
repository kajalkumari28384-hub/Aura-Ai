package com.aura.ai.data.repo

import com.aura.ai.data.db.dao.MemoryDao
import com.aura.ai.data.db.entity.MemoryEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Personal memory (Room-backed). The user can edit, delete, export and wipe
 * everything at any time — memory is opt-in via Settings.
 */
class MemoryRepository(private val dao: MemoryDao) {

    fun observeAll(): Flow<List<MemoryEntity>> = dao.observeAll()

    fun search(query: String): Flow<List<MemoryEntity>> = dao.search(query)

    suspend fun remember(key: String, value: String, category: String = "preference"): Long {
        val existing = dao.getAll().firstOrNull {
            it.key.equals(key, ignoreCase = true)
        }
        return if (existing != null) {
            dao.update(
                existing.copy(
                    value = value,
                    category = category,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            existing.id
        } else {
            dao.insert(MemoryEntity(key = key, value = value, category = category))
        }
    }

    suspend fun update(memory: MemoryEntity) =
        dao.update(memory.copy(updatedAt = System.currentTimeMillis()))

    suspend fun delete(memory: MemoryEntity) = dao.delete(memory)

    suspend fun clear() = dao.clear()

    suspend fun all(): List<MemoryEntity> = dao.getAll()

    /** JSON export of every memory (shareable from the Memory screen). */
    suspend fun exportJson(): String {
        val array = JSONArray()
        dao.getAll().forEach { m ->
            array.put(
                JSONObject()
                    .put("key", m.key)
                    .put("value", m.value)
                    .put("category", m.category)
                    .put("updated", m.updatedAt),
            )
        }
        return JSONObject().put("app", "AURA AI").put("memories", array).toString(2)
    }

    /** Compact block injected into AI prompts when memory is enabled. */
    suspend fun promptBlock(): String {
        val all = dao.getAll()
        if (all.isEmpty()) return ""
        return buildString {
            appendLine("Known user preferences (from local memory):")
            all.take(30).forEach { appendLine("- ${it.key}: ${it.value.take(160)}") }
        }
    }
}
