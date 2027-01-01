<div align="center">

# webThings

**by abrendan**

An Android home launcher inspired by the Palm Pre and webOS:<br>
cards you can flick away, a glassy dock, and icons with some depth to them.

Android 8.0+ · Native Kotlin · No account, ads or internet permission

<img src="docs/screenshots/home.png" width="260" alt="Home screen with the Pebbles wallpaper and dock">
<img src="docs/screenshots/cards-stacked.png" width="260" alt="Stacked cards with the Just type search bar">
<img src="docs/screenshots/launcher.png" width="260" alt="App launcher grid">

</div>

---

## Cards

Your recent apps sit on the home screen as cards. Swipe sideways to move between them, tap one to open it, and flick it up to get rid of it. Double-tap empty wallpaper to see an overview of them all.

<table>
<tr>
<td align="center"><img src="docs/screenshots/cards.png" width="300" alt="Classic card view"><br><b>Classic</b></td>
<td align="center"><img src="docs/screenshots/cards-stacked.png" width="300" alt="Stacked card view"><br><b>Stacked</b>, with quick search</td>
</tr>
</table>

In Normal mode a card shows the app's icon. With root access, cards show Android's still previews of your running tasks.

## Home screen

Prefer shortcuts instead of cards? In Normal mode, tap **Settings → Home screen** to switch to **App grid**. Pick **Choose home apps** to select your shortcuts, or hold an app in the launcher and release to add it to Home. **Grid columns** adjusts the spacing. Swipe sideways for more pages.

Hold and drag an icon to move it to any grid cell, leaving gaps if you like. Drop it on another icon to swap them, drag to the screen edge for another page, or drag to the top to remove it from Home. Switching to Root or Root+ brings cards back without erasing the grid.

<div align="center">
<img src="docs/screenshots/grid.png" width="300" alt="App grid on the home screen">
</div>

webThings draws its own webOS-style status bar. Swipe down once from the top for Android’s notification shade. If you prefer Android’s status bar, switch under **Settings → Status bar**.

## Launcher and dock

- **Swipe up** on the dock or wallpaper, or tap the arrow, to open your apps.
- **Filter apps** with All, Downloaded or System. Tap the magnifying glass to search that group, or the gear for launcher settings. Closing the drawer resets the group to All.
- **Scroll** through your apps in one continuous list. Swipe down from the top to close it, or switch to pages under **Settings → App list**.
- **Drag an app** onto the dock to pin it. Drag dock icons to swap them.
- **Hold a dock icon** and release to remove it. You can restore the default dock in Settings.
- **Hold an app** and release to change its icon.
- **Just type** on a physical keyboard to search, then press Enter to open the first match.

<table>
<tr>
<td align="center"><img src="docs/screenshots/launcher.png" width="300" alt="App launcher"><br><b>App launcher</b></td>
<td align="center"><img src="docs/screenshots/menu.png" width="300" alt="Drop-down menu"><br><b>Drop-down menu</b></td>
</tr>
</table>

## Make it yours

<table>
<tr>
<td align="center"><img src="docs/screenshots/wallpapers.png" width="260" alt="Wallpaper chooser"><br><b>Wallpapers</b></td>
<td align="center"><img src="docs/screenshots/icons.png" width="260" alt="Icon style chooser"><br><b>Icon styles</b></td>
<td align="center"><img src="docs/screenshots/settings.png" width="260" alt="Settings page"><br><b>Settings</b></td>
</tr>
</table>

- **Wallpapers:** Pebbles, Flowers, Prism or your own photo. A new wallpaper can also be set on the lock screen, where your device allows it.
- **Icons:** the original Glassworks style, your apps' default icons, or an installed ADW, Nova, Apex, GO or LauncherPro icon pack.
- **Single apps:** choose a Glassworks illustration or import an image.
- **Backups:** export your settings to a ZIP and import them again.

