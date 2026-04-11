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
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.canary.CanaryManager
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.panic.PanicState
import com.nopasscodes.ui.main.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SecureVaultService : Service() {
    private val TAG = "SecureVaultService"

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    @Inject
    lateinit var nukeProtocol: NukeProtocol

    @Inject
    lateinit var canaryManager: CanaryManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    companion object {
        private const val NOTIFICATION_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service started")

        // Start foreground
        startForeground(NOTIFICATION_ID, createNotification())

        // Observe states
        observePanicState()
        observeCanaryState()
        observeNukeState()

        // Start canary if enabled
        scope.launch {
            val canaryEnabled = configManager.canaryEnabled
            canaryEnabled.collectLatest { enabled ->
                if (enabled) {
                    canaryManager.enableCanary()
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "Service destroyed")
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SecureVaultApp.CHANNEL_SECURITY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(getString(R.string.app_name_display))
            .setContentText(getString(R.string.status_safe))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(title: String, text: String) {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, SecureVaultApp.CHANNEL_SECURITY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun observePanicState() {
        scope.launch {
            panicManager.panicState.collectLatest { state ->
                when (state) {
                    PanicState.Level1Activating -> {
                        updateNotification(getString(R.string.panic_activated), getString(R.string.panic_locked))
                    }

                    PanicState.Level1Active -> {
                        updateNotification(getString(R.string.panic_locked), getString(R.string.status_locked))
                    }

                    PanicState.Level2Activating, PanicState.Level2Active -> {
                        updateNotification(getString(R.string.panic_escalated), getString(R.string.status_nuked))
                    }

                    PanicState.Safe -> {
                        updateNotification(getString(R.string.status_safe), getString(R.string.app_name_display))
                    }
                }
            }
        }
    }

    private fun observeCanaryState() {
        scope.launch {
            canaryManager.canaryState.collectLatest { state ->
                when (state) {
                    com.nopasscodes.core.canary.CanaryState.Active -> {
                        val timeRemaining = canaryManager.getFormattedTimeRemaining()
                        updateNotification(
                            getString(R.string.canary_timer_label),
                            getString(R.string.canary_time_remaining, timeRemaining)
                        )
                    }

                    com.nopasscodes.core.canary.CanaryState.Warning -> {
                        updateNotification(getString(R.string.canary_timer_label), getString(R.string.status_warning))
                    }

                    else -> {}
                }
            }
        }
    }

    private fun observeNukeState() {
        scope.launch {
            nukeProtocol.nukeState.collectLatest { state ->
                when (state) {
                    com.nopasscodes.core.nuke.NukeState.Executing -> {
                        updateNotification(getString(R.string.nuke_activated), getString(R.string.status_nuked))
                    }

                    com.nopasscodes.core.nuke.NukeState.Complete -> {
                        // Service will be killed anyway
                    }

                    else -> {}
                }
            }
        }
    }
}
