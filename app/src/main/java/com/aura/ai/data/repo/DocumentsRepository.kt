package com.aura.ai.data.repo

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.aura.ai.data.db.dao.DocumentDao
import com.aura.ai.data.db.entity.DocumentEntity
import com.aura.ai.save.SavedDocument
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Document library: Room index of every file AURA saved, plus open/share/delete
 * with real verification that the file is gone after a delete.
 */
class DocumentsRepository(
    private val context: Context,
    private val dao: DocumentDao,
) {

    fun observeAll(): Flow<List<DocumentEntity>> = dao.observeAll()

    fun search(query: String): Flow<List<DocumentEntity>> = dao.search(query)

    suspend fun record(saved: SavedDocument, source: String): Long {
        val existing = dao.findByUri(saved.uri)
        if (existing != null) return existing.id
        return dao.insert(
            DocumentEntity(
                name = saved.name,
                format = saved.name.substringAfterLast('.', "bin"),
                uri = saved.uri,
                sizeBytes = saved.sizeBytes,
                source = source,
            ),
        )
    }

    suspend fun delete(entity: DocumentEntity): Result<Unit> {
        val uri = Uri.parse(entity.uri)
        return try {
            val removed = if (uri.scheme == "content") {
                val rows = context.contentResolver.delete(uri, null, null)
                rows > 0 || !exists(uri)
            } else {
                val file = File(uri.path ?: return Result.failure(IllegalStateException("bad uri")))
                file.delete() || !file.exists()
            }
            if (removed) {
                dao.delete(entity)
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("File delete nahi hua"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun findByTarget(target: String): DocumentEntity? =
        dao.findByNameOrUri(target, target) ?: dao.getAll().firstOrNull {
            it.name.equals(target, ignoreCase = true) || it.uri.endsWith(target)
        }

    suspend fun all(): List<DocumentEntity> = dao.getAll()

    suspend fun clearAll(entities: List<DocumentEntity>): Int {
        var count = 0
        entities.forEach { if (delete(it).isSuccess) count++ }
        return count
    }

    private fun exists(uri: Uri): Boolean = try {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null)
            ?.use { it.moveToFirst() } == true
    } catch (t: Throwable) {
        false
    }

    fun open(entity: DocumentEntity): Boolean {
        val uri = Uri.parse(entity.uri)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            val data = if (uri.scheme == "file") {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(uri.path!!),
                )
            } else {
                uri
            }
            setDataAndType(data, mimeFor(entity.format))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    fun share(entity: DocumentEntity): Boolean {
        val uri = Uri.parse(entity.uri)
        val content = if (uri.scheme == "file") {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(uri.path!!))
        } else {
            uri
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeFor(entity.format)
            putExtra(Intent.EXTRA_STREAM, content)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(
                Intent.createChooser(intent, "Share ${entity.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    private fun mimeFor(format: String): String = when (format.lowercase()) {
        "json" -> "application/json"
        "html" -> "text/html"
        "csv" -> "text/csv"
        "pdf" -> "application/pdf"
        else -> "text/plain"
    }
}
