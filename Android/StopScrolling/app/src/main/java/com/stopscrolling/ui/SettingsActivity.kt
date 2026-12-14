package com.stopscrolling.ui

import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.stopscrolling.BuildConfig
import com.stopscrolling.R
import com.stopscrolling.core.ProtectionStatus
import com.stopscrolling.core.ProtectionStore
import com.stopscrolling.databinding.ActivitySettingsBinding
import com.stopscrolling.service.ProtectionAccessibilityService

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsetsAndBars()

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.accessibilityRow.setOnClickListener { showAccessibilityExplanation() }
        binding.messageSwitch.isChecked = ProtectionStore.shouldShowBlockMessage(this)
        binding.messageSwitch.setOnCheckedChangeListener { _, checked ->
            val previous = ProtectionStore.shouldShowBlockMessage(this)
            ProtectionStore.setShowBlockMessage(this, checked)
            if (previous != checked) {
                Snackbar.make(
                    binding.root,
                    if (checked) R.string.block_message_enabled else R.string.block_message_disabled,
                    Snackbar.LENGTH_SHORT,
                ).show()
            }
        }
        binding.messageRow.setOnClickListener { binding.messageSwitch.toggle() }
        binding.versionText.text = getString(R.string.version_label, BuildConfig.VERSION_NAME)
        refresh()

        binding.root.alpha = 0f
        binding.root.animate().alpha(1f).setDuration(260L).start()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun applyInsetsAndBars() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val isNight = (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, binding.root).apply {
            isAppearanceLightStatusBars = !isNight
            isAppearanceLightNavigationBars = !isNight
        }
    }

    private fun refresh() {
        val snapshot = ProtectionStatus.snapshot(this)
        binding.messageSwitch.isChecked = ProtectionStore.shouldShowBlockMessage(this)
        when {
            !snapshot.enabled -> {
                binding.settingsStatusTitle.setText(R.string.protection_off)
                binding.settingsStatusSub.setText(R.string.settings_protection_hint)
                setSummaryPill(R.string.state_off_short, active = false, warning = false)
                setSummaryIcon(active = false, warning = false)
            }
            snapshot.fullProtection -> {
                binding.settingsStatusTitle.setText(R.string.protection_on)
                binding.settingsStatusSub.setText(R.string.status_summary_on)
                setSummaryPill(R.string.state_on_short, active = true, warning = false)
                setSummaryIcon(active = true, warning = false)
            }
            else -> {
                binding.settingsStatusTitle.setText(R.string.protection_partial)
                binding.settingsStatusSub.setText(R.string.status_partial_sub)
                setSummaryPill(R.string.state_no_short, active = false, warning = true)
                setSummaryIcon(active = false, warning = true)
            }
        }

        binding.accessibilityStatus.setText(
            if (snapshot.accessibilityEnabled) R.string.on else R.string.off,
        )
        binding.accessibilityStatus.setTextColor(
            getColor(if (snapshot.accessibilityEnabled) R.color.status_on else R.color.warning),
        )
    }

    private fun setSummaryPill(textRes: Int, active: Boolean, warning: Boolean) {
        binding.settingsStatusPill.setText(textRes)
        when {
            active -> {
                binding.settingsStatusPill.setBackgroundResource(R.drawable.bg_pill_on)
                binding.settingsStatusPill.setTextColor(getColor(R.color.status_on))
            }
            warning -> {
                binding.settingsStatusPill.setBackgroundResource(R.drawable.bg_pill_warning)
                binding.settingsStatusPill.setTextColor(getColor(R.color.warning))
            }
            else -> {
                binding.settingsStatusPill.setBackgroundResource(R.drawable.bg_pill_off)
                binding.settingsStatusPill.setTextColor(getColor(R.color.status_off))
            }
        }
    }

    private fun setSummaryIcon(active: Boolean, warning: Boolean) {
        val color = when {
            active -> getColor(R.color.accent)
            warning -> getColor(R.color.warning)
            else -> getColor(R.color.status_off)
        }
        binding.settingsStatusIcon.imageTintList = ColorStateList.valueOf(color)
        binding.settingsStatusIconWrap.setBackgroundResource(
            if (active || warning) R.drawable.bg_icon_soft else R.drawable.bg_icon_off,
        )
    }

    private fun showAccessibilityExplanation() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.accessibility_name)
            .setMessage(
                getString(R.string.accessibility_description) + "\n\n" +
                    getString(R.string.accessibility_instruction),
            )
            .setPositiveButton(R.string.open_settings) { _, _ -> openAccessibilitySettings() }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun openAccessibilitySettings() {
        val component = ComponentName(this, ProtectionAccessibilityService::class.java)
        val direct = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(
                "android.provider.extra.ACCESSIBILITY_SERVICE_COMPONENT",
                component.flattenToString(),
            )
        val started = runCatching { startActivity(direct); true }.getOrDefault(false)
        if (!started) {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        if (!ProtectionStore.isEnabled(this)) {
            Snackbar.make(
                binding.root,
                R.string.settings_enable_after_permission,
                Snackbar.LENGTH_LONG,
            ).show()
        } else {
            Snackbar.make(
                binding.root,
                R.string.snack_accessibility_settings,
                Snackbar.LENGTH_LONG,
            ).show()
        }
    }
}
