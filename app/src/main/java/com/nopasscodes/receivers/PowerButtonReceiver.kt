package com.nopasscodes.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.panic.InterferenceType
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.panic.PanicState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class PowerButtonReceiver : BroadcastReceiver() {
    private val TAG = "PowerButtonReceiver"

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_SHUTDOWN) {
            Log.d(TAG, "Power down detected")

            scope.launch {
                try {
                    // Only escalate if in panic level 1
                    val state = panicManager.getCurrentState()
                    if (state != PanicState.Level1Active) {
                        Log.d(TAG, "Not in panic state - allowing shutdown")
                        return@launch
                    }

                    val escalationEnabled = configManager.escalationOnPowerDown.first()
                    if (!escalationEnabled) {
                        Log.d(TAG, "Power down escalation disabled")
                        return@launch
                    }

                    Log.d(TAG, "Power down during panic - escalating to Level 2")
                    panicManager.handlePhysicalInterference(InterferenceType.POWER_DOWN)
                } catch (e: Exception) {
                    Log.e(TAG, "Error handling power down", e)
                }
            }
        }
    }
}
