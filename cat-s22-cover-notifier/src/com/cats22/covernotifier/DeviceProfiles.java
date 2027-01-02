package com.cats22.covernotifier;

import android.content.Context;
import android.graphics.Point;
import android.os.Build;
import android.view.Display;
import android.view.KeyEvent;

import java.util.Locale;

/**
 * Multi-Device External Screen Profile Database for Android Flip Phones:
 * - Auto-detects hardware via Build.MANUFACTURER / MODEL / DEVICE / PRODUCT
 * - Includes visual form-factor hint & per-device setup tips (EN / PL)
 * - Provides per-device external display resolution, aspect fit mode, and default side button keycodes
 */
public class DeviceProfiles {
    public static final int FIT_SQUARE = 0;  // Crisp 1:1 square centered (letterboxed on tall/wide screens)
    public static final int FIT_STRETCH = 1; // Stretch to fill full external display

    public static final int FORM_RUGGED_SQ = 0;    // Cat S22, Sonim, TCL, Vortex, MIVE, Aroot
    public static final int FORM_KEITAI_STRIP = 1; // Kyocera / Sharp Japanese Keitai (128x36 strip)
    public static final int FORM_FOLD_SMALL = 2;   // Galaxy Z Flip 3/4, OPPO Find N2/N3
    public static final int FORM_FOLD_FULL = 3;    // Galaxy Z Flip 5/6/7, Moto Razr 40/50 Ultra, Xiaomi MIX Flip
    public static final int FORM_FOLD_ROUND = 4;   // Nubia Flip / Tecno Phantom V Flip

    public static class Profile {
        public final String id;
        public final String name;
        public final int width;
        public final int height;
        public final int actionKeyCode;
        public final int actionScanCode;
        public final int upKeyCode;
        public final int downKeyCode;
        public final int fitMode;
        public final int formFactor;
        public final boolean twoButtonDefault;
        public final String tipEn;
        public final String tipPl;
        public final String[] matchTokens;

        public Profile(String id, String name, int width, int height,
                       int actionKeyCode, int actionScanCode, int upKeyCode, int downKeyCode,
                       int fitMode, int formFactor, String tipEn, String tipPl, String... matchTokens) {
            this.id = id;
            this.name = name;
            this.width = width;
            this.height = height;
            this.actionKeyCode = actionKeyCode;
            this.actionScanCode = actionScanCode;
            this.upKeyCode = upKeyCode;
            this.downKeyCode = downKeyCode;
            this.fitMode = fitMode;
            this.formFactor = formFactor;
            // Rugged 3-key flips have a real PTT key (285/228); 2-key flips default to 2-Button Mode!
            this.twoButtonDefault = (actionKeyCode != 285 && actionKeyCode != 228);
            this.tipEn = tipEn;
            this.tipPl = tipPl;
            this.matchTokens = matchTokens;
        }

        public String getTip(Context ctx) {
            return AppConfig.isEn(ctx) ? tipEn : tipPl;
        }
    }

