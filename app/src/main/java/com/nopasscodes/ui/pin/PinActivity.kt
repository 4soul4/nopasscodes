package com.nopasscodes.ui.pin

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.nopasscodes.R
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.canary.CanaryManager
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.panic.PanicState
import com.nopasscodes.core.security.SecurityCore
import com.nopasscodes.databinding.ActivityPinBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class PinActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPinBinding

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var securityCore: SecurityCore

    @Inject
    lateinit var panicManager: PanicManager

    @Inject
    lateinit var nukeProtocol: NukeProtocol

    @Inject
    lateinit var canaryManager: CanaryManager

    private var enteredPin = StringBuilder()
    private var mode = MODE_PRIMARY
    private var isConfirming = false
    private var firstPin = ""

    companion object {
        const val EXTRA_MODE = "pin_mode"
        const val MODE_PRIMARY = "primary"
        const val MODE_PANIC = "panic"
        const val MODE_NUKE = "nuke"
        const val MODE_FEED_CANARY = "feed_canary"
        const val MODE_ALL_CLEAR = "all_clear"
        const val MODE_SET_PRIMARY = "set_primary"
        const val MODE_SET_PANIC = "set_panic"
        const val MODE_SET_NUKE = "set_nuke"
        const val MODE_DISABLE_PANIC = "disable_panic"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPinBinding.inflate(layoutInflater)
        setContentView(binding.root)

        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_PRIMARY

        setupUI()
        setupBackPress()
    }

    private fun setupUI() {
        binding.apply {
            when (mode) {
                MODE_PRIMARY -> {
                    tvTitle.text = getString(R.string.enter_pin)
                }

                MODE_PANIC -> {
                    tvTitle.text = "Enter Panic PIN"
                }

                MODE_NUKE -> {
                    tvTitle.text = "Enter Nuke PIN"
                }

                MODE_FEED_CANARY -> {
                    tvTitle.text = getString(R.string.feed_canary)
                }

                MODE_ALL_CLEAR -> {
                    tvTitle.text = "Enter All Clear PIN"
                }

                MODE_SET_PRIMARY -> {
                    tvTitle.text = "Set Primary PIN"
                }

                MODE_SET_PANIC -> {
                    tvTitle.text = "Set Panic PIN"
                }

                MODE_SET_NUKE -> {
                    tvTitle.text = "Set Nuke PIN"
                }

                MODE_DISABLE_PANIC -> {
                    tvTitle.text = "Disable Panic"
                }
            }

            // Number pad
            listOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9).forEachIndexed { index, button ->
                button.setOnClickListener {
                    onDigitPressed(index.toString())
                }
            }

            btnBackspace.setOnClickListener {
                onBackspacePressed()
            }

            btnCancel.setOnClickListener {
                finish()
            }

            btnConfirm.setOnClickListener {
                onConfirmPressed()
            }
        }

        updatePinDisplay()
    }

    private fun setupBackPress() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (enteredPin.isNotEmpty()) {
                    onBackspacePressed()
                } else {
                    finish()
                }
            }
        })
    }

    private fun onDigitPressed(digit: String) {
        if (enteredPin.length < 8) {
            enteredPin.append(digit)
            updatePinDisplay()
        }
    }

    private fun onBackspacePressed() {
        if (enteredPin.isNotEmpty()) {
            enteredPin.deleteCharAt(enteredPin.length - 1)
            updatePinDisplay()
        }
    }

    private fun onConfirmPressed() {
        lifecycleScope.launch {
            when (mode) {
                MODE_PRIMARY -> verifyPrimaryPin()
                MODE_PANIC -> verifyPanicPin()
                MODE_NUKE -> verifyNukePin()
                MODE_FEED_CANARY -> feedCanary()
                MODE_ALL_CLEAR -> verifyAllClearPin()
                MODE_SET_PRIMARY -> setPrimaryPin()
                MODE_SET_PANIC -> setPanicPin()
                MODE_SET_NUKE -> setNukePin()
                MODE_DISABLE_PANIC -> disablePanic()
            }
        }
    }

    private suspend fun verifyPrimaryPin() {
        val storedHash = configManager.primaryPinHash.first()
        if (storedHash == null) {
            // No PIN set, go to setup
            mode = MODE_SET_PRIMARY
            binding.tvTitle.text = "Set Primary PIN"
            enteredPin.clear()
            updatePinDisplay()
            return
        }

        val inputHash = securityCore.hashPin(enteredPin.toString())
        if (inputHash == storedHash) {
            // Success - unlock or disable panic
            panicManager.disablePanic()
            Toast.makeText(this, "Device unlocked", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            showError()
        }
    }

    private suspend fun verifyPanicPin() {
        val storedHash = configManager.panicPinHash.first() ?: return

        val inputHash = securityCore.hashPin(enteredPin.toString())
        if (inputHash == storedHash) {
            val state = panicManager.getCurrentState()
            if (state == PanicState.Level1Active) {
                // Second entry of panic PIN escalates
                panicManager.handlePhysicalInterference(
                    com.nopasscodes.core.panic.InterferenceType.PANIC_PASSCODE_REENTERED
                )
            } else {
                // First entry activates panic
                panicManager.activatePanicLevel1()
            }
            finish()
        } else {
            panicManager.recordWrongPasscode()
            showError()
        }
    }

    private suspend fun verifyNukePin() {
        val storedHash = configManager.nukePinHash.first() ?: return

        val inputHash = securityCore.hashPin(enteredPin.toString())
        if (inputHash == storedHash) {
            nukeProtocol.executeImmediateNuke()
            finish()
        } else {
            showError()
        }
    }

    private suspend fun feedCanary() {
        val storedHash = configManager.canaryPinHash.first() ?: return

        val inputHash = securityCore.hashPin(enteredPin.toString())
        if (inputHash == storedHash) {
            canaryManager.feedCanary()
            Toast.makeText(this, "Canary fed", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            showError()
        }
    }

    private suspend fun verifyAllClearPin() {
        val storedHash = configManager.allClearPinHash.first() ?: return

        val inputHash = securityCore.hashPin(enteredPin.toString())
        if (inputHash == storedHash) {
            canaryManager.handleAllClear()
            Toast.makeText(this, "All clear", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            showError()
        }
    }

    private suspend fun setPrimaryPin() {
        if (!isConfirming) {
            firstPin = enteredPin.toString()
            enteredPin.clear()
            isConfirming = true
            binding.tvTitle.text = getString(R.string.confirm_pin)
            updatePinDisplay()
        } else {
            if (enteredPin.toString() == firstPin) {
                configManager.setPrimaryPinHash(securityCore.hashPin(firstPin))
                Toast.makeText(this, R.string.pin_set_success, Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, R.string.pin_mismatch, Toast.LENGTH_SHORT).show()
                enteredPin.clear()
                isConfirming = false
                binding.tvTitle.text = "Set Primary PIN"
                updatePinDisplay()
            }
        }
    }

    private suspend fun setPanicPin() {
        if (!isConfirming) {
            firstPin = enteredPin.toString()
            enteredPin.clear()
            isConfirming = true
            binding.tvTitle.text = getString(R.string.confirm_pin)
            updatePinDisplay()
        } else {
            if (enteredPin.toString() == firstPin) {
                configManager.setPanicPinHash(securityCore.hashPin(firstPin))
                Toast.makeText(this, R.string.pin_set_success, Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, R.string.pin_mismatch, Toast.LENGTH_SHORT).show()
                enteredPin.clear()
                isConfirming = false
                binding.tvTitle.text = "Set Panic PIN"
                updatePinDisplay()
            }
        }
    }

    private suspend fun setNukePin() {
        if (!isConfirming) {
            firstPin = enteredPin.toString()
            enteredPin.clear()
            isConfirming = true
            binding.tvTitle.text = getString(R.string.confirm_pin)
            updatePinDisplay()
        } else {
            if (enteredPin.toString() == firstPin) {
                configManager.setNukePinHash(securityCore.hashPin(firstPin))
                Toast.makeText(this, R.string.pin_set_success, Toast.LENGTH_SHORT).show()
                finish()
            } else {
                Toast.makeText(this, R.string.pin_mismatch, Toast.LENGTH_SHORT).show()
                enteredPin.clear()
                isConfirming = false
                binding.tvTitle.text = "Set Nuke PIN"
                updatePinDisplay()
            }
        }
    }

    private suspend fun disablePanic() {
        val panicHash = configManager.panicPinHash.first() ?: return

        val inputHash = securityCore.hashPin(enteredPin.toString())
        if (inputHash == panicHash) {
            panicManager.disablePanic()
            Toast.makeText(this, "Panic disabled", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            showError()
        }
    }

    private fun showError() {
        Toast.makeText(this, R.string.pin_invalid, Toast.LENGTH_SHORT).show()
        enteredPin.clear()
        updatePinDisplay()

        // Shake animation
        binding.cardPinDisplay.animate()
            .translationX(20f)
            .setDuration(50)
            .withEndAction {
                binding.cardPinDisplay.animate()
                    .translationX(-20f)
                    .setDuration(50)
                    .withEndAction {
                        binding.cardPinDisplay.animate()
                            .translationX(10f)
                            .setDuration(50)
                            .withEndAction {
                                binding.cardPinDisplay.animate()
                                    .translationX(0f)
                                    .setDuration(50)
                                    .start()
                            }
                            .start()
                    }
                    .start()
            }
            .start()
    }

    private fun updatePinDisplay() {
        binding.apply {
            tvPinDots.text = "*".repeat(enteredPin.length)
        }
    }
}
