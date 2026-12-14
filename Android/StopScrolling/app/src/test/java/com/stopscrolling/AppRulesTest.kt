package com.stopscrolling

import com.stopscrolling.core.AppRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRulesTest {

    @Test
    fun `google app and common launchers count as discover surfaces`() {
        assertTrue(AppRules.isDiscoverSurfacePackage("com.google.android.googlequicksearchbox"))
        assertTrue(AppRules.isDiscoverSurfacePackage("com.sec.android.app.launcher"))
        assertTrue(AppRules.isDiscoverSurfacePackage("com.google.android.apps.nexuslauncher"))
        assertFalse(AppRules.isDiscoverSurfacePackage("com.android.chrome"))
        assertFalse(AppRules.isDiscoverSurfacePackage(null))
    }

    @Test
    fun `tiktok and youtube package families are separated`() {
        assertTrue(AppRules.isTikTokPackage("com.zhiliaoapp.musically"))
        assertTrue(AppRules.isYouTubePackage("com.google.android.youtube"))
        assertFalse(AppRules.isTikTokPackage("com.google.android.youtube"))
    }
}
