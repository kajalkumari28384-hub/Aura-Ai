package com.aura.ai.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** All user-facing settings of AURA AI. */
data class UserSettings(
    val onboarded: Boolean = false,
    /** "mixed" | "hi" | "en" — voice & assistant language preference. */
    val language: String = "mixed",
    val voiceResponses: Boolean = true,
    val autoSave: Boolean = true,
    val autoSaveFormat: String = "md",
    val batterySaver: Boolean = false,
    val offlineCommands: Boolean = true,
    val memoryEnabled: Boolean = true,
    val storeChatHistory: Boolean = true,
    val selectedProvider: String = "OPENAI",
    val selectedModel: String = "",
    val orbScale: Float = 1.0f,
    val orbX: Int = -1,
    val orbY: Int = -1,
    val gestureSensitivity: Float = 0.5f,
    val gestureDwellMs: Int = 800,
    val gestureEngine: String = "auto",
    val maxRetries: Int = 2,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_settings")

class UserPrefs(private val context: Context) {

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            onboarded = p[KEY_ONBOARDED] ?: false,
            language = p[KEY_LANGUAGE] ?: "mixed",
            voiceResponses = p[KEY_VOICE_RESPONSES] ?: true,
            autoSave = p[KEY_AUTO_SAVE] ?: true,
            autoSaveFormat = p[KEY_AUTO_SAVE_FORMAT] ?: "md",
            batterySaver = p[KEY_BATTERY_SAVER] ?: false,
            offlineCommands = p[KEY_OFFLINE_COMMANDS] ?: true,
            memoryEnabled = p[KEY_MEMORY_ENABLED] ?: true,
            storeChatHistory = p[KEY_STORE_CHAT] ?: true,
            selectedProvider = p[KEY_PROVIDER] ?: "OPENAI",
            selectedModel = p[KEY_MODEL] ?: "",
            orbScale = p[KEY_ORB_SCALE] ?: 1.0f,
            orbX = p[KEY_ORB_X] ?: -1,
            orbY = p[KEY_ORB_Y] ?: -1,
            gestureSensitivity = p[KEY_GESTURE_SENS] ?: 0.5f,
            gestureDwellMs = p[KEY_GESTURE_DWELL] ?: 800,
            gestureEngine = p[KEY_GESTURE_ENGINE] ?: "auto",
            maxRetries = p[KEY_MAX_RETRIES] ?: 2,
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setOnboarded(v: Boolean) = edit { it[KEY_ONBOARDED] = v }
    suspend fun setLanguage(v: String) = edit { it[KEY_LANGUAGE] = v }
    suspend fun setVoiceResponses(v: Boolean) = edit { it[KEY_VOICE_RESPONSES] = v }
    suspend fun setAutoSave(v: Boolean) = edit { it[KEY_AUTO_SAVE] = v }
    suspend fun setAutoSaveFormat(v: String) = edit { it[KEY_AUTO_SAVE_FORMAT] = v }
    suspend fun setBatterySaver(v: Boolean) = edit { it[KEY_BATTERY_SAVER] = v }
    suspend fun setOfflineCommands(v: Boolean) = edit { it[KEY_OFFLINE_COMMANDS] = v }
    suspend fun setMemoryEnabled(v: Boolean) = edit { it[KEY_MEMORY_ENABLED] = v }
    suspend fun setStoreChatHistory(v: Boolean) = edit { it[KEY_STORE_CHAT] = v }
    suspend fun setSelectedProvider(v: String) = edit { it[KEY_PROVIDER] = v }
    suspend fun setSelectedModel(v: String) = edit { it[KEY_MODEL] = v }
    suspend fun setOrbScale(v: Float) = edit { it[KEY_ORB_SCALE] = v }
    suspend fun setOrbPosition(x: Int, y: Int) = edit {
        it[KEY_ORB_X] = x
        it[KEY_ORB_Y] = y
    }
    suspend fun setGestureSensitivity(v: Float) = edit { it[KEY_GESTURE_SENS] = v }
    suspend fun setGestureDwellMs(v: Int) = edit { it[KEY_GESTURE_DWELL] = v }
    suspend fun setGestureEngine(v: String) = edit { it[KEY_GESTURE_ENGINE] = v }
    suspend fun setMaxRetries(v: Int) = edit { it[KEY_MAX_RETRIES] = v.coerceIn(0, 5) }

    private suspend inline fun edit(crossinline block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
        AppLogger.d("UserPrefs", "settings updated")
    }

    companion object {
        private val KEY_ONBOARDED = booleanPreferencesKey("onboarded")
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_VOICE_RESPONSES = booleanPreferencesKey("voice_responses")
        private val KEY_AUTO_SAVE = booleanPreferencesKey("auto_save")
        private val KEY_AUTO_SAVE_FORMAT = stringPreferencesKey("auto_save_format")
        private val KEY_BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        private val KEY_OFFLINE_COMMANDS = booleanPreferencesKey("offline_commands")
        private val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        private val KEY_STORE_CHAT = booleanPreferencesKey("store_chat_history")
        private val KEY_PROVIDER = stringPreferencesKey("selected_provider")
        private val KEY_MODEL = stringPreferencesKey("selected_model")
        private val KEY_ORB_SCALE = floatPreferencesKey("orb_scale")
        private val KEY_ORB_X = intPreferencesKey("orb_x")
        private val KEY_ORB_Y = intPreferencesKey("orb_y")
        private val KEY_GESTURE_SENS = floatPreferencesKey("gesture_sensitivity")
        private val KEY_GESTURE_DWELL = intPreferencesKey("gesture_dwell_ms")
        private val KEY_GESTURE_ENGINE = stringPreferencesKey("gesture_engine")
        private val KEY_MAX_RETRIES = intPreferencesKey("max_retries")
    }
}
