package com.nopasscodes.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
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
class UsbStateReceiver : BroadcastReceiver() {
    private val TAG = "UsbStateReceiver"

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            UsbManager.ACTION_USB_STATE -> {
                val connected = intent.getBooleanExtra(UsbManager.USB_CONNECTED, false)
                val configured = intent.getBooleanExtra(UsbManager.USB_CONFIGURED, false)

                Log.d(TAG, "USB state changed - connected: $connected, configured: $configured")

                if (connected && configured) {
                    handleUsbConnected()
                }
            }

            Intent.ACTION_UMS_CONNECTED -> {
                Log.d(TAG, "USB mass storage connected")
                handleUsbConnected()
            }
        }
    }

    private fun handleUsbConnected() {
        scope.launch {
            try {
                // Only escalate if in panic level 1
                val state = panicManager.getCurrentState()
                if (state != PanicState.Level1Active) {
                    Log.d(TAG, "Not in panic state - ignoring USB")
                    return@launch
                }

                val escalationEnabled = configManager.escalationOnUsb.first()
                if (!escalationEnabled) {
                    Log.d(TAG, "USB escalation disabled")
                    return@launch
                }

                Log.d(TAG, "USB connected during panic - escalating to Level 2")
                panicManager.handlePhysicalInterference(InterferenceType.USB_CONNECTED)
            } catch (e: Exception) {
                Log.e(TAG, "Error handling USB connection", e)
            }
        }
    }
}
