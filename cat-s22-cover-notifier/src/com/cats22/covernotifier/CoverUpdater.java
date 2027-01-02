package com.cats22.covernotifier;

import android.app.DownloadManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Lightweight zero-dependency GitHub Releases updater:
 * - Checks https://api.github.com/repos/CrisiakS/cat-s22-front-screen-menu/releases/latest
 * - Parses latest version tag, Markdown changelog body, and direct .apk download URL
 * - Posts a single non-nagging Android notification when a newer version is available
 * - Downloads & launches the APK installer via Android's built-in DownloadManager
 */
public class CoverUpdater {
    private static final String API_URL = "https://api.github.com/repos/CrisiakS/cat-s22-front-screen-menu/releases/latest";
    private static final String RELEASES_PAGE = "https://github.com/CrisiakS/cat-s22-front-screen-menu/releases/latest";
    private static final String PREFS = "cover_updater_prefs";
    private static final String CH_ID = "cover_updates_ch";
    private static final int NOTIF_ID = 4780;
    private static final long CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L; // 6 hours
    public static volatile String coverStatus = "";
    public static volatile boolean coverUpdateReady = false;

    public static class ReleaseInfo {
        public String tag = "";
        public String version = "";
        public String changelog = "";
        public String apkUrl = "";
        public String htmlUrl = RELEASES_PAGE;
        public boolean updateAvailable = false;
        public String error = null;
    }

    public interface Callback {
        void onResult(ReleaseInfo info);
    }

    public static volatile ReleaseInfo cachedLatest = null;
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static String getCurrentVersion(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "4.8";
        }
    }

    public static void checkForUpdate(final Context ctx, final boolean force, final Callback cb) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext();
        final SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long lastCheck = sp.getLong("last_check_ms", 0L);
        if (!force && cachedLatest != null && (System.currentTimeMillis() - lastCheck) < CHECK_INTERVAL_MS) {
            if (cb != null) mainHandler.post(new Runnable() { @Override public void run() { cb.onResult(cachedLatest); } });
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                final ReleaseInfo info = fetchLatestSync(app);
                if (info.error == null) {
                    cachedLatest = info;
                    sp.edit().putLong("last_check_ms", System.currentTimeMillis()).apply();
                    coverUpdateReady = info.updateAvailable;
                    coverStatus = info.updateAvailable ? ("★ " + info.tag) : "";
                    if (info.updateAvailable) {
                        String lastNotified = sp.getString("last_notified_tag", "");
                        if (!info.tag.equals(lastNotified)) {
                            sp.edit().putString("last_notified_tag", info.tag).apply();
                            postUpdateNotification(app, info);
                        }
                    }
                }
                if (cb != null) {
                    mainHandler.post(new Runnable() {
                        @Override public void run() { cb.onResult(info); }
                    });
                }
            }
        }, "CoverUpdater").start();
    }

    private static ReleaseInfo fetchLatestSync(Context app) {
        ReleaseInfo info = new ReleaseInfo();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(API_URL).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "CatS22FrontScreenMenu/" + getCurrentVersion(app));

            int code = conn.getResponseCode();
            if (code != 200) {
                info.error = "HTTP " + code;
                return info;
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();

            JSONObject obj = new JSONObject(sb.toString());
            info.tag = obj.optString("tag_name", "").trim();
            info.version = info.tag.startsWith("v") || info.tag.startsWith("V") ? info.tag.substring(1) : info.tag;
            info.changelog = obj.optString("body", "").trim();
            info.htmlUrl = obj.optString("html_url", RELEASES_PAGE);

            JSONArray assets = obj.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String name = a.optString("name", "");
                    if (name.toLowerCase().endsWith(".apk")) {
                        info.apkUrl = a.optString("browser_download_url", "");
                        break;
                    }
                }
            }
            String cur = getCurrentVersion(app);
            info.updateAvailable = compareSemVer(info.version, cur) > 0;
        } catch (Exception e) {
            info.error = e.getClass().getSimpleName();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return info;
    }

    /** Compares dotted numeric versions like "4.8.1" vs "4.7.8". Returns > 0 if a > b. */
    public static int compareSemVer(String a, String b) {
        if (a == null || a.isEmpty()) return -1;
        if (b == null || b.isEmpty()) return 1;
        String[] pa = a.replaceAll("[^0-9.]", "").split("\\.");
        String[] pb = b.replaceAll("[^0-9.]", "").split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = (i < pa.length && !pa[i].isEmpty()) ? safeInt(pa[i]) : 0;
            int vb = (i < pb.length && !pb[i].isEmpty()) ? safeInt(pb[i]) : 0;
            if (va != vb) return va - vb;
        }
        return 0;
    }

    private static int safeInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    public static void postUpdateNotification(Context app, ReleaseInfo info) {
        try {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CH_ID,
                    AppConfig.tr(app, "Aktualizacje aplikacji", "App Updates"),
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            nm.createNotificationChannel(ch);

            Intent open = new Intent(app, MainActivity.class);
            open.putExtra("open_update_dialog", true);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(app, 4780, open, piFlags);

            String title = AppConfig.tr(app,
                    "Aktualizacja w apce: " + info.tag,
                    "Update in main app: " + info.tag);
            String text = AppConfig.tr(app,
                    "Otwórz aplikację, aby zobaczyć zmiany i zainstalować",
                    "Open main app to review changelog & install");

            Notification n = new Notification.Builder(app, CH_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build();
            nm.notify(NOTIF_ID, n);
        } catch (Exception ignored) {
        }
    }

    /** Downloads the APK via system DownloadManager and launches the Android package installer when done. */
    public static boolean downloadAndInstall(final Context ctx, final ReleaseInfo info) {
        if (ctx == null || info == null) return false;
        final String url = (info.apkUrl != null && !info.apkUrl.isEmpty()) ? info.apkUrl : info.htmlUrl;
        if (info.apkUrl == null || info.apkUrl.isEmpty()) {
            openUrl(ctx, url);
            return true;
        }
        try {
            final Context app = ctx.getApplicationContext();
            final DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                openUrl(ctx, url);
                return true;
            }
            String fileName = "CatS22FrontScreenMenu-" + info.tag + ".apk";
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(info.apkUrl));
            req.setTitle("Cat S22 Front-Screen Menu " + info.tag);
            req.setDescription(AppConfig.tr(app, "Pobieranie aktualizacji APK...", "Downloading APK update..."));
            req.setMimeType("application/vnd.android.package-archive");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, fileName);

            final long downloadId = dm.enqueue(req);
            BroadcastReceiver onComplete = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
                    if (id != downloadId) return;
                    try { app.unregisterReceiver(this); } catch (Exception ignored) {}
                    try {
                        Uri apkUri = dm.getUriForDownloadedFile(downloadId);
                        if (apkUri != null) {
                            Intent install = new Intent(Intent.ACTION_VIEW);
                            install.setDataAndType(apkUri, "application/vnd.android.package-archive");
                            install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            app.startActivity(install);
                        }
                    } catch (Exception e) {
                        openUrl(app, info.htmlUrl);
                    }
                }
            };
            try {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    java.lang.reflect.Method m = Context.class.getMethod(
                            "registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class);
                    m.invoke(app, onComplete, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), 2); // RECEIVER_EXPORTED
                } else {
                    app.registerReceiver(onComplete, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
                }
            } catch (Throwable t) {
                try { app.registerReceiver(onComplete, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)); } catch (Throwable ignored) {}
            }
            return true;
        } catch (Exception e) {
            openUrl(ctx, url);
            return true;
        }
    }

    public static void openUrl(Context ctx, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception ignored) {
        }
    }
}
