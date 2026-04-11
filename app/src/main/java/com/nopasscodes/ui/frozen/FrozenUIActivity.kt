package com.nopasscodes.ui.frozen

import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.nopasscodes.R
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.panic.PanicState
import com.nopasscodes.databinding.ActivityFrozenUiBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class FrozenUIActivity : AppCompatActivity() {
    private lateinit var binding: ActivityFrozenUiBinding

    @Inject
    lateinit var configManager: ConfigManager

    @Inject
    lateinit var panicManager: PanicManager

    private var keySequence = StringBuilder()
    private var expectedSequence = ""
    private var isSequenceEnabled = false
    private var lastKeyHold = false
    private var lastKeyTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep screen on and appear frozen
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE_MODAL
        )

        binding = ActivityFrozenUiBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupFrozenUI()
        loadKeySequence()
        observePanicState()
    }

    private fun setupFrozenUI() {
        // The UI is already frozen by the window flags
        // Just need to handle key sequence detection
        binding.root.setOnTouchListener { _, event ->
            handleTouch(event)
            true
        }
    }

    private fun loadKeySequence() {
        lifecycleScope.launch {
            isSequenceEnabled = configManager.keySequenceEnabled.first()
            expectedSequence = configManager.keySequence.first()
            lastKeyHold = configManager.keySequenceLastKeyHold.first()
        }
    }

    private fun handleTouch(event: MotionEvent) {
        if (!isSequenceEnabled || expectedSequence.isEmpty()) return

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val key = getKeyFromCoordinates(event.x, event.y)
                if (key != null) {
                    keySequence.append(key)
                    checkSequence()
                }
            }

            MotionEvent.ACTION_UP -> {
                // Reset sequence after timeout
                lastKeyTime = System.currentTimeMillis()
            }
        }
    }

    private fun getKeyFromCoordinates(x: Float, y: Float): Char? {
        // Map coordinates to key sequence keys
        // This is a simplified version - in a real app you'd have actual key positions
        val width = binding.root.width
        val height = binding.root.height

        // Divide into grid based on sequence length
        if (expectedSequence.isEmpty()) return null

        val cols = expectedSequence.length.coerceAtMost(3)
        val rows = ((expectedSequence.length - 1) / cols) + 1

        val cellWidth = width / cols
        val cellHeight = height / rows

        val col = (x / cellWidth).toInt().coerceIn(0, cols - 1)
        val row = (y / cellHeight).toInt().coerceIn(0, rows - 1)

        val index = row * cols + col
        if (index < expectedSequence.length) {
            return expectedSequence[index]
        }
        return null
    }

    private fun checkSequence() {
        // Check if current input matches the end of expected sequence
        if (keySequence.length > expectedSequence.length) {
            keySequence.clear()
            keySequence.append(expectedSequence.last())
            return
        }

        val suffix = expectedSequence.takeLast(keySequence.length)
        if (keySequence.toString() == suffix) {
            if (keySequence.length == expectedSequence.length) {
                // Sequence complete!
                onSequenceMatched()
            }
        } else {
            // Reset
            keySequence.clear()
        }
    }

    private fun onSequenceMatched() {
        lifecycleScope.launch {
            // Disable the key sequence to prevent accidental triggering
            configManager.setKeySequenceEnabled(false)

            // Disable panic mode
            panicManager.disablePanic()

            Toast.makeText(this@FrozenUIActivity, "Sequence matched - panic disabled", Toast.LENGTH_SHORT).show()

            // Allow touches again
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            finish()
        }
    }

    private fun observePanicState() {
        lifecycleScope.launch {
            panicManager.panicState.collectLatest { state ->
                when (state) {
                    PanicState.Safe -> {
                        // Panic was disabled from elsewhere
                        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                        finish()
                    }

                    PanicState.Level2Activating, PanicState.Level2Active -> {
                        // About to nuke - allow some time for UI to update
                        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                    }

                    else -> {}
                }
            }
        }
    }

    override fun onBackPressed() {
        // Do nothing - appear frozen
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        // Reset any inactivity timers if needed
    }
}
