# webThings by abrendan

Native Kotlin home launcher for Android 8.0+ (`com.abrendan.webthings`). Built with standard Android views and Gradle. No Expo, JavaScript, account, server, or internet access required. Network status is read locally for the top bar.

## GitHub Actions

Main builds run tests and verify four signed outputs. The installed edition appears at the top of Settings.

- `webThings-release-full.apk` — FOSS Full Edition: Normal, Root, optional Root+ with integrated LSPosed support for Android 14 and 17.
- `webThings-release-lite.apk` — FOSS Lite Edition: Normal and Root.
- `webThings-play.aab` — Play Store Edition: Normal and Root; upload bundle, not an installable APK.
- `webThings-debug.apk` — FOSS Full Edition with debugging and a separate signing identity.

 Download them from the private GitHub prerelease. Only switch between signing identities after selecting a different home app and noting your settings: uninstalling clears preferences. Play App Signing may use a different distribution certificate.

For recovery, restore the two base64-encoded PKCS12 files as Actions secrets `WEBTHINGS_RELEASE_P12` and `WEBTHINGS_DEBUG_P12` and the shared keystore password as `WEBTHINGS_STORE_PASSWORD`. Both aliases are `webthings`. Never commit the files or passwords. For a local debug build use JDK 17, Android SDK 36 and build tools 35.0.0: `bash gradlew :app:assembleFullDebug :app:testFullDebugUnitTest`.

## Use

Open webThings, tap **webThings → Settings → Default home app**, and select webThings. To switch back, choose the previous launcher in Android Settings → Apps → Default apps → Home app.

- **webThings → Settings → Icon style** shows previews for Glassworks, default app icons and installed packs advertising ADW, Nova, Apex, GO or LauncherPro support. Packs must supply an appfilter.xml resource or asset. Unmapped apps use their original icon. Glassworks uses handcrafted illustrations for common utilities and a glass bezel around other installed icons. The launcher arrow is a control, not an app.
- Tap the arrow or swipe up from anywhere on the dock or wallpaper to browse apps. Swipe sideways for pages. Choose Find apps in the top-left menu to search.
- Long-press an app and release → **Change icon** to pick a Glassworks illustration, import an image, or restore the original. **Use launcher style** removes the override.
- Hold an app, then drag it to a dock slot to replace its shortcut. Hold and release for the slot menu or app info. Drag between dock slots to swap them. Hold and release a dock shortcut to delete it without uninstalling the app. Settings → Reset dock restores the four defaults.
- In normal mode, recent cards are local shortcuts to apps opened through webThings, not live Android task screenshots. Flick up to remove a card. This does not terminate the underlying app.
- Open **Settings → Wallpaper** to preview Pebbles, Flowers or a photo from Android’s file picker. Home only changes webThings. Home and lock also requests Android’s lock wallpaper; device policies may block the lock change. One custom photo is stored in private app storage.
- **Settings → Physical keyboard → Type to search** is enabled by default. Type a printable character on the home screen to filter apps and press Enter to launch the first match. No global keyboard listener is installed.

