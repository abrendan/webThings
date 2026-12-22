# webThings by abrendan

Native Kotlin home launcher for Android 8.0+ (`com.abrendan.webthings`). Built with standard Android views and Gradle. No Expo, JavaScript, account, server, or internet access required. Network status is read locally for the top bar.

## GitHub Actions

Push the extracted project contents to the repository root, including `.github/workflows/android.yml` and the Gradle wrapper. Open **Actions → Build webThings APK**. Pushes to main and manual runs on main build the APK and run layout tests. Go to **Releases**, open the newest private prerelease and install `webThings-debug.apk`. Debug builds use temporary signing keys: a build from another machine or runner may require uninstalling the previous build, which removes preferences. Switch back to your previous launcher first.

For a local build use JDK 17, Android SDK 35 and build tools 35.0.0: `bash gradlew :app:assembleDebug :app:testDebugUnitTest`.

## Use

Open webThings, tap **webThings → Default home app**, and select webThings. To switch back, choose the previous launcher in Android Settings → Apps → Default apps → Home app.

- **webThings → Icon style** switches between the original Glassworks collection and unmodified app icons. Glassworks uses handcrafted illustrations for common utilities and a glass bezel around other installed icons. The launcher arrow is a control, not an app.
- Tap the arrow or swipe up on the wallpaper to browse apps. Swipe sideways for pages. Choose Find apps in the top-left menu to search.
- Hold an app to pin it to one of four dock slots or see app info. Hold a dock shortcut to restore its default.
- Recent cards are local shortcuts to apps opened through webThings, not live Android task screenshots. Flick up to remove a card. This does not terminate the underlying app.
- Tap the top-left menu to switch between the pebbles and flowers wallpapers.

Design references: the supplied Palm Pre photos and [Ars Technica’s webOS review](https://arstechnica.com/gadgets/2009/06/ars-palm-pre-review). Original wallpaper and launcher artwork. Not affiliated with Palm.