A backup holds your dock, custom icons, wallpaper and preferences, so keep it private. It does not include history, previews or permissions. Install third-party icon packs separately.

## Phones, tablets and foldables

webThings is designed with square keyboard phones such as the Zinwa Q25 in mind, and adapts to other shapes. On a tablet or an unfolded phone with at least 600 dp on both sides, the TouchPad-inspired layout adds a centered search field, a wider card view, a six-icon dock and a denser launcher. The blue Prism wallpaper appears by default on large screens unless you’ve chosen another wallpaper. Fold back to the cover display for the compact layout.

<div align="center">
<img src="docs/screenshots/tablet-cards.png" width="390" alt="Tablet layout with cards">
<img src="docs/screenshots/tablet-launcher.png" width="390" alt="Tablet app launcher">
<br>
<img src="docs/screenshots/tall-home.png" width="230" alt="Home screen on a tall phone">
<img src="docs/screenshots/tall-launcher.png" width="230" alt="App launcher on a tall phone">
</div>

## Modes

Choose one under **webThings → Settings → Launcher mode**.

| Mode | What you get | What you need |
|---|---|---|
| **Normal** | Cards for apps opened through webThings. Flicking one away does not close the app. | Nothing |
| **Root** | Cards for your recent Android tasks, with previews, grouping and reordering. Flicking one away removes the task. | Rooted Android 12+ |
| **Root+** | Root mode, plus a gesture handle that works inside other apps: pull up for cards, flick sideways to switch, or hold for the Wave Launcher. | Rooted Android 12+, “Display over other apps” and the Full edition |

<div align="center">
<img src="docs/screenshots/modes.png" width="300" alt="Launcher modes">
</div>

Only give root access to builds you trust, and save your work before flicking away a task. Protected apps show an icon instead of a preview.

### Wave Launcher · Root+ only

Hold the handle near the bottom of the screen while using another app. When the dock appears, slide your finger across the wave and lift to open the highlighted app. Slide back down to cancel.

<div align="center">
<img src="docs/screenshots/wave.png" width="340" alt="Root+ Wave Launcher with the selected dock shortcut raised above the others">
</div>

### Root+ system gestures (experimental)

The Full edition can optionally hook into Android's own swipe-up gesture through [LSPosed](https://github.com/LSPosed/LSPosed) (API 101 or newer). It's tested on Android 14 on the Zinwa Q25 and on Android 17 on the Zinwa P26. Other system launchers may not work. The Root+ handle works without it.

1. Set webThings as your Home app, start Root+ and check that navigation works.
2. In LSPosed, enable webThings for **`com.android.launcher3` only**, then reboot.
3. Open **Root+ setup → LSPosed integration** and tap **Connect module**.

If navigation misbehaves, switch to Normal or Root, or disable webThings in LSPosed and reboot. Know how to use your root manager's recovery options before trying this.

## Install

Get the latest version from the [Releases page](https://github.com/abrendan/webThings/releases).

| File | Edition | Modes |
|---|---|---|
| `webThings-release-full.apk` | FOSS Full Edition | Normal, Root, Root+ |
| `webThings-release-lite.apk` | FOSS Lite Edition | Normal, Root |

Then open webThings and choose **webThings → Settings → Default home app**. To switch back, pick your old launcher in Android's Home app settings.

Settings shows which edition you have.

## Build from source

With JDK 17 and Android SDK 36:

```sh
bash gradlew :app:assembleFullDebug
```

Use `assembleLiteDebug` or `assemblePlayDebug` for the other editions.

## License

Copyright © 2026 abrendan. webThings is free software under the [GNU General Public License v3.0](LICENSE). It comes with no warranty.

---

<sub>Screenshots were taken on an Android 14 emulator. The Root+ Wave Launcher is shown over the Flowers wallpaper; the other screenshots show Normal mode. Original wallpaper and icon artwork. Inspired by webOS; not affiliated with or endorsed by Palm or HP.</sub>
