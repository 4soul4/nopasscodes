package com.nopasscodes.receivers

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

class DeviceAdminReceiver : DeviceAdminReceiver() {
    private val TAG = "DeviceAdminReceiver"

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d(TAG, "Device admin enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.d(TAG, "Device admin disabled")
    }

    override fun onPasswordFailed(context: Context, intent: Intent, userHandle: android.os.UserHandle?) {
        super.onPasswordFailed(context, intent, userHandle)
        Log.d(TAG, "Password failed attempt")
    }

    override fun onPasswordSucceeded(context: Context, intent: Intent, userHandle: android.os.UserHandle?) {
        super.onPasswordSucceeded(context, intent, userHandle)
        Log.d(TAG, "Password succeeded")
    }

    override fun onDeviceAdminDisabledByUser(context: Context, intent: Intent) {
        super.onDeviceAdminDisabledByUser(context, intent)
        Log.d(TAG, "Device admin disabled by user")
    }

    override fun onPasswordChanged(context: Context, intent: Intent, userHandle: android.os.UserHandle?) {
        super.onPasswordChanged(context, intent, userHandle)
        Log.d(TAG, "Password changed")
    }

    override fun onForceLockRequested(context: Context, intent: Intent): Boolean {
        Log.d(TAG, "Force lock requested")
        return super.onForceLockRequested(context, intent)
    }

    override fun onWipeDataRequested(context: Context, intent: Intent): Boolean {
        Log.d(TAG, "Wipe data requested")
        return super.onWipeDataRequested(context, intent)
    }
}
