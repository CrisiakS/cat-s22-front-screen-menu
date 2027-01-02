package com.cats22.covernotifier;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Display;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Built-in Diagnostic & Crash Logger for Cat S22 Front-Screen Menu:
 * - Captures uncaught exceptions (with full stack traces) into internal rotating log file
 * - Logs key device/display/overlay/GPS events with zero background overhead
 * - Exports a complete human-readable .txt bug report directly into public Downloads/ via MediaStore
 */
public class CoverLogger {
    private static final String LOG_FILE = "cover_diagnostics.log";
    private static final long MAX_LOG_BYTES = 128 * 1024; // 128 KB cap
    private static volatile boolean handlerInstalled = false;
    private static Context appCtxRef = null;

    public static synchronized void init(Context ctx) {
        if (ctx == null) return;
        appCtxRef = ctx.getApplicationContext();
        if (handlerInstalled) return;
        handlerInstalled = true;

        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    log("CRASH", "Uncaught in thread [" + (t != null ? t.getName() : "?") + "]:\n" + sw.toString());
                } catch (Throwable ignored) {
                }
                if (prev != null) {
                    prev.uncaughtException(t, e);
                }
            }
        });
        String curVer = CoverUpdater.getCurrentVersion(appCtxRef);
        try {
            android.content.SharedPreferences lp = appCtxRef.getSharedPreferences("cover_logger_prefs", Context.MODE_PRIVATE);
            String prevVer = lp.getString("last_ver", "");
            if (!curVer.equals(prevVer)) {
                File f = new File(appCtxRef.getFilesDir(), LOG_FILE);
                if (f.exists()) f.delete();
                File old = new File(appCtxRef.getFilesDir(), LOG_FILE + ".prev");
                if (old.exists()) old.delete();
                lp.edit().putString("last_ver", curVer).apply();
            }
        } catch (Throwable ignored) {
        }
        log("INIT", "App started v" + curVer
                + " | " + DeviceProfiles.getHardwareFingerprint()
                + " | Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
    }

    public static synchronized void log(String tag, String msg) {
        Context ctx = appCtxRef;
        if (ctx == null || msg == null) return;
        try {
            File f = new File(ctx.getFilesDir(), LOG_FILE);
            if (f.exists() && f.length() > MAX_LOG_BYTES) {
                // Trim older half by rotating
                File old = new File(ctx.getFilesDir(), LOG_FILE + ".prev");
                if (old.exists()) old.delete();
                f.renameTo(old);
            }
            String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            String line = "[" + ts + "] [" + tag + "] " + msg + "\n";
            FileOutputStream fos = new FileOutputStream(f, true);
            fos.write(line.getBytes("UTF-8"));
            fos.flush();
            fos.close();
        } catch (Exception ignored) {
        }
    }

    public static void logError(String tag, String msg, Throwable t) {
        if (t == null) {
            log("ERR/" + tag, msg);
            return;
        }
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        log("ERR/" + tag, msg + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage() + "\n" + sw.toString());
    }

    /** Builds a full diagnostic report string (device specs, displays, permissions, settings + log history). */
    public static String buildFullReport(Context ctx) {
        Context app = ctx.getApplicationContext();
        StringBuilder sb = new StringBuilder();
        sb.append("=== CAT S22 FRONT-SCREEN MENU DIAGNOSTIC REPORT ===\n");
        sb.append("Generated: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append("\n");
        sb.append("App Version: v").append(CoverUpdater.getCurrentVersion(app)).append("\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Hardware: ").append(DeviceProfiles.getHardwareFingerprint()).append("\n");

        DeviceProfiles.Profile prof = DeviceProfiles.getActiveProfile(app);
        sb.append("Active Profile: ").append(prof.name).append(" (id=").append(prof.id)
                .append(", saved=").append(AppConfig.getDeviceProfileId(app)).append(")\n");
        sb.append("Custom Res: ").append(AppConfig.getCustomResW(app)).append("x").append(AppConfig.getCustomResH(app))
                .append(" | Fit=").append(AppConfig.getCoverFitMode(app) == DeviceProfiles.FIT_STRETCH ? "STRETCH" : "SQUARE_1:1")
                .append(" | Rot=").append(AppConfig.getCoverRotationDeg(app)).append("deg\n");
        sb.append("Display-Only Mode: ").append(AppConfig.isDisplayOnlyMode(app)).append("\n");
        sb.append("Permissions: OVERLAY=").append(Settings.canDrawOverlays(app))
                .append(" NOTIF_LISTENER=").append(CoverNotifListener.isConnected)
                .append(" ACCESSIBILITY=").append(CoverKeyAccessibilityService.isConnected).append("\n");
        sb.append("Last Key Seen: ").append(CoverKeyAccessibilityService.lastKeySeen).append("\n");
        sb.append("Last Cover Status: ").append(CoverPopupController.lastStatus).append("\n");

        sb.append("\n--- DETECTED DISPLAYS ---\n");
        try {
            DisplayManager dm = (DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                Display[] all = dm.getDisplays();
                if (all != null) {
                    for (Display d : all) {
                        android.graphics.Point pt = new android.graphics.Point();
                        d.getRealSize(pt);
                        sb.append("Display id=").append(d.getDisplayId())
                                .append(" name=\"").append(d.getName()).append("\" ")
                                .append(pt.x).append("x").append(pt.y)
                                .append(" state=").append(d.getState()).append("\n");
                    }
                }
            }
        } catch (Exception e) {
            sb.append("Display query error: ").append(e.getMessage()).append("\n");
        }

        sb.append("\n--- EVENT & CRASH LOG ---\n");
        appendFileIfExists(sb, new File(app.getFilesDir(), LOG_FILE + ".prev"));
        appendFileIfExists(sb, new File(app.getFilesDir(), LOG_FILE));
        return sb.toString();
    }

    private static void appendFileIfExists(StringBuilder sb, File f) {
        if (!f.exists()) return;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (Exception ignored) {
        } finally {
            if (br != null) try { br.close(); } catch (Exception ignored) {}
        }
    }

    public static class ExportResult {
        public boolean ok;
        public String fileName;
        public String locationLabel;
        public Uri uri;
        public String reportText;
        public String error;
    }

    /** Exports diagnostic report directly to public Downloads/<filename>.txt (works on Android 10+ with zero extra perms!). */
    public static ExportResult exportToDownloads(Context ctx) {
        ExportResult res = new ExportResult();
        Context app = ctx.getApplicationContext();
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        res.fileName = "CatS22Menu_Log_" + ts + ".txt";
        res.reportText = buildFullReport(app);

        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, res.fileName);
                cv.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                ContentResolver cr = app.getContentResolver();
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    OutputStream os = cr.openOutputStream(uri);
                    if (os != null) {
                        os.write(res.reportText.getBytes("UTF-8"));
                        os.flush();
                        os.close();
                        res.ok = true;
                        res.uri = uri;
                        res.locationLabel = "Downloads/" + res.fileName;
                        return res;
                    }
                }
            } catch (Throwable e) {
                res.error = e.getMessage();
            }
        }

        // Fallback to app external files dir
        try {
            File f = new File(app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), res.fileName);
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(res.reportText.getBytes("UTF-8"));
            fos.flush();
            fos.close();
            res.ok = true;
            res.locationLabel = f.getAbsolutePath();
        } catch (Exception e2) {
            res.ok = false;
            res.error = e2.getMessage();
        }
        return res;
    }

    public static synchronized void clearLogs(Context ctx) {
        if (ctx == null) return;
        try {
            new File(ctx.getFilesDir(), LOG_FILE).delete();
            new File(ctx.getFilesDir(), LOG_FILE + ".prev").delete();
        } catch (Exception ignored) {
        }
    }
}
