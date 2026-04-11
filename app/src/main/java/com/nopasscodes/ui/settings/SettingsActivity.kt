package com.nopasscodes.ui.settings

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.nopasscodes.R
import com.nopasscodes.config.ConfigManager
import com.nopasscodes.databinding.ActivitySettingsBinding
import com.nopasscodes.ui.pin.PinActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding

    @Inject
    lateinit var configManager: ConfigManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        loadSettings()
    }

    private fun setupUI() {
        binding.apply {
            // PIN Settings
            btnSetPrimaryPin.setOnClickListener {
                startActivity(Intent(this@SettingsActivity, PinActivity::class.java).apply {
                    putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SET_PRIMARY)
                })
            }

            btnSetPanicPin.setOnClickListener {
                startActivity(Intent(this@SettingsActivity, PinActivity::class.java).apply {
                    putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SET_PANIC)
                })
            }

            btnSetNukePin.setOnClickListener {
                startActivity(Intent(this@SettingsActivity, PinActivity::class.java).apply {
                    putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SET_NUKE)
                })
            }

            // Canary Settings
            switchCanaryEnabled.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setCanaryEnabled(isChecked)
                }
            }

            // Panic Timer
            sliderPanicTimer.addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    tvPanicTimerValue.text = "${value.toInt()} min"
                }
            }

            sliderPanicTimer.addOnSliderTouchListener(object : com.google.android.material.slider.Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: com.google.android.material.slider.Slider) {}
                override fun onStopTrackingTouch(slider: com.google.android.material.slider.Slider) {
                    lifecycleScope.launch {
                        configManager.setPanicTimer(slider.value.toInt())
                    }
                }
            })

            // Canary Interval
            sliderCanaryInterval.addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    tvCanaryIntervalValue.text = "${value.toInt()} min"
                }
            }

            sliderCanaryInterval.addOnSliderTouchListener(object : com.google.android.material.slider.Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: com.google.android.material.slider.Slider) {}
                override fun onStopTrackingTouch(slider: com.google.android.material.slider.Slider) {
                    lifecycleScope.launch {
                        configManager.setCanaryInterval(slider.value.toInt())
                    }
                }
            })

            // Canary App Name
            etCanaryAppName.setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) {
                    lifecycleScope.launch {
                        configManager.setCanaryAppName(binding.etCanaryAppName.text.toString())
                    }
                }
            }

            // SMS Trigger
            switchSmsTrigger.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setSmsTriggerEnabled(isChecked)
                }
            }

            etSmsKeyword.setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) {
                    lifecycleScope.launch {
                        configManager.setSmsTriggerKeyword(binding.etSmsKeyword.text.toString())
                    }
                }
            }

            // Escalation Settings
            switchEscalationUsb.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setEscalationOnUsb(isChecked)
                }
            }

            switchEscalationWrongPasscode.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setEscalationOnWrongPasscode(isChecked)
                }
            }

            switchEscalationPowerDown.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setEscalationOnPowerDown(isChecked)
                }
            }

            // Key Sequence
            switchKeySequence.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setKeySequenceEnabled(isChecked)
                }
            }

            etKeySequence.setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) {
                    lifecycleScope.launch {
                        configManager.setKeySequence(binding.etKeySequence.text.toString())
                    }
                }
            }

            switchKeySequenceLastHold.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    configManager.setKeySequenceLastKeyHold(isChecked)
                }
            }

            // Back button
            btnBack.setOnClickListener {
                finish()
            }
        }
    }

    private fun loadSettings() {
        lifecycleScope.launch {
            binding.apply {
                // Canary
                switchCanaryEnabled.isChecked = configManager.canaryEnabled.first()
                sliderCanaryInterval.value = configManager.canaryIntervalMinutes.first().toFloat()
                tvCanaryIntervalValue.text = "${configManager.canaryIntervalMinutes.first()} min"
                etCanaryAppName.setText(configManager.canaryAppName.first())

                // Panic Timer
                sliderPanicTimer.value = configManager.panicTimerMinutes.first().toFloat()
                tvPanicTimerValue.text = "${configManager.panicTimerMinutes.first()} min"

                // SMS Trigger
                switchSmsTrigger.isChecked = configManager.smsTriggerEnabled.first()
                etSmsKeyword.setText(configManager.smsTriggerKeyword.first())

                // Escalation
                switchEscalationUsb.isChecked = configManager.escalationOnUsb.first()
                switchEscalationWrongPasscode.isChecked = configManager.escalationOnWrongPasscode.first()
                switchEscalationPowerDown.isChecked = configManager.escalationOnPowerDown.first()

                // Key Sequence
                switchKeySequence.isChecked = configManager.keySequenceEnabled.first()
                etKeySequence.setText(configManager.keySequence.first())
                switchKeySequenceLastHold.isChecked = configManager.keySequenceLastKeyHold.first()
            }
        }
    }
}