Design references: the supplied Palm Pre photos and [Ars Technica’s webOS review](https://arstechnica.com/gadgets/2009/06/ars-palm-pre-review). Original wallpaper and launcher artwork. Not affiliated with Palm.

## Modes · 1.5.0

Open **webThings → Settings → Launcher mode**. Normal uses local shortcuts. Root requires an already-rooted Android 12+ device. Approve the prompt in your superuser manager. Only grant access to builds you trust. Return to Normal to stop using root, and revoke permission separately in the manager if desired.

In Full only, Root+ adds a configurable gesture area above Android’s reserved bottom gestures. The overlay needs no module or reboot. In **Root+ setup**, request root, open Android’s Display over other apps list, select webThings and allow it, then come back and start Root+. Enable notifications for a stop button. The handle is hidden on Home, on the lock screen and where Android disallows overlays. Stop it via the notification or switch modes. On Android 14+ the user-started handle runs as a special-use foreground service. Lite and Play exclude the service and its permissions.

Pull the silver handle up for cards at any distance, or retreat to cancel. Only the Home dock swipe and the explicit launcher arrow open the drawer. To open Wave without a swipe, hold still for 270 ms, then slide up onto a dock icon and release. You can also pause partway through a pull. **Navigation hint** hides only the silver bar. **Raise gesture area** lifts the touch zone another 24 dp. Flick left to return to the previous Android task or right to cycle to the oldest. Customize these shortcuts in **Gestures**. With the handle alone, the original system navigation bar and Recents implementation are not changed. A deliberate pull requests a still Recents frame of the current task. Frames may not arrive before short gestures end. The overlay uses still previews. In Root and Root+, supported Android Home gestures can also use the native Quickstep v1 contract to target the actual card bounds. Android owns the animated window and decides whether to honor the request. No firmware modification is needed.

Pull the center card down to open it. Hold a Root card to reorder or group tasks. Hold a group to pick its front card or separate it. A group swipe asks for confirmation before removing all its tasks. Positions and groups last for the launcher session. Disable **Card groups** to show every task individually.

The launcher requests up to 24 standard Android Recents tasks from the current profile on return to Home. This includes resumable tasks even if Android reclaimed their process. Tap a card to resume its exact task, or flick it upward to remove it like Android Recents. Save work before dismissing; this is not a force-stop. Swiping up from the dock opens the drawer in either mode.

Previews are Android’s cached snapshots, not a live screen recording. They stay in memory, and webThings blocks screenshots of its window during Root mode. Missing or protected previews use icons. Some OEMs restrict task management independently of superuser approval. If task listing fails, the launcher returns to normal mode. The Android build tests check gesture routing and task filtering, not actual root privileges or visual behavior on a device.

## Integrated Root+ · Full only, experimental

Normal and Root do not require any module. The regular APK works on stock firmware. **Android 14 targets the Zinwa Q25; Android 17 targets the Zinwa P26. Physical validation of the integrated module is pending.** Their OEM launcher builds may differ, including obfuscated or renamed classes. The emulator tests cover the launcher and the overlay, not an active LSPosed installation.

1. Make webThings the default Home app and start Root+. Check that regular navigation works first.
2. With an existing [LSPosed](https://github.com/LSPosed/LSPosed) installation supporting modern API 101, disable and remove any legacy standalone webThings companion. No new companion APK is needed.
3. Enable webThings itself only for the preinstalled `com.android.launcher3` app. Restart the phone. In **Root+ setup → LSPosed integration**, tap **Connect module**. Full selects the Android version automatically. Installed does not mean connected. Check the list of independently detected features: **Bottom swipe** redirects the gesture directly. The backup route returns from a focused Launcher3 Overview to webThings if needed. **Last Home route** distinguishes actual use from capability detection. A brief system transition may remain. **Direct pull** hands off vertical movement after Quickstep recognizes the swipe. A short pause low opens Wave; swipe through and release for cards. Horizontal quick switching stays with Android. Choose **Use system motion** to revert. If the build is unsupported use the regular handle.
4. On matching Quickstep builds this changes the animated task's destination and fade, selects the Home card deck instead of the stock Overview gesture target, and handles Wave on a paused short system swipe. The OS still owns live transitions; idle cards are still images, not interactive app surfaces. Quick switching stays with Android. No SystemUI or framework scope is needed.
5. To return to stock gestures disconnect in settings, change modes or disable webThings in LSPosed and reboot. **Use Android Recents** keeps the animation change without replacing Overview. Keep access to your root manager's recovery options before testing.

## Settings backups

In Settings → Backup, **Export settings** saves a portable ZIP using Android’s file picker. Keep it private: it includes dock shortcuts, app-specific customizations, wallpaper and imported icon images. **Import settings** asks before replacing settings. Install any third-party icon pack separately. Reduced editions skip Full-only preferences. History, previews, root authorizations, mode activation and LSPosed consent are not transferred.

## Card navigation

Classic is the default. Tap **webThings → Settings → Card style** to switch to the angled Stacked layout with quick search. Double-tap empty wallpaper near the cards to see a scrollable overview. Tap a thumbnail to focus it, then tap the card to resume. Done or Back leaves the overview.

With Root mode active, **Settings → Multitasking** lists aggregate snapshot results. Refresh previews retries the Android Recents cache. Protected or unavailable images retain their icons. No previews are written to disk.
