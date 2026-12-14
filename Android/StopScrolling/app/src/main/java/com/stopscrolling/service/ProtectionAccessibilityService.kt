package com.stopscrolling.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.stopscrolling.R
import com.stopscrolling.core.AppRules
import com.stopscrolling.core.BlockRules
import com.stopscrolling.core.ProtectionStore
import com.stopscrolling.databinding.ViewBlockOverlayBinding
import com.stopscrolling.ui.SettingsActivity
import java.util.ArrayDeque

/**
 * Accessibility-only protection.
 *
 * - TikTok is detected by package name; the official app is sent home behind a
 *   full-screen explanation overlay.
 * - YouTube Shorts is detected by the player's own view IDs (never by the word
 *   "Shorts"), then YouTube is restarted at its normal home task.
 * - Browser URLs are read from address-bar nodes. This works for Chrome,
 *   Firefox, Samsung Internet and other browsers that expose their address bar
 *   in the accessibility tree.
 *
 * All work is event driven and throttled; there are no polling loops and no
 * network interception, so the user's own VPN keeps working.
 */
class ProtectionAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val windowManager by lazy { getSystemService(WindowManager::class.java) }

    private var overlay: ViewBlockOverlayBinding? = null
    private var autoDismiss: Runnable? = null

    private var lastScanAt = 0L
    private var lastTikTokBlockAt = 0L
    private var lastFullBlockAt = 0L
    private var lastShortsAt = 0L
    private var lastBrowserShortsAt = 0L
    private var lastBrowserScanAt = 0L
    private var lastRedirectedShortsUrl: String? = null
    private var redirectUntil = 0L
    private var listeningToPreferences = false

    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "protection_enabled" -> {
                if (!ProtectionStore.isEnabled(this)) {
                    dismissBlockOverlay()
                } else {
                    handler.postDelayed({ reevaluateForeground() }, 450L)
                }
            }
            "show_block_message" -> {
                if (!ProtectionStore.shouldShowBlockMessage(this)) dismissBlockOverlay()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val info = serviceInfo ?: return
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
            AccessibilityEvent.TYPE_VIEW_FOCUSED or
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        info.flags = info.flags or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        setServiceInfo(info)
        if (!listeningToPreferences) {
            ProtectionStore.prefs(this).registerOnSharedPreferenceChangeListener(preferenceListener)
            listeningToPreferences = true
        }
        handler.postDelayed({ reevaluateForeground() }, 600L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!ProtectionStore.isEnabled(this)) {
            dismissBlockOverlay()
            return
        }
        val packageName = event.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        val now = SystemClock.uptimeMillis()
        if (now < redirectUntil) return

        val isWindowState = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (!isWindowState && now - lastScanAt < SCAN_THROTTLE_MS) return
        lastScanAt = now

        val fullOptimizer = ProtectionStore.isFullOptimizerEnabled(this)
        when {
            AppRules.isTikTokPackage(packageName) -> blockTikTok()
            AppRules.isYouTubePackage(packageName) -> {
                if (fullOptimizer) {
                    blockFullOptimizer()
                } else if (isShortsOpen(packageName)) {
                    redirectFromYouTube(packageName)
                }
            }
            AppRules.isDiscoverSurfacePackage(packageName) -> {
                if (fullOptimizer && isGoogleDiscoverOpen()) {
                    blockFullOptimizer()
                } else if (AppRules.isBrowserPackage(packageName)) {
                    inspectBrowser(packageName)
                }
            }
            AppRules.isBrowserPackage(packageName) -> inspectBrowser(packageName)
        }
    }

    override fun onInterrupt() {
        dismissBlockOverlay()
    }

    override fun onDestroy() {
        dismissBlockOverlay()
        if (listeningToPreferences) {
            runCatching {
                ProtectionStore.prefs(this)
                    .unregisterOnSharedPreferenceChangeListener(preferenceListener)
            }
            listeningToPreferences = false
        }
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * Called after the user enables protection or after Android reconnects the
     * service at boot. Without this, an already-open blocked app/window would
     * wait for the next accessibility event before being handled.
     */
    fun reevaluateForeground() {
        if (!ProtectionStore.isEnabled(this)) {
            dismissBlockOverlay()
            return
        }
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        val packageName = root.packageName?.toString() ?: return
        if (packageName == this.packageName) return
        val fullOptimizer = ProtectionStore.isFullOptimizerEnabled(this)
        when {
            AppRules.isTikTokPackage(packageName) -> blockTikTok()
            AppRules.isYouTubePackage(packageName) -> {
                if (fullOptimizer) {
                    blockFullOptimizer()
                } else if (isShortsOpen(packageName)) {
                    redirectFromYouTube(packageName)
                }
            }
            AppRules.isDiscoverSurfacePackage(packageName) -> {
                if (fullOptimizer && isGoogleDiscoverOpen()) {
                    blockFullOptimizer()
                } else if (AppRules.isBrowserPackage(packageName)) {
                    inspectBrowser(packageName)
                }
            }
            AppRules.isBrowserPackage(packageName) -> inspectBrowser(packageName)
        }
    }

    // ---------------------------------------------------------------------
    // TikTok
    // ---------------------------------------------------------------------

    private fun blockTikTok() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTikTokBlockAt < TIKTOK_DEBOUNCE_MS) return
        lastTikTokBlockAt = now
        Log.i(TAG, "TikTok block triggered by app package")
        leaveAppAndShowBlock(R.string.overlay_tiktok_title, R.string.overlay_tiktok_message)
    }

    private fun blockBrowserTikTok() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTikTokBlockAt < TIKTOK_DEBOUNCE_MS) return
        lastTikTokBlockAt = now
        Log.i(TAG, "TikTok block triggered by browser")
        leaveAppAndShowBlock(R.string.overlay_tiktok_title, R.string.overlay_tiktok_message)
    }

    private fun blockFullOptimizer() {
        val now = SystemClock.uptimeMillis()
        if (now - lastFullBlockAt < FULL_BLOCK_DEBOUNCE_MS) return
        lastFullBlockAt = now
        Log.i(TAG, "FULL OPTIMIZER block triggered")
        leaveAppAndShowBlock(R.string.overlay_full_title, R.string.overlay_full_message)
    }

    /**
     * Back first closes an active player (which could otherwise enter
     * picture-in-picture), then Home leaves the task. The explanation is shown
     * over the launcher, so no blocked frame stays visible.
     */
    private fun leaveAppAndShowBlock(titleRes: Int, messageRes: Int) {
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            performGlobalAction(GLOBAL_ACTION_HOME)
            if (ProtectionStore.shouldShowBlockMessage(this)) {
                handler.postDelayed({ showBlockOverlay(titleRes, messageRes) }, 140L)
            }
        }, 120L)
    }

    // ---------------------------------------------------------------------
    // YouTube Shorts — official app
    // ---------------------------------------------------------------------

    /**
     * Uses player-only view IDs. We never look for the word "Shorts", because
     * YouTube shows a Shorts shelf on the normal home feed and blocking that
     * would break ordinary YouTube use.
     */
    private fun isShortsOpen(youtubePackage: String): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        if (root.packageName?.toString() != youtubePackage) return false

        // A Shorts player owns a nearly full-screen vertical recycler. The home
        // feed's Shorts shelf has a small horizontal recycler, so its bounds are
        // the discriminator. Scan for one ID first; only the player path asks for
        // the remaining IDs. This keeps YouTube's accessibility tree cheap.
        val recyclers = visibleViewIds(root, youtubePackage, "reel_recycler")
        if (recyclers.isNotEmpty()) {
            val fullscreen = recyclers.any { node -> coversMostOfWindow(node, root) }
            if (!fullscreen) return false
            val hasNext = hasVisibleViewId(root, youtubePackage, "reel_next_reel_button")
            val hasPlayPause = hasVisibleViewId(root, youtubePackage, "reel_play_pause_button")
            val hasControls = hasVisibleViewId(root, youtubePackage, "reel_a11y_controls")
            val detected = hasNext || hasPlayPause || hasControls ||
                hasVisibleViewId(root, youtubePackage, "watch_while_layout_coordinator_layout")
            if (detected) {
                Log.i(
                    TAG,
                    "Shorts detected: fullscreen recycler next=$hasNext play=$hasPlayPause controls=$hasControls",
                )
            }
            return detected
        }

        // Some YouTube builds omit the recycler from the accessibility tree but
        // keep both player controls.
        val next = hasVisibleViewId(root, youtubePackage, "reel_next_reel_button")
        val playPause = hasVisibleViewId(root, youtubePackage, "reel_play_pause_button")
        val detected = next && playPause
        if (detected) Log.i(TAG, "Shorts detected: player controls without recycler")
        return detected
    }

    private fun visibleViewIds(
        root: AccessibilityNodeInfo,
        packageName: String,
        id: String,
    ): List<AccessibilityNodeInfo> {
        val nodes = runCatching {
            root.findAccessibilityNodeInfosByViewId("$packageName:id/$id")
        }.getOrNull() ?: return emptyList()
        return nodes.filter { node ->
            runCatching { node.isVisibleToUser }.getOrDefault(false)
        }
    }

    private fun coversMostOfWindow(node: AccessibilityNodeInfo, root: AccessibilityNodeInfo): Boolean {
        val nodeBounds = android.graphics.Rect()
        val rootBounds = android.graphics.Rect()
        if (!runCatching {
                node.getBoundsInScreen(nodeBounds)
                root.getBoundsInScreen(rootBounds)
                true
            }.getOrDefault(false)
        ) {
            return false
        }
        if (rootBounds.width() <= 0 || rootBounds.height() <= 0) return false
        val widthRatio = nodeBounds.width().toFloat() / rootBounds.width()
        val heightRatio = nodeBounds.height().toFloat() / rootBounds.height()
        return widthRatio >= 0.80f && heightRatio >= 0.55f
    }

    private fun hasVisibleViewId(
        root: AccessibilityNodeInfo,
        packageName: String,
        id: String,
    ): Boolean {
        val nodes = runCatching {
            root.findAccessibilityNodeInfosByViewId("$packageName:id/$id")
        }.getOrNull() ?: return false
        return nodes.any { node -> runCatching { node.isVisibleToUser }.getOrDefault(false) }
    }

    private fun redirectFromYouTube(youtubePackage: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastShortsAt < SHORTS_DEBOUNCE_MS) return
        lastShortsAt = now
        redirectUntil = now + REDIRECT_GRACE_MS
        Log.i(TAG, "Redirecting from YouTube Shorts")
        if (ProtectionStore.shouldShowBlockMessage(this)) {
            Toast.makeText(this, R.string.toast_shorts_redirect, Toast.LENGTH_SHORT).show()
        }

        // Start a clean YouTube task without pressing Home first. Pressing Home
        // while a Short is playing can put YouTube into picture-in-picture, which
        // would leave the Short visible in a floating window.
        if (openYouTubeHome(youtubePackage)) return

        // Fallback for OEMs that reject the background launch: close the player
        // and retry once.
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({
            if (!ProtectionStore.isEnabled(this)) return@postDelayed
            if (!openYouTubeHome(youtubePackage)) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                Toast.makeText(this, R.string.toast_shorts_failed, Toast.LENGTH_LONG).show()
            }
        }, 260L)
    }

    private fun openYouTubeHome(youtubePackage: String): Boolean {
        val launch = packageManager.getLaunchIntentForPackage(youtubePackage)
        if (launch != null) {
            launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
            )
            if (safeStartActivity(launch)) {
                Log.i(TAG, "YouTube home task opened")
                return true
            }
        }
        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com/"))
            .setPackage(youtubePackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (safeStartActivity(fallback)) {
            Log.i(TAG, "YouTube home URL opened")
            return true
        }
        val generic = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com/"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (safeStartActivity(generic)) {
            Log.i(TAG, "YouTube home URL opened generically")
            return true
        }
        Log.w(TAG, "Could not open YouTube home")
        return false
    }

    // ---------------------------------------------------------------------
    // Browser address bars
    // ---------------------------------------------------------------------

    private fun inspectBrowser(browserPackage: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastBrowserScanAt < BROWSER_SCAN_THROTTLE_MS) return
        lastBrowserScanAt = now
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        if (root.packageName?.toString() != browserPackage) return
        val url = findAddressBarUrl(root) ?: return
        if (ProtectionStore.isFullOptimizerEnabled(this) && BlockRules.containsYouTubeUrl(url)) {
            blockFullOptimizer()
            return
        }
        if (BlockRules.containsTikTokUrl(url)) {
            blockBrowserTikTok()
            return
        }
        if (BlockRules.containsShortsUrl(url)) {
            redirectBrowserShorts(browserPackage, url)
        }
    }

    /**
     * Google Discover is rendered inside the Google app and appears as a
     * launcher page on Samsung/Pixel devices. Its unique recycler ID lets us
     * block only the Discover feed, not the Google search app itself.
     */
    private fun isGoogleDiscoverOpen(): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val nodes = runCatching {
            root.findAccessibilityNodeInfosByViewId(
                "${AppRules.googleAppPackage}:id/googleapp_discover_recycler_view",
            )
        }.getOrNull() ?: return false
        val detected = nodes.any { node ->
            runCatching { node.isVisibleToUser }.getOrDefault(false)
        }
        if (detected) Log.i(TAG, "Google Discover detected")
        return detected
    }

    /**
     * BFS is capped at 320 nodes. The address bar is near the root in all
     * supported browsers, so this stays far away from scanning whole pages.
     */
    private fun findAddressBarUrl(root: AccessibilityNodeInfo): String? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_BROWSER_NODES) {
            val node = queue.removeFirst()
            visited++
            if (isAddressBarNode(node)) {
                val text = node.text?.toString()?.trim()
                    ?: node.contentDescription?.toString()?.trim()
                if (!text.isNullOrBlank() &&
                    (text.contains("://") || text.contains('.'))
                ) {
                    return text
                }
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (index in 0 until childCount.coerceAtMost(20)) {
                runCatching { node.getChild(index) }.getOrNull()?.let(queue::addLast)
            }
        }
        return null
    }

    private fun isAddressBarNode(node: AccessibilityNodeInfo): Boolean {
        val className = node.className?.toString().orEmpty()
        if (className == "android.widget.EditText") return true
        val id = node.viewIdResourceName?.toString()?.lowercase().orEmpty()
        return id.contains("url") ||
            id.contains("omnibox") ||
            id.contains("address") ||
            id.contains("location")
    }

    private fun redirectBrowserShorts(browserPackage: String, blockedUrl: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastBrowserShortsAt < BROWSER_DEBOUNCE_MS) return
        if (lastRedirectedShortsUrl == blockedUrl && now - lastBrowserShortsAt < SAME_URL_COOLDOWN_MS) {
            return
        }
        lastBrowserShortsAt = now
        lastRedirectedShortsUrl = blockedUrl
        redirectUntil = now + REDIRECT_GRACE_MS
        Log.i(TAG, "Redirecting browser Shorts: $blockedUrl")
        if (ProtectionStore.shouldShowBlockMessage(this)) {
            Toast.makeText(this, R.string.toast_shorts_redirect, Toast.LENGTH_SHORT).show()
        }

        val normal = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com/"))
            .setPackage(browserPackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (safeStartActivity(normal)) return

        val generic = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com/"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!safeStartActivity(generic)) {
            Toast.makeText(this, R.string.toast_shorts_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun safeStartActivity(intent: Intent): Boolean {
        return runCatching {
            startActivity(intent)
            true
        }.getOrElse { error ->
            Log.w(TAG, "Could not start redirect: ${error.javaClass.simpleName}")
            false
        }
    }

    // ---------------------------------------------------------------------
    // Blocking overlay
    // ---------------------------------------------------------------------

    private fun showBlockOverlay(titleRes: Int, messageRes: Int) {
        if (!ProtectionStore.isEnabled(this) || overlay != null) return
        val themed = ContextThemeWrapper(this, R.style.Theme_StopScrolling_Overlay)
        val binding = ViewBlockOverlayBinding.inflate(LayoutInflater.from(themed))
        val root = binding.root
        binding.overlayTitle.setText(titleRes)
        binding.overlayMessage.setText(messageRes)
        binding.overlayIcon.setImageResource(R.drawable.ic_shield_check)
        binding.overlayIcon.imageTintList =
            android.content.res.ColorStateList.valueOf(getColor(R.color.overlay_accent))

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        root.setOnClickListener { /* consume taps behind the card */ }
        root.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                dismissBlockOverlay()
                performGlobalAction(GLOBAL_ACTION_HOME)
                true
            } else {
                false
            }
        }
        binding.overlayHomeButton.setOnClickListener {
            dismissBlockOverlay()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        binding.overlaySettingsButton.setOnClickListener {
            dismissBlockOverlay()
            safeStartActivity(
                Intent(this, SettingsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "Stop Scrolling"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }

        try {
            windowManager.addView(root, params)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not add accessibility overlay: ${t.javaClass.simpleName}")
            performGlobalAction(GLOBAL_ACTION_HOME)
            return
        }
        ViewCompat.getWindowInsetsController(root)?.apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        @Suppress("DEPRECATION")
        root.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        overlay = binding
        root.alpha = 0f
        binding.overlayCard.translationY = 36f
        root.animate().alpha(1f).setDuration(180L).start()
        binding.overlayCard.animate().translationY(0f).setDuration(240L).start()
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        root.announceForAccessibility(getString(titleRes))

        val dismissRunnable = Runnable {
            dismissBlockOverlay()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        autoDismiss = dismissRunnable
        handler.postDelayed(dismissRunnable, OVERLAY_AUTO_DISMISS_MS)
    }

    fun dismissBlockOverlay() {
        autoDismiss?.let { handler.removeCallbacks(it) }
        autoDismiss = null
        val binding = overlay ?: return
        overlay = null
        runCatching { binding.root.animate().cancel() }
        runCatching { windowManager.removeView(binding.root) }
    }

    companion object {
        private const val TAG = "ProtectionA11y"
        private const val SCAN_THROTTLE_MS = 700L
        private const val BROWSER_SCAN_THROTTLE_MS = 1_200L
        private const val TIKTOK_DEBOUNCE_MS = 2_500L
        private const val FULL_BLOCK_DEBOUNCE_MS = 2_500L
        private const val SHORTS_DEBOUNCE_MS = 4_500L
        private const val BROWSER_DEBOUNCE_MS = 6_000L
        private const val SAME_URL_COOLDOWN_MS = 15_000L
        private const val REDIRECT_GRACE_MS = 5_000L
        private const val OVERLAY_AUTO_DISMISS_MS = 9_000L
        private const val MAX_BROWSER_NODES = 160

        @Volatile
        var instance: ProtectionAccessibilityService? = null
            private set
    }
}