    public static final Profile[] ALL = new Profile[]{
            // --- Rugged & Classic Android T9 Flips ---
            new Profile("cat_s22", "Cat S22 Flip", 128, 128,
                    285, 585, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "Native flagship! Enable Overlay + Notification Access + Accessibility. Yellow PTT wakes cover; hold Yellow = Menu; hold Vol- = instant screen off.",
                    "Natywny model! Włącz Nakładkę + Dostęp do powiadomień + Dostępność. Żółty budzi klapkę, długi Żółty = Menu, długi Vol- = natychmiastowe wygaszenie.",
                    "s22", "s22 flip", "cats22", "bullitt"),
            new Profile("sonim_xp3p", "Sonim XP3plus", 240, 240,
                    285, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "240×240 square IPS scales cleanly 1:1. Use Map Buttons to bind the side PTT/SOS key as Action if 285 isn't triggered.",
                    "Kwadratowy ekran 240×240 skaluje się czysto 1:1. W razie potrzeby przypisz boczny przycisk PTT/SOS jako Akcję w Mapowaniu.",
                    "xp3plus", "xp3900", "sonim"),
            new Profile("sonim_xp3p5g", "Sonim XP3plus 5G", 160, 128,
                    285, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "160×128 TFT outer display. Try 1:1 Square or Stretch Fill depending on preference; map side PTT key if needed.",
                    "Ekranik 160×128 TFT. Wypróbuj Kwadrat 1:1 lub Rozciągnij i przypisz boczny klawisz PTT w Mapowaniu przycisków.",
                    "xp3plus 5g", "xp3910"),
            new Profile("tcl_flip2", "TCL Flip 2 / Flip Pro", 128, 128,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "1.44\" cover display. Since there is no PTT key, map Volume Up/Down or a side key as Action, or use Display-Only mode.",
                    "Ekranik 1.44\". Brak osobnego przycisku PTT — przypisz klawisz boczny w Mapowaniu albo użyj trybu samego ekranu (Display-only).",
                    "t408dl", "tcl flip", "4056s", "4056w", "4058"),
            new Profile("schok_classic", "Schok Classic", 176, 220,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "176×220 color cover LCD. Keep 1:1 Square Fit enabled so the pixel UI stays crisp and centered.",
                    "Kolorowy ekran 176×220. Zostaw Kwadrat 1:1, żeby pikselowy interfejs był ostry i wyśrodkowany.",
                    "sc3218", "schok"),
            new Profile("kyocera_duraxv", "Kyocera DuraXV Extreme / DuraXA", 102, 90,
                    228, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_STRETCH, FORM_RUGGED_SQ,
                    "Compact 102×90 monochrome outer LCD. Best paired with Nokia 3310 or Playdate 1-Bit theme + Stretch Fill; map Speaker/PTT side key as Action.",
                    "Mały monochromatyczny ekranik 102×90. Najlepiej wygląda z motywem Nokia 3310 lub Playdate 1-Bit + Rozciągnij; podepnij boczny klawisz PTT.",
                    "e4810", "e4811", "e4830", "duraxv", "duraxa"),
            new Profile("vortex_v3", "Vortex V3 Flip", 128, 128,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "Android 11 Go flip. Grant Overlay & Notification Access; bind any side key in Button Mapping.",
                    "Klapkowiec na Android 11 Go. Nadaj Nakładkę i Dostęp do powiadomień; w Mapowaniu przypisz dostępny przycisk boczny.",
                    "vortex", "v3"),
            new Profile("zte_tflip_5g", "Telstra T-Flip 5G (ZTE Z2338T)", 128, 160,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "1.8\" 128×160 outer display on Android 13. Uses 2-Button Mode (Vol+ / Vol-). Also supports Fullscreen Cover Activity (via app or adb --display 1).",
                    "Zewnętrzny ekranik 1.8\" 128×160 na Androidzie 13. Działa w trybie 2-przyciskowym (Vol+ / Vol-) oraz przez pełnoekranowe CoverScreenActivity (z apki lub adb --display 1).",
                    "z2338t", "t-flip", "telstra"),
            new Profile("mive_folder2", "ALT MIVE Style Folder 2 (AT-M140)", 284, 240,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "1.83\" outer screen (284×240, Display #2) on Android 14 Go. Uses direct WindowContext overlay automatically; uses 2-Button Mode (Vol±) or Display-Only Mode.",
                    "Ekranik 1.83\" (284×240, Display #2) na Android 14 Go. Automatycznie używa nakładki WindowContext; tryb 2-BTN (Vol±) albo Display-only.",
                    "at-m140", "at-m120", "mive", "thor2"),
            new Profile("aroot_a1pro", "Aroot Folder A1 Pro", 240, 240,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "Outer AMOLED screen on Android 14. Escape '97 NY & Keitai VFD themes look awesome on AMOLED with deep blacks!",
                    "Zewnętrzny AMOLED na Android 14. Motywy Escape '97 NY i Keitai VFD wyglądają świetnie z głęboką czernią AMOLED!",
                    "aroot", "a1 pro"),
            new Profile("lg_classic", "LG Classic Flip / Exalt LTE / Folder 2", 128, 128,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "Classic dual-screen Android flip. Uses 2-Button Mode (Long Vol+ = OK, Vol+&− = Menu) by default, or map your side shortcut key.",
                    "Klasyczny klapkowiec LG. Domyślnie działa w trybie 2-BTN (Dł. Vol+ = OK, Vol+&− = Menu) albo możesz zmapować klawisz boczny.",
                    "l125dl", "lg-d486", "wine smart", "lg folder", "vn220", "exalt", "lm-y120"),
            new Profile("orbic_journey", "Orbic Journey V / L / Pro 4G", 128, 160,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "1.44\"-1.77\" AOSP flip (128×160). Uses 2-Button Mode (Vol+ / Vol−) by default; enable Overlay + Notification Access in Settings.",
                    "Klapkowiec AOSP (128×160). Domyślnie tryb 2-BTN (Vol+ / Vol−); nadaj uprawnienie Nakładki i Powiadomień w Ustawieniach.",
                    "rc2200", "rc2200l", "journey v", "journey l", "journey pro", "orbic"),
            new Profile("ttfone_tt970", "TTfone TT970 / TT280", 128, 160,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "UK/EU Android keypad flip with outer display. Uses 2-Button Mode by default; check Rotation in Screen Settings if needed.",
                    "Popularny europejski klapkowiec na Androidzie. Domyślnie tryb 2-BTN; w razie potrzeby sprawdź obrót ekranu w ustawieniach.",
                    "tt970", "tt280", "ttfone"),
            new Profile("kazuna_etalk", "Kazuna eTalk", 128, 128,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "Compact Android 8.1 flip. Uses 2-Button Mode (Long Vol+ = OK, Vol+&− = Menu); enable Overlay & Accessibility.",
                    "Kompaktowy klapkowiec Android 8.1. Domyślnie tryb 2-BTN (Dł. Vol+ = OK, Vol+&− = Menu); włącz Nakładkę i Dostępność.",
                    "etalk", "kazuna", "k-t01"),
            new Profile("sunbeam_f1", "Sunbeam F1 Pro / Horizon", 128, 128,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "If sideloading is unlocked, enable Overlay + Notification Access and check Display Settings if rotated.",
                    "Jeśli masz odblokowane instalowanie APK, włącz Nakładkę + Powiadomienia i sprawdź obrót ekranu w ustawieniach.",
                    "sunbeam", "f1 pro", "f1 horizon"),

            // --- Japanese Android Keitai (Sub-LCD Strips) ---
            new Profile("kyocera_keitai", "Kyocera Digno Keitai 3/4 (902KC / A202KC / KY-42C)", 128, 36,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_STRETCH, FORM_KEITAI_STRIP,
                    "Narrow 128×36 OLED strip! Use Stretch Fill + Playdate/Nokia theme for high contrast. Note: some Keitai firmwares restrict Display 1 overlays.",
                    "Wąski pasek OLED 128×36! Użyj trybu Rozciągnij + kontrastowego motywu (Nokia/Playdate). Uwaga: część softów Keitai blokuje nakładki na Display 1.",
                    "902kc", "903kc", "a202kc", "a203kc", "ky-42c", "kyf37", "kyf39", "kyf42", "digno"),
            new Profile("sharp_keitai", "Sharp Aquos Keitai 2/3/4 (601SH / SH-02L / A205SH)", 128, 36,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_STRETCH, FORM_KEITAI_STRIP,
                    "Narrow 128×36 sub-display strip. Enable Stretch Fill and check Rotation (0° or 180°) if upside down.",
                    "Wąski pasek 128×36. Włącz Rozciągnij i sprawdź obrót 0°/180°, jeśli obraz jest do góry nogami.",
                    "601sh", "602sh", "sh-01j", "sh-02l", "a205sh", "a206sh", "sh-n01", "shf31"),
            new Profile("fujitsu_arrows", "Fujitsu Arrows Keitai (F-03L / F-41C)", 128, 36,
                    KeyEvent.KEYCODE_CAMERA, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_STRETCH, FORM_KEITAI_STRIP,
                    "Japanese Android Keitai sub-display. Uses 2-Button Mode + Stretch Fill; check Target Display in Screen Settings if needed.",
                    "Japoński klapkowiec Fujitsu na Androidzie. Tryb 2-BTN + Rozciągnij; w razie potrzeby sprawdź Docelowy ekran w ustawieniach.",
                    "f-03l", "f-41c", "f-05g", "arrows keitai"),

            // --- Universal Fallback ---
            new Profile("generic_flip", "Generic / Custom Keypad Flip", 128, 128,
                    285, 0, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
                    FIT_SQUARE, FORM_RUGGED_SQ,
                    "Unlisted keypad flip phone? Leave resolution on Auto (0×0) to read Display 1 size, map your side keys, and export a diagnostic .txt log if anything doesn't attach!",
                    "Inny model klapkofonu? Zostaw rozdzielczość na Auto (0×0), przypisz przyciski boczne w Mapowaniu, a w razie problemów wyeksportuj log .txt!",
                    "")
    };

