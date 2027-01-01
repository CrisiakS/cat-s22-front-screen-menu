package com.cats22.covernotifier;

import android.content.Context;
import android.content.SharedPreferences;

public class AppConfig {
    private static final String PREFS = "cover_notifier_prefs";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ALL_APPS = "all_apps";
    private static final String KEY_DURATION = "duration_sec";
    private static final String KEY_SOUND = "sound_enabled";
    private static final String KEY_MANUAL_ONLY = "manual_only_mode";
    private static final String KEY_DISPLAY_ONLY = "display_only_mode";
    private static final String KEY_THEME = "cover_theme";
    private static final String KEY_LANG_EN = "lang_en";
    private static final String KEY_FAKE_MAP = "fake_map_demo";
    private static final String KEY_PREFIX_APP = "app_";

    public static final int THEME_NOKIA = 0;
    public static final int THEME_CASIO = 1;
    public static final int THEME_MAC84 = 2;
    public static final int THEME_NOTHING = 3;
    public static final int THEME_PAGER = 4;
    public static final int THEME_PLAYDATE = 5;
    public static final int THEME_LEICA = 6;
    public static final int THEME_KEITAI = 7;
    public static final int THEME_ESCAPE97 = 8;

    public static final String[] THEME_NAMES = new String[]{
            "Nokia 3310 LCD",
            "Casio F-91W LCD",
            "Mac OS 1984",
            "Nothing / TE",
            "Pager Amber",
            "Playdate 1-Bit",
            "Leica / Braun",
            "Keitai '04 VFD",
            "Escape '97 NY"
    };

    public static class AppEntry {
        public final String label;
        public final String shortCode;
        public final String[] packages;
        public final int color;
        public final boolean defaultOn;

        public AppEntry(String label, String shortCode, int color, boolean defaultOn, String... packages) {
            this.label = label;
            this.shortCode = shortCode;
            this.color = color;
            this.defaultOn = defaultOn;
            this.packages = packages;
        }
    }

    public static final AppEntry[] WATCHED_APPS = new AppEntry[]{
            new AppEntry("WhatsApp", "WA", 0xFF22C55E, true, "com.whatsapp"),
            new AppEntry("Messenger", "MSG", 0xFF3B82F6, true, "com.facebook.orca"),
            new AppEntry("mBank", "BANK", 0xFFEF4444, true, "pl.mbank"),
            new AppEntry("SMS", "SMS", 0xFF38BDF8, true, "com.google.android.apps.messaging", "com.android.messaging"),
            new AppEntry("Teams", "TEAM", 0xFF818CF8, true, "com.microsoft.teams"),
            new AppEntry("Gmail", "MAIL", 0xFFEA4335, true, "com.google.android.gm"),
            new AppEntry("Połączenia", "CALL", 0xFFF59E0B, true, "com.android.server.telecom", "org.codeaurora.dialer", "com.android.dialer")
    };

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context ctx, boolean v) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, v).apply();
    }

    public static boolean isAllApps(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ALL_APPS, true);
    }

    public static void setAllApps(Context ctx, boolean v) {
        prefs(ctx).edit().putBoolean(KEY_ALL_APPS, v).apply();
    }

    public static int getDurationSec(Context ctx) {
        return prefs(ctx).getInt(KEY_DURATION, 8);
    }

    public static void setDurationSec(Context ctx, int sec) {
        prefs(ctx).edit().putInt(KEY_DURATION, sec).apply();
    }

    public static boolean isSoundEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SOUND, true);
    }

    public static void setSoundEnabled(Context ctx, boolean v) {
        prefs(ctx).edit().putBoolean(KEY_SOUND, v).apply();
    }

    public static boolean isManualOnlyMode(Context ctx) {
        return prefs(ctx).getBoolean(KEY_MANUAL_ONLY, false);
    }

    public static void setManualOnlyMode(Context ctx, boolean v) {
        prefs(ctx).edit().putBoolean(KEY_MANUAL_ONLY, v).apply();
    }

    public static boolean isDisplayOnlyMode(Context ctx) {
        return ctx != null && prefs(ctx).getBoolean(KEY_DISPLAY_ONLY, false);
    }

    public static void setDisplayOnlyMode(Context ctx, boolean v) {
        if (ctx != null) prefs(ctx).edit().putBoolean(KEY_DISPLAY_ONLY, v).apply();
    }

    public static int getTheme(Context ctx) {
        int t = prefs(ctx).getInt(KEY_THEME, THEME_ESCAPE97);
        if (t < 0 || t >= THEME_NAMES.length) return THEME_ESCAPE97;
        return t;
    }

    public static void setTheme(Context ctx, int theme) {
        prefs(ctx).edit().putInt(KEY_THEME, theme).apply();
    }

    public static boolean isEn(Context ctx) {
        if (ctx == null) return true;
        boolean defaultEn = !"pl".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage());
        return prefs(ctx).getBoolean(KEY_LANG_EN, defaultEn);
    }

    public static void setEn(Context ctx, boolean en) {
        if (ctx != null) prefs(ctx).edit().putBoolean(KEY_LANG_EN, en).apply();
    }

    public static String tr(Context ctx, String pl, String en) {
        return isEn(ctx) ? en : pl;
    }

    public static boolean isFakeMapEnabled(Context ctx) {
        return ctx != null && prefs(ctx).getBoolean(KEY_FAKE_MAP, false);
    }

    public static void setFakeMapEnabled(Context ctx, boolean v) {
        if (ctx != null) prefs(ctx).edit().putBoolean(KEY_FAKE_MAP, v).apply();
    }

    public static boolean isAppEnabled(Context ctx, AppEntry entry) {
        return prefs(ctx).getBoolean(KEY_PREFIX_APP + entry.label, entry.defaultOn);
    }

    public static void setAppEnabled(Context ctx, AppEntry entry, boolean v) {
        prefs(ctx).edit().putBoolean(KEY_PREFIX_APP + entry.label, v).apply();
    }

    public static AppEntry matchPackage(Context ctx, String pkg) {
        if (pkg == null) return null;
        if ("com.android.shell".equals(pkg)) {
            return new AppEntry("Test", "TEST", 0xFF38BDF8, true, pkg);
        }
        for (AppEntry e : WATCHED_APPS) {
            for (String p : e.packages) {
                if (p.equals(pkg)) {
                    return isAppEnabled(ctx, e) ? e : null;
                }
            }
        }
        if (isAllApps(ctx)) {
            String shortName = pkg;
            int idx = pkg.lastIndexOf('.');
            if (idx >= 0 && idx + 1 < pkg.length()) {
                shortName = pkg.substring(idx + 1);
            }
            String code = shortName.length() > 4 ? shortName.substring(0, 4).toUpperCase() : shortName.toUpperCase();
            return new AppEntry(shortName, code, 0xFFEAB308, true, pkg);
        }
        return null;
    }
}
