package com.stopscrolling.core

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import com.stopscrolling.service.ProtectionAccessibilityService

data class ProtectionSnapshot(
    val enabled: Boolean,
    val accessibilityEnabled: Boolean,
) {
    val fullProtection: Boolean
        get() = enabled && accessibilityEnabled

    val partialProtection: Boolean
        get() = enabled && !accessibilityEnabled
}

object ProtectionStatus {

    fun snapshot(context: Context): ProtectionSnapshot {
        val appContext = context.applicationContext
        return ProtectionSnapshot(
            enabled = ProtectionStore.isEnabled(appContext),
            accessibilityEnabled = isAccessibilityEnabled(appContext),
        )
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        val expectedPackage = context.packageName
        val expectedClass = ProtectionAccessibilityService::class.java.name
        return manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                serviceInfo.packageName == expectedPackage && serviceInfo.name == expectedClass
            }
    }
}
