package com.aura.ai.save

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SavedDocument(
    val name: String,
    val uri: String,
    val sizeBytes: Long,
    val mimeType: String,
)

/**
 * Writes exported files to public Downloads/AuraAI and VERIFIES the file
 * really exists (MediaStore re-query / File check) before reporting success.
 */
class DocumentSaver(private val context: Context) {

    suspend fun save(
        content: String,
        format: String,
        fileName: String?,
        source: String,
    ): SavedDocument = withContext(Dispatchers.IO) {
        val fmt = DocumentExporter.Format.from(format)
        val base = sanitize(fileName ?: defaultName(fmt))
            .removeSuffix(".${fmt.ext}")
            .removeSuffix(".${fmt.ext.uppercase()}")
        val name = "$base.${fmt.ext}"
        val bytes = DocumentExporter.export(content, fmt, title = base, source = source)

        val saved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(name, fmt, bytes)
        } else {
            saveLegacy(name, fmt, bytes)
        }

        // --- Verification: the file must really exist with the right size ---
        val verified = verify(saved)
        if (verified == null) {
            AppLogger.e(TAG, "verification FAILED for $name")
            throw IllegalStateException("File create nahi hua: $name")
        }
        AppLogger.i(TAG, "saved+verified ${verified.name} (${verified.sizeBytes} bytes)")
        verified
    }

    private fun defaultName(fmt: DocumentExporter.Format): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
            .format(java.util.Date())
        return "AURA_$stamp"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveViaMediaStore(name: String, fmt: DocumentExporter.Format, bytes: ByteArray): SavedDocument {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, fmt.mime)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore insert failed for $name")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IllegalStateException("openOutputStream returned null for $name")
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)

        return SavedDocument(
            name = name,
            uri = uri.toString(),
            sizeBytes = bytes.size.toLong(),
            mimeType = fmt.mime,
        )
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(name: String, fmt: DocumentExporter.Format, bytes: ByteArray): SavedDocument {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            FOLDER,
        )
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Downloads folder create nahi ho paya (storage permission chahiye)")
        }
        val file = File(dir, name)
        file.writeBytes(bytes)
        return SavedDocument(
            name = name,
            uri = Uri.fromFile(file).toString(),
            sizeBytes = bytes.size.toLong(),
            mimeType = fmt.mime,
        )
    }

    private fun verify(doc: SavedDocument): SavedDocument? {
        return try {
            val uri = Uri.parse(doc.uri)
            if (uri.scheme == "content") {
                val size = context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DISPLAY_NAME),
                    null, null, null,
                )?.use { c ->
                    if (c.moveToFirst() && c.columnCount > 0) {
                        val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else -1L
                    } else {
                        -1L
                    }
                } ?: -1L
                if (size > 0) doc.copy(sizeBytes = size) else null
            } else {
                val file = File(uri.path ?: return null)
                if (file.exists() && file.length() > 0) doc.copy(sizeBytes = file.length()) else null
            }
        } catch (t: Throwable) {
            AppLogger.e(TAG, "verify error", t)
            null
        }
    }

    companion object {
        private const val TAG = "DocumentSaver"
        const val FOLDER = "AuraAI"

        fun sanitize(name: String): String {
            val cleaned = name.replace(Regex("""[\\/:*?"<>|\x00-\x1F]"""), "_").trim()
            return cleaned.take(80).ifEmpty { "AURA_note" }
        }

        fun contentUriFor(uriString: String): Uri = Uri.parse(uriString)
    }
}
