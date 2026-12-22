package com.aura.ai

import android.app.Application
import android.app.NotificationManager
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator

/**
 * AURA AI application entry point.
 * Initialises the manual DI container (ServiceLocator) and notification channels.
 */
class AuraApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        ServiceLocator.init(this)
        AppLogger.i(TAG, "AURA AI initialised (minSdk=$minSdkVersion)")
    }

    private fun createNotificationChannels() {
        val orbChannel = android.app.NotificationChannel(
            CHANNEL_ORB,
            getString(R.string.orb_channel_name),
            android.app.NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.orb_channel_description)
        }
        val captureChannel = android.app.NotificationChannel(
            CHANNEL_CAPTURE,
            getString(R.string.capture_channel_name),
            android.app.NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.capture_channel_description)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(orbChannel)
        nm.createNotificationChannel(captureChannel)
    }

    companion object {
        private const val TAG = "AuraApp"
        const val CHANNEL_ORB = "aura_agent"
        const val CHANNEL_CAPTURE = "aura_capture"
        private const val minSdkVersion = 26
    }
}
