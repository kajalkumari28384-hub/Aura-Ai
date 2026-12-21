package com.aura.ai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import com.aura.ai.ui.nav.AuraNavHost
import com.aura.ai.ui.theme.AuraTheme
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Single-activity Compose host for all AURA screens.
 * Also accepts shared text from other apps ("Share → AURA").
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ServiceLocator.init(application)
        consumeSharedText(intent)

        setContent {
            AuraTheme {
                AuraNavHost()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeSharedText(intent)
    }

    private fun consumeSharedText(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                AppLogger.i(TAG, "shared text received (${shared.length} chars)")
                pendingSharedText.value = shared
            }
        }
    }

    companion object {
        private const val TAG = "MainActivity"

        /** One-shot shared text consumed by the Chat screen. */
        val pendingSharedText = MutableStateFlow<String?>(null)
    }
}
