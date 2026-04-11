package com.nopasscodes.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.services.SecureVaultService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    private val TAG = "BootReceiver"

    @Inject
    lateinit var configManager: ConfigManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON" ||
            intent.action == "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            Log.d(TAG, "Boot completed - starting SecureVault service")

            scope.launch {
                try {
                    // Start the foreground service
                    val serviceIntent = Intent(context, SecureVaultService::class.java)
                    context.startForegroundService(serviceIntent)

                    // If canary was enabled, restart it
                    val canaryEnabled = configManager.canaryEnabled.first()
                    if (canaryEnabled) {
                        Log.d(TAG, "Restarting canary service")
                        // Canary will be restarted by SecureVaultService
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start service on boot", e)
                }
            }
        }
    }
}
