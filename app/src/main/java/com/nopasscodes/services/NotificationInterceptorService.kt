package com.nopasscodes.services

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.panic.PanicState
import com.nopasscodes.core.panic.PanicManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NotificationInterceptorService : NotificationListenerService() {
    private val TAG = "NotificationInterceptor"

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Notification interceptor created")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return

        scope.launch {
            try {
                val state = panicManager.getCurrentState()
                if (state != PanicState.Level1Active) {
                    return@launch
                }

                // In panic mode, suppress all notifications except our own
                val packageName = sbn.packageName
                if (packageName != "com.nopasscodes") {
                    Log.d(TAG, "Suppressing notification from: $packageName")
                    cancelNotification(sbn.key)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error intercepting notification", e)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Can track removed notifications if needed
    }
}
