package com.aura.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.aura.ai.data.db.dao.ChatDao
import com.aura.ai.data.db.dao.DocumentDao
import com.aura.ai.data.db.dao.MemoryDao
import com.aura.ai.data.db.dao.PromptDao
import com.aura.ai.data.db.entity.ChatMessageEntity
import com.aura.ai.data.db.entity.DocumentEntity
import com.aura.ai.data.db.entity.MemoryEntity
import com.aura.ai.data.db.entity.PromptEntity

@Database(
    entities = [
        ChatMessageEntity::class,
        PromptEntity::class,
        MemoryEntity::class,
        DocumentEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun promptDao(): PromptDao
    abstract fun memoryDao(): MemoryDao
    abstract fun documentDao(): DocumentDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aura_ai.db",
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
