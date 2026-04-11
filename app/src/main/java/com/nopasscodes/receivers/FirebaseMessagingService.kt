package com.nopasscodes.receivers

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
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
class FirebaseMessagingService : FirebaseMessagingService() {
    private val TAG = "FirebaseMsgService"

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    @Inject
    lateinit var nukeProtocol: NukeProtocol

    @Inject
    lateinit var canaryManager: CanaryManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(TAG, "Firebase message received")

        scope.launch {
            try {
                val enabled = configManager.messagingAppEnabled.first()
                if (!enabled) {
                    Log.d(TAG, "Messaging trigger disabled")
                    return@launch
                }

                val keyword = configManager.messagingAppKeyword.first().lowercase()
                val data = remoteMessage.data

                // Check data payload
                val command = data["command"]?.lowercase() ?: ""
                val message = data["message"]?.lowercase() ?: ""

                if (message.contains(keyword) || command.isNotEmpty()) {
                    handleCommand(command.ifEmpty { message }, keyword)
                }

                // Check notification payload
                remoteMessage.notification?.let { notification ->
                    val body = notification.body?.lowercase() ?: ""
                    if (body.contains(keyword)) {
                        handleCommand(body, keyword)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing Firebase message", e)
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Firebase token refreshed: $token")
        // In a real app, you would send this token to your server
    }

    private suspend fun handleCommand(command: String, keyword: String) {
        val action = command.substringAfter(keyword).trim().lowercase()

        when {
            action.startsWith("panic") -> {
                Log.d(TAG, "Messaging trigger: PANIC")
                panicManager.activatePanicLevel1()
            }

            action.startsWith("nuke") -> {
                Log.d(TAG, "Messaging trigger: NUKE")
                nukeProtocol.executeImmediateNuke()
            }

            action.startsWith("test") -> {
                Log.d(TAG, "Messaging trigger: TEST")
            }

            action.startsWith("feed") || action.startsWith("clear") -> {
                Log.d(TAG, "Messaging trigger: FEED CANARY")
                canaryManager.feedCanary()
            }

            action.startsWith("disable") || action.startsWith("off") -> {
                Log.d(TAG, "Messaging trigger: DISABLE PANIC")
                panicManager.disablePanic()
            }
        }
    }
}
