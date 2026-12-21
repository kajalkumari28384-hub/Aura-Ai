package com.aura.ai.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator

/**
 * Notification actions for the agent: STOP / PAUSE / RESUME / OPEN.
 * STOP is handled synchronously here — it never waits for anything.
 */
class AgentActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP -> {
                AppLogger.w(TAG, "STOP from notification")
                ServiceLocator.agentEngine.cancel("notification")
                ServiceLocator.voiceManager.stopSpeaking()
                ServiceLocator.voiceManager.stopListening()
            }

            ACTION_PAUSE -> {
                AppLogger.i(TAG, "PAUSE from notification")
                ServiceLocator.agentEngine.pause()
            }

            ACTION_RESUME -> {
                AppLogger.i(TAG, "RESUME from notification")
                ServiceLocator.agentEngine.resume()
            }

            ACTION_OPEN -> {
                val launch = Intent(context, com.aura.ai.MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(launch)
            }
        }
    }

    companion object {
        private const val TAG = "AgentReceiver"
        const val ACTION_STOP = "com.aura.ai.action.STOP"
        const val ACTION_PAUSE = "com.aura.ai.action.PAUSE"
        const val ACTION_RESUME = "com.aura.ai.action.RESUME"
        const val ACTION_OPEN = "com.aura.ai.action.OPEN"
    }
}
