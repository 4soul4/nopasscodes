package com.nopasscodes.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.nopasscodes.R
import com.nopasscodes.SecureVaultApp
import com.nopasscodes.core.canary.CanaryManager
import com.nopasscodes.core.canary.CanaryState
import com.nopasscodes.ui.main.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CanaryService : Service() {
    private val TAG = "CanaryService"

    @Inject
    lateinit var canaryManager: CanaryManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    companion object {
        private const val NOTIFICATION_ID = 1002
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Canary service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Canary service started")

        // Start foreground
        startForeground(NOTIFICATION_ID, createNotification())

        // Observe canary state
        observeCanaryState()

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "Canary service destroyed")
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SecureVaultApp.CHANNEL_CANARY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.canary_timer_label))
            .setContentText(getString(R.string.canary_enabled))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(timeRemaining: String) {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, SecureVaultApp.CHANNEL_CANARY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.canary_timer_label))
            .setContentText(getString(R.string.canary_time_remaining, timeRemaining))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun observeCanaryState() {
        scope.launch {
            canaryManager.canaryState.collectLatest { state ->
                when (state) {
                    CanaryState.Active -> {
                        val timeRemaining = canaryManager.getFormattedTimeRemaining()
                        updateNotification(timeRemaining)
                    }

                    CanaryState.Warning -> {
                        updateNotification(getString(R.string.status_warning))
                    }

                    CanaryState.EscalatingToLockdown,
                    CanaryState.EscalatedToLockdown -> {
                        // Will be handled by SecureVaultService
                        stopSelf()
                    }

                    CanaryState.Inactive -> {
                        stopSelf()
                    }
                }
            }
        }

        scope.launch {
            canaryManager.timeRemaining.collectLatest { millis ->
                if (canaryManager.isActive()) {
                    val timeRemaining = canaryManager.getFormattedTimeRemaining()
                    updateNotification(timeRemaining)
                }
            }
        }
    }
}
