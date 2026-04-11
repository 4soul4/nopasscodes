package com.nopasscodes.core.panic

import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CountDownTimer
import android.os.SystemClock
import android.util.Log
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.config.SecureVaultState
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.core.security.SecurityCore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PanicManager @Inject constructor(
    private val context: Context,
    private val securityCore: SecurityCore,
    private val configManager: ConfigManager
) {
    private val TAG = "PanicManager"

    private val _panicState = MutableStateFlow<PanicState>(PanicState.Safe)
    val panicState: StateFlow<PanicState> = _panicState

    private var panicTimer: CountDownTimer? = null
    private var secondaryTimer: CountDownTimer? = null

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val devicePolicyManager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val deviceAdminComponent = ComponentName(context, "com.nopasscodes.receivers.DeviceAdminReceiver")

    /**
     * Activate Level 1 Panic (Lockdown)
     */
    suspend fun activatePanicLevel1(): Boolean {
        Log.d(TAG, "Activating Panic Level 1")
        _panicState.value = PanicState.Level1Activating

        try {
            // 1. Kill all target processes
            val targetPackages = configManager.targetPackages.first()
            val killedApps = securityCore.killTargetProcesses(targetPackages)
            Log.d(TAG, "Killed ${killedApps.size} processes")

            // 2. Suspend notifications
            suspendNotifications()

            // 3. Disable biometrics
            securityCore.disableBiometrics()

            // 4. Suspend background tasks
            suspendBackgroundTasks()

            // 5. Lock storage via vold (move to BFU)
            securityCore.lockStorage()
            Log.d(TAG, "Storage locked via vold")

            // 6. Lock the device
            securityCore.lockDevice()

            // 7. Disable work profile if enabled
            val workProfileEnabled = configManager.workProfileEnabled.first()
            if (workProfileEnabled) {
                securityCore.disableWorkProfile()
                Log.d(TAG, "Work profile disabled")
            }

            // 8. Clear encryption keys from RAM
            securityCore.clearEncryptionKeys()

            // 9. Update state
            configManager.setCurrentState(SecureVaultState.LOCKED)
            configManager.setPanicLevel(1)
            _panicState.value = PanicState.Level1Active

            // 10. Start panic timer for escalation
            startPanicTimer()

            Log.d(TAG, "Panic Level 1 activated successfully")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to activate Panic Level 1", e)
            _panicState.value = PanicState.Safe
            return false
        }
    }

    /**
     * Activate Level 2 Panic (Destructive)
     */
    suspend fun activatePanicLevel2(): Boolean {
        Log.d(TAG, "Activating Panic Level 2")
        _panicState.value = PanicState.Level2Activating

        try {
            // Cancel timers
            cancelTimers()

            // 1. Final process kill
            val targetPackages = configManager.targetPackages.first()
            securityCore.killTargetProcesses(targetPackages)

            // 2. Lock storage one more time
            securityCore.lockStorage()

            // 3. Update state
            configManager.setCurrentState(SecureVaultState.NUKED)
            configManager.setPanicLevel(2)
            _panicState.value = PanicState.Level2Active

            Log.d(TAG, "Panic Level 2 state activated")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to activate Panic Level 2 state", e)
            return false
        }
    }

    /**
     * Escalate from Level 1 to Level 2
     */
    suspend fun escalateToLevel2(): Boolean {
        Log.d(TAG, "Escalating from Level 1 to Level 2")

        if (_panicState.value != PanicState.Level1Active) {
            Log.w(TAG, "Cannot escalate - not in Level 1 state")
            return false
        }

        return activatePanicLevel2()
    }

    /**
     * Handle physical interference detection during Level 1
     */
    suspend fun handlePhysicalInterference(type: InterferenceType): Boolean {
        val state = _panicState.value
        if (state != PanicState.Level1Active) {
            return false
        }

        Log.d(TAG, "Physical interference detected: $type")

        return when (type) {
            InterferenceType.USB_CONNECTED -> {
                val escalationEnabled = configManager.escalationOnUsb.first()
                if (escalationEnabled) {
                    escalateToLevel2()
                } else false
            }

            InterferenceType.WRONG_PASSCODES -> {
                val maxAttempts = configManager.maxWrongPasscodeAttempts.first()
                val attempts = configManager.wrongPasscodeAttempts.first()
                val escalationEnabled = configManager.escalationOnWrongPasscode.first()

                if (escalationEnabled && attempts >= maxAttempts) {
                    escalateToLevel2()
                } else false
            }

            InterferenceType.POWER_DOWN -> {
                val escalationEnabled = configManager.escalationOnPowerDown.first()
                if (escalationEnabled) {
                    escalateToLevel2()
                } else false
            }

            InterferenceType.PANIC_PASSCODE_REENTERED -> {
                escalateToLevel2()
            }

            InterferenceType.KEY_SEQUENCE_DETECTED -> {
                // Disable panic mode
                disablePanic()
                true
            }
        }
    }

    /**
     * Record wrong passcode attempt
     */
    suspend fun recordWrongPasscode(): Int {
        configManager.incrementWrongPasscodeAttempts()
        val attempts = configManager.wrongPasscodeAttempts.first()
        Log.d(TAG, "Wrong passcode attempts: $attempts")

        // Check if we need to escalate
        handlePhysicalInterference(InterferenceType.WRONG_PASSCODES)
        return attempts
    }

    /**
     * Reset wrong passcode counter
     */
    suspend fun resetWrongPasscodeAttempts() {
        configManager.resetWrongPasscodeAttempts()
    }

    /**
     * Disable panic mode (return to safe state)
     */
    suspend fun disablePanic(): Boolean {
        Log.d(TAG, "Disabling panic mode")
        cancelTimers()

        // Reset state
        configManager.setCurrentState(SecureVaultState.SAFE)
        configManager.setPanicLevel(0)
        configManager.resetWrongPasscodeAttempts()

        // Resume notifications
        resumeNotifications()

        _panicState.value = PanicState.Safe
        return true
    }

    /**
     * Handle panic timer expiry
     */
    private suspend fun onPanicTimerExpired() {
        Log.d(TAG, "Panic timer expired - escalating to Level 2")
        escalateToLevel2()
    }

    /**
     * Start the panic escalation timer
     */
    private suspend fun startPanicTimer() {
        cancelPanicTimer()

        val panicTimerMinutes = configManager.panicTimerMinutes.first()
        val panicTimerMillis = panicTimerMinutes * 60 * 1000L

        Log.d(TAG, "Starting panic timer: $panicTimerMinutes minutes")

        panicTimer = object : CountDownTimer(panicTimerMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                // Timer ticking - could update UI if needed
            }

            override fun onFinish() {
                // Use a coroutine to avoid ANR
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    kotlinx.coroutines.runBlocking {
                        onPanicTimerExpired()
                    }
                }
            }
        }.start()
    }

    /**
     * Cancel the panic timer
     */
    private fun cancelPanicTimer() {
        panicTimer?.cancel()
        panicTimer = null
    }

    /**
     * Start secondary timer (for Dead Man Switch)
     */
    suspend fun startSecondaryTimer(minutes: Int) {
        cancelSecondaryTimer()

        val timerMillis = minutes * 60 * 1000L
        Log.d(TAG, "Starting secondary timer: $minutes minutes")

        secondaryTimer = object : CountDownTimer(timerMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                // Timer ticking
            }

            override fun onFinish() {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    kotlinx.coroutines.runBlocking {
                        escalateToLevel2()
                    }
                }
            }
        }.start()
    }

    /**
     * Cancel secondary timer
     */
    private fun cancelSecondaryTimer() {
        secondaryTimer?.cancel()
        secondaryTimer = null
    }

    /**
     * Cancel all timers
     */
    private fun cancelTimers() {
        cancelPanicTimer()
        cancelSecondaryTimer()
    }

    /**
     * Suspend all notifications
     */
    private fun suspendNotifications() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
            }
            Log.d(TAG, "Notifications suspended")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to suspend notifications", e)
        }
    }

    /**
     * Resume notifications
     */
    private fun resumeNotifications() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
            Log.d(TAG, "Notifications resumed")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resume notifications", e)
        }
    }

    /**
     * Suspend background tasks (best effort)
     */
    private suspend fun suspendBackgroundTasks() {
        try {
            // Request to stop background services - best effort
            securityCore.killTargetProcesses(setOf("*"))
            Log.d(TAG, "Background tasks suspended")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to suspend background tasks", e)
        }
    }

    /**
     * Get current panic state
     */
    fun getCurrentState(): PanicState = _panicState.value
}

enum class PanicState {
    Safe,
    Level1Activating,
    Level1Active,
    Level2Activating,
    Level2Active
}

enum class InterferenceType {
    USB_CONNECTED,
    WRONG_PASSCODES,
    POWER_DOWN,
    PANIC_PASSCODE_REENTERED,
    KEY_SEQUENCE_DETECTED
}
