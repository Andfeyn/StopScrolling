# Testing notes

Date: 2026-12-14  
Device: Samsung Galaxy A34 5G, Android 17 / API 37  
Build: `com.stopscrolling` 1.2 (versionCode 3), minSdk 26, targetSdk 37  
Apps: YouTube 21.49.127, TikTok 47.4.3, Chrome 158.0.8127.107  
Network: Wi-Fi; a third-party VPN (VLESS/Hysteria2) was active.
No root, no unlocked bootloader.

Scenarios 1–12 were verified on 1.0.0. The 1.1 message switch and the 1.2
FULL OPTIMIZER switch were verified additionally on the same physical device
(2026-12-14).

## Automated checks

```text
./gradlew :app:testDebugUnitTest   BUILD SUCCESSFUL
./gradlew :app:lintDebug          BUILD SUCCESSFUL (0 errors)
./gradlew :app:assembleRelease    BUILD SUCCESSFUL
```

`BlockRulesTest` covers:

- TikTok domains/subdomains and lookalikes (`tiktok.com.evil.example` is not blocked);
- `vt.tiktok.com`, `m.tiktok.com`, CDN/API subdomains;
- Shorts paths, mobile hosts and query strings;
- false positives: normal `watch?v=`, search results, `@channel/shorts`, `shortshelf`;
- normal YouTube remains unblocked.

## Scenario results

### 1. Enable / disable

- Fresh install, protection disabled, indicators "Доступен" / "Доступны".
- Tapping the button shows the explanation and then the partial/full state depending
  on accessibility permission.
- Disabling via the in-app confirmation stopped all blocking; TikTok opened normally.
- Re-enabling restored blocking without a VPN dialog.
- State is in `SharedPreferences`; it survived a reboot.

### 2. Official TikTok app

Launch command:

```bash
adb shell monkey -p com.zhiliaoapp.musically \
  -c android.intent.category.LAUNCHER 1
```

Observed log:

```text
I ProtectionA11y: TikTok block triggered by app package
```

Top activity after two seconds was the launcher, and the full-screen overlay
"TikTok ограничен" was displayed. This is intentional: the service sends HOME
first so TikTok cannot continue playing in the background.

### 3. TikTok website in Chrome

```bash
adb shell am start -a android.intent.action.VIEW \
  -d 'https://www.tiktok.com' -p com.android.chrome
```

Observed log:

```text
I ProtectionA11y: TikTok block triggered by browser
```

The browser was sent to the background and the same overlay appeared.

### 4. YouTube Shorts direct link (app)

```bash
adb shell am force-stop com.google.android.youtube
adb shell am start -a android.intent.action.VIEW \
  -d 'https://www.youtube.com/shorts/<VIDEO_ID>'
```

Observed log:

```text
I ProtectionA11y: Shorts detected: fullscreen recycler next=false play=false controls=false
I ProtectionA11y: Redirecting from YouTube Shorts
I ProtectionA11y: YouTube home task opened
```

After four seconds the top activity was
`com.google.android.youtube/.app.honeycomb.Shell$HomeActivity` (normal home),
not the Shorts player and not a picture-in-picture window.

### 5. Shorts tab inside the YouTube app

After opening YouTube home, ADB tapped the Shorts tab. Observed log:

```text
I ProtectionA11y: Shorts detected: fullscreen recycler next=false play=false controls=false
I ProtectionA11y: Redirecting from YouTube Shorts
I ProtectionA11y: YouTube home task opened
```

The app returned to the normal home feed. The home-feed Shorts shelf does not
trigger false positives: it is a small horizontal recycler and was visible
throughout the test without redirect loops.

### 6. Shorts in Chrome

```bash
adb shell am start -a android.intent.action.VIEW \
  -d 'https://m.youtube.com/shorts/<VIDEO_ID>' -p com.android.chrome
```

Observed log:

```text
I ProtectionA11y: Redirecting browser Shorts: m.youtube.com/shorts/<VIDEO_ID>
```

The address bar then contained `m.youtube.com` (normal YouTube home), and the
bottom navigation showed the regular YouTube mobile site rather than the
Shorts player.

