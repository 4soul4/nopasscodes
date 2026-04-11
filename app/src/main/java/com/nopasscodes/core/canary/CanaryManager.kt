package com.nopasscodes.core.canary

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CountDownTimer
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.nopasscodes.R
import com.nopasscodes.SecureVaultApp
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.config.SecureVaultState
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.panic.PanicState
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.ui.main.MainActivity
import com.nopasscodes.ui.pin.PinActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CanaryManager @Inject constructor(
    private val context: Context,
    private val configManager: ConfigManager,
    private val panicManager: PanicManager,
    private val nukeProtocol: NukeProtocol
) {
    private val TAG = "CanaryManager"

    private val _canaryState = MutableStateFlow<CanaryState>(CanaryState.Inactive)
    val canaryState: StateFlow<CanaryState> = _canaryState

    private val _timeRemaining = MutableStateFlow(0L)
    val timeRemaining: StateFlow<Long> = _timeRemaining

    private var canaryTimer: CountDownTimer? = null
    private var warningTimer60: CountDownTimer? = null
    private var warningTimer30: CountDownTimer? = null
    private var warningTimer5: CountDownTimer? = null

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val NOTIFICATION_ID_60 = 9001
        private const val NOTIFICATION_ID_30 = 9002
        private const val NOTIFICATION_ID_5 = 9003
        private const val NOTIFICATION_ID_URGENT = 9004
    }

    /**
     * Enable and start the canary
     */
    suspend fun enableCanary(): Boolean {
        Log.d(TAG, "Enabling canary")

        try {
            configManager.setCanaryEnabled(true)
            configManager.setCanaryLastFedTime(System.currentTimeMillis())

            startCanaryTimer()
            _canaryState.value = CanaryState.Active

            Log.d(TAG, "Canary enabled")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enable canary", e)
            return false
        }
    }

    /**
     * Disable the canary
     */
    suspend fun disableCanary(): Boolean {
        Log.d(TAG, "Disabling canary")

        try {
            cancelAllTimers()
            configManager.setCanaryEnabled(false)
            configManager.setCanaryLastFedTime(0L)

            // Cancel any pending notifications
            notificationManager.cancel(NOTIFICATION_ID_60)
            notificationManager.cancel(NOTIFICATION_ID_30)
            notificationManager.cancel(NOTIFICATION_ID_5)
            notificationManager.cancel(NOTIFICATION_ID_URGENT)

            _canaryState.value = CanaryState.Inactive
            _timeRemaining.value = 0L

            Log.d(TAG, "Canary disabled")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable canary", e)
            return false
        }
    }

    /**
     * Feed the canary (reset the timer)
     */
    suspend fun feedCanary(): Boolean {
        Log.d(TAG, "Feeding canary")

        try {
            // Cancel all timers
            cancelAllTimers()

            // Reset timer
            configManager.setCanaryLastFedTime(System.currentTimeMillis())

            // Cancel warning notifications
            notificationManager.cancel(NOTIFICATION_ID_60)
            notificationManager.cancel(NOTIFICATION_ID_30)
            notificationManager.cancel(NOTIFICATION_ID_5)
            notificationManager.cancel(NOTIFICATION_ID_URGENT)

            // If in warning state, return to active
            if (_canaryState.value == CanaryState.Warning) {
                _canaryState.value = CanaryState.Active
            }

            // Start new timer
            startCanaryTimer()

            Log.d(TAG, "Canary fed successfully")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to feed canary", e)
            return false
        }
    }

    /**
     * Get time remaining until canary deadline
     */
    suspend fun getTimeRemainingMillis(): Long {
        val lastFedTime = configManager.canaryLastFedTime.first()
        val intervalMinutes = configManager.canaryIntervalMinutes.first()
        val intervalMillis = intervalMinutes * 60 * 1000L
        val deadline = lastFedTime + intervalMillis
        return maxOf(0L, deadline - System.currentTimeMillis())
    }

    /**
     * Get formatted time remaining string
     */
    suspend fun getFormattedTimeRemaining(): String {
        val remaining = getTimeRemainingMillis()
        val hours = remaining / (60 * 60 * 1000)
        val minutes = (remaining % (60 * 60 * 1000)) / (60 * 1000)
        val seconds = (remaining % (60 * 1000)) / 1000

        return when {
            hours > 0 -> String.format("%dh %dm", hours, minutes)
            minutes > 0 -> String.format("%dm %ds", minutes, seconds)
            else -> String.format("%ds", seconds)
        }
    }

    /**
     * Start the main canary timer
     */
    private suspend fun startCanaryTimer() {
        cancelCanaryTimer()

        val intervalMinutes = configManager.canaryIntervalMinutes.first()
        val intervalMillis = intervalMinutes * 60 * 1000L

        Log.d(TAG, "Starting canary timer: $intervalMinutes minutes")

        canaryTimer = object : CountDownTimer(intervalMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                _timeRemaining.value = millisUntilFinished
                checkWarningTimers(millisUntilFinished)
            }

            override fun onFinish() {
                _timeRemaining.value = 0L
                onCanaryExpired()
            }
        }.start()
    }

    /**
     * Check and schedule warning timers
     */
    private fun checkWarningTimers(millisUntilFinish: Long) {
        val oneHour = 60 * 60 * 1000L
        val thirtyMin = 30 * 60 * 1000L
        val fiveMin = 5 * 60 * 1000L

        // Schedule 60 minute warning
        if (millisUntilFinish <= oneHour && warningTimer60 == null) {
            scheduleWarningNotification(60, NOTIFICATION_ID_60)
            warningTimer60 = object : CountDownTimer(oneHour, oneHour) {
                override fun onTick(millisUntilFinished: Long) {}
                override fun onFinish() {}
            }.start()
        }

        // Schedule 30 minute warning
        if (millisUntilFinish <= thirtyMin && warningTimer30 == null) {
            scheduleWarningNotification(30, NOTIFICATION_ID_30)
            warningTimer30 = object : CountDownTimer(thirtyMin, thirtyMin) {
                override fun onTick(millisUntilFinished: Long) {}
                override fun onFinish() {}
            }.start()
        }

        // Schedule 5 minute warning
        if (millisUntilFinish <= fiveMin && warningTimer5 == null) {
            scheduleUrgentNotification(NOTIFICATION_ID_5)
            warningTimer5 = object : CountDownTimer(fiveMin, fiveMin) {
                override fun onTick(millisUntilFinished: Long) {}
                override fun onFinish() {}
            }.start()
        }
    }

    /**
     * Schedule a fake "update available" notification
     */
    private suspend fun scheduleWarningNotification(minutesBefore: Int, notificationId: Int) {
        val appName = configManager.canaryAppName.first()

        val intent = Intent(context, PinActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_FEED_CANARY)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, SecureVaultApp.CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.notification_update_title))
            .setContentText(context.getString(R.string.notification_update_text, appName))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(notificationId, notification)
        Log.d(TAG, "Scheduled $minutesBefore minute warning notification")
    }

    /**
     * Schedule urgent notification (5 minutes)
     */
    private suspend fun scheduleUrgentNotification(notificationId: Int) {
        val appName = configManager.canaryAppName.first()

        val intent = Intent(context, PinActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_FEED_CANARY)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, SecureVaultApp.CHANNEL_CANARY)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(context.getString(R.string.notification_update_urgent))
            .setContentText(context.getString(R.string.notification_update_urgent_text, appName))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(notificationId, notification)
        Log.d(TAG, "Scheduled urgent notification")
    }

    /**
     * Handle canary expiration (Dead Man Switch Stage 1)
     */
    private suspend fun onCanaryExpired() {
        Log.d(TAG, "Canary expired - Dead Man Switch Stage 1: Warning")

        // Vibrate and play tone
        playWarningSignal()

        // Move to warning state
        _canaryState.value = CanaryState.Warning

        // Start secondary timer before escalating to panic
        val secondaryTimerMinutes = configManager.canarySecondaryTimerMinutes.first()

        // Send final urgent notification
        scheduleUrgentNotification(NOTIFICATION_ID_URGENT)

        // Wait for all clear or escalate
        kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.delay(60 * 1000) // 1 minute grace period
            escalateToPanicLevel1()
        }
    }

    /**
     * Escalate to Panic Level 1 (Dead Man Switch Stage 2)
     */
    private suspend fun escalateToPanicLevel1() {
        Log.d(TAG, "Dead Man Switch Stage 2: Lockdown (Panic Level 1)")

        _canaryState.value = CanaryState.EscalatingToLockdown

        // Check if already in lockdown
        if (panicManager.getCurrentState() == PanicState.Level1Active) {
            Log.d(TAG, "Already in lockdown state")
            return
        }

        // Activate panic level 1
        panicManager.activatePanicLevel1()

        // Start secondary timer for nuke escalation
        val secondaryTimerMinutes = configManager.canarySecondaryTimerMinutes.first()
        panicManager.startSecondaryTimer(secondaryTimerMinutes)

        _canaryState.value = CanaryState.EscalatedToLockdown
    }

    /**
     * Handle "All Clear" PIN entry
     */
    suspend fun handleAllClear(): Boolean {
        Log.d(TAG, "All clear received")

        return when (_canaryState.value) {
            CanaryState.Warning -> {
                // Cancel escalation, feed canary
                feedCanary()
            }

            CanaryState.EscalatingToLockdown, CanaryState.EscalatedToLockdown -> {
                // Disable panic mode
                panicManager.disablePanic()
                configManager.setCanaryEnabled(false)
                _canaryState.value = CanaryState.Inactive
                true
            }

            else -> false
        }
    }

    /**
     * Play warning vibration and tone
     */
    private fun playWarningSignal() {
        try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createWaveform(
                    longArrayOf(0, 500, 200, 500, 200, 500),
                    -1
                ))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 500, 200, 500, 200, 500), -1)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play warning signal", e)
        }
    }

    /**
     * Cancel all timers
     */
    private fun cancelAllTimers() {
        cancelCanaryTimer()
        warningTimer60?.cancel()
        warningTimer60 = null
        warningTimer30?.cancel()
        warningTimer30 = null
        warningTimer5?.cancel()
        warningTimer5 = null
    }

    /**
     * Cancel canary timer only
     */
    private fun cancelCanaryTimer() {
        canaryTimer?.cancel()
        canaryTimer = null
    }

    /**
     * Get current state
     */
    fun getCurrentState(): CanaryState = _canaryState.value

    /**
     * Check if canary is active
     */
    fun isActive(): Boolean = _canaryState.value != CanaryState.Inactive
}

enum class CanaryState {
    Inactive,
    Active,
    Warning,
    EscalatingToLockdown,
    EscalatedToLockdown
}
