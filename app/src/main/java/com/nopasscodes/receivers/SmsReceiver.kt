package com.nopasscodes.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.canary.CanaryManager
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.core.panic.PanicManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {
    private val TAG = "SmsReceiver"

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    @Inject
    lateinit var nukeProtocol: NukeProtocol

    @Inject
    lateinit var canaryManager: CanaryManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            return
        }

        scope.launch {
            try {
                val enabled = configManager.smsTriggerEnabled.first()
                if (!enabled) {
                    Log.d(TAG, "SMS trigger disabled")
                    return@launch
                }

                val keyword = configManager.smsTriggerKeyword.first().lowercase()
                val messages = Telephony.Sms.Intents.getMessagesFrom(intent)

                for (message in messages) {
                    val body = message.messageBody?.lowercase() ?: continue

                    if (body.contains(keyword)) {
                        Log.d(TAG, "SMS trigger received with keyword: $keyword")
                        handleTriggerCommand(body, keyword)
                        break
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing SMS", e)
            }
        }
    }

    private suspend fun handleTriggerCommand(body: String, keyword: String) {
        val command = body.substringAfter(keyword).trim().lowercase()

        when {
            command.startsWith("panic") -> {
                Log.d(TAG, "SMS trigger: PANIC")
                panicManager.activatePanicLevel1()
            }

            command.startsWith("nuke") -> {
                Log.d(TAG, "SMS trigger: NUKE")
                nukeProtocol.executeImmediateNuke()
            }

            command.startsWith("test") -> {
                Log.d(TAG, "SMS trigger: TEST")
                // Test mode - just log
            }

            command.startsWith("feed") || command.startsWith("clear") -> {
                Log.d(TAG, "SMS trigger: FEED CANARY")
                canaryManager.feedCanary()
            }

            command.startsWith("disable") || command.startsWith("off") -> {
                Log.d(TAG, "SMS trigger: DISABLE PANIC")
                panicManager.disablePanic()
            }
        }
    }
}