### 7. Normal YouTube video

Opened `https://m.youtube.com/watch?v=dQw4w9WgXcQ` in Chrome. The address bar
remained on `/watch?v=...`; no redirect log appeared. The native YouTube player
was also tested with a normal video and continued to work.

### 8. YouTube search

Opened `https://www.youtube.com/results?search_query=android` in the native
app. Results rendered normally and no Shorts player was detected.

### 9. Reboot

Rebooted with protection enabled and accessibility granted.

After boot:

```text
settings get secure enabled_accessibility_services
com.stopscrolling/com.stopscrolling.service.ProtectionAccessibilityService
```

`dumpsys accessibility` confirmed the service was bound. The app showed
"Защита включена". Launching TikTok produced the blocking overlay. No boot
receiver is needed: Android re-binds an enabled accessibility service, and the
preference survives in local storage.

Note: the third-party VPN does not auto-connect after reboot; it was reconnected
manually for the YouTube tests. Stop Scrolling itself has no VPN and never
touches that connection.

### 10. Background / long-running behaviour

- Work is event-driven with a 700 ms throttle; there is no polling loop,
  `while(true)`, foreground service, alarm or network socket.
- After pressing Home and waiting 20 seconds:
  - `dumpsys cpuinfo`: `0% user + 0% kernel` for `com.stopscrolling`;
  - `dumpsys meminfo`: **44,311 KB PSS**, 151,184 KB RSS;
  - no app-specific wake lock was present in `dumpsys batterystats`.
- During the session the app did not hold the VPN slot and did not add a
  notification.

A direct process-kill recovery test could not be performed on the release build
because the app is non-debuggable and `adb shell` cannot signal its UID without
root. The reboot test exercises the same system re-bind path. A debug build can
be used for a `kill -9` test if needed.

### 11. Battery / resources

No network permission, no VPN service, no foreground service and no continuous
animation. The only always-present component is the system-bound accessibility
service. Idle CPU measured at 0% and idle PSS at ~44 MB on the test device.
Actual battery impact will vary by OEM and usage but should be far below a
VPN-based implementation.

### 13. Silent block setting (1.1)

The new `show_block_message` preference defaults to `true`. The service reads it
at block time:

- TikTok: `leaveAppAndShowBlock()` performs Back + Home; the overlay is created
  only when the preference is `true`.
- YouTube Shorts: the redirect still opens the normal YouTube home; the toast is
  skipped when the preference is `false`.
- Browser Shorts: same toast policy.
- Changing the switch while an overlay is visible dismisses the overlay through
  the service preference listener.

The 1.1 message switch was verified on the device: with it off, opening YouTube
with FULL OPTIMIZER enabled returned to the launcher without any overlay or
toast. The normal message path still works when it is enabled.

### 14. FULL OPTIMIZER (1.2)

- Enabled the vertical switch next to the main button.
- Launching the YouTube app returned to the launcher with the "FULL OPTIMIZER"
  overlay.
- Opening a normal YouTube watch URL in Chrome returned to the launcher with the
  same overlay.
- Swiping right from the home screen to Google Discover returned to the normal
  home and showed the overlay. The accessibility tree contained
  `com.google.android.googlequicksearchbox:id/googleapp_discover_recycler_view`.
- Turning FULL OPTIMIZER off: YouTube opened normally, a direct Shorts link was
  still redirected to the normal YouTube home, and Google Discover opened
  normally.
- Turning the main protection off resets FULL OPTIMIZER to off; it does not
  unexpectedly reactivate YouTube blocking next time.

## Screenshots

- `screenshots/main-dark.png`
- `screenshots/main-light.png`
- `screenshots/full-optimizer.png`
- `screenshots/settings.png`
- `screenshots/partial-access.png`

## Not verified

- Every Android OEM and every browser version.
- A browser that hides its address bar completely.
- Future YouTube versions with different internal view IDs (fallback IDs are
  implemented, but no version can be guaranteed).
- Google Play policy review for the accessibility service.

These are documented in the app and in the README.