    public static final int[][] RES_PRESETS = new int[][]{
            {0, 0},       // Auto-detect from Display 1 / Profile
            {128, 128},   // Cat S22 / TCL Flip 2 / Vortex V3 / LG / Sunbeam
            {128, 36},    // Japanese Keitai sub-LCD strip
            {102, 90},    // Kyocera DuraXV Extreme
            {160, 128},   // Sonim XP3plus 5G
            {176, 220},   // Schok Classic
            {240, 240},   // Sonim XP3plus / Aroot A1 Pro
            {240, 284}    // ALT MIVE Style Folder 2
    };

    public static String getHardwareFingerprint() {
        return ((Build.MANUFACTURER != null ? Build.MANUFACTURER : "") + " "
                + (Build.MODEL != null ? Build.MODEL : "") + " "
                + (Build.DEVICE != null ? Build.DEVICE : "") + " "
                + (Build.PRODUCT != null ? Build.PRODUCT : "")).trim();
    }

    /** Attempts to match the current phone hardware against known Android flip phone profiles. */
    public static Profile detectHardwareProfile() {
        String fp = getHardwareFingerprint().toLowerCase(Locale.US);
        for (Profile p : ALL) {
            if (p.matchTokens == null) continue;
            for (String tok : p.matchTokens) {
                if (tok != null && !tok.isEmpty() && fp.contains(tok)) {
                    return p;
                }
            }
        }
        return null;
    }

