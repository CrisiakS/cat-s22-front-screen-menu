# Cat S22 Front-Screen Menu

> **Turn the tiny 128×128 external cover display of the Cat S22 Flip into a full-featured, 3-button retro CRT Mini-OS** — inspired by *Escape from New York (1981 / USPF-97)*, with offline vector GPS & A\* walking navigation, 3-button & accelerometer arcade games, native Google Clock alarm sync, kitchen timer, weather, 5MP cover selfie camera, voice recorder, and 9 switchable themes.

[![Device](https://img.shields.io/badge/Device-Cat%20S22%20Flip%20%2B%2017%20Keypad%20Flips-33FF66?style=for-the-badge&logo=android&logoColor=000)](APK/CatS22FrontScreenMenu-v4.9.3.apk)
[![Version](https://img.shields.io/badge/Release-v4.9.3-FF2A2A?style=for-the-badge)](APK/CatS22FrontScreenMenu-v4.9.3.apk)
[![Changelog](https://img.shields.io/badge/Changelog-View%20History-38BDF8?style=for-the-badge)](CHANGELOG.md)
[![Languages](https://img.shields.io/badge/Languages-EN%20%2F%20PL-FACC15?style=for-the-badge)](#-system-settings)
[![License](https://img.shields.io/badge/License-MIT-2CF2FF?style=for-the-badge)](LICENSE)

> [!TIP]
> **New in v4.9.3:** Added **Custom Cover Wallpapers** (`JPG / PNG / GIF / WebM / MP4`) directly behind all 9 themes (replacing the Manhattan skyline in Escape '97!) with **Loop / Ping-Pong**, **2–24 FPS**, **Smooth Crossfade vs Crisp Pixels**, **Opacity / Theme Color Filter / Clock Backdrop** sliders, **Width / Height / X / Y** framing & a **sticky live preview** on Home, plus an experimental **Volume-Broadcast Control Fallback** for **ALT MIVE Style Folder 2** (with smart music-friendly combo) and automatic log cleanup on update — see the full [Changelog](CHANGELOG.md).

> [!NOTE]
> **100% Vibecoded Personal Project:** This app was 100% vibecoded as a personal side project to cut down on screentime and make it possible to handle most everyday tasks on the Cat S22 Flip **without even opening the phone**. Feel free to download, use, or modify it if it's useful to you — shared as-is!

---

## Real Hardware Photos (Cat S22 Flip)

| <img src="docs/photos/photo_clock_desk.jpg" width="190" alt="Cat S22 Flip Escape '97 Clock on desk" /> | <img src="docs/photos/photo_clock_hand.jpg" width="190" alt="Cat S22 Flip Escape '97 Clock in hand" /> | <img src="docs/photos/photo_tetris_hand.jpg" width="190" alt="Playing Tetris '97 on cover screen" /> | <img src="docs/photos/photo_selfie_hand.jpg" width="190" alt="Live 5MP Cover Selfie viewfinder" /> |
| :---: | :---: | :---: | :---: |
| **USPF-97 Idle Clock** | **In Hand (CRT Glow)** | **Tetris '97 Live** | **5MP Cover Selfie** |

---

## Screenshots (Real Cat S22 Flip Captures)

| <img src="docs/screenshots/mockup_idle.png" width="150" alt="USPF-97 Idle Clock HUD with Charging Bolt" /> | <img src="docs/screenshots/mockup_menu.png" width="150" alt="USPF-97 Counted Folder Menu" /> | <img src="docs/screenshots/mockup_gps.png" width="150" alt="Offline Vector GPS '97 with A* Walking Route" /> | <img src="docs/screenshots/mockup_call.png" width="150" alt="Hands-Free Speakerphone Call HUD" /> | <img src="docs/screenshots/mockup_maze.png" width="150" alt="Maze '97 Tilt-Ball Labyrinth" /> |
| :---: | :---: | :---: | :---: | :---: |
| **Idle Clock + Charging** | **Folder Menu** | **Offline GPS '97 + A\*** | **Speakerphone Call** | **Tilt-Ball Maze '97** |

---

## Why This App?

By default, the **Cat S22 Flip**'s external 128×128 screen only shows a basic clock and truncated notification icons — and it has **no touchscreen**. **Cat S22 Front-Screen Menu** replaces that idle screen with a crisp, zero-bloat Mini-OS operated entirely with the phone's **3 physical side buttons** (`Vol+`, `Vol−`, and the side `Yellow PTT` key), plus built-in **accelerometer** and **barometer** sensors — with **zero background battery drain** when the cover screen is off.

---

## Menu Structure & Features

Everything is neatly organized into a clean root menu with a **1-click Sound/Vibrate/Silent toggle** right under Notifications and **counted subfolders** (available in **English** and **Polish**):

### 1. Notifications, Smart Idle HUD & Hands-Free Speakerphone Calls
- Wakes directly onto the custom cover screen on a single press of the `Yellow` key.
- Displays sender, app icon, message preview, exact battery % (with **animated charging bars & pixel lightning bolt `⚡`** when plugged in), live weather icon & temperature, and a conditional alarm bell icon (shown **only** when a system alarm is active).
- Scroll alerts with `Vol+` / `Vol−`, double-click `Yellow` to dismiss with a retro **pixel-dust disintegration animation** and subtle haptic feedback.
- **Hands-Free Incoming & Active Call HUD (Closed-Lid Speakerphone):** When someone calls while the flip is closed, the cover screen switches to a retro USPF-97 Caller ID screen showing the contact name & number. Press **Yellow** to answer **directly on speakerphone** without opening the lid (`Vol+` silences ringer, `Vol−` declines). During the call, see the live `MM:SS` timer and Speaker/Mic badges (`Vol+` toggles speaker, `Vol−` mutes mic, `Yellow` hangs up).

| <img src="docs/screenshots/notif_card.png" width="160" alt="Notification Card" /> | <img src="docs/screenshots/call_hud.png" width="160" alt="Incoming Speakerphone Call" /> | <img src="docs/screenshots/call_active.png" width="160" alt="Active Call HUD" /> |
| :---: | :---: | :---: |
| **Notification Card** | **Incoming Call (Speaker)** | **Active Call HUD** |

---

### 2. Offline Vector `GPS '97`
- **100% offline vector map engine** (`.c22map` binary format) showing roads, footpaths, parks, water, wireframe buildings, road shields, and street labels.
- **High-accuracy fused GNSS + Cellular positioning**, north-up orientation, tactical mini-compass, and optional **Snap-to-Road**.
- **Offline A\* walking router:** pick any target using the 3-button panning X/Y radar crosshair and get a glowing crimson walking route along real streets and footpaths.
- **On-device OSM downloader:** download a 5 km local walking map right from the cover screen (`2× Yellow → Vol+`), or download huge multi-sector regions in the companion main-screen app.

| <img src="docs/screenshots/gps_offline.png" width="160" alt="Offline Vector Map + A* Route" /> | <img src="docs/screenshots/gps_picker.png" width="160" alt="3-Button Radar Target Picker" /> | <img src="docs/screenshots/gps_telemetry.png" width="160" alt="GNSS Telemetry HUD" /> |
| :---: | :---: | :---: |
| **Offline Map + A\* Route** | **3-Button Target Picker** | **GNSS Telemetry** |

---

### 3. `GAMES [3]`
- **`TETRIS '97`:** Classic 3-button Tetris (`Vol+` left, `Vol−` right, `Yellow` rotate, short-hold `Yellow` = Hard Drop) with persistent high score.
- **`ESCAPE '97`:** Sideways rooftop platformer (rotate the closed phone 90° clockwise: `Vol−` left, `Vol+` right, `Yellow` instant Jump + Double Jump) with moving platforms, patrolling drones, laser spikes, and extraction helipads.
- **`MAZE '97`:** 6 handcrafted **accelerometer tilt-ball labyrinth levels** — tilt the phone to roll the steel ball past crimson trap holes to the target. Press `Yellow` anytime to calibrate your current angle as flat zero.

| <img src="docs/screenshots/tetris_game.png" width="160" alt="Tetris '97" /> | <img src="docs/screenshots/escape_game.png" width="160" alt="Escape '97 Rooftop Platformer" /> | <img src="docs/screenshots/maze_game.png" width="160" alt="Maze '97 Tilt-Ball Labyrinth" /> |
| :---: | :---: | :---: |
| **Tetris '97 (Hard Drop)** | **Escape '97 (Sideways)** | **Maze '97 (Tilt-Ball)** |

---

### 4. `TOOLS [4]`
- **`ALARM`:** 100% native integration with the built-in **Google Clock** (`AlarmManager.getNextAlarmClock()`, `ACTION_SET_ALARM`, `ACTION_DISMISS_ALARM`) — supports multiple alarms with zero overlap.
- **`TIMER`:** Kitchen countdown timer (`1–90 min`) with 7-segment display, progress bar, and rhythmic vibration alert when time runs out.
- **`WEATHER`:** Open-Meteo current conditions, wind, rain probability, local barometer reading, and 3-day forecast.
- **`WALK`:** Step counter, distance, elapsed time, calories, and live **ICP-10100 barometer** pressure & elevation delta.

| <img src="docs/screenshots/alarm_screen.png" width="150" alt="Native Google Clock Alarm Sync" /> | <img src="docs/screenshots/timer_clock.png" width="150" alt="Kitchen Timer '97" /> | <img src="docs/screenshots/weather_screen.png" width="150" alt="Open-Meteo Weather" /> | <img src="docs/screenshots/walk_screen.png" width="150" alt="Walk Pedometer & Barometer" /> |
| :---: | :---: | :---: | :---: |
| **Google Clock Alarm** | **Kitchen Timer** | **Open-Meteo Weather** | **Walk + Barometer** |

---

### 5. `MEDIA [3]`
- **`SELFIE 5MP`:** Live rear-camera optical viewfinder right on the 128×128 cover screen (`Vol+` 0s/3s timer, `Vol−` flash, `Yellow` snap).
- **`RECORDER`:** One-press `.m4a` voice note recorder with live 10-column LED VU meter.
- **`SAND 360°`:** Real-time 2D accelerometer sand particle physics with adjustable density and grain size.

| <img src="docs/screenshots/selfie_hud.png" width="160" alt="Selfie 5MP Cover HUD" /> | <img src="docs/screenshots/recorder_screen.png" width="160" alt="Voice Recorder with LED VU Meter" /> | <img src="docs/screenshots/sand_screen.png" width="160" alt="Sand 360° Accelerometer Physics" /> |
| :---: | :---: | :---: |
| **Selfie 5MP HUD** | **Voice Recorder (VU)** | **Sand 360° Physics** |

---

### 6. `SYSTEM` Settings
- **`THEME`:** Switch live between **9 retro themes** *(full gallery below!)*.
- **`LANG`:** Instant **`EN` / `PL`** language switch across all cover apps.
- **`ROAD SNAP`:** Toggle GPS Snap-to-Road.
- **`SCREEN`:** Cover display timeout (`6s / 10s / 15s / 30s`).
- **`INFO`:** Live battery % and temperature readout.

| <img src="docs/screenshots/system_screen.png" width="160" alt="System Settings" /> | <img src="docs/screenshots/menu_folders.png" width="160" alt="USPF-97 Folder Menu" /> |
| :---: | :---: |
| **System Settings** | **Counted Folder Menu** |

---

## 9 Switchable Retro Themes

Switch themes live right from **`SYSTEM → THEME`** on the cover screen:

| <img src="docs/screenshots/theme_escape97.png" width="160" alt="Escape '97 NY" /> | <img src="docs/screenshots/theme_nokia.png" width="160" alt="Nokia 3310 LCD" /> | <img src="docs/screenshots/theme_casio.png" width="160" alt="Casio F-91W LCD" /> |
| :---: | :---: | :---: |
| **Escape '97 NY** | **Nokia 3310 LCD** | **Casio F-91W LCD** |
| <img src="docs/screenshots/theme_mac84.png" width="160" alt="Mac OS 1984" /> | <img src="docs/screenshots/theme_nothing.png" width="160" alt="Nothing / TE" /> | <img src="docs/screenshots/theme_pager.png" width="160" alt="Pager Amber" /> |
| **Mac OS 1984** | **Nothing / TE** | **Pager Amber** |
| <img src="docs/screenshots/theme_playdate.png" width="160" alt="Playdate 1-Bit" /> | <img src="docs/screenshots/theme_leica.png" width="160" alt="Leica / Braun" /> | <img src="docs/screenshots/theme_keitai.png" width="160" alt="Keitai '04 VFD" /> |
| **Playdate 1-Bit** | **Leica / Braun** | **Keitai '04 VFD** |

---

## Custom Cover Wallpaper Editor (`JPG / PNG / GIF / WebM / MP4`)

<p align="center">
  <img src="docs/screenshots/wallpaper_editor.jpg" width="460" alt="Custom Cover Wallpaper Editor with sticky live preview and external display" />
</p>

Personalize any of the 9 themes right from the **`HOME`** tab with a **sticky live preview** pinned at the top of the screen:

- **Replaces Theme Background Only:** Your image, animated GIF, or short video clip (`MP4` / `WebM`) renders behind the active theme's clock, HUD, and notifications (for example, replacing the Manhattan skyline in **Escape '97** while keeping the full USPF-97 HUD!). Tap **Default** at any time to restore the original theme background.
- **Appearance Sliders (Live Preview):**
  - **Background Opacity (`0–100%`)** — dial in how bright or subtle your wallpaper looks.
  - **Theme Color Filter (`0–100%`)** — blend from original full colors (`0%`) to a full theme-matched retro tint (`100%`).
  - **Clock & HUD Backdrop (`0–100%`)** — add an adjustable translucent dark/LCD plate behind the clock and text for sharp readability over bright artwork.
- **Position & Size (`W / H / X / Y`):** Independently adjust **Width (`25–250%`)**, **Height (`25–250%`)**, **Offset X**, and **Offset Y** (preserving full original aspect ratio), plus 1-tap **Center & Reset**.
- **Animation Controls** *(automatically shown for GIF / WebM / MP4)*:
  - **Loop** (`0 → N → 0`) or **Ping-Pong** (`0 → N → 0` smooth reverse playback).
  - **Animation Speed (`2–24 FPS`)** slider.
  - **Smoothness:** **Blended Crossfade** vs **Crisp Pixel Step** (great for pixel-art GIFs).
  - *Tip: stick to lightweight, short clips (~3–4 s) to keep RAM usage tiny and battery life high.*

---

## Controls Cheat Sheet (3-Button & 2-Button Modes)

### 3-Button Mode (Cat S22 Flip, Sonim XP3plus, Kyocera DuraXV)

| Action | Button |
| :--- | :--- |
| Wake custom cover screen | Short press **Yellow / Action** |
| Open / Close Menu (or exit subfolder) | Hold **Yellow / Action** (`~420 ms`) |
| **Instant screen-off** (from any cover app) | Hold **Vol−** (`~460 ms`) |
| Scroll Menu / Notifications / Zoom GPS | **Vol+** / **Vol−** |
| Dismiss notification | **2× Short Yellow** |
| Incoming call: Answer on **Speakerphone** / Silence / Decline | **Yellow** / **Vol+** / **Vol−** |
| Active call: **End Call** / Toggle Speaker / Mute Mic | **Yellow** / **Vol+** / **Vol−** |

### 2-Button Mode (`Vol+` / `Vol−` Only — for Flip Phones Without a 3rd Side Key)

| Action | Button |
| :--- | :--- |
| Wake / Scroll Up & Down | Short press **Vol+** / **Vol−** |
| **OK / Action / Answer Call / Snap Selfie** | Hold **Vol+** (`~380 ms`) |
| **Open / Close Menu (Back)** | Press **Vol+ & Vol− together** |
| **Instant screen-off** | Hold **Vol−** (`~460 ms`) |

> [!TIP]
> You can switch between **AUTO / 3-Button / 2-Button**, remap any physical side key interactively, adjust display resolution / rotation / Target Display ID, and export a `.txt` diagnostic log from the **DEVICE** tab in the companion app.

---

## Device Compatibility & Feedback Wanted

> [!IMPORTANT]
> **Cat S22 Flip works natively and is fully tested on real hardware (Android 11 Go + Android 12–17 GSIs).**
> All other keypad flip phones listed below are **experimental / untested** — if you own one of them, please try it out and **open a [GitHub Issue](https://github.com/CrisiakS/cat-s22-front-screen-menu/issues)** with your feedback (and attach a `.txt` log exported from **DEVICE → Export Diagnostic Logs** if anything doesn't attach or needs tweaking!).

| Device | External Display | Default Controls | Status |
| :--- | :---: | :---: | :---: |
| **Cat S22 Flip** | `128×128` (1:1) | 3-Button (`Vol±` + PTT) | ✅ **Native / Tested** |
| **Sonim XP3plus** | `240×240` (1:1) | 3-Button | 🧪 Untested — feedback welcome |
| **Sonim XP3plus 5G** | `160×128` (1:1) | 3-Button | 🧪 Untested — feedback welcome |
| **Kyocera DuraXV Extreme / DuraXA** | `102×90` (Fill) | 3-Button | 🧪 Untested — feedback welcome |
| **TCL Flip 2 / Flip Pro** | `128×128` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Schok Classic** | `176×220` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Vortex V3 Flip** | `128×128` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **ALT MIVE Style Folder 2 (AT-M140)** | `240×284` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Aroot Folder A1 Pro** | `240×240` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **LG Classic Flip / Exalt LTE / Folder 2** | `128×128` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Orbic Journey V / L / Pro 4G** | `128×160` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **TTfone TT970 / TT280** | `128×160` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Kazuna eTalk** | `128×128` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Sunbeam F1 Pro / Horizon** | `128×128` (1:1) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Kyocera Digno Keitai 3/4 (902KC / KY-42C)** | `128×36` (Fill) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Sharp Aquos Keitai 2/3/4 (SH-02L / A205SH)** | `128×36` (Fill) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Fujitsu Arrows Keitai (F-03L / F-41C)** | `128×36` (Fill) | 2-Button (`Vol±`) | 🧪 Untested — feedback welcome |
| **Generic / Custom Keypad Flip** | Auto (`0×0`) | Configurable | 🧪 Experimental fallback |

---

## Download & Installation

### Option A — Ready-to-Install `.apk` (No PC Required)
1. Download the latest pre-built signed APK:
   - **[CatS22FrontScreenMenu-v4.9.3.apk (Direct Download from Releases)](https://github.com/CrisiakS/cat-s22-front-screen-menu/releases/latest/download/CatS22FrontScreenMenu-v4.9.3.apk)** *(or grab it directly from [`APK/CatS22FrontScreenMenu-v4.9.3.apk`](APK/CatS22FrontScreenMenu-v4.9.3.apk) · see full [CHANGELOG.md](CHANGELOG.md))*
2. Transfer it to your **Cat S22 Flip** (or download it in the phone's browser) and tap to install *(enable "Install unknown apps" if prompted)*.
3. Open **Settings** on the phone and enable:
   - **Display over other apps** → `Cat S22 Front-Screen Menu`
   - **Notification Access** → `Cat S22 Front-Screen Menu`
   - **Accessibility** → `Cat S22 Front-Screen Menu`
   - Optional permissions inside the app: Location (for `GPS '97` & `Weather`), Camera (`Selfie 5MP`), Microphone (`Recorder`), Physical Activity (`Walk`).

### Option B — One-Click USB Install via ADB (Recommended)
Connect your Cat S22 Flip with **USB Debugging** enabled and run:

```powershell
powershell -ExecutionPolicy Bypass -File ".\install_all.ps1"
```

This installs the APK and grants all runtime permissions (including `SYSTEM_ALERT_WINDOW`, `ACCESS_BACKGROUND_LOCATION`, and Data Saver whitelist for weather) automatically. Afterwards, enable **Notification Access** and **Accessibility** in Settings.

---

## Building from Source

This project is pure **Java 8 + Android SDK 30** with **zero Gradle / Android Studio bloat** — it compiles in ~5 seconds!

### Prerequisites
1. **JDK 11 or JDK 17** (`javac`, `java`, `jar`, `keytool` on `PATH` or `JAVA_HOME` set).
2. **Android SDK** (`ANDROID_HOME` set) with:
   - `platforms;android-30` (`android.jar`)
   - `build-tools;30.0.3` (or newer `aapt2`, `d8`, `zipalign`, `apksigner`)
3. **ADB** (optional — only needed for automatic USB install).

### Build on Windows (PowerShell)
```powershell
git clone https://github.com/CrisiakS/cat-s22-front-screen-menu.git
cd cat-s22-front-screen-menu\cat-s22-cover-notifier

# Build APK and install directly to connected Cat S22 Flip:
powershell -ExecutionPolicy Bypass -File ".\build.ps1"

# Or build APK only (without installing via ADB):
powershell -ExecutionPolicy Bypass -File ".\build.ps1" -NoInstall
```

### Build on Linux / macOS
```bash
git clone https://github.com/CrisiakS/cat-s22-front-screen-menu.git
cd cat-s22-front-screen-menu/cat-s22-cover-notifier
chmod +x build.sh

# Build and install via ADB:
./build.sh

# Or build APK only:
./build.sh --no-install
```

The signed APK is output to `cat-s22-cover-notifier/build/CatS22FrontScreenMenu.apk`. *(On first build, the script automatically generates a local `debug.keystore` for signing.)*

---

*Built specifically for the Cat S22 Flip · MIT License.*
