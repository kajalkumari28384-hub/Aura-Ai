package com.aura.ai.data.repo

import com.aura.ai.data.db.dao.PromptDao
import com.aura.ai.data.db.entity.PromptEntity
import kotlinx.coroutines.flow.Flow

class PromptRepository(private val dao: PromptDao) {

    fun observeAll(): Flow<List<PromptEntity>> = dao.observeAll()

    fun search(query: String): Flow<List<PromptEntity>> = dao.search(query)

    fun observeFavorites(): Flow<List<PromptEntity>> = dao.observeFavorites()

    suspend fun save(
        title: String,
        input: String,
        output: String,
        category: String = "general",
        favorite: Boolean = false,
    ): Long = dao.insert(
        PromptEntity(
            title = title.take(80),
            input = input,
            output = output,
            category = category,
            favorite = favorite,
        ),
    )

    suspend fun toggleFavorite(prompt: PromptEntity) =
        dao.update(prompt.copy(favorite = !prompt.favorite))

    suspend fun delete(prompt: PromptEntity) = dao.delete(prompt)

    suspend fun clear() = dao.clear()
}
