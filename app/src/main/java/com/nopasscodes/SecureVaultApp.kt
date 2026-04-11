package com.nopasscodes

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SecureVaultApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(NotificationManager::class.java)

            // Security Alerts Channel
            val securityChannel = NotificationChannel(
                CHANNEL_SECURITY,
                getString(R.string.notification_channel_security),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Critical security alerts and panic mode notifications"
                setShowBadge(true)
                enableVibration(true)
            }

            // Canary Alerts Channel
            val canaryChannel = NotificationChannel(
                CHANNEL_CANARY,
                getString(R.string.notification_channel_canary),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Dead man switch and canary check-in reminders"
                setShowBadge(true)
            }

            // System Updates Channel (Fake)
            val updateChannel = NotificationChannel(
                CHANNEL_UPDATES,
                getString(R.string.notification_channel_updates),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "System update notifications"
                setShowBadge(false)
            }

            notificationManager.createNotificationChannels(
                listOf(securityChannel, canaryChannel, updateChannel)
            )
        }
    }

    companion object {
        const val CHANNEL_SECURITY = "security_alerts"
        const val CHANNEL_CANARY = "canary_alerts"
        const val CHANNEL_UPDATES = "system_updates"
    }
}
