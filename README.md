# Cat S22 Flip — Escape '97 (USPF-97) Custom Suite

> **A complete, zero-bloat, Escape from New York (1981) CRT ecosystem for the Cat S22 Flip** — turning the 128×128 external cover screen and 2.8" internal display into a retro tactical handheld with offline vector GPS, A* walking routing, 3-button arcade games, native clock/alarm sync, and a phosphor-green Home Launcher.

[![Platform](https://img.shields.io/badge/Device-Cat%20S22%20Flip%20(Android%2011%20Go)-33FF66?style=for-the-badge&logo=android&logoColor=000)](APK/)
[![Cover OS](https://img.shields.io/badge/Cover%20Notifier-v4.6-FF2A2A?style=for-the-badge)](APK/CoverNotifier-v4.6.apk)
[![Launcher](https://img.shields.io/badge/NY%20'97%20OS-v1.0-FACC15?style=for-the-badge)](APK/NY97Launcher-v1.0.apk)
[![License](https://img.shields.io/badge/License-MIT-2CF2FF?style=for-the-badge)](LICENSE)

---

## Included Applications (`APK/`)

| App | Version | Size | Description |
| :--- | :---: | :---: | :--- |
| **[Cover Notifier](APK/CoverNotifier-v4.6.apk)** | `v4.6` | ~685 KB | Full **128×128 Cover Mini-OS** controlled by the 3 side buttons (`Vol+`, `Vol−`, `Yellow PTT`). Bilingual **EN / PL**, 9 retro themes (including *Escape '97 NY*), organized into counted subfolders (`GAMES [3]`, `TOOLS [4]`, `MEDIA [3]`). |
| **[NY '97 OS Launcher](APK/NY97Launcher-v1.0.apk)** | `v1.0` | ~66 KB | Lightweight **Home Launcher** for the 480×640 main display. 4 CRT phosphor palettes, Manhattan '97 radar HUD, live stock Clock alarm, 3×3 speed-dial mapped to physical keys `1–9`, app directory on `0`, torch on `*`, ringer on `#`. |
| **[Cat ProCam](APK/CatProCam-v1.0.apk)** | `v1.0` | ~38 KB | Crisp Camera2 `LEVEL_3` camera app with `HQ`, `NR 4x`, `HDR 3x`, `FILM`, `B&W` modes and cover-screen preview support. |
| **[Cat Files](APK/CatFiles-v1.0.apk)** | `v1.0` | ~29 KB | Fast, offline D-Pad & touch file manager with built-in image, audio, and text viewers. |

---

## Cover Mini-OS Highlights (`Cover Notifier v4.6`)

- **Smart Notifications & Idle HUD:** Wake directly onto the custom cover screen; scroll with `Vol±`, double-press `Yellow` to disintegrate notifications with a pixel-dust animation. Shows exact battery %, live weather icon/temp, and next system alarm bell (only when set).
- **Offline Vector `GPS '97`:** High-accuracy GNSS+Fused location, north-up vector map with buildings, footpaths, road shields, mini-compass, Snap-to-Road, **100% offline A\* walking routing**, 3-button map browser & target picker, on-device OSM `.c22map` downloader, plus **Fake Map Demo Mode** (`SYSTEM → FAKE MAP`) preloaded with Manhattan '97 (13,341 ways).
- **Counted Subfolders (`EN` & `PL`):**
  - **`GAMES [3]`:** **Tetris '97** (with Hard Drop), **Escape '97** (sideways rooftop platformer), **Maze '97** (6-level accelerometer tilt-ball labyrinth with zero-tilt calibration).
  - **`TOOLS [4]`:** **Alarm** (100% native Google Clock sync via `AlarmManager` & `SET_ALARM`), **Kitchen Timer** (`1–90 min` countdown with haptic alert), **Weather** (Open-Meteo current + 3-day forecast), **Walk + Barometer**.
  - **`MEDIA [3]`:** **Selfie 5MP** (live rear camera preview on the 128×128 cover screen!), **Voice Recorder** (`.m4a` with VU meter), **Sand 360°** (real-time accelerometer grain physics).
  - **`SYSTEM`:** Live Theme switcher (9 themes), **PL / EN** language toggle, **Fake Map** demo launcher, Road Snap toggle, Screen timeout, Battery & Barometer diagnostics.
- **Universal Instant Screen-Off:** Hold `Vol−` (~460 ms) in any cover app to lock/turn off the cover screen immediately.

---

## Quick USB Install (ADB)

Connect your **Cat S22 Flip** with USB Debugging enabled and run:

```powershell
powershell -ExecutionPolicy Bypass -File ".\install_all.ps1"
```

After first install, enable **Notification Access** and **Accessibility Service** (`Cover Notifier`) in Android Settings.

---

## Building from Source

Each app (`cat-s22-cover-notifier/`, `cat-s22-ny97-launcher/`, `cat-s22-procam/`, `cat-s22-files/`) is pure **Java 8 + Android SDK 30** with zero Gradle bloat — just run its `build.ps1` script.

---

*Built for Cat S22 Flip · Zero background battery drain · 100% open source (MIT).*
