package com.stopscrolling.core

import android.content.Context
import android.content.SharedPreferences

/**
 * The single source of truth for the user's protection choice.
 *
 * Protection is deliberately kept in plain SharedPreferences: it is one boolean,
 * and every component (activity, VPN, accessibility service, boot receiver) can
 * read it synchronously without waking up a database or a coroutine runtime.
 */
object ProtectionStore {
    private const val PREFS_NAME = "stop_scrolling"
    private const val KEY_ENABLED = "protection_enabled"
    private const val KEY_ONBOARDED = "onboarding_seen"
    private const val KEY_LAST_ACCESSIBILITY_WARNING = "last_accessibility_warning"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun hasSeenOnboarding(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDED, false)

    fun setOnboardingSeen(context: Context) {
        prefs(context).edit().putBoolean(KEY_ONBOARDED, true).apply()
    }

    fun shouldShowAccessibilityWarning(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val last = prefs(context).getLong(KEY_LAST_ACCESSIBILITY_WARNING, 0L)
        return now - last > 6 * 60 * 60 * 1000L
    }

    fun markAccessibilityWarningShown(context: Context) {
        prefs(context).edit()
            .putLong(KEY_LAST_ACCESSIBILITY_WARNING, System.currentTimeMillis())
            .apply()
    }
}
