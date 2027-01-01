package com.cats22.ny97launcher;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;
import android.text.TextPaint;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Top Escape from New York (1981 / USPF-97) CRT Terminal HUD Banner:
 * - Telemetry status bar: USPF·97, Network, Live Stock Clock Alarm, Battery % + segmented bar
 * - Huge pixel digital clock with pulsing crimson seconds & Polish date
 * - Mini wireframe Manhattan '97 skyline + subtle sweeping USPF radar reticle
 * - Live RAM / Storage / Ringer / Torch status strip
 */
public class CrtHudBannerView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private int batPct = 100;
    private boolean charging = false;
    private String netTag = "OFFLINE";
    private String alarmText = "";
    private String ramText = "RAM --";
    private String diskText = "DSK --";
    private String ringerTag = "DŹW";
    private boolean torchOn = false;
    private float radarPhase = 0f;

    private static final String[] PL_DAYS = {"", "NDZ", "PON", "WT", "ŚR", "CZW", "PT", "SOB"};
    private static final String[] PL_MONTHS = {"STY", "LUT", "MAR", "KWI", "MAJ", "CZE", "LIP", "SIE", "WRZ", "PAŹ", "LIS", "GRU"};

    // Wireframe Manhattan '97 iconic skyline (normalized 0..1 X, height 0..1)
    private static final float[][] SKYLINE = new float[][]{
            {0.02f, 0.14f, 0.34f},
            {0.16f, 0.25f, 0.52f},
            {0.27f, 0.38f, 0.90f}, // WTC North
            {0.40f, 0.51f, 0.88f}, // WTC South
            {0.53f, 0.64f, 0.58f},
            {0.66f, 0.77f, 0.72f}, // Empire State spire
            {0.79f, 0.90f, 0.44f},
            {0.91f, 0.98f, 0.28f}
    };

    public CrtHudBannerView(Context context) {
        super(context);
        Typeface tf = LauncherConfig.getPixelFont(context);
        tp.setTypeface(tf);
        lineP.setStyle(Paint.Style.STROKE);
        refreshTelemetry(false);
    }

    public void setTorchOn(boolean on) {
        this.torchOn = on;
        invalidate();
    }

    public void advanceRadar() {
        radarPhase = (radarPhase + 0.08f) % 1.0f;
        invalidate();
    }

    public void refreshTelemetry(boolean heavy) {
        Context ctx = getContext();
        if (ctx == null) return;

        // Battery
        try {
            Intent bi = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (lv >= 0 && sc > 0) batPct = (lv * 100) / sc;
                int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                charging = (st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL);
            }
        } catch (Exception ignored) {
        }

        // Next stock Clock alarm
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo info = (am != null) ? am.getNextAlarmClock() : null;
            if (info != null && info.getTriggerTime() > System.currentTimeMillis() - 60_000L) {
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(info.getTriggerTime());
                alarmText = String.format(Locale.US, "⏰ %02d:%02d",
                        cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
            } else {
                alarmText = "";
            }
        } catch (Exception ignored) {
            alarmText = "";
        }

        // Ringer profile
        try {
            AudioManager au = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (au != null) {
                int rm = au.getRingerMode();
                if (rm == AudioManager.RINGER_MODE_SILENT) ringerTag = "CISZA";
                else if (rm == AudioManager.RINGER_MODE_VIBRATE) ringerTag = "WIBR";
                else ringerTag = "DŹWIĘK";
            }
        } catch (Exception ignored) {
        }

        // Network
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network net = (cm != null) ? cm.getActiveNetwork() : null;
            NetworkCapabilities nc = (cm != null && net != null) ? cm.getNetworkCapabilities(net) : null;
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) netTag = "WI-FI";
            else if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) netTag = "GSM";
            else netTag = "OFFLINE";
        } catch (Exception ignored) {
            netTag = "OFFLINE";
        }

        if (heavy) {
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    ramText = "RAM " + (mi.availMem / (1024L * 1024L)) + "M";
                }
            } catch (Exception ignored) {
            }
            try {
                StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
                double gb = (sf.getAvailableBytes()) / (1024.0 * 1024.0 * 1024.0);
                diskText = String.format(Locale.US, "DSK %.1fG", gb);
            } catch (Exception ignored) {
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        LauncherConfig.Palette pal = LauncherConfig.getPalette(getContext());

        // Panel background
        p.setColor(pal.panelBg);
        c.drawRect(0, 0, w, h, p);

        // Tactical background grid
        p.setColor(pal.grid);
        int step = Math.max(18, Math.round(22 * d));
        for (int gx = step; gx < w; gx += step) c.drawRect(gx, 0, gx + 1, h, p);
        for (int gy = step; gy < h; gy += step) c.drawRect(0, gy, w, gy + 1, p);

        // Top telemetry header strip
        float hdrH = 22f * d;
        p.setColor(pal.bg);
        c.drawRect(0, 0, w, hdrH, p);
        p.setColor(pal.dim);
        c.drawRect(0, hdrH, w, hdrH + Math.max(1f, d), p);

        tp.setFakeBoldText(true);
        tp.setTextSize(11f * d);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setColor(pal.primary);
        c.drawText("USPF·97", 8f * d, 15.5f * d, tp);

        tp.setTextSize(10f * d);
        tp.setColor(netTag.equals("OFFLINE") ? pal.dim : pal.bright);
        c.drawText("[" + netTag + "]", 68f * d, 15.5f * d, tp);

        // Live stock Clock alarm (only when set!)
        if (!alarmText.isEmpty()) {
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setColor(pal.accent);
            c.drawText(alarmText, w * 0.57f, 15.5f * d, tp);
        }

        // Battery % + segmented phosphor bar on top-right
        int batColor = (batPct <= 15 && !charging) ? pal.alert : (charging ? pal.accent : pal.primary);
        tp.setTextAlign(Paint.Align.RIGHT);
        tp.setColor(batColor);
        c.drawText((charging ? "⚡" : "") + batPct + "%", w - 34f * d, 15.5f * d, tp);

        float bx = w - 30f * d, by = 6.5f * d, bw = 22f * d, bh = 9f * d;
        lineP.setColor(batColor);
        lineP.setStrokeWidth(1.2f * d);
        c.drawRect(bx, by, bx + bw, by + bh, lineP);
        p.setColor(batColor);
        c.drawRect(bx + bw, by + 2.5f * d, bx + bw + 2.2f * d, by + bh - 2.5f * d, p);
        float fillW = Math.max(0f, (bw - 3f * d) * (batPct / 100f));
        c.drawRect(bx + 1.5f * d, by + 1.5f * d, bx + 1.5f * d + fillW, by + bh - 1.5f * d, p);

        // --- HERO SECTION: LEFT = DIGITAL CLOCK & DATE, RIGHT = MANHATTAN '97 WIREFRAME ---
        Calendar now = Calendar.getInstance();
        String hm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
        String sec = String.format(Locale.US, ":%02d", now.get(Calendar.SECOND));
        int dow = now.get(Calendar.DAY_OF_WEEK);
        int mon = now.get(Calendar.MONTH);
        String dateLine = ((dow >= 1 && dow <= 7) ? PL_DAYS[dow] : "")
                + " · " + String.format(Locale.US, "%02d", now.get(Calendar.DAY_OF_MONTH))
                + " " + ((mon >= 0 && mon < 12) ? PL_MONTHS[mon] : "")
                + " " + now.get(Calendar.YEAR);

        float clockBaseY = hdrH + 46f * d;
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setFakeBoldText(true);
        tp.setTextSize(42f * d);
        tp.setColor(pal.bright);
        c.drawText(hm, 10f * d, clockBaseY, tp);

        float hmW = tp.measureText(hm);
        tp.setTextSize(17f * d);
        tp.setColor(pal.alert); // Plissken wrist-watch crimson seconds!
        c.drawText(sec, 12f * d + hmW, clockBaseY - 16f * d, tp);

        tp.setTextSize(11.5f * d);
        tp.setColor(pal.primary);
        c.drawText(dateLine, 12f * d, clockBaseY + 18f * d, tp);

        // Right-side Wireframe Manhattan '97 Skyline + Radar Sweep box
        float boxL = w * 0.57f;
        float boxT = hdrH + 7f * d;
        float boxR = w - 8f * d;
        float boxB = h - 24f * d;
        if (boxR - boxL > 50f * d && boxB - boxT > 34f * d) {
            p.setColor(pal.bg);
            c.drawRect(boxL, boxT, boxR, boxB, p);
            lineP.setColor(pal.dim);
            lineP.setStrokeWidth(1.0f * d);
            c.drawRect(boxL, boxT, boxR, boxB, lineP);

            // Wireframe horizon + perspective floor lines
            float bwBox = boxR - boxL;
            float bhBox = boxB - boxT;
            float groundY = boxB - bhBox * 0.22f;
            lineP.setColor(pal.dim);
            lineP.setStrokeWidth(0.9f * d);
            c.drawLine(boxL, groundY, boxR, groundY, lineP);
            for (int k = 1; k <= 3; k++) {
                float lx = boxL + bwBox * (k * 0.25f);
                c.drawLine(lx, groundY, boxL + bwBox * (0.5f + (k - 2) * 0.42f), boxB, lineP);
            }

            // Manhattan '97 wireframe towers
            lineP.setColor(pal.primary);
            lineP.setStrokeWidth(1.1f * d);
            float maxTowerH = (groundY - boxT) * 0.85f;
            for (int i = 0; i < SKYLINE.length; i++) {
                float x0 = boxL + SKYLINE[i][0] * bwBox;
                float x1 = boxL + SKYLINE[i][1] * bwBox;
                float topY = groundY - SKYLINE[i][2] * maxTowerH;
                c.drawRect(x0, topY, x1, groundY, lineP);
                // Spire on Empire State
                if (i == 5) {
                    float cx = (x0 + x1) * 0.5f;
                    c.drawLine(cx, topY, cx, topY - 6f * d, lineP);
                }
            }

            // Sweeping radar scan bar across Manhattan
            float sweepX = boxL + radarPhase * bwBox;
            lineP.setColor(pal.bright);
            lineP.setStrokeWidth(1.2f * d);
            c.drawLine(sweepX, boxT + 1f, sweepX, boxB - 1f, lineP);

            // Pulsing crimson Plissken beacon target
            boolean pulse = ((System.currentTimeMillis() / 500L) & 1L) == 0;
            float tx = boxL + bwBox * 0.44f;
            float ty = boxT + bhBox * 0.34f;
            float sz = (pulse ? 4.2f : 2.8f) * d;
            lineP.setColor(pal.alert);
            lineP.setStrokeWidth(1.5f * d);
            c.drawLine(tx, ty - sz, tx + sz, ty, lineP);
            c.drawLine(tx + sz, ty, tx, ty + sz, lineP);
            c.drawLine(tx, ty + sz, tx - sz, ty, lineP);
            c.drawLine(tx - sz, ty, tx, ty - sz, lineP);

            tp.setTextAlign(Paint.Align.LEFT);
            tp.setTextSize(8.2f * d);
            tp.setColor(pal.primary);
            c.drawText("MANHATTAN '97", boxL + 4f * d, boxB - 3f * d, tp);
        }

        // Bottom Telemetry Footer inside Banner
        float footY = h - 19f * d;
        p.setColor(pal.bg);
        c.drawRect(0, footY, w, h, p);
        p.setColor(pal.dim);
        c.drawRect(0, footY, w, footY + Math.max(1f, d), p);
        c.drawRect(0, h - Math.max(1.5f, 1.5f * d), w, h, p);

        tp.setTextSize(9.5f * d);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setColor(pal.primary);
        c.drawText(ramText + " · " + diskText, 8f * d, h - 5.5f * d, tp);

        tp.setTextAlign(Paint.Align.RIGHT);
        tp.setColor(torchOn ? pal.accent : pal.dim);
        String torchTxt = torchOn ? "LAT:WŁ" : "LAT:WYŁ";
        c.drawText(torchTxt + " · " + ringerTag, w - 8f * d, h - 5.5f * d, tp);

        // Subtle CRT scanlines overlay
        if (LauncherConfig.isScanlinesEnabled(getContext())) {
            p.setColor(0x20000000);
            int scanStep = Math.max(2, Math.round(2.5f * d));
            for (int sy = 0; sy < h; sy += scanStep) {
                c.drawRect(0, sy, w, sy + 1, p);
            }
        }
    }
}
