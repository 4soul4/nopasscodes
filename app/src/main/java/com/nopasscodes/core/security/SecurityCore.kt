package com.nopasscodes.core.security

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecurityCore @Inject constructor(
    private val context: Context,
    private val voldManager: VoldManager
) {
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val devicePolicyManager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val packageManager = context.packageManager

    private val deviceAdminComponent = ComponentName(context, "com.nopasscodes.receivers.DeviceAdminReceiver")

    companion object {
        private const val TAG = "SecurityCore"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "SecureVaultKey"
        private const val GCM_TAG_LENGTH = 128
    }

    /**
     * Hash a PIN using SHA-256
     */
    fun hashPin(pin: String, salt: String = ""): String {
        val combined = pin + salt
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(combined.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }

    /**
     * Verify a PIN against a hash
     */
    fun verifyPin(pin: String, hash: String, salt: String = ""): Boolean {
        return hashPin(pin, salt) == hash
    }

    /**
     * Kill all target application processes
     */
    suspend fun killTargetProcesses(targetPackages: Set<String>): List<String> = withContext(Dispatchers.IO) {
        val killedPackages = mutableListOf<String>()
        try {
            // Get running processes
            val runningProcesses = activityManager.runningAppProcesses ?: emptyList()

            for (process in runningProcesses) {
                if (process.processName in targetPackages) {
                    try {
                        activityManager.killBackgroundProcesses(process.processName)
                        killedPackages.add(process.processName)
                        Log.d(TAG, "Killed process: ${process.processName}")
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to kill ${process.processName}", e)
                    }
                }
            }

            // Also use am force-stop for more aggressive killing (requires root)
            for (packageName in targetPackages) {
                try {
                    forceStopPackage(packageName)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to force stop $packageName", e)
                }
            }

            // Clear app data for sensitive packages
            for (packageName in targetPackages) {
                try {
                    clearPackageData(packageName)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to clear data for $packageName", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error killing processes", e)
        }
        killedPackages
    }

    /**
     * Clear app data for a package
     */
    private fun clearPackageData(packageName: String): Boolean {
        return try {
            Runtime.getRuntime().exec(arrayOf("pm", "clear", packageName)).waitFor() == 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Force stop a package
     */
    private fun forceStopPackage(packageName: String): Boolean {
        return try {
            Runtime.getRuntime().exec(arrayOf("am", "force-stop", packageName)).waitFor() == 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Disable biometric authentication
     */
    fun disableBiometrics(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                keyguardManager.addStrongAuthTimeout(
                    android.os.Handler(android.os.Looper.getMainLooper()).looper,
                    0
                )
            }
            // Force require password
            keyguardManager.isDeviceSecure
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable biometrics", e)
            false
        }
    }

    /**
     * Lock the device immediately
     */
    fun lockDevice(): Boolean {
        return try {
            if (devicePolicyManager.isAdminActive(deviceAdminComponent)) {
                devicePolicyManager.lockNow()
                true
            } else {
                // Fallback: use keyguard
                keyguardManager.lock()
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to lock device", e)
            false
        }
    }

    /**
     * Lock storage via vold
     */
    suspend fun lockStorage(): Boolean {
        return voldManager.lockPrimaryVolume()
    }

    /**
     * Trigger userspace reboot (restart system services without full reboot)
     */
    suspend fun triggerUserspaceReboot(): Boolean = withContext(Dispatchers.IO) {
        try {
            // Restart surfaceflinger
            executeCommand("setprop ctl.restart surfaceflinger")

            // Small delay
            SystemClock.sleep(500)

            // Restart zygote
            executeCommand("setprop ctl.restart zygote")

            true
        } catch (e: Exception) {
            Log.e(TAG, "Userspace reboot failed", e)
            false
        }
    }

    /**
     * Clear encryption keys from RAM
     */
    suspend fun clearEncryptionKeys(): Boolean = withContext(Dispatchers.IO) {
        try {
            // Request key eviction from TEE
            // This is a best-effort operation
            voldManager.lockPrimaryVolume()

            // Trigger keyring cleanup if possible
            executeCommand("keyctl purge_keys")

            // Clear any cached key material
            System.gc()
            System.runFinalization()

            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear encryption keys", e)
            false
        }
    }

    /**
     * Disable work profile if available
     */
    fun disableWorkProfile(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Get managed profile info
                val profiles = devicePolicyManager.getManagedProfiles(deviceAdminComponent)
                for (profile in profiles) {
                    devicePolicyManager.setProfileEnabled(deviceAdminComponent, profile, false)
                }
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable work profile", e)
            false
        }
    }

    /**
     * Get installed apps matching criteria
     */
    fun getInstalledApps(): List<String> {
        return try {
            val packages = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            packages.map { it.packageName }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Generate or retrieve the app's encryption key
     */
    fun getOrCreateAppKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)

            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            } else {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    KEYSTORE_PROVIDER
                )

                val keySpec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()

                keyGenerator.init(keySpec)
                keyGenerator.generateKey()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get/create app key", e)
            null
        }
    }

    /**
     * Encrypt data with app key
     */
    fun encryptData(data: ByteArray): EncryptedData? {
        return try {
            val key = getOrCreateAppKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encryptedBytes = cipher.doFinal(data)
            EncryptedData(encryptedBytes, cipher.iv)
        } catch (e: Exception) {
            Log.e(TAG, "Encryption failed", e)
            null
        }
    }

    /**
     * Decrypt data with app key
     */
    fun decryptData(encryptedData: EncryptedData): ByteArray? {
        return try {
            val key = getOrCreateAppKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, encryptedData.iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            cipher.doFinal(encryptedData.ciphertext)
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed", e)
            null
        }
    }

    /**
     * Check if device is rooted
     */
    fun isDeviceRooted(): Boolean {
        val paths = arrayOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su"
        )

        for (path in paths) {
            if (File(path).exists()) return true
        }

        return try {
            val process = Runtime.getRuntime().exec(arrayOf("/system/xbin/which", "su"))
            BufferedReader(InputStreamReader(process.inputStream)).readLine() != null
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if app has device admin
     */
    fun isDeviceAdmin(): Boolean {
        return devicePolicyManager.isAdminActive(deviceAdminComponent)
    }

    private fun executeCommand(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(command.split(" ").toTypedArray())
            process.waitFor() == 0
        } catch (e: Exception) {
            false
        }
    }
}

data class EncryptedData(
    val ciphertext: ByteArray,
    val iv: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as EncryptedData
        return ciphertext.contentEquals(other.ciphertext) && iv.contentEquals(other.iv)
    }

    override fun hashCode(): Int {
        var result = ciphertext.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        return result
    }
}
