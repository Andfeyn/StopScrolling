package com.stopscrolling

import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.stopscrolling.core.ProtectionSnapshot
import com.stopscrolling.core.ProtectionStatus
import com.stopscrolling.core.ProtectionStore
import com.stopscrolling.databinding.ActivityMainBinding
import com.stopscrolling.service.ProtectionAccessibilityService
import com.stopscrolling.ui.SettingsActivity

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val handler = Handler(Looper.getMainLooper())

    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "protection_enabled") runOnUiThread { refreshStatus() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsetsAndBars()

        binding.protectionButton.setOnClickListener { onProtectionButtonClicked() }
        binding.optimizerToggle.setOnClickListener { onOptimizerToggleClicked() }
        binding.settingsButton.setOnClickListener { openSettings() }
        binding.warningAction.setOnClickListener { openSettings() }

        binding.protectionButton.setActive(ProtectionStore.isEnabled(this), animate = false)
        binding.optimizerToggle.setActive(
            ProtectionStore.isEnabled(this) && ProtectionStore.isFullOptimizerEnabled(this),
            animate = false,
        )
        binding.optimizerToggle.setAvailable(ProtectionStore.isEnabled(this))
        refreshStatus()
        playEntranceAnimation()
        handler.postDelayed({ maybeShowOnboarding() }, 450L)
    }

    override fun onStart() {
        super.onStart()
        ProtectionStore.prefs(this).registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onStop() {
        runCatching {
            ProtectionStore.prefs(this).unregisterOnSharedPreferenceChangeListener(preferenceListener)
        }
        super.onStop()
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

    private fun playEntranceAnimation() {
        binding.mainContent.alpha = 0f
        binding.mainContent.translationY = 18f * resources.displayMetrics.density
        binding.mainContent.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(60L)
            .setDuration(460L)
            .start()
    }

    private fun onProtectionButtonClicked() {
        if (ProtectionStore.isEnabled(this)) {
            confirmDisable()
        } else {
            enableProtection()
        }
    }

    private fun onOptimizerToggleClicked() {
        if (!ProtectionStore.isEnabled(this)) {
            Snackbar.make(
                binding.root,
                R.string.optimizer_requires_protection,
                Snackbar.LENGTH_SHORT,
            ).show()
            return
        }
        val enabled = !ProtectionStore.isFullOptimizerEnabled(this)
        ProtectionStore.setFullOptimizerEnabled(this, enabled)
        refreshStatus()
        Snackbar.make(
            binding.root,
            if (enabled) R.string.optimizer_enabled else R.string.optimizer_disabled,
            Snackbar.LENGTH_SHORT,
        ).show()
    }

    private fun enableProtection() {
        ProtectionStore.setEnabled(this, true)
        binding.protectionButton.setActive(true, animate = true)
        refreshStatus()
        ProtectionAccessibilityService.instance?.reevaluateForeground()
        Snackbar.make(binding.root, R.string.snack_enabled, Snackbar.LENGTH_SHORT).show()
        handler.postDelayed({ showAccessibilityWarningDialogIfNeeded() }, 650L)
    }

    private fun confirmDisable() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_disable_title)
            .setMessage(R.string.dialog_disable_message)
            .setPositiveButton(R.string.disable) { _, _ -> disableProtection() }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun disableProtection() {
        ProtectionStore.setEnabled(this, false)
        // Turning the main switch off returns the whole app to its normal
        // state; FULL OPTIMIZER must not silently reactivate later.
        ProtectionStore.setFullOptimizerEnabled(this, false)
        ProtectionAccessibilityService.instance?.dismissBlockOverlay()
        binding.protectionButton.setActive(false, animate = true)
        refreshStatus()
        Snackbar.make(binding.root, R.string.snack_disabled, Snackbar.LENGTH_SHORT).show()
    }

    private fun refreshStatus(): ProtectionSnapshot {
        val snapshot = ProtectionStatus.snapshot(this)
        val fullOptimizer = snapshot.enabled && ProtectionStore.isFullOptimizerEnabled(this)
        if (binding.protectionButton.isActive != snapshot.enabled) {
            binding.protectionButton.setActive(snapshot.enabled, animate = true)
        }
        binding.optimizerToggle.setAvailable(snapshot.enabled)
        binding.optimizerToggle.setActive(fullOptimizer, animate = true)

        when {
            !snapshot.enabled -> {
                binding.statusTitle.setText(R.string.status_off)
                binding.statusSubtitle.setText(R.string.status_off_sub)
            }
            snapshot.fullProtection -> {
                binding.statusTitle.setText(R.string.status_on)
                binding.statusSubtitle.setText(
                    if (fullOptimizer) R.string.status_on_full_sub else R.string.status_on_sub,
                )
            }
            else -> {
                binding.statusTitle.setText(R.string.status_partial)
                binding.statusSubtitle.setText(R.string.status_partial_sub)
            }
        }

        val tiktokActive = snapshot.enabled && snapshot.accessibilityEnabled
        setRowState(
            icon = binding.tiktokIcon,
            iconWrap = binding.tiktokIconWrap,
            statusView = binding.tiktokStatus,
            active = tiktokActive,
            partial = snapshot.enabled && !tiktokActive,
            text = when {
                !snapshot.enabled -> getString(R.string.tiktok_available)
                tiktokActive -> getString(R.string.tiktok_blocked)
                else -> getString(R.string.tiktok_unprotected)
            },
        )

        val shortsActive = snapshot.enabled && snapshot.accessibilityEnabled
        setRowState(
            icon = binding.shortsIcon,
            iconWrap = binding.shortsIconWrap,
            statusView = binding.shortsStatus,
            active = shortsActive,
            partial = snapshot.enabled && !shortsActive,
            text = when {
                !snapshot.enabled -> getString(R.string.shorts_available)
                shortsActive -> getString(R.string.shorts_blocked)
                else -> getString(R.string.shorts_unprotected)
            },
        )

        if (snapshot.enabled && !snapshot.accessibilityEnabled) {
            binding.warningCard.visibility = View.VISIBLE
            binding.warningText.setText(R.string.warning_accessibility)
        } else {
            binding.warningCard.visibility = View.GONE
        }
        return snapshot
    }

    private fun setRowState(
        icon: android.widget.ImageView,
        iconWrap: View,
        statusView: TextView,
        active: Boolean,
        partial: Boolean,
        text: String,
    ) {
        statusView.text = text
        when {
            active -> {
                statusView.setBackgroundResource(R.drawable.bg_pill_on)
                statusView.setTextColor(getColor(R.color.status_on))
                iconWrap.setBackgroundResource(R.drawable.bg_icon_soft)
                icon.imageTintList = ColorStateList.valueOf(getColor(R.color.accent))
            }
            partial -> {
                statusView.setBackgroundResource(R.drawable.bg_pill_warning)
                statusView.setTextColor(getColor(R.color.warning))
                iconWrap.setBackgroundResource(R.drawable.bg_icon_soft)
                icon.imageTintList = ColorStateList.valueOf(getColor(R.color.warning))
            }
            else -> {
                statusView.setBackgroundResource(R.drawable.bg_pill_off)
                statusView.setTextColor(getColor(R.color.status_off))
                iconWrap.setBackgroundResource(R.drawable.bg_icon_off)
                icon.imageTintList = ColorStateList.valueOf(getColor(R.color.status_off))
            }
        }
    }

    private fun showAccessibilityWarningDialogIfNeeded() {
        if (!ProtectionStore.isEnabled(this) || isFinishing) return
        if (ProtectionStatus.isAccessibilityEnabled(this)) return
        if (!ProtectionStore.shouldShowAccessibilityWarning(this)) return
        ProtectionStore.markAccessibilityWarningShown(this)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_accessibility_title)
            .setMessage(R.string.dialog_accessibility_message)
            .setPositiveButton(R.string.open_settings) { _, _ -> openAccessibilitySettings() }
            .setNegativeButton(R.string.later, null)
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
        Snackbar.make(
            binding.root,
            R.string.snack_accessibility_settings,
            Snackbar.LENGTH_LONG,
        ).show()
    }

    private fun maybeShowOnboarding() {
        if (isFinishing || ProtectionStore.hasSeenOnboarding(this)) return
        ProtectionStore.setOnboardingSeen(this)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.onboarding_title)
            .setMessage(
                getString(R.string.onboarding_body) + "\n\n" +
                    getString(R.string.onboarding_permissions),
            )
            .setPositiveButton(R.string.onboarding_setup) { _, _ -> openSettings() }
            .setNegativeButton(R.string.onboarding_skip, null)
            .show()
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }
}
