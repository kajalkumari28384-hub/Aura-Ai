package com.aura.ai.screen

import android.graphics.Bitmap
import android.graphics.Rect
import com.aura.ai.core.util.AppLogger
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrBlock(
    val text: String,
    val bounds: Rect,
)

data class OcrResult(
    val text: String,
    val blocks: List<OcrBlock>,
    val recognizer: String,
)

/**
 * On-device OCR with ML Kit (Latin + Devanagari). Runs fully offline —
 * the models ship inside the app dependencies.
 */
object OcrManager {

    private const val TAG = "OcrManager"

    suspend fun recognize(bitmap: Bitmap): OcrResult = withContext(Dispatchers.Default) {
        val input = try {
            InputImage.fromBitmap(bitmap, 0)
        } catch (t: Throwable) {
            return@withContext OcrResult("", emptyList(), "input-error: ${t.message}")
        }

        val latin = runCatching { recognizeWith(latinRecognizer, input) }.getOrDefault("")
        val devanagari = runCatching { recognizeWith(devanagariRecognizer, input) }.getOrDefault("")

        val blocks = mutableListOf<OcrBlock>()
        val seen = LinkedHashSet<String>()
        var used = "latin"
        if (devanagari.isNotBlank() && devanagari.length >= latin.length) {
            used = "devanagari"
        }
        val preferred = if (used == "devanagari") devanagari else latin
        val other = if (used == "devanagari") latin else devanagari

        // Prefer the richer result, merge unique lines from the other one.
        for (line in preferred.lines()) {
            val t = line.trim()
            if (t.isNotEmpty() && seen.add(t)) blocks.add(OcrBlock(t, Rect()))
        }
        for (line in other.lines()) {
            val t = line.trim()
            if (t.isNotEmpty() && t.length > 2 && seen.add(t)) blocks.add(OcrBlock(t, Rect()))
        }

        val merged = blocks.joinToString("\n") { it.text }
        AppLogger.i(TAG, "OCR done via $used: ${merged.length} chars, ${blocks.size} lines")
        OcrResult(merged, blocks, used)
    }

    /** Runs one recognizer and returns its full text. */
    private suspend fun recognizeWith(recognizer: TextRecognizer, input: InputImage): String {
        val text: Text = suspendCancellableCoroutine { cont ->
            recognizer.process(input)
                .addOnSuccessListener { result -> if (cont.isActive) cont.resume(result) }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        }
        return text.text
    }

    /** Bounded singletons — ML Kit recognizers are heavyweight. */
    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val devanagariRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
    }
}
