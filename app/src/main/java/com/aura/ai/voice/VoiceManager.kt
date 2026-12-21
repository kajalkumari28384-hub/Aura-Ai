package com.aura.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.aura.ai.agent.CancelBus
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Speech input + spoken responses.
 *
 * Cancellation words (stop / ruko / bas karo / cancel / band karo) are checked
 * against PARTIAL results, so the agent stops within milliseconds — no cloud
 * round-trip involved.
 */
class VoiceManager(
    private val context: Context,
    private val prefs: UserPrefs,
    private val cancelBus: CancelBus,
) {

    fun interface UtteranceHandler {
        fun onUtterance(text: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeak: String? = null
    private var restartAttempts = 0

    var continuous: Boolean = false
    var onUtterance: UtteranceHandler? = null

    private var languagePref: String = "mixed"

    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude

    private val _status = MutableStateFlow("idle")
    val status: StateFlow<String> = _status

    private val _lastFinal = MutableStateFlow("")
    val lastFinal: StateFlow<String> = _lastFinal

    private var voiceResponses = true

    init {
        tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                AppLogger.i(TAG, "TTS ready")
                applyTtsLanguage()
                pendingSpeak?.let { speakInternal(it) }
                pendingSpeak = null
            } else {
                AppLogger.w(TAG, "TTS init failed on this device")
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {}
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {}
        })

        scope.launch {
            prefs.settings.collect { s ->
                voiceResponses = s.voiceResponses
                languagePref = s.language
                applyTtsLanguage()
            }
        }
    }

    // ------------------------------------------------------------- listening

    @android.annotation.SuppressLint("MissingPermission")
    fun startListening() {
        mainHandler.post {
            if (_listening.value) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _status.value = "Speech recognition is not available on this device"
                AppLogger.w(TAG, "recognition unavailable")
                return@post
            }
            try {
                stopRecognizerInternal()
                val r = SpeechRecognizer.createSpeechRecognizer(context)
                recognizer = r
                r.setRecognitionListener(recognitionListener)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    when (languagePref) {
                        "hi" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                        "en" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                        else -> putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    }
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }
                _listening.value = true
                _amplitude.value = 0f
                _status.value = "listening…"
                r.startListening(intent)
                AppLogger.i(TAG, "startListening (lang=$languagePref, continuous=$continuous)")
            } catch (t: Throwable) {
                _listening.value = false
                _status.value = "mic start failed: ${t.message}"
                AppLogger.e(TAG, "startListening failed", t)
            }
        }
    }

    fun stopListening() {
        mainHandler.post { stopRecognizerInternal() }
    }

    private fun stopRecognizerInternal() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (ignored: Throwable) {
        }
        recognizer = null
        _listening.value = false
        _amplitude.value = 0f
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {
            _amplitude.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            _status.value = "processing…"
        }

        override fun onError(error: Int) {
            _listening.value = false
            _amplitude.value = 0f
            val message = when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission chahiye"
                SpeechRecognizer.ERROR_NETWORK -> "Network error — speech service unreachable"
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network timeout"
                SpeechRecognizer.ERROR_AUDIO -> "Mic capture error"
                SpeechRecognizer.ERROR_SERVER -> "Speech server error"
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                -> "Selected language pack nahi mila (Google app update karein)"

                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                -> "…"

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "busy"
                else -> "speech error $error"
            }
            _status.value = message
            if (message != "…" && message != "busy") AppLogger.w(TAG, "recognizer error: $message")

            // Automatic bounded retry for transient failures while continuous mode is on.
            if (continuous && (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT)) {
                if (restartAttempts < 3) {
                    restartAttempts++
                    mainHandler.postDelayed({ if (continuous) startListening() }, 700)
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = firstResult(partialResults) ?: return
            _partialText.value = text
            if (cancelBus.looksLikeCancel(text)) {
                AppLogger.w(TAG, "voice CANCEL word in partial: \"$text\"")
                triggerEmergencyCancel()
            }
        }

        override fun onResults(results: Bundle?) {
            restartAttempts = 0
            val text = firstResult(results)
            _partialText.value = ""
            _amplitude.value = 0f
            if (text.isNullOrBlank()) {
                _listening.value = false
                _status.value = "no speech heard"
                if (continuous) startListening()
                return
            }
            _lastFinal.value = text
            if (cancelBus.looksLikeCancel(text)) {
                triggerEmergencyCancel()
            } else {
                _status.value = "heard: \"$text\""
                onUtterance?.onUtterance(text)
            }
            _listening.value = false
            if (continuous && !cancelBus.isCancelled) startListening()
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        private fun firstResult(bundle: Bundle?): String? =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
    }

    private fun triggerEmergencyCancel() {
        stopListening()
        stopSpeaking()
        _status.value = "cancelled by voice"
        cancelBus.cancel("voice")
    }

    // ---------------------------------------------------------------- speak

    fun speak(text: String, force: Boolean = false) {
        if (text.isBlank()) return
        if (!force && !voiceResponses) return
        val cleaned = text.replace(Regex("\\s+"), " ").trim().take(900)
        if (!ttsReady) {
            pendingSpeak = cleaned
            return
        }
        speakInternal(cleaned)
    }

    private fun speakInternal(text: String) {
        val engine = tts ?: return
        applyTtsLanguage()
        engine.setSpeechRate(1.0f)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aura_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (ignored: Throwable) {
        }
        pendingSpeak = null
    }

    private fun applyTtsLanguage() {
        val engine = tts ?: return
        if (!ttsReady) return
        val locale = when (languagePref) {
            "hi" -> Locale("hi", "IN")
            "en" -> Locale("en", "IN")
            else -> null // mixed → decide per utterance
        }
        if (locale != null) {
            val res = engine.setLanguage(locale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                AppLogger.w(TAG, "TTS locale $locale not supported — falling back to device default")
                engine.language = Locale.getDefault()
            }
        }
    }

    /** Picks hi-IN automatically for Devanagari content in mixed mode. */
    fun speakAuto(text: String, force: Boolean = false) {
        if (languagePref == "mixed" && ttsReady && text.any { it.code in 0x0900..0x097F }) {
            val engine = tts
            engine?.setLanguage(Locale("hi", "IN"))
            speak(text, force)
            applyTtsLanguage()
        } else {
            speak(text, force)
        }
    }

    fun shutdown() {
        stopListening()
        stopSpeaking()
        try {
            tts?.shutdown()
        } catch (ignored: Throwable) {
        }
        tts = null
        ttsReady = false
    }

    companion object {
        private const val TAG = "VoiceManager"

        /** Statuses shown on the Voice screen for a given recognizer error. */
        fun errorLabel(code: Int): String = when (code) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission chahiye"
            SpeechRecognizer.ERROR_NO_MATCH -> "Kuch sunai nahi diya"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout"
            else -> "error $code"
        }
    }
}
