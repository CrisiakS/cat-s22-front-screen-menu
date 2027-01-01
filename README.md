# Cat S22 Front-Screen Menu

> **Turn the tiny 128×128 external cover display of the Cat S22 Flip into a full-featured, 3-button retro CRT Mini-OS** — inspired by *Escape from New York (1981 / USPF-97)*, with offline vector GPS & A\* walking navigation, 3-button & accelerometer arcade games, native Google Clock alarm sync, kitchen timer, weather, 5MP cover selfie camera, voice recorder, and 9 switchable themes.

[![Device](https://img.shields.io/badge/Device-Cat%20S22%20Flip%20(Android%2011%20Go)-33FF66?style=for-the-badge&logo=android&logoColor=000)](APK/CatS22FrontScreenMenu-v4.6.1.apk)
[![Version](https://img.shields.io/badge/Release-v4.6.1-FF2A2A?style=for-the-badge)](APK/CatS22FrontScreenMenu-v4.6.1.apk)
[![Languages](https://img.shields.io/badge/Languages-EN%20%2F%20PL-FACC15?style=for-the-badge)](#-system-settings)
[![License](https://img.shields.io/badge/License-MIT-2CF2FF?style=for-the-badge)](LICENSE)

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/menu_folders.png" width="180" alt="USPF-97 Folder Menu" />
  <img src="docs/screenshots/gps_offline.png" width="180" alt="Offline Vector GPS '97 with A* Routing" />
  <img src="docs/screenshots/maze_game.png" width="180" alt="Maze '97 Tilt-Ball Labyrinth" />
  <img src="docs/screenshots/timer_clock.png" width="180" alt="Kitchen Timer '97" />
</p>

<p align="center">
  <sub><b>1.</b> Counted Folder Menu (<code>GAMES [3]</code>, <code>TOOLS [4]</code>, <code>MEDIA [3]</code>) · <b>2.</b> Offline Vector GPS '97 + A* Route · <b>3.</b> Tilt-Ball Maze '97 · <b>4.</b> 7-Segment Kitchen Timer</sub>
</p>

---

## Why This App?

By default, the **Cat S22 Flip**'s external 128×128 screen only shows a basic clock and truncated notification icons — and it has **no touchscreen**. **Cat S22 Front-Screen Menu** replaces that idle screen with a crisp, zero-bloat Mini-OS operated entirely with the phone's **3 physical side buttons** (`Vol+`, `Vol−`, and the side `Yellow PTT` key), plus built-in **accelerometer** and **barometer** sensors — with **zero background battery drain** when the cover screen is off.

---

## Menu Structure & Features

Everything is neatly organized into a 6-item root menu with **counted subfolders** (available in **English** and **Polish**):

### 1. Notifications & Smart Idle HUD
- Wakes directly onto the custom cover screen on a single press of the `Yellow` key.
- Displays sender, app icon, message preview, exact battery %, live weather icon & temperature, and a conditional alarm bell icon (shown **only** when a system alarm is active).
- Scroll alerts with `Vol+` / `Vol−`, double-click `Yellow` to dismiss with a retro **pixel-dust disintegration animation** and subtle haptic feedback.

### 2. Offline Vector `GPS '97`
- **100% offline vector map engine** (`.c22map` binary format) showing roads, footpaths, parks, water, wireframe buildings, road shields, and street labels.
- **High-accuracy fused GNSS + Cellular positioning**, north-up orientation, tactical mini-compass, and optional **Snap-to-Road**.
- **Offline A\* walking router:** pick any target using the 3-button panning X/Y radar crosshair and get a glowing crimson walking route along real streets and footpaths.
- **On-device OSM downloader:** download a 5 km local walking map right from the cover screen (`2× Yellow → Vol+`), or download huge multi-sector regions in the companion main-screen app.
- **Fake Map Demo Mode (`SYSTEM → FAKE MAP`):** instantly launches a live **Manhattan '97** demo (13,341 preloaded vector ways + A\* route) so you can showcase offline navigation anywhere indoors.

### 3. `GAMES [3]`
- **`TETRIS '97`:** Classic 3-button Tetris (`Vol+` left, `Vol−` right, `Yellow` rotate, short-hold `Yellow` = Hard Drop) with persistent high score.
- **`ESCAPE '97`:** Sideways rooftop platformer (rotate the closed phone 90° clockwise: `Vol−` left, `Vol+` right, `Yellow` instant Jump + Double Jump) with moving platforms, patrolling drones, laser spikes, and extraction helipads.
- **`MAZE '97`:** 6 handcrafted **accelerometer tilt-ball labyrinth levels** — tilt the phone to roll the steel ball past crimson trap holes to the target. Press `Yellow` anytime to calibrate your current angle as flat zero.

### 4. `TOOLS [4]`
- **`ALARM`:** 100% native integration with the built-in **Google Clock** (`AlarmManager.getNextAlarmClock()`, `ACTION_SET_ALARM`, `ACTION_DISMISS_ALARM`) — supports multiple alarms with zero overlap.
- **`TIMER`:** Kitchen countdown timer (`1–90 min`) with 7-segment display, progress bar, and rhythmic vibration alert when time runs out.
- **`WEATHER`:** Open-Meteo current conditions, wind, rain probability, local barometer reading, and 3-day forecast.
- **`WALK`:** Step counter, distance, elapsed time, calories, and live **ICP-10100 barometer** pressure & elevation delta.

### 5. `MEDIA [3]`
- **`SELFIE 5MP`:** Live rear-camera optical viewfinder right on the 128×128 cover screen (`Vol+` 0s/3s timer, `Vol−` flash, `Yellow` snap).
- **`RECORDER`:** One-press `.m4a` voice note recorder with live 10-column LED VU meter.
- **`SAND 360°`:** Real-time 2D accelerometer sand particle physics with adjustable density and grain size.

### 6. `SYSTEM` Settings
- **`THEME`:** Switch live between **9 retro themes** (*Escape '97 NY*, *Nokia 3310 LCD*, *Casio F-91W*, *Mac OS 1984*, *Nothing / TE*, *Pager Amber*, *Playdate 1-Bit*, *Leica / Braun*, *Keitai '04 VFD*).
- **`LANG`:** Instant **`EN` / `PL`** language switch across all cover apps.
- **`FAKE MAP`:** Toggle Manhattan '97 offline GPS demo mode.
- **`ROAD SNAP`:** Toggle GPS Snap-to-Road.
- **`SCREEN`:** Cover display timeout (`6s / 10s / 15s / 30s`).
- **`INFO`:** Live battery % and temperature readout.

---

## 3-Button Controls Cheat Sheet

| Action | Button |
| :--- | :--- |
| Wake custom cover screen | Short press **Yellow** |
| Open / Close Menu (or exit subfolder) | Hold **Yellow** (`~420 ms`) |
| **Instant screen-off** (from any cover app) | Hold **Vol−** (`~460 ms`) |
| Scroll Menu / Notifications / Zoom GPS | **Vol+** / **Vol−** |
| Dismiss notification | **2× Short Yellow** |

---

## Installation (USB / ADB)

1. Download **[CatS22FrontScreenMenu-v4.6.1.apk](APK/CatS22FrontScreenMenu-v4.6.1.apk)** (or clone this repo).
2. Connect your Cat S22 Flip with **USB Debugging** enabled and run:

```powershell
powershell -ExecutionPolicy Bypass -File ".\install_all.ps1"
```

3. On the phone, open **Settings** and enable:
   - **Notification Access** → `Cat S22 Front-Screen Menu`
   - **Accessibility** → `Cat S22 Front-Screen Menu`

---

## Building from Source

Pure **Java 8 + Android SDK 30** (no Gradle required):

```powershell
powershell -ExecutionPolicy Bypass -File ".\cat-s22-cover-notifier\build.ps1"
```

---

*Built specifically for the Cat S22 Flip · MIT License.*
