package com.nopasscodes.core.nuke

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.config.SecureVaultState
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.security.SecurityCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NukeProtocol @Inject constructor(
    private val context: Context,
    private val securityCore: SecurityCore,
    private val configManager: ConfigManager
) {
    private val TAG = "NukeProtocol"

    private val _nukeState = MutableStateFlow<NukeState>(NukeState.Idle)
    val nukeState: StateFlow<NukeState> = _nukeState

    private val devicePolicyManager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val deviceAdminComponent = ComponentName(context, "com.nopasscodes.receivers.DeviceAdminReceiver")

    companion object {
        // High-value file targets for shredding
        private val HIGH_VALUE_TARGETS = listOf(
            "/data/data/com.whatsapp/databases/msgstore.db",
            "/data/data/com.whatsapp/databases/wa.db",
            "/data/data/org.thoughtcrime.securesms/databases/sms.db",
            "/data/data/org.telegram.messenger/databases/telegram.db",
            "/data/data/com.facebook.katana/databases/threads_db2.db",
            "/data/data/com.google.android.gm/databases/mail.store.provider.db",
            "/data/data/*/databases/*.db",
            "/data/misc/keystore/*",
            "/data/misc/keychain/*",
            "/data/ssh/*",
            "/data/local/tmp/*"
        )

        // Metadata/encryption header locations
        private val METADATA_TARGETS = listOf(
            "/dev/block/by-name/metadata",
            "/dev/block/by-name/persist",
            "/dev/block/by-name/frp"
        )

        private val DATA_PARTITION = "/dev/block/by-name/userdata"
    }

    /**
     * Execute immediate nuke (bypass Level 1, go straight to Level 2)
     */
    suspend fun executeImmediateNuke(): Boolean {
        Log.d(TAG, "Executing immediate nuke protocol")
        _nukeState.value = NukeState.Executing

        try {
            // 1. Update state
            configManager.setCurrentState(SecureVaultState.NUKED)

            // 2. Kill all processes
            val targetPackages = configManager.targetPackages.first()
            securityCore.killTargetProcesses(targetPackages)

            // 3. Lock storage first (ensures keys are evicted)
            securityCore.lockStorage()

            // 4. Shred high-value targets
            shredHighValueTargets()

            // 5. Destroy encryption headers
            destroyEncryptionHeaders()

            // 6. Execute factory reset
            executeFactoryReset()

            _nukeState.value = NukeState.Complete
            Log.d(TAG, "Nuke protocol complete")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Nuke protocol failed", e)
            _nukeState.value = NukeState.Failed(e.message ?: "Unknown error")
            return false
        }
    }

    /**
     * Shred high-value targets (databases, keys, tokens)
     */
    private suspend fun shredHighValueTargets() = withContext(Dispatchers.IO) {
        Log.d(TAG, "Shredding high-value targets")
        _nukeState.value = NukeState.Shredding

        for (target in HIGH_VALUE_TARGETS) {
            try {
                shredFile(target)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to shred $target", e)
            }
        }

        // Use shred command if available
        try {
            executeShredWithPasses("/data/data", 7)
        } catch (e: Exception) {
            Log.e(TAG, "Failed shred command", e)
        }
    }

    /**
     * Shred a single file with multiple passes
     */
    private fun shredFile(path: String) {
        try {
            val file = File(path)
            if (!file.exists()) return

            if (file.isDirectory) {
                file.listFiles()?.forEach { shredFile(it.absolutePath) }
            } else {
                // Multiple overwrite passes
                repeat(7) { pass ->
                    if (file.exists() && file.canWrite()) {
                        val randomData = java.security.SecureRandom().generateSeed(file.length().toInt())
                        file.outputStream().use { it.write(randomData) }
                    }
                }
                // Final zero pass
                if (file.exists() && file.canWrite()) {
                    val zeros = ByteArray(4096)
                    var remaining = file.length()
                    file.outputStream().use { os ->
                        while (remaining > 0) {
                            val toWrite = minOf(remaining, zeros.size.toLong()).toInt()
                            os.write(zeros, 0, toWrite)
                            remaining -= toWrite
                        }
                    }
                }
                // Delete
                file.delete()
            }
            Log.d(TAG, "Shredded: $path")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to shred $path", e)
        }
    }

    /**
     * Execute shred command with multiple passes
     */
    private fun executeShredWithPasses(path: String, passes: Int) {
        try {
            // Try using shred command if available
            val command = "shred -n $passes -v -z $path"
            executeRootCommand(command)
        } catch (e: Exception) {
            Log.e(TAG, "shred command failed", e)
        }
    }

    /**
     * Destroy encryption headers (LUKS/Android metadata)
     */
    private suspend fun destroyEncryptionHeaders() = withContext(Dispatchers.IO) {
        Log.d(TAG, "Destroying encryption headers")
        _nukeState.value = NukeState.DestroyingHeaders

        for (target in METADATA_TARGETS) {
            try {
                wipePartitionHeader(target)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to wipe header $target", e)
            }
        }

        // Also wipe via dd with random data
        try {
            // Wipe first 16KB of userdata (contains encryption header)
            executeRootCommand("dd if=/dev/urandom of=$DATA_PARTITION bs=512 count=32 2>/dev/null")
            Log.d(TAG, "Wiped userdata header")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wipe userdata header", e)
        }
    }

    /**
     * Wipe partition header with random data
     */
    private fun wipePartitionHeader(partition: String) {
        try {
            // Check if partition exists
            val partitionFile = File(partition)
            if (!partitionFile.exists()) {
                Log.w(TAG, "Partition does not exist: $partition")
                return
            }

            // Wipe first 2048 sectors (1MB) with random data
            val command = "dd if=/dev/urandom of=$partition bs=512 count=2048 2>/dev/null"
            executeRootCommand(command)
            Log.d(TAG, "Wiped header: $partition")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wipe $partition", e)
        }
    }

    /**
     * Execute factory reset via device admin or recovery
     */
    private suspend fun executeFactoryReset() = withContext(Dispatchers.IO) {
        Log.d(TAG, "Executing factory reset")
        _nukeState.value = NukeState.FactoryReset

        try {
            if (devicePolicyManager.isAdminActive(deviceAdminComponent)) {
                // Use device admin wipe data
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    devicePolicyManager.wipeData(
                        DevicePolicyManager.WIPE_RESET_PROTECTION_DATA
                    )
                } else {
                    devicePolicyManager.wipeData(0)
                }
            } else {
                // Fallback: try recovery command
                executeRecoveryWipe()
            }

            // Final attempt: reboot to recovery and wipe
            triggerRecoveryWipe()

        } catch (e: Exception) {
            Log.e(TAG, "Factory reset failed", e)
            // Even if this fails, we've destroyed the encryption header
        }
    }

    /**
     * Execute wipe via recovery
     */
    private fun executeRecoveryWipe() {
        try {
            // Trigger recovery
            val command = "reboot recovery"
            executeRootCommand(command)
        } catch (e: Exception) {
            Log.e(TAG, "Recovery wipe failed", e)
        }
    }

    /**
     * Trigger recovery wipe via system properties
     */
    private fun triggerRecoveryWipe() {
        try {
            // Set properties to trigger factory reset
            executeRootCommand("setprop ctl.stopzygote")
            SystemClock.sleep(500)

            // Wipe data partition via dd
            executeRootCommand("dd if=/dev/zero of=$DATA_PARTITION bs=1M count=10 2>/dev/null")

            // Reboot
            executeRootCommand("reboot")
        } catch (e: Exception) {
            Log.e(TAG, "Trigger recovery wipe failed", e)
        }
    }

    /**
     * Execute command with root privileges
     */
    private fun executeRootCommand(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su")
            val outputStream = DataOutputStream(process.outputStream)
            outputStream.writeBytes("$command\n")
            outputStream.writeBytes("exit\n")
            outputStream.flush()
            process.waitFor()
            process.exitValue() == 0
        } catch (e: Exception) {
            Log.e(TAG, "Root command failed: $command", e)
            false
        }
    }

    /**
     * Get current nuke state
     */
    fun getCurrentState(): NukeState = _nukeState.value

    /**
     * Reset nuke state
     */
    fun resetState() {
        _nukeState.value = NukeState.Idle
    }
}

enum class NukeState {
    Idle,
    Executing,
    Shredding,
    DestroyingHeaders,
    FactoryReset,
    Complete,
    Failed(String)
}
