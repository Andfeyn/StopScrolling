package com.stopscrolling.core

object AppRules {
    val tiktokPackages: Set<String> = setOf(
        "com.zhiliaoapp.musically",       // TikTok (global)
        "com.zhiliaoapp.musically.go",    // TikTok Lite
        "com.ss.android.ugc.trill",       // TikTok (some regions)
        "com.ss.android.ugc.aweme",       // Douyin, TikTok's sibling app
        "com.ss.android.ugc.aweme.lite",  // Douyin Lite
        "com.ss.android.ugc.live",        // TikTok Live Studio
        "com.tiktok.android",             // regional/legacy package name
        "com.tiktok.lite",                // regional/legacy Lite package
        "com.musical.ly",
    )

    val youtubePackages: Set<String> = setOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.mango", // YouTube Go (legacy)
    )

    /**
     * Browsers we can read the address bar from reliably. The service also
     * inspects any package whose URL bar is visible, but this list lets us
     * prioritize scans and avoid scanning unrelated apps.
     */
    val browserPackages: Set<String> = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.chromium.chrome",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "com.sec.android.app.sbrowser",
        "com.sec.android.app.sbrowser.beta",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.duckduckgo.mobile.android",
        "com.yandex.browser",
        "com.yandex.browser.lite",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        "com.ecosia.android",
        "org.mozilla.klar",
        "com.qwant.liberty",
        "com.UCMobile.intl",
        "com.mi.globalbrowser",
        "com.google.android.googlequicksearchbox",
    )

    /** Google app hosts the Discover feed on most launchers. */
    val googleAppPackage: String = "com.google.android.googlequicksearchbox"

    /**
     * Launchers that can host Google Discover or a similar -1 page. The
     * service confirms Discover by its content view ID before blocking, so
     * this list is only a cheap pre-filter.
     */
    val launcherPackages: Set<String> = setOf(
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.oneplus.launcher",
        "net.oneplus.launcher",
        "com.miui.home",
        "com.oppo.launcher",
        "com.realme.launcher",
        "com.bbk.launcher2",
        "com.huawei.android.launcher",
        "com.teslacoilsw.launcher",
        "app.lawnchair",
        "ch.deletescape.lawnchair.plah",
    )

    fun isGoogleAppPackage(packageName: String?): Boolean =
        packageName == googleAppPackage

    fun isLauncherPackage(packageName: String?): Boolean =
        packageName != null && packageName in launcherPackages

    fun isDiscoverSurfacePackage(packageName: String?): Boolean =
        isGoogleAppPackage(packageName) || isLauncherPackage(packageName)

    fun isTikTokPackage(packageName: String?): Boolean =
        packageName != null && packageName in tiktokPackages

    fun isYouTubePackage(packageName: String?): Boolean =
        packageName != null && packageName in youtubePackages

    fun isBrowserPackage(packageName: String?): Boolean =
        packageName != null && packageName in browserPackages

    fun isOwnPackage(contextPackageName: String?, packageName: String?): Boolean =
        contextPackageName != null && contextPackageName == packageName
}
