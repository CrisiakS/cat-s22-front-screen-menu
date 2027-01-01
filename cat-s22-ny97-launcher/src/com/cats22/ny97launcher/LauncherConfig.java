package com.cats22.ny97launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;

import java.util.HashSet;
import java.util.Set;

/**
 * Persistent configuration & authentic Escape from New York (1981 / USPF-97) CRT phosphor palettes.
 */
public class LauncherConfig {
    private static final String PREFS = "ny97_launcher_prefs";
    private static final String KEY_PALETTE = "palette";
    private static final String KEY_SCANLINES = "scanlines";
    private static final String KEY_MONO_ICONS = "mono_icons";
    private static final String KEY_HIDDEN = "hidden_pkgs";
    private static final String KEY_SLOT_PREFIX = "slot_";

    public static final String[] PALETTE_NAMES = new String[]{
            "USPF '97 GREEN (Oryginał)",
            "CRT '81 AMBER (Bursztyn)",
            "PLISSKEN RED (Alarm)",
            "VECTOR CYAN (Radar)"
    };

    public static class Palette {
        public final int bg;
        public final int panelBg;
        public final int focusBg;
        public final int primary;
        public final int bright;
        public final int dim;
        public final int grid;
        public final int alert;
        public final int accent;
        public final float rMul, gMul, bMul;

        Palette(int bg, int panelBg, int focusBg, int primary, int bright, int dim,
                int grid, int alert, int accent, float r, float g, float b) {
            this.bg = bg;
            this.panelBg = panelBg;
            this.focusBg = focusBg;
            this.primary = primary;
            this.bright = bright;
            this.dim = dim;
            this.grid = grid;
            this.alert = alert;
            this.accent = accent;
            this.rMul = r;
            this.gMul = g;
            this.bMul = b;
        }
    }

    private static final Palette[] PALETTES = new Palette[]{
            // 0: Escape from New York '97 USPF Phosphor Green
            new Palette(0xFF010703, 0xFF04140A, 0xFF0C381C, 0xFF33FF66, 0xFFC8FFD8, 0xFF146630,
                    0xFF0A2A15, 0xFFFF2A2A, 0xFFFACC15, 0.25f, 1.0f, 0.42f),
            // 1: 1981 Vintage Amber CRT
            new Palette(0xFF080501, 0xFF170E03, 0xFF3D2406, 0xFFFFB020, 0xFFFFE7B3, 0xFF70460C,
                    0xFF2B1B05, 0xFFFF3B30, 0xFF33FF66, 1.0f, 0.72f, 0.16f),
            // 2: Plissken Countdown Crimson
            new Palette(0xFF080102, 0xFF190406, 0xFF420A10, 0xFFFF3838, 0xFFFFD0D0, 0xFF73151B,
                    0xFF2B080B, 0xFFFACC15, 0xFFFF9800, 1.0f, 0.26f, 0.26f),
            // 3: Vector Radar Cyan
            new Palette(0xFF010709, 0xFF04151B, 0xFF0B3745, 0xFF2CF2FF, 0xFFD2FBFF, 0xFF13606E,
                    0xFF092A33, 0xFFFF3838, 0xFFFACC15, 0.20f, 0.94f, 1.0f)
    };

    private static Typeface cachedFont = null;

    public static Typeface getPixelFont(Context ctx) {
        if (cachedFont == null && ctx != null) {
            try {
                cachedFont = Typeface.createFromAsset(ctx.getApplicationContext().getAssets(), "fonts/pixel.ttf");
            } catch (Exception e) {
                cachedFont = Typeface.MONOSPACE;
            }
        }
        return cachedFont != null ? cachedFont : Typeface.MONOSPACE;
    }

    public static int getPaletteIndex(Context ctx) {
        int idx = prefs(ctx).getInt(KEY_PALETTE, 0);
        return (idx >= 0 && idx < PALETTES.length) ? idx : 0;
    }

    public static void setPaletteIndex(Context ctx, int idx) {
        if (idx < 0 || idx >= PALETTES.length) idx = 0;
        prefs(ctx).edit().putInt(KEY_PALETTE, idx).apply();
    }

    public static Palette getPalette(Context ctx) {
        return PALETTES[getPaletteIndex(ctx)];
    }

    public static boolean isScanlinesEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SCANLINES, true);
    }

    public static void setScanlinesEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_SCANLINES, on).apply();
    }

    public static boolean isMonoIconsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_MONO_ICONS, true);
    }

    public static void setMonoIconsEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_MONO_ICONS, on).apply();
    }

    public static String getSlotPackage(Context ctx, int slotIndex) {
        return prefs(ctx).getString(KEY_SLOT_PREFIX + slotIndex, null);
    }

    public static void setSlotPackage(Context ctx, int slotIndex, String pkg) {
        prefs(ctx).edit().putString(KEY_SLOT_PREFIX + slotIndex, pkg).apply();
    }

    public static Set<String> getHiddenPackages(Context ctx) {
        Set<String> s = prefs(ctx).getStringSet(KEY_HIDDEN, null);
        return s != null ? new HashSet<String>(s) : new HashSet<String>();
    }

    public static void toggleHiddenPackage(Context ctx, String pkg) {
        Set<String> set = getHiddenPackages(ctx);
        if (set.contains(pkg)) set.remove(pkg);
        else set.add(pkg);
        prefs(ctx).edit().putStringSet(KEY_HIDDEN, set).apply();
    }

    /** Smart default 1..9 speed-dial candidates tailored for this Cat S22 Flip ecosystem. */
    public static final String[][] DEFAULT_SLOT_CANDIDATES = new String[][]{
            {"org.codeaurora.dialer", "com.google.android.dialer", "com.android.dialer"},
            {"com.google.android.apps.messaging", "com.android.messaging"},
            {"com.whatsapp", "com.facebook.orca", "com.google.android.gm"},
            {"com.cats22.procam", "com.android.camera"},
            {"com.cats22.covernotifier"},
            {"com.cats22.files", "com.google.android.apps.nbu.files"},
            {"com.google.android.apps.maps"},
            {"com.google.android.deskclock"},
            {"org.mozilla.firefox", "com.android.settings"}
    };

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