    public static Profile findById(String id) {
        if (id == null || id.isEmpty() || "auto".equals(id)) return null;
        for (Profile p : ALL) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    /** Returns the active Profile (manual override if chosen, otherwise auto-detected, otherwise Generic). */
    public static Profile getActiveProfile(Context ctx) {
        String savedId = AppConfig.getDeviceProfileId(ctx);
        Profile manual = findById(savedId);
        if (manual != null) return manual;
        Profile auto = detectHardwareProfile();
        return auto != null ? auto : ALL[ALL.length - 1];
    }

    public static boolean isAutoDetected(Context ctx) {
        String savedId = AppConfig.getDeviceProfileId(ctx);
        return (savedId == null || savedId.isEmpty() || "auto".equals(savedId)) && detectHardwareProfile() != null;
    }

    /** Resolves effective external cover resolution: Custom WxH -> Live Display 1 size -> Active Profile default. */
    public static int[] getEffectiveResolution(Context ctx, Display cover) {
        int cw = AppConfig.getCustomResW(ctx);
        int ch = AppConfig.getCustomResH(ctx);
        if (cw >= 32 && ch >= 32) {
            return new int[]{cw, ch};
        }
        if (cover != null) {
            try {
                Point pt = new Point();
                cover.getRealSize(pt);
                if (pt.x >= 32 && pt.y >= 32) {
                    return new int[]{pt.x, pt.y};
                }
            } catch (Exception ignored) {
            }
        }
        Profile p = getActiveProfile(ctx);
        return new int[]{p.width, p.height};
    }

    public static String keyCodeLabel(int code, int scan) {
        if (code == 285 || scan == 585) return "YELLOW PTT (285)";
        if (code == 228) return "PTT / SIDE (228)";
        if (code <= 0 && scan > 0) return "SCAN " + scan;
        if (code <= 0) return "NONE";
        String s = KeyEvent.keyCodeToString(code);
        if (s != null && s.startsWith("KEYCODE_")) s = s.substring(8);
        return s + " (" + code + ")";
    }
}
