# Changelog

All notable changes to **Cat S22 Front-Screen Menu** are documented in this file.

## [v4.9.3] — Custom Animated Cover Wallpapers (JPG/GIF/WebM/MP4) & ALT MIVE 2 Volume-Broadcast Controls
- **Custom Theme Backgrounds (`CoverWallpaper` — JPG / PNG / WebP / GIF / WebM / MP4):** Replace the background behind any of the 9 themes (including replacing the Manhattan skyline in Escape '97 while keeping the full USPF-97 HUD!) on both the idle clock and notifications, with 1-click **Reset to Default**.
- **Full Live Wallpaper Studio (Sticky Home Preview):** Pinned the live cover preview to the top of the `HOME` tab so every tweak updates in real time:
  - **Background Opacity (`0–100%`)**, **Theme Color Filter (`0–100%`)**, and **Clock & HUD Backdrop (`0–100%`)** sliders.
  - **Position & Size (`Width`, `Height`, `Offset X`, `Offset Y` + Center reset)** preserving original aspect ratio.
  - **Animation Controls** *(shown automatically for GIF / WebM / MP4)*: **Loop vs Ping-Pong**, **2–24 FPS** speed slider, and **Smooth Crossfade vs Crisp Pixel Step**.
- **Experimental Volume-Broadcast Control Fallback (`CoverVolumeFallback` — for ALT MIVE Style Folder 2 & locked-key ROMs):** Opt-in toggle under **DEVICE → Buttons** that listens to system volume broadcasts when the flip is closed (`1× Vol±` = scroll, `2× Vol+` = OK/Shutter, `2× Vol−` = Menu/Back). Smart music-friendly: while music is playing on the idle clock, normal `Vol+`/`Vol−` still adjusts music volume, and a quick `Vol+ → Vol−` combo opens Menu control!
- **Automatic Log Cleanup on Upgrade:** `CoverLogger` now resets old diagnostic logs automatically when updating to a new version so exported `.txt` reports stay small and clean.

## [v4.9.2] — Standalone Fullscreen Cover Activity, Telstra T-Flip 5G Profile & Complete Per-App `.lang` Localization
- **Standalone Fullscreen `CoverScreenActivity` (No-Overlay Mode + ADB `--display` Support):** Launch the full interactive cover UI as a regular Android Activity — directly from the Home tab (**On This Screen** for testing/preview, or **On Cover Disp** to push it straight to the external display via `ActivityOptions.setLaunchDisplayId()` without needing ADB!), via `adb shell am start --display 1 -n com.cats22.covernotifier/.CoverScreenActivity`, or automatically as a **Tier 5 fallback** if a ROM blocks all overlay tiers. Supports both hardware buttons and touch zones (top/bottom = scroll, center = OK, hold center = Menu).
- **Telstra T-Flip 5G (ZTE Z2338T) Device Profile:** Added built-in `128×160` 2-Button profile with auto-detection for `Z2338T` / `T-Flip` / `Telstra`.
- **100% EN / PL Per-App `.lang` Localization (`Lang.java` + 7 `assets/lang_*.lang` files):** Split all user-facing text into per-module bilingual `.lang` files (`lang_main`, `lang_menu`, `lang_gps`, `lang_camera`, `lang_weather`, `lang_alarm`, `lang_tools`) and eliminated every remaining mixed-language leak (including the Escape '97 ringer pill, Weather refresh screen, Media Remote, Map Browser, OSM downloader, and MainActivity dialogs).
- **About & GitHub Card:** Added an **About** card on the Home tab with direct links to the GitHub repository and issue templates.

## [v4.9.1] — Android 12–17 / ALT MIVE 2 Display Fix, Android 8.0+ Support & Stability Hardening
- **Android 12–17 / ALT MIVE Style Folder 2 Cover Overlay Fix (`CoverWindowHost`):** Fixed `IllegalArgumentException: Window type mismatch (2037 vs 2038)` on Android 14+ by introducing `DirectOverlayHost` using `createWindowContext(display, TYPE_APPLICATION_OVERLAY)` + `WindowManager.addView()` directly (verified live on Android 14 `284×240` secondary display!).
- **Eliminated 60 FPS Binder IPC Stalls / ANRs:** Throttled battery/alarm/ringer system polls to 2-second intervals during high-FPS cover games (`Sand 360°`, `Escape '97`, `Maze '97`, `Tetris '97`) and cached preview icons in `MainActivity` to prevent "app busy / not responding" on low-RAM Android Go phones.
- **Selfie 5MP Black Screen & Camera Rotation:** Fixed solid black background covering the live `TextureView` in `Selfie 5MP`, added camera session race protection on rapid open/close, and added a **Selfie Camera Rotation (`AUTO / 90° / 180° / 270° / 0°`)** option in **DEVICE → Screen**.
- **Android 8.0 Oreo+ (`minSdkVersion 26`) Support:** Lowered minimum SDK from Android 10 (API 29) to Android 8.0 (API 26) and guarded API 28–34+ calls across `GPS '97`, `TelecomManager.endCall()`, `MediaStore` (Selfie & Voice Recorder), `CoverCameraService`, `CoverLogger`, `PendingIntent`, and `registerReceiver`.
- **Android Go Overlay Tip & ALT MIVE 2 Profile Update:** Updated `ALT MIVE Style Folder 2` default resolution to `284×240` and added a helpful 1-line ADB tip when tapping `OVR: OFF` on Android Go devices.

## [v4.9] — Multi-Device Keypad Flip Support, 4-Tab Companion UI, 2-Button Mode & Cover Update Check
- **Redesigned 4-Tab Companion App (`HOME` · `DEVICE` · `GPS` · `APPS`):** Compact, single-screen tabbed layout tailored for 2.8" flip phone screens with a sticky top bar (`CAT S22 MENU`, 1-click `EN/PL`, `● ON/OFF`), 2-column button grids, and 3 tappable permission pills (`OVR` / `NOTIF` / `KEYS`).
- **Multi-Device Keypad Flip Phone Support (17 Models + Generic):** Added visual phone picker with real bundled product photos and bilingual (`EN`/`PL`) setup tips for Cat S22 Flip *(natively tested)* plus 16 additional Android keypad flip phones *(untested — community feedback & logs welcome!)*.
- **2-Button Control Mode (`Vol+` / `Vol−` only) & Live Hardware Button Remapping:** Phones without a 3rd PTT/side key automatically default to 2-Button Mode (`Short Vol±` = scroll/wake, `Long Vol+` = OK/Action/Answer, `Vol+ & Vol−` together = Menu/Back, `Long Vol−` = instant screen off), plus interactive live key capture in **DEVICE → Buttons**.
- **Multi-Android (Android 8–17 / GSI) Display Detection & Viewport Controls:** 4-source display discovery (`PRESENTATION`, `DEFAULT`, `ALL_INCLUDING_DISABLED`, `BUILTIN`), 3-tier `Presentation` attachment chain, manual `Target Display ID` picker, custom resolution (`W×H` + presets), `1:1` Square vs `Stretch Fill`, and `0°/90°/180°/270°` rotation — reflected live on both the cover screen and main-app preview.
- **Inline Cover `UPDATE` Button & Consent-First Installer:** Added an inline `UPDATE` row directly below `GPS '97` in the root cover menu — glows bright yellow when a new GitHub Release is available (`UPDATE IN MAIN APP`) and posts a clickable Android notification; installation is strictly manual from the main app after reviewing the Changelog and explicit consent (`Agree & Install`).
- **Manual-Only Offline Maps (Opt-in Auto-Refresh):** Offline maps are 100% manual by default, with an optional `Auto-update offline maps (>30 days)` checkbox in the `GPS` tab.
- **Built-In Diagnostic & Crash Logger (`CoverLogger`):** Captures uncaught exceptions, display driver details, and key events with 1-click export to `Downloads/CatS22Menu_Log_*.txt` + Share/Copy for GitHub bug reports.
- **GPS Fix Acquisition Refinement:** Forces an immediate fresh GNSS/fused fix (`getCurrentLocation`), rejects coarse network jumps, and cleanly hides the `◎ ACQUIRING GPS...` / `◎ WEAK GPS` banner once locked (`<= 80 m`).

## [v4.8] — In-App Updater & Changelog
- **In-App GitHub Updater (`CoverUpdater`):** Automatically checks GitHub Releases (at most once every 6 hours) when opening the companion app, plus a manual **Updates & Changelog** button in Settings.
- **Update Notification & Changelog Viewer:** Posts a single non-nagging Android notification when a newer version is released; tapping it opens an in-app scrollable **Changelog** dialog with 1-click **Download & Install APK** via Android's `DownloadManager`.
- Added `CHANGELOG.md` to the repository.

## [v4.7.8] — Companion Settings UI Overhaul & Language Toggle
- **Redesigned Main Companion App (`MainActivity`):** Clean 4-card Escape '97 dark CRT layout (Cover Preview & Core Controls, Options & KeyMapper Mode, GPS '97 / Weather / Alarms, and Notification Apps).
- **1-Click Language Switch (`LANG: EN / PL`):** Added a top-bar language toggle right inside the main app with full English & Polish localization across all buttons and labels.

## [v4.7.7] — Android 12–17 (GSI / Custom ROM) Support
- Uses `createDisplayContext(cover).createWindowContext(TYPE_APPLICATION_OVERLAY, null)` on API 31+ along with `FLAG_TURN_SCREEN_ON` so the cover overlay attaches cleanly on newer Android GSIs without `BadTokenException`.

## [v4.7.6] — Display-Only Mode (KeyMapper Friendly)
- Added **"Display-only mode (disable side buttons/menus for KeyMapper)"** in main app settings so users with custom KeyMapper button remaps can use the custom cover screen and notifications with zero button interference.

## [v4.7.5] — GPS Fix Acquisition Banner
- Added a pulsing `◎ ACQUIRING GPS...` / `◎ USTALAM POZYCJĘ...` banner (with live satellite count `SAT x/y`) on `GPS '97` until the first fresh, accurate GNSS/fused fix arrives.

## [v4.7.4] — Offline A\* Walking Router Fix
- Added fast spatial-grid proximity stitching (`~6 m`) in `OfflineRouter` to weld nearby sidewalks, footpaths, crosswalks, and T-junctions across separate OSM ways, eliminating weird detours from disconnected pedestrian islands.
- Fixed A\* edge weights to be strictly admissible (`>= 1.0f`) for guaranteed optimal shortest walking routes.

## [v4.7.3] — GPS '97 Vector Road Rendering Fix & Smart Defaults
- Stopped background building polygons from exhausting the per-frame time budget and starving residential roads/footpaths in dense cities.
- Added off-screen segment culling in batched road drawing and improved visual contrast between background buildings and phosphor streets.
- Smart first-launch defaults: auto-selects English on non-Polish phones, `Escape '97 NY` theme, and All-Apps notifications enabled out of the box.

## [v4.7.2] — 1-Click Sound Mode Toggle in Root Menu
- Added a dedicated `SOUND` / `DŹWIĘK` quick-toggle directly under Notifications in the root menu — 1 press of Yellow cycles `RING → VIBRATE → SILENT` with a dynamic pixel speaker icon and color.

## [v4.7.1] — Animated Charging Battery & PC Cover Viewer
- Added retro sweeping charging fill bars and a pulsing pixel lightning bolt (`⚡`) inside the top-bar battery icon when plugged in (zero drain when screen is off).
- Added zero-dependency `tools/cover_viewer.py` (`cover_viewer.bat`) live 128×128 cover display viewer & screenshot grabber for Windows/PC.

## [v4.7] — Hands-Free Closed-Lid Speakerphone Call HUD
- Added Escape '97 CRT incoming & active call HUD (`MODE_CALL`) with Caller ID (Contacts + Dialer notification).
- 1-press **Yellow** answers directly onto **Speakerphone** without opening the flip lid (`Vol+` silence, `Vol−` decline; during call: live `MM:SS` timer, speaker toggle, mic mute, hang up).

## [v4.6.2] — Public Release Foundation
- Renamed app to **Cat S22 Front-Screen Menu** with counted subfolders (`GAMES [3]`, `TOOLS [4]`, `MEDIA [3]`), 9 retro themes, full `EN / PL` cover localization, offline vector `GPS '97`, `Tetris '97`, `Escape '97`, `Maze '97`, native Google Clock alarm sync, Kitchen Timer, Weather, Walk + Barometer, Selfie 5MP, Voice Recorder, and Sand 360°.
