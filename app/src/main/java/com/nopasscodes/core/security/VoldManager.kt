package com.nopasscodes.core.security

import android.content.Context
import android.os.Build
import android.os.SystemProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoldManager @Inject constructor(
    private val context: Context
) {
    private val voldPath = "/system/bin/vdc"
    private val voldPathAlt = "/system/bin/vold"

    /**
     * Lock the primary storage volume
     * This triggers key eviction and moves the device from AFU to BFU state
     */
    suspend fun lockPrimaryVolume(): Boolean = withContext(Dispatchers.IO) {
        try {
            // Method 1: Use vdc command
            executeCommand("$voldPath volume lock primary") ||
            executeCommand("$voldPathAlt volume lock primary") ||
            // Method 2: Use vdc with stub
            executeCommand("vdc volume lock primary") ||
            // Method 3: Use setprop trigger
            triggerVoldLock()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unlock the primary storage volume
     */
    suspend fun unlockPrimaryVolume(): Boolean = withContext(Dispatchers.IO) {
        try {
            executeCommand("$voldPath volume unlock primary") ||
            executeCommand("$voldPathAlt volume unlock primary") ||
            executeCommand("vdc volume unlock primary")
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Mount the volume
     */
    suspend fun mountVolume(volumeId: String = "primary"): Boolean = withContext(Dispatchers.IO) {
        try {
            executeCommand("$voldPath volume mount $volumeId") ||
            executeCommand("$voldPathAlt volume mount $volumeId")
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Unmount the volume
     */
    suspend fun unmountVolume(volumeId: String = "primary", force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        try {
            val forceFlag = if (force) " force" else ""
            executeCommand("$voldPath volume unmount $volumeId$forceFlag") ||
            executeCommand("$voldPathAlt volume unmount $volumeId$forceFlag")
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if vold is available
     */
    suspend fun isVoldAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val result = executeCommandQuiet("$voldPath volume list")
            result.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Get current encryption state
     */
    suspend fun getEncryptionState(): EncryptionState = withContext(Dispatchers.IO) {
        try {
            val state = SystemProperties.get("ro.crypto.state", "unknown")
            when (state) {
                "encrypted" -> EncryptionState.ENCRYPTED
                "unencrypted" -> EncryptionState.UNENCRYPTED
                else -> EncryptionState.UNKNOWN
            }
        } catch (e: Exception) {
            EncryptionState.UNKNOWN
        }
    }

    /**
     * Get current volume state
     */
    suspend fun getVolumeState(volumeId: String = "primary"): VolumeState = withContext(Dispatchers.IO) {
        try {
            val state = SystemProperties.get("vold.volume.$volumeId.state", "unknown")
            when (state) {
                "mounted" -> VolumeState.MOUNTED
                "unmounted" -> VolumeState.UNMOUNTED
                "ejected" -> VolumeState.EJECTED
                "mounting" -> VolumeState.MOUNTING
                "unmounting" -> VolumeState.UNMOUNTING
                else -> VolumeState.UNKNOWN
            }
        } catch (e: Exception) {
            VolumeState.UNKNOWN
        }
    }

    /**
     * Check if device is in BFU (Before First Unlock) state
     */
    suspend fun isInBFUState(): Boolean = withContext(Dispatchers.IO) {
        try {
            val cryptComplete = SystemProperties.get("vold.decrypt", "unknown")
            val cryptType = SystemProperties.get("ro.crypto.type", "unknown")

            // BFU state: either showing encryption screen or not yet unlocked
            cryptComplete != "trigger_restart_framework" && cryptType == "block"
        } catch (e: Exception) {
            false
        }
    }

    private fun triggerVoldLock(): Boolean {
        return try {
            // Trigger through system properties
            SystemProperties.set("vold.encrypt", "trigger_restart_min_framework")
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun executeCommand(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(command)
            val exitCode = process.waitFor()
            exitCode == 0 || exitCode == 255 // 255 can be normal for vold
        } catch (e: Exception) {
            false
        }
    }

    private fun executeCommandQuiet(command: String): String {
        return try {
            val process = Runtime.getRuntime().exec(command)
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val output = reader.readText()
            reader.close()
            output
        } catch (e: Exception) {
            ""
        }
    }
}

enum class EncryptionState {
    ENCRYPTED,
    UNENCRYPTED,
    UNKNOWN
}

enum class VolumeState {
    MOUNTED,
    UNMOUNTED,
    EJECTED,
    MOUNTING,
    UNMOUNTING,
    UNKNOWN
}
