package com.nopasscodes.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.nopasscodes.R
import com.nopasscodes.config.SecureVaultState
import com.nopasscodes.core.canary.CanaryManager
import com.nopasscodes.core.canary.CanaryState
import com.nopasscodes.core.nuke.NukeProtocol
import com.nopasscodes.core.nuke.NukeState
import com.nopasscodes.core.panic.PanicManager
import com.nopasscodes.core.panic.PanicState
import com.nopasscodes.databinding.ActivityMainBinding
import com.nopasscodes.ui.frozen.FrozenUIActivity
import com.nopasscodes.ui.pin.PinActivity
import com.nopasscodes.ui.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    @Inject
    lateinit var panicManager: PanicManager

    @Inject
    lateinit var nukeProtocol: NukeProtocol

    @Inject
    lateinit var canaryManager: CanaryManager

    private var isNuking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        handleIntent(intent)
        setupUI()
        observeStates()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.let { handleIntent(it) }
    }

    private fun handleIntent(intent: Intent) {
        when (intent.action) {
            "panic" -> {
                lifecycleScope.launch {
                    panicManager.activatePanicLevel1()
                }
            }

            "nuke" -> {
                lifecycleScope.launch {
                    nukeProtocol.executeImmediateNuke()
                }
            }

            "test" -> {
                Toast.makeText(this, R.string.test_success, Toast.LENGTH_SHORT).show()
            }

            "canary" -> {
                lifecycleScope.launch {
                    val isActive = canaryManager.isActive()
                    if (isActive) {
                        canaryManager.disableCanary()
                    } else {
                        canaryManager.enableCanary()
                    }
                }
            }
        }

        val mode = intent.getStringExtra("mode")
        when (mode) {
            "panic" -> {
                lifecycleScope.launch {
                    panicManager.activatePanicLevel1()
                }
            }

            "nuke" -> {
                lifecycleScope.launch {
                    nukeProtocol.executeImmediateNuke()
                }
            }

            "canary" -> {
                lifecycleScope.launch {
                    val isActive = canaryManager.isActive()
                    if (isActive) {
                        canaryManager.disableCanary()
                    } else {
                        canaryManager.enableCanary()
                    }
                }
            }
        }
    }

    private fun setupUI() {
        binding.apply {
            // Panic button
            btnPanic.setOnClickListener {
                lifecycleScope.launch {
                    panicManager.activatePanicLevel1()
                }
            }

            // Nuke button
            btnNuke.setOnClickListener {
                lifecycleScope.launch {
                    nukeProtocol.executeImmediateNuke()
                }
            }

            // Test button
            btnTest.setOnClickListener {
                Toast.makeText(this@MainActivity, R.string.test_success, Toast.LENGTH_SHORT).show()
            }

            // Canary toggle
            btnCanary.setOnClickListener {
                lifecycleScope.launch {
                    val isActive = canaryManager.isActive()
                    if (isActive) {
                        canaryManager.disableCanary()
                        Toast.makeText(this@MainActivity, R.string.canary_disabled, Toast.LENGTH_SHORT).show()
                    } else {
                        canaryManager.enableCanary()
                        Toast.makeText(this@MainActivity, R.string.canary_enabled, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            // Settings button
            btnSettings.setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
    }

    private fun observeStates() {
        lifecycleScope.launch {
            panicManager.panicState.collectLatest { state ->
                when (state) {
                    PanicState.Level1Activating -> {
                        binding.tvStatus.text = getString(R.string.panic_activated)
                        binding.tvStatus.setTextColor(getColor(R.color.status_warning))
                        showFrozenUI()
                    }

                    PanicState.Level1Active -> {
                        binding.tvStatus.text = getString(R.string.panic_locked)
                        binding.tvStatus.setTextColor(getColor(R.color.status_locked))
                    }

                    PanicState.Level2Activating, PanicState.Level2Active -> {
                        binding.tvStatus.text = getString(R.string.status_nuked)
                        binding.tvStatus.setTextColor(getColor(R.color.status_danger))
                        isNuking = true
                    }

                    PanicState.Safe -> {
                        binding.tvStatus.text = getString(R.string.status_safe)
                        binding.tvStatus.setTextColor(getColor(R.color.status_safe))
                        isNuking = false
                    }
                }
            }
        }

        lifecycleScope.launch {
            canaryManager.canaryState.collectLatest { state ->
                when (state) {
                    CanaryState.Active -> {
                        binding.cardCanary.visibility = View.VISIBLE
                        updateCanaryTimer()
                    }

                    CanaryState.Warning -> {
                        binding.tvCanaryTimer.setTextColor(getColor(R.color.status_warning))
                    }

                    else -> {
                        binding.cardCanary.visibility = View.GONE
                    }
                }
            }
        }

        lifecycleScope.launch {
            canaryManager.timeRemaining.collectLatest {
                updateCanaryTimer()
            }
        }

        lifecycleScope.launch {
            nukeProtocol.nukeState.collectLatest { state ->
                if (state == NukeState.Complete || state is NukeState.Failed) {
                    isNuking = false
                }
            }
        }
    }

    private suspend fun updateCanaryTimer() {
        val timeRemaining = canaryManager.getFormattedTimeRemaining()
        binding.tvCanaryTimer.text = getString(R.string.canary_time_remaining, timeRemaining)
    }

    private fun showFrozenUI() {
        val intent = Intent(this, FrozenUIActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        startActivity(intent)
    }

    override fun onBackPressed() {
        // Minimize instead of closing
        moveTaskToBack(true)
    }
}
