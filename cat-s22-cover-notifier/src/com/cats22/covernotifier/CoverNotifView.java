package com.cats22.covernotifier;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class CoverNotifView extends View {
    private static class DustParticle {
        float x, y, vx, vy, delay, life;
        int color, seed;
    }

    public static final int MODE_NOTIFS = 0;
    public static final int MODE_MENU = 1;
    public static final int MODE_WALK = 2;
    public static final int MODE_MUSIC = 3;
    public static final int MODE_STOPWATCH = 4;
    public static final int MODE_TOOLS = 5;
    public static final int MODE_SELFIE = 6;
    public static final int MODE_SAND = 7;
    public static final int MODE_RECORDER = 8;
    public static final int MODE_GPS = 9;
    public static final int MODE_WEATHER = 10;
    public static final int MODE_TETRIS = 11;
    public static final int MODE_ALARM = 12;
    public static final int MODE_PLATFORMER = 13;
    public static final int MODE_MAZE = 14;
    public static final int MODE_CALL = 15;

    public static final String[] MENU_LABELS = new String[]{
            "POWIADOMIENIA",
            "GPS '97",
            "POGODA",
            "BUDZIK",
            "TIMER",
            "TETRIS '97",
            "ESCAPE '97",
            "SPACER",
            "SELFIE 5MP",
            "DYKTAFON",
            "PIASEK 360°",
            "SYSTEM",
            "LABIRYNT '97"
    };

    public static final String[] MENU_LABELS_EN = new String[]{
            "NOTIFICATIONS",
            "GPS '97",
            "WEATHER",
            "ALARM",
            "TIMER",
            "TETRIS '97",
            "ESCAPE '97",
            "WALK",
            "SELFIE 5MP",
            "RECORDER",
            "SAND 360°",
            "SYSTEM",
            "MAZE '97"
    };

    public static final int ID_BACK = -1;
    public static final int ID_FOLDER_GAMES = 100;
    public static final int ID_FOLDER_TOOLS = 101;
    public static final int ID_FOLDER_MEDIA = 102;
    public static final int ID_SOUND_TOGGLE = 103;
    public static final int ID_UPDATE_CHECK = 104;

    public static final int FOLDER_ROOT = 0;
    public static final int FOLDER_GAMES = 1;
    public static final int FOLDER_TOOLS = 2;
    public static final int FOLDER_MEDIA = 3;

    public static final int[] ITEMS_ROOT  = new int[]{0, ID_SOUND_TOGGLE, 1, ID_UPDATE_CHECK, ID_FOLDER_GAMES, ID_FOLDER_TOOLS, ID_FOLDER_MEDIA, 11};
    public static final int[] ITEMS_GAMES = new int[]{ID_BACK, 5, 6, 12};
    public static final int[] ITEMS_TOOLS = new int[]{ID_BACK, 3, 4, 2, 7};
    public static final int[] ITEMS_MEDIA = new int[]{ID_BACK, 8, 9, 10};

    public static volatile int activeFolder = FOLDER_ROOT;

    public static int[] getActiveFolderItems() {
        switch (activeFolder) {
            case FOLDER_GAMES: return ITEMS_GAMES;
            case FOLDER_TOOLS: return ITEMS_TOOLS;
            case FOLDER_MEDIA: return ITEMS_MEDIA;
            default: return ITEMS_ROOT;
        }
    }

    public static String getActiveFolderHeader(Context ctx) {
        boolean en = AppConfig.isEn(ctx);
        switch (activeFolder) {
            case FOLDER_GAMES: return en ? "GAMES [3]" : "GRY [3]";
            case FOLDER_TOOLS: return en ? "TOOLS [4]" : "NARZĘDZIA [4]";
            case FOLDER_MEDIA: return "MEDIA [3]";
            default: return "USPF·MENU";
        }
    }

    private String getMenuLabel(int itemId) {
        boolean en = AppConfig.isEn(getContext());
        if (itemId == ID_BACK) return en ? "← BACK" : "← WRÓĆ";
        if (itemId == ID_FOLDER_GAMES) return en ? "GAMES" : "GRY";
        if (itemId == ID_FOLDER_TOOLS) return en ? "TOOLS" : "NARZĘDZIA";
        if (itemId == ID_FOLDER_MEDIA) return "MEDIA";
        if (itemId == ID_SOUND_TOGGLE) return en ? "SOUND" : "DŹWIĘK";
        if (itemId == ID_UPDATE_CHECK) return en ? "UPDATE" : "AKTUALIZ.";
        if (itemId < 0 || itemId >= MENU_LABELS.length) return "";
        return en ? MENU_LABELS_EN[itemId] : MENU_LABELS[itemId];
    }

    private int screenMode = MODE_NOTIFS;
    private int menuIndex = 0;
    private int unreadCount = 0;
    private int walkAnimFrame = 0;
    private CoverModules.MediaInfo mediaInfo = new CoverModules.MediaInfo();
    private CoverModules.BatteryInfo batInfo = new CoverModules.BatteryInfo();
    private String ringerLabel = "DZWONEK";
    private int selfieCountdown = 0;
    private String selfieBanner = null;
    private boolean selfieShutterBlink = false;
    private boolean confirmDismissArmed = false;

    private int theme = AppConfig.THEME_NOKIA;
    private boolean emptyMode = true;
    private String appName = "WhatsApp";
    private int accentColor = 0xFF22C55E;
    private Bitmap appIcon = null;
    private String sender = "Kuba";
    private String message = "";
    private int index = 0;
    private int total = 1;
    private int batteryPct = 78;
    private boolean batteryCharging = false;
    private boolean batteryPlugged = false;

    // Pixel-dust snap animation state (VSync smooth 30fps on 128x128 offscreen bitmap!)
    private boolean snapping = false;
    private float snapT = 0f;
    private Bitmap snapBuffer = null;
    private final List<DustParticle> dust = new ArrayList<DustParticle>();
    private float slideInOffset = 0f; // smooth slide-in for incoming next card
    private final Paint invertPaint = new Paint();

    private final Paint p = new Paint();
    private final Paint strokeP = new Paint();
    private final Paint gpsLineP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconP = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint bmpP = new Paint();
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint monoP = new TextPaint();

    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());

    private static final String[][] DIGITS_3X5 = {
            {"111","101","101","101","111"}, // 0
            {"010","110","010","010","111"}, // 1
            {"111","001","111","100","111"}, // 2
            {"111","001","111","001","111"}, // 3
            {"101","101","111","001","001"}, // 4
            {"111","100","111","001","111"}, // 5
            {"111","100","111","101","111"}, // 6
            {"111","001","001","001","001"}, // 7
            {"111","101","111","101","111"}, // 8
            {"111","101","111","001","111"}  // 9
    };

    private static final int[][] SEG7 = {
            {1,1,1,1,1,1,0}, {0,1,1,0,0,0,0}, {1,1,0,1,1,0,1}, {1,1,1,1,0,0,1},
            {0,1,1,0,0,1,1}, {1,0,1,1,0,1,1}, {1,0,1,1,1,1,1}, {1,1,1,0,0,0,0},
            {1,1,1,1,1,1,1}, {1,1,1,1,0,1,1}
    };

    public CoverNotifView(Context context) {
        super(context);
        p.setAntiAlias(false);
        strokeP.setAntiAlias(false);
        strokeP.setStyle(Paint.Style.STROKE);
        gpsLineP.setStyle(Paint.Style.STROKE);
        gpsLineP.setStrokeCap(Paint.Cap.ROUND);
        gpsLineP.setStrokeJoin(Paint.Join.ROUND);
        bmpP.setFilterBitmap(false);
        bmpP.setAntiAlias(false);
        try {
            Typeface pixelTf = Typeface.createFromAsset(context.getAssets(), "fonts/pixel.ttf");
            monoP.setTypeface(pixelTf);
            monoP.setAntiAlias(true);
        } catch (Exception e) {
            monoP.setTypeface(Typeface.MONOSPACE);
            monoP.setAntiAlias(false);
        }
        ColorMatrix inv = new ColorMatrix(new float[]{
                -1f, 0f, 0f, 0f, 255f,
                 0f,-1f, 0f, 0f, 255f,
                 0f, 0f,-1f, 0f, 255f,
                 0f, 0f, 0f, 1f, 0f
        });
        invertPaint.setColorFilter(new ColorMatrixColorFilter(inv));
        invertPaint.setFilterBitmap(false);
    }

    public void setRingerLabel(String ringerLabel) {
        this.ringerLabel = ringerLabel != null ? ringerLabel : "DZWONEK";
    }

    public void setConfirmDismissArmed(boolean armed) {
        this.confirmDismissArmed = armed;
    }

    public void setBatteryCharging(boolean charging, boolean plugged) {
        this.batteryCharging = charging;
        this.batteryPlugged = plugged;
    }

    public void setTheme(int theme) {
        this.theme = theme;
        invalidate();
    }

    public void setNotification(int theme, String appName, int accentColor, Bitmap appIcon,
                                String sender, String message, int index, int total, int batteryPct) {
        this.screenMode = MODE_NOTIFS;
        this.theme = theme;
        this.emptyMode = false;
        this.snapping = false;
        this.appName = appName != null ? appName : "Alert";
        this.accentColor = accentColor;
        this.appIcon = appIcon;
        this.sender = sender != null ? sender : "";
        this.message = message != null ? message : "";
        this.index = index;
        this.total = Math.max(1, total);
        this.unreadCount = total;
        this.batteryPct = batteryPct;
        invalidate();
    }

    public void setEmptyState(int theme, int batteryPct) {
        this.screenMode = MODE_NOTIFS;
        this.theme = theme;
        this.emptyMode = true;
        this.snapping = false;
        this.unreadCount = 0;
        this.batteryPct = batteryPct;
        invalidate();
    }

    public void setMenuState(int theme, int menuIndex, int unreadCount, int batteryPct) {
        this.screenMode = MODE_MENU;
        this.theme = theme;
        this.menuIndex = menuIndex;
        this.unreadCount = unreadCount;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setWalkState(int theme, int animFrame, int batteryPct) {
        this.screenMode = MODE_WALK;
        this.theme = theme;
        this.walkAnimFrame = animFrame;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setMusicState(int theme, CoverModules.MediaInfo info, int batteryPct) {
        this.screenMode = MODE_MUSIC;
        this.theme = theme;
        this.mediaInfo = info != null ? info : new CoverModules.MediaInfo();
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setStopwatchState(int theme, int batteryPct) {
        this.screenMode = MODE_STOPWATCH;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setToolsState(int theme, CoverModules.BatteryInfo bInfo, String ringerLabel) {
        this.screenMode = MODE_TOOLS;
        this.theme = theme;
        this.batInfo = bInfo != null ? bInfo : new CoverModules.BatteryInfo();
        this.batteryPct = this.batInfo.pct;
        this.ringerLabel = ringerLabel != null ? ringerLabel : "DZWONEK";
        this.snapping = false;
        invalidate();
    }

    public void setRecorderState(int theme, int batteryPct) {
        this.screenMode = MODE_RECORDER;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setSelfieHud(int theme, int countdown, String banner, boolean shutterBlink) {
        this.screenMode = MODE_SELFIE;
        this.theme = theme;
        this.selfieCountdown = countdown;
        this.selfieBanner = banner;
        this.selfieShutterBlink = shutterBlink;
        this.snapping = false;
        invalidate();
    }

    public void setSandState(int theme, int batteryPct) {
        this.screenMode = MODE_SAND;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setGpsState(int theme, int batteryPct) {
        this.screenMode = MODE_GPS;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setWeatherState(int theme, int batteryPct) {
        this.screenMode = MODE_WEATHER;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setTetrisState(int theme, int batteryPct) {
        this.screenMode = MODE_TETRIS;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setAlarmState(int theme, int batteryPct) {
        this.screenMode = MODE_ALARM;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setPlatformerState(int theme, int batteryPct) {
        this.screenMode = MODE_PLATFORMER;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setMazeState(int theme, int batteryPct) {
        this.screenMode = MODE_MAZE;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    public void setCallState(int theme, int batteryPct) {
        this.screenMode = MODE_CALL;
        this.theme = theme;
        this.batteryPct = batteryPct;
        this.snapping = false;
        invalidate();
    }

    /** Captures the current 128x128 card and prepares ~110 chunky retro dust blocks strictly below top bar (y >= 17). */
    public void beginDustSnap() {
        if (snapBuffer == null || snapBuffer.isRecycled()) {
            snapBuffer = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        }
        Canvas off = new Canvas(snapBuffer);
        snapping = false;
        confirmDismissArmed = false;
        renderCardAt128(off);

        int bg = getThemeBgColor();
        int br = Color.red(bg), bgc = Color.green(bg), bb = Color.blue(bg);

        dust.clear();
        Random rng = new Random(System.currentTimeMillis());
        int step = 5; // Chunky 4x4/5x5 blocks -> ~100-130 particles total, zero lag!
        for (int y = 18; y < 125; y += step) {
            for (int x = 2; x < 125; x += step) {
                int foundColor = 0;
                boolean hit = false;
                for (int dy = 0; dy < step && !hit; dy += 2) {
                    for (int dx = 0; dx < step && !hit; dx += 2) {
                        int px = snapBuffer.getPixel(Math.min(127, x + dx), Math.min(127, y + dy));
                        int diff = Math.abs(Color.red(px) - br)
                                + Math.abs(Color.green(px) - bgc)
                                + Math.abs(Color.blue(px) - bb);
                        if (diff >= 28) {
                            foundColor = px;
                            hit = true;
                        }
                    }
                }
                if (!hit) continue;
                DustParticle dp = new DustParticle();
                dp.x = x;
                dp.y = y;
                dp.color = foundColor;
                float norm = ((128f - x) / 128f) * 0.60f + rng.nextFloat() * 0.14f;
                dp.delay = norm * 0.44f; // NO flash delay: instant smooth disintegration!
                dp.vx = 18f + rng.nextFloat() * 26f;
                dp.vy = -4f - rng.nextFloat() * 18f;
                dp.seed = rng.nextInt(100);
                dp.life = 0.34f + rng.nextFloat() * 0.22f;
                dust.add(dp);
            }
        }
        snapping = true;
        snapT = 0f;
        slideInOffset = 0f;
        invalidate();
    }

    public void updateDustSnap(float t) {
        this.snapT = t;
        invalidate();
    }

    public void endDustSnap() {
        this.snapping = false;
        this.dust.clear();
        invalidate();
    }

    public void setSlideInOffset(float px) {
        this.slideInOffset = px;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Apply custom resolution OR manual phone profile aspect ratio, plus rotation & fit mode!
        int effW = AppConfig.getCustomResW(getContext());
        int effH = AppConfig.getCustomResH(getContext());
        if (effW < 32 || effH < 32) {
            String savedId = AppConfig.getDeviceProfileId(getContext());
            if (savedId != null && !"auto".equals(savedId) && !"generic_flip".equals(savedId)) {
                DeviceProfiles.Profile prof = DeviceProfiles.getActiveProfile(getContext());
                effW = prof.width;
                effH = prof.height;
            }
        }
        int rot = AppConfig.getCoverRotationDeg(getContext());
        int fitMode = AppConfig.getCoverFitMode(getContext());

        canvas.save();
        if (screenMode != MODE_SELFIE) {
            p.setColor(0xFF000000);
            canvas.drawRect(0, 0, w, h, p);
        }

        if (effW >= 32 && effH >= 32) {
            float s = Math.min((float) w / effW, (float) h / effH);
            float vw = effW * s;
            float vh = effH * s;
            float vx = (w - vw) * 0.5f;
            float vy = (h - vh) * 0.5f;
            canvas.translate(vx, vy);
            canvas.clipRect(0, 0, vw, vh);
            w = Math.max(1, Math.round(vw));
            h = Math.max(1, Math.round(vh));
        }

        if (rot != 0) {
            canvas.translate(w * 0.5f, h * 0.5f);
            canvas.rotate(rot);
            boolean swap = (rot == 90 || rot == 270);
            int rw = swap ? h : w;
            int rh = swap ? w : h;
            canvas.translate(-rw * 0.5f, -rh * 0.5f);
            w = rw;
            h = rh;
        }

        if (fitMode == DeviceProfiles.FIT_SQUARE && w != h) {
            float side = Math.min(w, h);
            float dx = (w - side) * 0.5f;
            float dy = (h - side) * 0.5f;
            canvas.translate(dx, dy);
            canvas.clipRect(0, 0, side, side);
            canvas.scale(side / 128f, side / 128f);
        } else {
            canvas.scale(w / 128f, h / 128f);
        }

        if (snapping && snapBuffer != null && !snapBuffer.isRecycled()) {
            drawDustSnapFrame(canvas);
        } else if (slideInOffset > 0.5f) {
            // Keep top bar pinned while new card glides smoothly into place
            renderCardAt128(canvas);
            int bg = getThemeBgColor();
            canvas.save();
            canvas.clipRect(0, 17, 128, 128);
            p.setColor(bg);
            canvas.drawRect(0, 17, 128, 128, p);
            canvas.translate(0, slideInOffset);
            renderCardAt128(canvas);
            canvas.restore();
        } else {
            renderCardAt128(canvas);
        }
        canvas.restore();
    }

    private boolean drawThemeWallpaperBg(Canvas c, int fallbackBg, boolean lightTheme) {
        CoverWallpaper.FrameBlend fb = CoverWallpaper.getCurrentFrameBlend(getContext());
        if (fb != null && fb.curr != null && !fb.curr.isRecycled()) {
            // User-adjustable theme color tint filter (0% = original full colors, 100% = full theme filter!)
            int tintPct = AppConfig.getWallpaperTintPct(getContext());
            android.graphics.ColorMatrixColorFilter cf = null;
            if (tintPct > 0) {
                float k = tintPct / 100f;
                android.graphics.ColorMatrix target = new android.graphics.ColorMatrix();
                if (theme == AppConfig.THEME_ESCAPE97) {
                    target.setSaturation(1f - 0.72f * k);
                    target.postConcat(new android.graphics.ColorMatrix(new float[]{
                            1f - 0.45f * k, 0, 0, 0, 0,
                            0, 1f - 0.05f * k, 0, 0, 6f * k,
                            0, 0, 1f - 0.42f * k, 0, 0,
                            0, 0, 0, 1, 0
                    }));
                } else if (theme == AppConfig.THEME_PAGER) {
                    target.setSaturation(1f - 0.75f * k);
                    target.postConcat(new android.graphics.ColorMatrix(new float[]{
                            1f, 0, 0, 0, 6f * k,
                            0, 1f - 0.28f * k, 0, 0, 0,
                            0, 0, 1f - 0.75f * k, 0, 0,
                            0, 0, 0, 1, 0
                    }));
                } else if (theme == AppConfig.THEME_KEITAI) {
                    target.setSaturation(1f - 0.55f * k);
                    target.postConcat(new android.graphics.ColorMatrix(new float[]{
                            1f - 0.42f * k, 0, 0, 0, 0,
                            0, 1f - 0.12f * k, 0, 0, 4f * k,
                            0, 0, 1f, 0, 6f * k,
                            0, 0, 0, 1, 0
                    }));
                } else if (lightTheme) {
                    target.setSaturation(1f - 0.70f * k);
                } else {
                    target.setSaturation(1f - 0.65f * k);
                }
                cf = new android.graphics.ColorMatrixColorFilter(target);
            }

            // Fill theme background first (visible if user scales/moves wallpaper smaller than 128x128)
            p.setColor(fallbackBg);
            c.drawRect(0, 0, 128, 128, p);

            // Compute custom W/H scale & X/Y position preserving source aspect at 100%x100%
            int fw = Math.max(1, fb.curr.getWidth());
            int fh = Math.max(1, fb.curr.getHeight());
            float baseScale = 128f / (float) Math.min(fw, fh); // cover-fit at 100%
            float drawW = fw * baseScale * (AppConfig.getWallpaperScaleW(getContext()) / 100f);
            float drawH = fh * baseScale * (AppConfig.getWallpaperScaleH(getContext()) / 100f);
            float cx = 64f + AppConfig.getWallpaperOffsetX(getContext());
            float cy = 64f + AppConfig.getWallpaperOffsetY(getContext());
            RectF dstRect = new RectF(cx - drawW * 0.5f, cy - drawH * 0.5f, cx + drawW * 0.5f, cy + drawH * 0.5f);

            boolean smooth = AppConfig.isWallpaperSmooth(getContext());
            bmpP.setFilterBitmap(smooth);
            bmpP.setColorFilter(cf);
            bmpP.setAlpha(255);
            c.drawBitmap(fb.curr, new Rect(0, 0, fw, fh), dstRect, bmpP);
            if (smooth && fb.next != null && !fb.next.isRecycled() && fb.frac > 0.02f) {
                bmpP.setAlpha(Math.max(0, Math.min(255, Math.round(fb.frac * 255f))));
                c.drawBitmap(fb.next, new Rect(0, 0, fb.next.getWidth(), fb.next.getHeight()), dstRect, bmpP);
                bmpP.setAlpha(255);
            }
            bmpP.setColorFilter(null);
            bmpP.setFilterBitmap(true);

            // User-adjustable wallpaper opacity (100% = full brightness, 0% = hidden behind theme bg)
            int wpOpacity = AppConfig.getWallpaperOpacityPct(getContext());
            int dimAlpha = Math.round(((100 - wpOpacity) / 100f) * 245f);
            if (dimAlpha > 0) {
                p.setColor((dimAlpha << 24) | (fallbackBg & 0x00FFFFFF));
                c.drawRect(0, 0, 128, 128, p);
            }

            // User-adjustable dark (or light-LCD) backdrop behind clock, header & notification text!
            int hudPct = AppConfig.getHudBackdropPct(getContext());
            if (hudPct > 0) {
                int hudAlpha = Math.round((hudPct / 100f) * 235f);
                int plateRgb = lightTheme ? (fallbackBg & 0x00FFFFFF) : 0x000000;
                p.setColor((hudAlpha << 24) | plateRgb);
                // Top HUD bar backdrop
                c.drawRect(0, 0, 128, 16, p);
                if (emptyMode) {
                    // Clean rounded pill behind main clock + bottom date/weather bar
                    c.drawRoundRect(new RectF(6, 21, 122, 70), 5f, 5f, p);
                    c.drawRect(0, 108, 128, 128, p);
                } else {
                    // Clean card backdrop behind notification sender & message
                    c.drawRoundRect(new RectF(3, 18, 125, 114), 4f, 4f, p);
                }
            }
            return true;
        }
        p.setColor(fallbackBg);
        c.drawRect(0, 0, 128, 128, p);
        return false;
    }

    private void drawDustSnapFrame(Canvas c) {
        int bg = getThemeBgColor();
        // 1. Top bar (0..17) stays 100% crisp and untouched
        c.drawBitmap(snapBuffer, new Rect(0, 0, 128, 17), new Rect(0, 0, 128, 17), bmpP);
        // 2. Clean background below top bar
        p.setColor(bg);
        c.drawRect(0, 17, 128, 128, p);

        // 3. Strict clip below top bar (y >= 17) — NO invert flash, straight into silky dust!
        c.save();
        c.clipRect(0, 17, 128, 128);

        // Intact sharp region to the left of the smooth sweeping wave
        float waveP = Math.min(1f, snapT / 0.50f);
        float waveEase = waveP * waveP * (3f - 2f * waveP);
        int waveX = Math.max(0, Math.round(128f * (1f - waveEase)));
        if (waveX > 0) {
            c.drawBitmap(snapBuffer, new Rect(0, 17, waveX, 128), new Rect(0, 17, waveX, 128), bmpP);
        }

        // Silky-smooth VSync pixel blocks drifting with gentle eased arc (zero stutter!)
        for (int i = 0; i < dust.size(); i++) {
            DustParticle dp = dust.get(i);
            if (snapT < dp.delay) continue;
            float age = (snapT - dp.delay) / dp.life;
            if (age >= 1f) continue;

            // Smooth ease-out drift + gentle sine breeze (no harsh frame jitter!)
            float ease = 1f - (1f - age) * (1f - age);
            float px = dp.x + dp.vx * ease;
            float py = dp.y + dp.vy * ease + (float) Math.sin(age * 6.0 + dp.seed) * 1.8f;

            p.setColor(dp.color);
            float sz = age < 0.40f ? 4f : (age < 0.78f ? 3f : 2f);
            c.drawRect(px, py, px + sz, py + sz, p);
        }
        c.restore();
    }

    private int getThemeBgColor() {
        switch (theme) {
            case AppConfig.THEME_NOKIA: return 0xFF98B57C;
            case AppConfig.THEME_CASIO: return 0xFFC5CBBD;
            case AppConfig.THEME_MAC84: return 0xFFF3F3F0;
            case AppConfig.THEME_PLAYDATE: return 0xFFE5E1D4;
            case AppConfig.THEME_PAGER: return 0xFF080500;
            case AppConfig.THEME_KEITAI: return 0xFF000408;
            case AppConfig.THEME_ESCAPE97: return 0xFF000502;
            default: return 0xFF000000;
        }
    }

    private void renderCardAt128(Canvas c) {
        if (screenMode == MODE_CALL) {
            renderCallScreen(c);
            return;
        }
        if (screenMode == MODE_SELFIE) {
            renderSelfieOverlay(c);
            return;
        }
        if (screenMode == MODE_GPS) {
            renderGpsScreen(c);
            return;
        }
        if (screenMode == MODE_PLATFORMER) {
            CoverPlatformerEngine.render(c, p, strokeP, monoP);
            return;
        }
        if (screenMode == MODE_MAZE) {
            CoverMazeEngine.render(c, p, strokeP, monoP, getContext());
            return;
        }
        if (screenMode != MODE_NOTIFS) {
            renderMiniOsScreen(c);
            return;
        }
        switch (theme) {
            case AppConfig.THEME_NOKIA: renderNokia(c); break;
            case AppConfig.THEME_CASIO: renderCasio(c); break;
            case AppConfig.THEME_MAC84: renderMac84(c); break;
            case AppConfig.THEME_NOTHING: renderNothing(c); break;
            case AppConfig.THEME_PAGER: renderPager(c); break;
            case AppConfig.THEME_PLAYDATE: renderPlaydate(c); break;
            case AppConfig.THEME_LEICA: renderLeica(c); break;
            case AppConfig.THEME_KEITAI: renderKeitai(c); break;
            case AppConfig.THEME_ESCAPE97: renderEscape97(c); break;
            default: renderNokia(c); break;
        }
        // Subtle weather icon + temperature badge on notifications across non-Escape themes too
        if (CoverWeather.hasData && !emptyMode && !snapping && theme != AppConfig.THEME_ESCAPE97) {
            int[] pal = getMiniOsPalette();
            if (theme == AppConfig.THEME_NOKIA || theme == AppConfig.THEME_KEITAI) {
                monoP.setColor(pal[1]); monoP.setFakeBoldText(true); monoP.setTextSize(8f);
                monoP.setTextAlign(Paint.Align.LEFT);
                c.drawText(CoverWeather.tempC + "°", 21, 11, monoP);
            } else {
                drawWeatherGlyph(c, CoverWeather.getCurrentIconType(), 43, 4, 1, pal[2], pal[1]);
                monoP.setColor(pal[1]); monoP.setFakeBoldText(true); monoP.setTextSize(8.2f);
                monoP.setTextAlign(Paint.Align.LEFT);
                c.drawText(CoverWeather.tempC + "°", 53, 11, monoP);
            }
        }
        // Conditional Alarm bell icon + time on non-Escape idle clocks ONLY when an alarm is armed!
        if (CoverAlarm.enabled && emptyMode && !snapping && theme != AppConfig.THEME_ESCAPE97) {
            int[] pal = getMiniOsPalette();
            drawAlarmBellGlyph(c, 5, 114, 1, pal[2]);
            monoP.setColor(pal[1]); monoP.setFakeBoldText(true); monoP.setTextSize(8f);
            monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(CoverAlarm.getTimeString(), 14, 121, monoP);
        }
        if (confirmDismissArmed && !emptyMode && !snapping) {
            boolean isLightLcd = (theme == AppConfig.THEME_NOKIA || theme == AppConfig.THEME_CASIO
                    || theme == AppConfig.THEME_MAC84 || theme == AppConfig.THEME_PLAYDATE);
            int barBg = isLightLcd ? 0xFF161816 : 0xFFE11D24;
            int barFg = isLightLcd ? getThemeBgColor() : 0xFFFFFFFF;
            p.setColor(barBg);
            c.drawRect(3, 108, 125, 125, p);
            strokeP.setColor(barFg); strokeP.setStrokeWidth(1f);
            c.drawRect(3, 108, 125, 125, strokeP);
            monoP.setColor(barFg); monoP.setFakeBoldText(true); monoP.setTextSize(8.8f);
            monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(AppConfig.tr(getContext(), "● JESZCZE RAZ = USUŃ", "● PRESS AGAIN = DISMISS"), 64, 119.5f, monoP);
        }
    }

    // Theme palette helper for Menu + Walk + Music + Stopwatch + Tools so EVERY theme stays cohesive!
    private int[] getMiniOsPalette() {
        // [bg, ink, accent, muted, selBg, selText]
        switch (theme) {
            case AppConfig.THEME_NOKIA:    return new int[]{0xFF98B57C, 0xFF162412, 0xFF162412, 0xFF425E3A, 0xFF162412, 0xFF98B57C};
            case AppConfig.THEME_CASIO:    return new int[]{0xFFC5CBBD, 0xFF1A1E1A, 0xFF1D3C78, 0xFF6B736B, 0xFF1A1E1A, 0xFFC5CBBD};
            case AppConfig.THEME_MAC84:    return new int[]{0xFFF3F3F0, 0xFF111111, 0xFF111111, 0xFF666666, 0xFF111111, 0xFFF3F3F0};
            case AppConfig.THEME_NOTHING:  return new int[]{0xFF000000, 0xFFFFFFFF, 0xFFFF2D20, 0xFF737373, 0xFFFFFFFF, 0xFF000000};
            case AppConfig.THEME_PAGER:    return new int[]{0xFF080500, 0xFFFF9F1C, 0xFFFFD166, 0xFF7C4A08, 0xFFFF9F1C, 0xFF080500};
            case AppConfig.THEME_PLAYDATE: return new int[]{0xFFE5E1D4, 0xFF161614, 0xFF161614, 0xFF6B6960, 0xFF161614, 0xFFE5E1D4};
            case AppConfig.THEME_LEICA:    return new int[]{0xFF000000, 0xFFF5F0E6, 0xFFD4A359, 0xFF78736A, 0xFFD4A359, 0xFF000000};
            case AppConfig.THEME_KEITAI:   return new int[]{0xFF000408, 0xFF38E8FF, 0xFFFF4D94, 0xFF166373, 0xFF38E8FF, 0xFF000408};
            case AppConfig.THEME_ESCAPE97: return new int[]{0xFF000502, 0xFF33FF66, 0xFFFF2A2A, 0xFF0F5C28, 0xFF33FF66, 0xFF000502};
            default:                       return new int[]{0xFF98B57C, 0xFF162412, 0xFF162412, 0xFF425E3A, 0xFF162412, 0xFF98B57C};
        }
    }

    private void renderMiniOsScreen(Canvas c) {
        int[] pal = getMiniOsPalette();
        int bg = pal[0], ink = pal[1], acc = pal[2], muted = pal[3], selBg = pal[4], selTxt = pal[5];

        p.setColor(bg); c.drawRect(0, 0, 128, 128, p);
        if (theme == AppConfig.THEME_NOKIA) {
            p.setColor(0xFF8AA86E);
            for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, p);
        } else if (theme == AppConfig.THEME_ESCAPE97) {
            p.setColor(0xFF051A0C);
            for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, p);
        }

        // Clean themed top bar
        monoP.setColor(ink); monoP.setFakeBoldText(true); monoP.setTextSize(9f);
        monoP.setTextAlign(Paint.Align.LEFT); c.drawText(timeFmt.format(new Date()), 4, 11.5f, monoP);
        boolean enHdr = AppConfig.isEn(getContext());
        String topTag = screenMode == MODE_MENU
                ? getActiveFolderHeader(getContext())
                : (screenMode == MODE_WEATHER ? (CoverWeather.fetching ? "SCAN..." : "METEO·97")
                : (screenMode == MODE_ALARM ? (CoverAlarm.ringing ? "!! ALARM !!" : "ALARM·97")
                : (screenMode == MODE_TETRIS ? "TETRIS·97"
                : (screenMode == MODE_WALK ? (CoverModules.walkActive ? (enHdr ? "WALK ●" : "SPACER ●") : (enHdr ? "WALK" : "SPACER"))
                : (screenMode == MODE_RECORDER ? (CoverModules.recording ? "REC ●" : (enHdr ? "RECORDER" : "DYKTAFON"))
                : (screenMode == MODE_SAND ? CoverSandEngine.getHeaderLabel()
                : (screenMode == MODE_MUSIC ? (enHdr ? "MUSIC" : "MUZYKA")
                : (screenMode == MODE_STOPWATCH ? (CoverModules.timerRinging ? "!! TIMER !!" : "TIMER·97") : "SYSTEM"))))))));
        monoP.setColor(acc); monoP.setTextAlign(Paint.Align.CENTER); c.drawText(topTag, 59, 11.5f, monoP);
        drawMiniBattery(c, 106, 4, ink, acc, batteryPct);
        p.setColor(muted); c.drawRect(3, 15, 125, 16, p);

        if (screenMode == MODE_MENU) {
            drawMenuBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_WEATHER) {
            drawWeatherBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_ALARM) {
            drawAlarmBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_TETRIS) {
            CoverTetrisEngine.draw(c, p, strokeP, monoP, theme, bg, ink, acc, muted);
        } else if (screenMode == MODE_WALK) {
            drawWalkBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_RECORDER) {
            drawRecorderBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_SAND) {
            if (theme == AppConfig.THEME_ESCAPE97) {
                CoverSandEngine.draw(c, p, 0xFF33FF66, 0xFFB8FFCC, 0xFFFF2A2A);
            } else {
                int thirdCol = (theme == AppConfig.THEME_NOKIA || theme == AppConfig.THEME_CASIO || theme == AppConfig.THEME_MAC84 || theme == AppConfig.THEME_PLAYDATE) ? muted : 0xFFFFCD11;
                CoverSandEngine.draw(c, p, acc, ink, thirdCol);
            }
        } else if (screenMode == MODE_MUSIC) {
            drawMusicBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_STOPWATCH) {
            drawStopwatchBody(c, bg, ink, acc, muted, selBg, selTxt);
        } else if (screenMode == MODE_TOOLS) {
            drawToolsBody(c, bg, ink, acc, muted, selBg, selTxt);
        }
    }

    /** Authentic 1981 Escape-from-New-York USPF-97 4-row tactical CRT Command Deck!
     *  Shows prev item, highlighted active card (with 24x24 dynamic icon + live status), and next 2 items + live tags. */
    private void drawMenuBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        final boolean isDark = isEsc || theme == AppConfig.THEME_NOTHING || theme == AppConfig.THEME_PAGER
                || theme == AppConfig.THEME_LEICA || theme == AppConfig.THEME_KEITAI;
        final int[] items = getActiveFolderItems();
        final int n = items.length;
        final int curPos = Math.max(0, Math.min(n - 1, menuIndex));
        final int curId = items[curPos];
        final int prevPos = (curPos - 1 + n) % n;
        final int next1Pos = (curPos + 1) % n;
        final int next2Pos = (curPos + 2) % n;

        // 1. Previous item row (y: 19..32) — dimmed phosphor preview
        drawMenuNeighborRow(c, prevPos, items[prevPos], 29.5f, isEsc ? 0xFF1A8A40 : muted, isEsc ? 0xFF105C2A : muted);

        // 2. ACTIVE ESCAPE '97 FOCUS CARD (y: 35..73, height 38px)
        int cardBg = isEsc ? 0xFF062612 : (isDark ? 0xFF14181E : selBg);
        int cardBorder = isEsc ? 0xFF33FF66 : ink;
        int cardTitle = isEsc ? 0xFFD0FFE0 : (isDark ? ink : selTxt);
        int cardSub = isEsc ? 0xFF33FF66 : (isDark ? acc : selTxt);

        p.setColor(cardBg);
        c.drawRect(3, 35, 121, 73, p);
        strokeP.setColor(cardBorder); strokeP.setStrokeWidth(1.2f);
        c.drawRect(3, 35, 121, 73, strokeP);
        // Crimson Plissken left target lock bar + bright corner ticks
        p.setColor(acc);
        c.drawRect(3, 35, 6.5f, 73, p);
        c.drawRect(116, 35, 121, 37, p);
        c.drawRect(119, 35, 121, 40, p);
        c.drawRect(116, 71, 121, 73, p);
        c.drawRect(119, 68, 121, 73, p);

        // Left 24x24 dynamic icon chamber (x: 10..34, y: 42..66)
        p.setColor(isEsc ? 0xFF021107 : (isDark ? 0xFF080A0D : bg));
        c.drawRect(9, 41, 35, 67, p);
        strokeP.setColor(isEsc ? 0xFF167336 : muted); strokeP.setStrokeWidth(0.9f);
        c.drawRect(9, 41, 35, 67, strokeP);

        int iconColor = isDark ? ink : acc;
        if (curId == 2) {
            int wt = CoverWeather.getCurrentIconType();
            iconColor = (wt == CoverWeather.ICON_SUN) ? (isDark ? 0xFFFACC15 : acc)
                    : ((wt == CoverWeather.ICON_RAIN || wt == CoverWeather.ICON_SNOW) ? (isDark ? 0xFF38E8FF : acc)
                    : (wt == CoverWeather.ICON_STORM ? acc : iconColor));
        } else if (curId == 3) {
            iconColor = CoverAlarm.enabled ? (isDark ? 0xFFFACC15 : acc) : muted;
        } else if (curId == 4) {
            iconColor = CoverModules.timerRinging ? (isDark ? 0xFFFF2A2A : acc)
                    : (CoverModules.timerRunning ? (isDark ? 0xFFFACC15 : acc) : iconColor);
        } else if (curId == ID_SOUND_TOGGLE) {
            String rl = ringerLabel != null ? ringerLabel.toUpperCase(Locale.US) : "";
            boolean isSilent = rl.contains("CICH") || rl.contains("MUTE") || rl.contains("SIL");
            boolean isVib = rl.contains("WIB") || rl.contains("VIB");
            iconColor = isSilent ? (isDark ? 0xFFFF3344 : acc)
                    : (isVib ? (isDark ? 0xFFFACC15 : acc) : (isDark ? 0xFF33FF66 : acc));
        } else if (curId == ID_UPDATE_CHECK) {
            iconColor = CoverUpdater.coverUpdateReady ? (isDark ? 0xFFFACC15 : acc) : (isDark ? 0xFF33FF66 : acc);
        } else if (curId >= 100) {
            iconColor = isDark ? 0xFFFACC15 : acc; // Folders glow amber!
        } else if (curId == 0 && unreadCount > 0) {
            iconColor = acc;
        }
        drawBigMenuIcon(c, curId, 10, 42, 3, iconColor, cardTitle);

        // Right text stack inside active focus card (x: 39..118 -> 79px clear width!)
        String activeTitle = getMenuLabel(curId);
        if (curId == ID_FOLDER_GAMES) activeTitle += " [3]";
        else if (curId == ID_FOLDER_TOOLS) activeTitle += " [4]";
        else if (curId == ID_FOLDER_MEDIA) activeTitle += " [3]";
        int titleCol = (curId == ID_UPDATE_CHECK && CoverUpdater.coverUpdateReady && isDark) ? 0xFFFACC15 : cardTitle;
        monoP.setColor(titleCol); monoP.setFakeBoldText(true); monoP.setTextSize(10.8f);
        monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(activeTitle, monoP, 79), 39, 50.5f, monoP);

        // Subtle divider line inside focus card
        p.setColor(isEsc ? 0xFF125A2A : muted);
        c.drawRect(39, 54, 117, 55, p);

        // Live colored status line inside active card
        String sub = getMenuLiveSubtitle(curId);
        int subCol = cardSub;
        if (curId == 3 && CoverAlarm.enabled) subCol = isDark ? 0xFFFACC15 : selTxt;
        else if (curId == 4 && CoverModules.timerRinging) subCol = isDark ? 0xFFFF4444 : selTxt;
        else if (curId == 4 && CoverModules.timerRunning) subCol = isDark ? 0xFFFACC15 : selTxt;
        else if (curId == ID_SOUND_TOGGLE) {
            String rl = ringerLabel != null ? ringerLabel.toUpperCase(Locale.US) : "";
            boolean isSilent = rl.contains("CICH") || rl.contains("MUTE") || rl.contains("SIL");
            boolean isVib = rl.contains("WIB") || rl.contains("VIB");
            subCol = isSilent ? (isDark ? 0xFFFF4444 : selTxt)
                    : (isVib ? (isDark ? 0xFFFACC15 : selTxt) : (isDark ? 0xFF33FF66 : selTxt));
        } else if (curId == ID_UPDATE_CHECK) {
            subCol = CoverUpdater.coverUpdateReady ? (isDark ? 0xFFFACC15 : selTxt) : (isDark ? 0xFF86EFAC : selTxt);
        } else if (curId >= 100) subCol = isDark ? 0xFFFACC15 : selTxt;
        else if (curId == 0 && unreadCount > 0) subCol = isDark ? 0xFFFF5555 : selTxt;
        monoP.setColor(subCol); monoP.setFakeBoldText(true); monoP.setTextSize(8.2f);
        monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(sub, monoP, 79), 39, 66.5f, monoP);

        // 3. Next two items below (y: 77..90 and y: 93..106) with live right-hand tags!
        drawMenuNeighborRow(c, next1Pos, items[next1Pos], 86.5f, isEsc ? 0xFF20A84E : ink, isEsc ? 0xFF147032 : muted);
        drawMenuNeighborRow(c, next2Pos, items[next2Pos], 102.5f, isEsc ? 0xFF12682F : muted, isEsc ? 0xFF0C4820 : muted);

        // 4. Right-edge vertical tactical CRT scrollbar (x: 123..126, y: 19..106)
        p.setColor(isEsc ? 0xFF0A2E17 : muted);
        c.drawRect(124, 19, 126, 106, p);
        float thumbH = Math.max(8f, 87f / n);
        float thumbY = 19f + (curPos * (87f - thumbH)) / Math.max(1, n - 1);
        p.setColor(acc);
        c.drawRect(123, thumbY, 127, thumbY + thumbH, p);

        // 5. Bottom Escape '97 CRT Terminal Footer (y: 110..128)
        p.setColor(isEsc ? 0xFF04170B : bg);
        c.drawRect(0, 110, 128, 128, p);
        p.setColor(muted);
        c.drawRect(3, 110, 125, 111, p);
        monoP.setFakeBoldText(true); monoP.setTextSize(7.8f);
        monoP.setColor(ink); monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(AppConfig.isEn(getContext()) ? "±SCROLL  ●OK" : "±PRZEWIŃ  ●OK", 4, 122, monoP);
        monoP.setColor(acc); monoP.setTextAlign(Paint.Align.RIGHT);
        c.drawText(String.format(Locale.US, "%02d/%02d", curPos + 1, n), 124, 122, monoP);
    }

    private void drawMenuNeighborRow(Canvas c, int rowPos, int itemId, float baselineY, int nameCol, int tagCol) {
        if (itemId == ID_UPDATE_CHECK && CoverUpdater.coverUpdateReady) {
            nameCol = 0xFFFACC15;
            tagCol = 0xFFFACC15;
        }
        monoP.setFakeBoldText(true); monoP.setTextSize(8.2f);
        monoP.setColor(tagCol); monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(itemId == ID_BACK ? "<<" : String.format(Locale.US, "%02d", rowPos + 1), 4, baselineY, monoP);

        String tag = getMenuShortTag(itemId);
        float maxNameW = tag.isEmpty() ? 100f : 72f;
        monoP.setColor(nameCol); monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(getMenuLabel(itemId), monoP, maxNameW), 19, baselineY, monoP);

        if (!tag.isEmpty()) {
            monoP.setColor(tagCol); monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(tag, 120, baselineY, monoP);
        }
    }

    private String getMenuShortTag(int idx) {
        boolean en = AppConfig.isEn(getContext());
        if (idx == ID_BACK) return en ? "ROOT" : "MENU";
        if (idx == ID_FOLDER_GAMES) return "[3]>";
        if (idx == ID_FOLDER_TOOLS) return "[4]>";
        if (idx == ID_FOLDER_MEDIA) return "[3]>";
        if (idx == ID_SOUND_TOGGLE) return ringerLabel != null ? ringerLabel : "";
        if (idx == ID_UPDATE_CHECK) {
            if (CoverUpdater.coverUpdateReady) return en ? "★NEW!" : "★NOWA!";
            return "v" + CoverUpdater.getCurrentVersion(getContext());
        }
        switch (idx) {
            case 0: return unreadCount > 0 ? ("[" + unreadCount + "]") : "";
            case 1: return CoverGpsEngine.hasWaypoint ? Lang.t(getContext(), "gps", "target_tag") : "N↑";
            case 2: return CoverWeather.hasData ? (CoverWeather.tempC + "°") : "";
            case 3: return CoverAlarm.enabled ? CoverAlarm.getTimeString() : (en ? "OFF" : "WYŁ");
            case 4:
                if (CoverModules.timerRinging) return "!!";
                long tMs = CoverModules.getTimerRemainingMs(getContext());
                int tm = (int) (tMs / 60000L), ts = (int) ((tMs / 1000L) % 60L);
                return CoverModules.timerRunning ? String.format(Locale.US, "%d:%02d", tm, ts) : ((CoverModules.timerPresetSec / 60) + "m");
            case 5: return CoverTetrisEngine.highScore > 0 ? String.valueOf(CoverTetrisEngine.highScore) : (en ? "PLAY" : "GRA");
            case 6: return CoverPlatformerEngine.highScore > 0 ? String.valueOf(CoverPlatformerEngine.highScore) : (en ? "RUN↻" : "GRA↻");
            case 7: return CoverModules.walkSteps > 0 ? (CoverModules.walkSteps + (en ? "st" : "kr")) : "";
            case 9: return CoverModules.recording ? "●REC" : "";
            case 11: return en ? "EN" : "PL";
            case 12: return (en ? "L" : "P") + CoverMazeEngine.level + "/" + CoverMazeEngine.NUM_LEVELS;
            default: return "";
        }
    }

    private String getMenuLiveSubtitle(int idx) {
        boolean en = AppConfig.isEn(getContext());
        if (idx == ID_BACK) return en ? "MAIN MENU" : "MENU GŁÓWNE";
        if (idx == ID_FOLDER_GAMES) return en ? "3 GAMES · ● OPEN" : "3 GRY · ● OTWÓRZ";
        if (idx == ID_FOLDER_TOOLS) return en ? "4 TOOLS · ● OPEN" : "4 NARZĘDZIA · ● OTW.";
        if (idx == ID_FOLDER_MEDIA) return en ? "3 APPS · ● OPEN" : "3 APKI · ● OTWÓRZ";
        if (idx == ID_SOUND_TOGGLE) return (ringerLabel != null ? ringerLabel : "RING") + (en ? " · ● CYCLE" : " · ● ZMIEŃ");
        if (idx == ID_UPDATE_CHECK) {
            if (CoverUpdater.coverUpdateReady) {
                return en ? "UPDATE IN MAIN APP" : "AKTUALIZUJ W APCE";
            }
            if (CoverUpdater.coverStatus != null && !CoverUpdater.coverStatus.isEmpty()) {
                return CoverUpdater.coverStatus;
            }
            return (en ? "UP TO DATE v" : "AKTUALNA v") + CoverUpdater.getCurrentVersion(getContext());
        }
        switch (idx) {
            case 0: return unreadCount > 0
                    ? (unreadCount + (en ? " NEW ALERTS" : " NOWE ALERTY"))
                    : (en ? "NO ALERTS" : "BRAK ALERTÓW");
            case 1: return CoverGpsEngine.hasWaypoint
                    ? ("◆ " + CoverGpsEngine.formatDistance(CoverGpsEngine.getWaypointDistanceM()))
                    : (en ? "OFFLINE MAP · N↑" : "MAPA OFFLINE · N↑");
            case 2: return CoverWeather.hasData
                    ? (CoverWeather.tempC + "°C " + CoverWeather.getConditionLabel(getContext()))
                    : (en ? "FETCH METEO" : "POBIERZ METEO");
            case 3: return CoverAlarm.enabled
                    ? ("● " + CoverAlarm.getTimeString() + (CoverAlarm.nextDayTag.isEmpty() ? "" : (" " + CoverAlarm.nextDayTag)))
                    : (en ? "○ NONE (CLOCK)" : "○ BRAK (ZEGAR)");
            case 4:
                if (CoverModules.timerRinging) return en ? "!! TIME UP !!" : "!! KONIEC CZASU !!";
                long tMs = CoverModules.getTimerRemainingMs(getContext());
                int tm = (int) (tMs / 60000L), ts = (int) ((tMs / 1000L) % 60L);
                return CoverModules.timerRunning
                        ? String.format(Locale.US, "● %02d:%02d LEFT", tm, ts)
                        : ((en ? "KITCHEN " : "MINUTNIK ") + (CoverModules.timerPresetSec / 60) + " MIN");
            case 5: return CoverTetrisEngine.highScore > 0
                    ? ("BEST " + CoverTetrisEngine.highScore + (en ? " PTS" : " PKT"))
                    : (en ? "3-BTN ARCADE" : "GRA 3 PRZYCISKI");
            case 6: return CoverPlatformerEngine.highScore > 0
                    ? ("BEST " + CoverPlatformerEngine.highScore + " · ↻")
                    : (en ? "PLATFORMER ↻" : "PLATFORMÓWKA ↻");
            case 7: return CoverModules.walkActive
                    ? (CoverModules.walkSteps + (en ? " ST ●ON" : " KR ●ON"))
                    : (CoverModules.walkSteps + (en ? " STEPS" : " KROKÓW"));
            case 8: return en ? "REAR CAMERA" : "TYLNA KAMERA";
            case 9: return CoverModules.recording
                    ? (en ? "● REC .M4A" : "● NAGRYWA .M4A")
                    : (en ? "VOICE .M4A" : "NOTATKA .M4A");
            case 10: return en ? "360° PHYSICS" : "FIZYKA 360°";
            case 12: return en ? ("TILT BALL · L" + CoverMazeEngine.bestLevel + "/6") : ("KULKA 360° · P" + CoverMazeEngine.bestLevel + "/6");
            default: return en ? "THEME · LANG · INFO" : "MOTYW · PL/EN · INFO";
        }
    }

    /** Crisp 8x8 pixel-art menu icons scaled 3x/4x! */
    private void drawBigMenuIcon(Canvas c, int idx, int x, int y, int px, int acc, int ink) {
        if (idx == 2) {
            drawWeatherGlyph(c, CoverWeather.hasData ? CoverWeather.getCurrentIconType() : CoverWeather.ICON_PARTLY,
                    x, y, px, acc, ink);
            return;
        }
        String[] g;
        if (idx == ID_BACK) {
            // Back arrow
            g = new String[]{"00010000","00110000","01111111","11111111","01111111","00110000","00010000","00000000"};
        } else if (idx == ID_SOUND_TOGGLE) {
            String rl = ringerLabel != null ? ringerLabel.toUpperCase(Locale.US) : "";
            boolean isSilent = rl.contains("CICH") || rl.contains("MUTE") || rl.contains("SIL");
            if (isSilent) {
                // Speaker muted (with X)
                g = new String[]{"00010000","00110000","11110101","11110010","11110101","00110000","00010000","00000000"};
            } else {
                // Speaker with sound waves
                g = new String[]{"00010010","00110001","11110101","11110101","11110101","00110001","00010010","00000000"};
            }
        } else if (idx == ID_UPDATE_CHECK) {
            // Crisp downward update arrow + tray
            g = new String[]{"00011000","00011000","00011000","01111110","00111100","00011000","11111111","11111111"};
        } else if (idx >= 100) {
            // Crisp Folder icon
            g = new String[]{"01110000","11111110","10000001","10111101","10000001","10000001","11111111","00000000"};
        } else {
            String[][] glyphs = {
                // 0: Envelope (Powiadomienia)
                {"00000000","11111111","11000011","10100101","10011001","10000001","11111111","00000000"},
                // 1: Tactical GPS Crosshair Radar (GPS '97)
                {"00111100","01011010","10011001","11100111","11100111","10011001","01011010","00111100"},
                // 2: Weather (handled above)
                {"00000000","00000000","00000000","00000000","00000000","00000000","00000000","00000000"},
                // 3: Alarm Bell (BUDZIK)
                {"00011000","00111100","01111110","01111110","01111110","11111111","00011000","00000000"},
                // 4: Hourglass / Kitchen Timer (TIMER)
                {"11111111","01000010","00111100","00011000","00100100","01011010","11111111","00000000"},
                // 5: Tetris Tetromino blocks (TETRIS '97)
                {"00110000","00110000","11111100","11111100","00001111","11001111","11111111","11111111"},
                // 6: Jumping Runner (ESCAPE '97)
                {"00111000","00111000","00010000","01111100","00010010","00101000","01000100","11101110"},
                // 7: Walker (Spacer)
                {"00011000","00011000","00111100","01011010","00011000","00100100","01000010","00000000"},
                // 8: Camera (Selfie 5MP)
                {"00111100","01111110","11100111","11011011","11011011","11100111","11111111","00000000"},
                // 9: Microphone (Dyktafon)
                {"00011000","00111100","00111100","00111100","01011010","00111100","00011000","00111100"},
                // 10: Falling pixels (Piasek 360)
                {"01000010","00010000","00100100","00001000","01010010","11011101","11111111","11111111"},
                // 11: System Settings Gear/Chip (System)
                {"01010100","00111100","11100111","00100100","00100100","11100111","00111100","01010100"},
                // 12: Tilt Maze Labyrinth (LABIRYNT '97)
                {"11111111","10001001","10101001","10100011","10111001","10001101","11000001","11111111"}
            };
            g = glyphs[Math.max(0, Math.min(glyphs.length - 1, idx))];
        }
        p.setColor(acc);
        for (int r = 0; r < 8; r++) {
            for (int col = 0; col < 8; col++) {
                if (g[r].charAt(col) == '1') {
                    c.drawRect(x + col * px, y + r * px, x + col * px + px - 0.5f, y + r * px + px - 0.5f, p);
                }
            }
        }
    }

    /** Crisp 8x8 pixel-art weather glyphs (Sun, Partly, Cloud, Fog, Rain, Snow, Storm, Moon) — scales cleanly 1x..4x! */
    private void drawWeatherGlyph(Canvas c, int type, int x, int y, int px, int mainCol, int secCol) {
        String[][] wGlyphs = {
                // 0: SUN
                {"00010000","10010010","00111100","11111111","00111100","01010010","00010000","00000000"},
                // 1: PARTLY CLOUDY
                {"01010000","00111000","01111100","00111110","01111111","11111111","01111110","00000000"},
                // 2: CLOUD
                {"00000000","00111000","01111100","11111110","11111111","01111110","00000000","00000000"},
                // 3: FOG
                {"00000000","11111100","00000000","01111111","00000000","11111100","00000000","01111110"},
                // 4: RAIN
                {"00111000","01111100","11111110","01111110","00000000","01010100","10101000","00000000"},
                // 5: SNOW
                {"00111000","01111100","11111110","01111110","00000000","01001010","00100100","01001010"},
                // 6: STORM
                {"00111000","01111100","11111110","00011000","00110000","00111000","00010000","00100000"},
                // 7: CLEAR NIGHT (Crescent Moon)
                {"00011100","00111000","01110000","01110000","01110000","00111000","00011100","00000000"}
        };
        String[] g = wGlyphs[Math.max(0, Math.min(wGlyphs.length - 1, type))];
        for (int r = 0; r < 8; r++) {
            for (int col = 0; col < 8; col++) {
                if (g[r].charAt(col) == '1') {
                    // Use secondary color for rain/snow/lightning drops on lower rows!
                    boolean isPrecip = (type == CoverWeather.ICON_RAIN || type == CoverWeather.ICON_SNOW || type == CoverWeather.ICON_STORM) && r >= 4;
                    p.setColor(isPrecip ? secCol : mainCol);
                    float gap = px > 1 ? 0.4f : 0f;
                    c.drawRect(x + col * px, y + r * px, x + col * px + px - gap, y + r * px + px - gap, p);
                }
            }
        }
    }

    /** USPF-97 CRT Meteo Station (Page 0: Current + Barometer, Page 1: 3-Day Forecast). */
    private void drawWeatherBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        if (!CoverWeather.hasData) {
            drawCornerBrackets(c, 6, 22, 122, 92, ink, 7);
            monoP.setColor(ink); monoP.setFakeBoldText(true); monoP.setTextSize(10f);
            monoP.setTextAlign(Paint.Align.CENTER);
            boolean enW = AppConfig.isEn(getContext());
            c.drawText(CoverWeather.fetching ? (enW ? "FETCHING METEO..." : "POBIERAM METEO...")
                    : (enW ? "NO WEATHER DATA" : "BRAK DANYCH METEO"), 64, 52, monoP);
            monoP.setColor(muted); monoP.setTextSize(8.5f);
            c.drawText(clip(CoverWeather.lastError.isEmpty() ? Lang.t(getContext(), "weather", "press_yellow") : CoverWeather.lastError, monoP, 108), 64, 70, monoP);
            drawEscapeActionBar(c, 6, 104, 122, 121, selBg, selTxt, acc, Lang.t(getContext(), "weather", "btn_refresh"));
            return;
        }

        if (CoverWeather.weatherPage == 0) {
            // Page 0: Current CRT Weather Terminal
            drawCornerBrackets(c, 5, 19, 123, 62, ink, 6);
            int wt = CoverWeather.getCurrentIconType();
            int wCol = (wt == CoverWeather.ICON_SUN) ? (isEsc ? 0xFFFACC15 : acc)
                    : ((wt == CoverWeather.ICON_RAIN || wt == CoverWeather.ICON_SNOW) ? (isEsc ? 0xFF38E8FF : ink)
                    : (wt == CoverWeather.ICON_STORM ? acc : ink));
            int dropCol = (wt == CoverWeather.ICON_STORM) ? (isEsc ? 0xFFFACC15 : acc) : (isEsc ? 0xFF38E8FF : acc);
            drawWeatherGlyph(c, wt, 11, 27, 3, wCol, dropCol);

            // Big temperature + feels-like
            monoP.setColor(isEsc ? 0xFFC8FFD8 : ink); monoP.setFakeBoldText(true); monoP.setTextSize(23f);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(CoverWeather.tempC + "°C", 119, 44, monoP);
            monoP.setColor(muted); monoP.setTextSize(8.5f);
            c.drawText(Lang.t(getContext(), "weather", "feels_like") + " " + CoverWeather.feelsLikeC + "° · " + CoverWeather.updatedHHmm, 119, 57, monoP);

            // Condition + Wind + Rain + Real Barometer box (y: 66..101)
            strokeP.setColor(muted); strokeP.setStrokeWidth(1f);
            c.drawRect(5, 66, 123, 101, strokeP);
            monoP.setColor(ink); monoP.setTextSize(9f); monoP.setTextAlign(Paint.Align.LEFT);
            boolean enW = AppConfig.isEn(getContext());
            c.drawText(clip("// " + CoverWeather.getConditionLabel(getContext()), monoP, 112), 9, 77, monoP);
            monoP.setColor(isEsc ? 0xFF38E8FF : acc); monoP.setTextSize(8.5f);
            c.drawText((enW ? "WIND " : "WIATR ") + CoverWeather.windKmh + "km/h", 9, 89, monoP);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText((enW ? "RAIN " : "OPAD ") + CoverWeather.rainProbPct + "%", 119, 89, monoP);

            monoP.setColor(muted); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(8f);
            String baro = CoverModules.currentPressureHpa > 300f
                    ? String.format(Locale.US, "%.0fhPa · %s", CoverModules.currentPressureHpa, CoverWeather.locationName)
                    : CoverWeather.locationName;
            c.drawText(clip(baro, monoP, 112), 9, 98.5f, monoP);

            drawEscapeActionBar(c, 5, 105, 123, 122, selBg, selTxt, acc,
                    CoverWeather.fetching ? (enW ? "● SYNCING..." : "● ŁĄCZĘ...")
                            : (enW ? "● REFRESH  (± 3 DAY)" : "● ODŚWIEŻ  (± 3 DNI)"));
        } else {
            // Page 1: 3-Day CRT Forecast Table
            boolean enW = AppConfig.isEn(getContext());
            monoP.setColor(acc); monoP.setFakeBoldText(true); monoP.setTextSize(8.5f);
            monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(clip((enW ? "// FORECAST: " : "// PROGNOZA: ") + CoverWeather.locationName, monoP, 118), 5, 28, monoP);

            for (int i = 0; i < 3; i++) {
                int ry = 33 + i * 23;
                strokeP.setColor(muted); strokeP.setStrokeWidth(1f);
                c.drawRect(5, ry, 123, ry + 20, strokeP);

                monoP.setColor(ink); monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.LEFT);
                c.drawText(CoverWeather.getDayLabel(getContext(), i), 9, ry + 13, monoP);

                int dType = CoverWeather.getIconType(CoverWeather.dayWmo[i], true);
                drawWeatherGlyph(c, dType, 47, ry + 6, 1, ink, acc);

                monoP.setColor(isEsc ? 0xFFC8FFD8 : ink); monoP.setTextAlign(Paint.Align.CENTER);
                c.drawText(CoverWeather.dayMinC[i] + "°/" + CoverWeather.dayMaxC[i] + "°", 80, ry + 13, monoP);

                monoP.setColor(CoverWeather.dayRainPct[i] >= 40 ? (isEsc ? 0xFF38E8FF : acc) : muted);
                monoP.setTextAlign(Paint.Align.RIGHT);
                c.drawText(CoverWeather.dayRainPct[i] + "%", 119, ry + 13, monoP);
            }

            drawEscapeActionBar(c, 5, 105, 123, 122, selBg, selTxt, acc,
                    CoverWeather.fetching ? (enW ? "● SYNCING..." : "● ŁĄCZĘ...")
                            : (enW ? "● REFRESH  (± NOW)" : "● ODŚWIEŻ  (± TERAZ)"));
        }
    }

    /** Crisp 7x7 pixel-art alarm bell icon for idle cover screen & alarm setup. */
    private void drawAlarmBellGlyph(Canvas c, int x, int y, int px, int color) {
        String[] bell = {
                "0011100",
                "0111110",
                "0111110",
                "0111110",
                "1111111",
                "0001000",
                "0000000"
        };
        p.setColor(color);
        for (int r = 0; r < bell.length; r++) {
            for (int col = 0; col < bell[r].length(); col++) {
                if (bell[r].charAt(col) == '1') {
                    c.drawRect(x + col * px, y + r * px, x + col * px + px, y + r * px + px, p);
                }
            }
        }
    }

    /** Escape '97 USPF-97 Stock-Clock Alarm Manager (reads Google Clock next alarm + adds multiple alarms!). */
    private void drawAlarmBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        final boolean en = AppConfig.isEn(getContext());
        boolean editH = (CoverAlarm.editField == CoverAlarm.EDIT_HOUR);
        boolean editM = (CoverAlarm.editField == CoverAlarm.EDIT_MIN);
        boolean editing = editH || editM;

        drawCornerBrackets(c, 6, 20, 122, 72, ink, 7);

        String t = editing ? CoverAlarm.getEditTimeString()
                : (CoverAlarm.enabled ? CoverAlarm.getTimeString() : "--:--");
        int armedCol = isEsc ? 0xFFFF2A2A : acc;
        int editCol = isEsc ? 0xFFFACC15 : acc;
        int ghost = isEsc ? 0xFF1A0606 : muted;

        if (!editing && !CoverAlarm.enabled) {
            monoP.setColor(muted); monoP.setFakeBoldText(true); monoP.setTextSize(12f);
            monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(en ? "NO ALARMS" : "BRAK BUDZIKÓW", 64, 46, monoP);
            monoP.setColor(ink); monoP.setTextSize(8f);
            c.drawText(en ? "SYSTEM CLOCK" : "ZEGAR SYSTEMOWY", 64, 60, monoP);
        } else {
            int hCol = editH ? editCol : (editing ? ink : armedCol);
            int mCol = editM ? editCol : (editing ? ink : armedCol);
            draw7Seg(c, t.charAt(0), 16, 27, 17, 30, 3, hCol, ghost);
            draw7Seg(c, t.charAt(1), 37, 27, 17, 30, 3, hCol, ghost);
            p.setColor(editing ? ink : armedCol);
            c.drawRect(62, 34, 66, 38, p); c.drawRect(62, 46, 66, 50, p);
            draw7Seg(c, t.charAt(3), 73, 27, 17, 30, 3, mCol, ghost);
            draw7Seg(c, t.charAt(4), 94, 27, 17, 30, 3, mCol, ghost);

            if (editH) {
                p.setColor(editCol); c.drawRect(16, 62, 54, 65, p);
            } else if (editM) {
                p.setColor(editCol); c.drawRect(73, 62, 111, 65, p);
            }
        }

        // Status line (live next alarm day OR edit prompt OR confirmation!)
        String status;
        int stCol;
        if (!CoverAlarm.feedbackMsg.isEmpty()) {
            status = CoverAlarm.feedbackMsg;
            stCol = isEsc ? 0xFF33FF66 : ink;
        } else if (editH) {
            status = en ? "± NEW: HOUR" : "± NOWY: GODZINA";
            stCol = editCol;
        } else if (editM) {
            status = en ? "± NEW: MINUTES (5m)" : "± NOWY: MINUTY (5m)";
            stCol = editCol;
        } else if (CoverAlarm.enabled) {
            status = (en ? "NEXT: " : "NASTĘPNY: ") + (CoverAlarm.nextDayTag.isEmpty() ? (en ? "ACTIVE" : "AKTYWNY") : CoverAlarm.nextDayTag);
            stCol = armedCol;
        } else {
            status = en ? "ADD TO CLOCK" : "DODAJ DO ZEGARA";
            stCol = muted;
        }
        monoP.setColor(stCol); monoP.setFakeBoldText(true); monoP.setTextSize(8.5f);
        monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(clip(status, monoP, 118), 64, 86, monoP);

        String btnTxt = editH ? (en ? "● NEXT (MINUTES)" : "● DALEJ (MINUTY)")
                : (editM ? (en ? "● SAVE TO CLOCK" : "● ZAPISZ W ZEGARZE")
                : (en ? "● + ADD ALARM" : "● + DODAJ BUDZIK"));
        drawEscapeActionBar(c, 6, 95, 122, 112, selBg, selTxt, acc, btnTxt);

        monoP.setColor(muted); monoP.setTextSize(7.4f); monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(editing
                ? (en ? "HOLD ● CANCEL" : "DŁUGI ● ANULUJ")
                : (CoverAlarm.enabled
                ? (en ? "VOL+ add · VOL- off next" : "VOL+ dodaj · VOL- wył. nast.")
                : (en ? "VOL± set · HOLD ● menu" : "VOL± ustaw · DŁUGI ● menu")), 64, 123.5f, monoP);
    }

    private void drawRecorderBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        final int ghostCol = isEsc ? 0xFF280606 : muted;
        long ms = CoverModules.getRecElapsedMs();
        int m = (int) ((ms / 60000L) % 100);
        int s = (int) ((ms / 1000L) % 60);

        // Tactical CRT targeting frame around 7-segment audio timer (y: 20..56)
        drawCornerBrackets(c, 6, 20, 122, 56, ink, 7);
        boolean blink = CoverModules.recording && (((System.currentTimeMillis() / 450L) & 1L) == 0);
        if (CoverModules.recording) {
            p.setColor(blink ? 0xFFFF2A2A : 0xFF551111);
            c.drawRect(11, 25, 17, 31, p);
        }
        int segCol = CoverModules.recording ? (isEsc ? 0xFFFF2A2A : acc) : ink;
        int segGhost = CoverModules.recording ? ghostCol : (isEsc ? 0xFF0A2A14 : muted);
        String dur = String.format(Locale.US, "%02d:%02d", m, s);
        draw7Seg(c, dur.charAt(0), 23, 25, 15, 25, 2, segCol, segGhost);
        draw7Seg(c, dur.charAt(1), 41, 25, 15, 25, 2, segCol, segGhost);
        p.setColor(segCol); c.drawRect(60, 31, 63, 34, p); c.drawRect(60, 41, 63, 44, p);
        draw7Seg(c, dur.charAt(3), 67, 25, 15, 25, 2, segCol, segGhost);
        draw7Seg(c, dur.charAt(4), 85, 25, 15, 25, 2, segCol, segGhost);

        monoP.setColor(CoverModules.recording ? acc : muted);
        monoP.setFakeBoldText(true); monoP.setTextSize(8f); monoP.setTextAlign(Paint.Align.RIGHT);
        c.drawText(CoverModules.recording ? "REC" : "STBY", 119, 32, monoP);

        // 10-column segmented LED VU meter inside CRT box (y: 61..87)
        strokeP.setColor(muted); strokeP.setStrokeWidth(1f);
        c.drawRect(6, 61, 122, 87, strokeP);
        int level = CoverModules.recAmpLevel; // 0..8 -> map to 10 bars
        int activeBars = Math.min(10, Math.round(level * 1.25f));
        for (int i = 0; i < 10; i++) {
            int bx = 11 + i * 11;
            int col = (i >= 8) ? 0xFFFF2A2A : (i >= 6 ? 0xFFFACC15 : ink);
            for (int seg = 0; seg < 4; seg++) {
                int sy = 82 - seg * 5;
                boolean lit = (i < activeBars) && (seg <= (i * 3) / 9 + 1);
                p.setColor(lit ? col : (isEsc ? 0xFF0A2413 : muted));
                c.drawRect(bx, sy, bx + 7, sy + 3.5f, p);
            }
        }

        // Status readout + Escape '97 inverted command banner
        monoP.setColor(CoverModules.recording ? acc : ink);
        monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(clip("// " + CoverModules.recStatus, monoP, 118), 64, 99, monoP);

        boolean enR = AppConfig.isEn(getContext());
        drawEscapeActionBar(c, 6, 105, 122, 122, selBg, selTxt, acc,
                CoverModules.recording ? (enR ? "● STOP & SAVE" : "● STOP I ZAPISZ")
                        : (enR ? "● RECORD NOTE" : "● NAGRAJ NOTATKĘ"));
    }

    /** Escape '97 Tactical Optical Recon Viewfinder HUD drawn over live mirrored 128x128 Camera2 TextureView! */
    private void renderSelfieOverlay(Canvas c) {
        if (selfieShutterBlink) {
            p.setColor(0xDD33FF66);
            c.drawRect(0, 0, 128, 128, p);
            return;
        }

        final int GREEN = 0xFF33FF66, BRIGHT = 0xFFC8FFD8, DIM = 0xFF146B32, RED = 0xFFFF2A2A, AMBER = 0xFFFACC15;

        // Subtle translucent CRT top bar (USPF-97 Optical Recon)
        p.setColor(0xCC000804); c.drawRect(0, 0, 128, 15, p);
        p.setColor(DIM); c.drawRect(0, 14, 128, 15, p);

        monoP.setFakeBoldText(true); monoP.setTextSize(8.2f);
        monoP.setColor(CoverCameraController.timerSec > 0 ? AMBER : GREEN);
        monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(CoverCameraController.timerSec > 0 ? "TMR:3s" : "TMR:0s", 3, 10.5f, monoP);

        // Blinking crimson tactical REC/CAM pip in center
        boolean pulse = ((System.currentTimeMillis() / 550L) & 1L) == 0;
        p.setColor(pulse ? RED : 0xFF551111);
        c.drawCircle(48, 7.5f, 2.3f, p);
        monoP.setTextAlign(Paint.Align.CENTER);
        monoP.setColor(BRIGHT);
        c.drawText("OPT·5MP", 69, 10.5f, monoP);

        monoP.setTextAlign(Paint.Align.RIGHT);
        monoP.setColor(CoverCameraController.flashEnabled ? AMBER : DIM);
        c.drawText(CoverCameraController.flashEnabled ? "FL:ON" : "FL:OFF", 125, 10.5f, monoP);

        // Phosphor-green tactical viewfinder corner brackets + open center reticle
        drawCornerBrackets(c, 7, 20, 121, 108, 0xDD33FF66, 10);
        // Subtle open targeting crosshairs (never block face in center!)
        p.setColor(0x9933FF66);
        c.drawRect(63.5f, 20, 64.5f, 27, p);
        c.drawRect(63.5f, 101, 64.5f, 108, p);
        c.drawRect(7, 63.5f, 14, 64.5f, p);
        c.drawRect(114, 63.5f, 121, 64.5f, p);

        // Center 7-segment crimson countdown (3..2..1) when self-timer is active!
        if (selfieCountdown > 0) {
            p.setColor(0xCC000804);
            c.drawRect(44, 38, 84, 90, p);
            drawCornerBrackets(c, 44, 38, 84, 90, RED, 8);
            char dig = (char) ('0' + Math.min(9, Math.max(0, selfieCountdown)));
            draw7Seg(c, dig, 53, 46, 22, 36, 4, RED, 0xFF280606);
        } else if (selfieBanner != null && !selfieBanner.isEmpty()) {
            p.setColor(0xDD000804);
            c.drawRect(12, 52, 116, 76, p);
            strokeP.setColor(GREEN); strokeP.setStrokeWidth(1.2f);
            c.drawRect(12, 52, 116, 76, strokeP);
            monoP.setColor(BRIGHT);
            monoP.setTextSize(10f);
            monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(clip(selfieBanner.toUpperCase(Locale.getDefault()), monoP, 96), 64, 67.5f, monoP);
        }

        // Bottom CRT tactical control strip
        p.setColor(0xCC000804); c.drawRect(0, 113, 128, 128, p);
        p.setColor(DIM); c.drawRect(0, 113, 128, 114, p);
        monoP.setColor(GREEN);
        monoP.setTextSize(8.2f);
        monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText("● SNAP  +TMR  -FLASH", 64, 123.5f, monoP);
    }

    private void drawWalkBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        if (CoverModules.walkPage == 0) {
            // Left framed animated recon walker + right step readout
            drawCornerBrackets(c, 5, 20, 33, 52, muted, 5);
            drawPixelWalker(c, 10, 25, CoverModules.walkActive ? (walkAnimFrame % 2) : 0, CoverModules.walkActive ? acc : ink);

            monoP.setColor(ink); monoP.setFakeBoldText(true); monoP.setTextSize(21f);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(String.valueOf(CoverModules.walkSteps), 123, 40, monoP);
            boolean enWk = AppConfig.isEn(getContext());
            monoP.setColor(muted); monoP.setTextSize(8f);
            c.drawText(CoverModules.walkActive ? (enWk ? "● STEPS" : "● KROKÓW") : (enWk ? "STEPS" : "KROKÓW"), 123, 51, monoP);

            // 10-segment tactical 8000-step progress bar (y: 57..62)
            float pct = Math.min(1f, CoverModules.walkSteps / 8000f);
            int litSegs = Math.round(pct * 10f);
            for (int i = 0; i < 10; i++) {
                int sx = 6 + i * 12;
                p.setColor(i < litSegs ? acc : (isEsc ? 0xFF0A2413 : muted));
                c.drawRect(sx, 57, sx + 9, 62, p);
            }

            // Boxed 2-column bio-telemetry readout (y: 67..100)
            strokeP.setColor(muted); strokeP.setStrokeWidth(1f);
            c.drawRect(6, 67, 122, 100, strokeP);
            long sec = CoverModules.getWalkElapsedMs() / 1000L;
            String dur = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
            String km = String.format(Locale.US, "%.2f km", CoverModules.getWalkKm());

            monoP.setColor(ink); monoP.setTextSize(10.5f); monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(km, 10, 81, monoP);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(dur, 118, 81, monoP);

            monoP.setColor(muted); monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.LEFT);
            String elev = String.format(Locale.US, "Δ%+.0fm · %.0fhPa", CoverModules.elevationDeltaM,
                    CoverModules.currentPressureHpa > 300 ? CoverModules.currentPressureHpa : 1013f);
            c.drawText(elev, 10, 95, monoP);

            boolean enWk2 = AppConfig.isEn(getContext());
            drawEscapeActionBar(c, 6, 105, 122, 122, selBg, selTxt, acc,
                    CoverModules.walkActive ? (enWk2 ? "● PAUSE  (± BARO)" : "● PAUZA  (± BARO)") : "● START  (± BARO)");
        } else {
            // Page 1: USPF-97 Atmospheric Barometer Terminal (ICP-10100)
            drawCornerBrackets(c, 5, 20, 123, 94, ink, 7);
            monoP.setColor(acc); monoP.setFakeBoldText(true); monoP.setTextSize(8.5f);
            monoP.setTextAlign(Paint.Align.LEFT); c.drawText("// ICP-10100 BARO", 10, 31, monoP);

            monoP.setColor(ink); monoP.setTextSize(17f);
            String hpa = CoverModules.currentPressureHpa > 300f
                    ? String.format(Locale.US, "%.1f hPa", CoverModules.currentPressureHpa)
                    : "SCAN...";
            c.drawText(hpa, 10, 52, monoP);

            monoP.setColor(ink); monoP.setTextSize(10f);
            c.drawText(String.format(Locale.US, "ΔALT: %+.1f m", CoverModules.elevationDeltaM), 10, 70, monoP);
            monoP.setColor(muted); monoP.setTextSize(9.5f);
            c.drawText("BURN: " + CoverModules.getWalkKcal() + " kcal", 10, 86, monoP);

            boolean enWk3 = AppConfig.isEn(getContext());
            drawEscapeActionBar(c, 6, 100, 122, 115, isEsc ? 0xFF330808 : selBg,
                    isEsc ? 0xFFFF4D4D : selTxt, acc, enWk3 ? "● RESET WALK" : "● RESETUJ SPACER");
            monoP.setColor(muted); monoP.setTextSize(8f); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(enWk3 ? "± back  |  hold ● menu" : "± powrót  |  długi ● menu", 64, 125, monoP);
        }
    }

    private void drawPixelWalker(Canvas c, int x, int y, int frame, int color) {
        String[] f0 = {
                "001100",
                "001100",
                "011110",
                "101101",
                "001100",
                "010010",
                "100001"
        };
        String[] f1 = {
                "001100",
                "001100",
                "011110",
                "001100",
                "001100",
                "001100",
                "010010"
        };
        String[] g = frame == 0 ? f0 : f1;
        p.setColor(color);
        for (int r = 0; r < g.length; r++) {
            for (int col = 0; col < g[r].length(); col++) {
                if (g[r].charAt(col) == '1') {
                    c.drawRect(x + col * 3, y + r * 3, x + col * 3 + 3, y + r * 3 + 3, p);
                }
            }
        }
    }

    private void drawMusicBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        // Top Escape '97 Audio Deck viewport: Play/Pause icon left + 8-bar CRT visualizer right!
        drawCornerBrackets(c, 6, 20, 122, 54, ink, 7);
        p.setColor(mediaInfo.playing ? acc : ink);
        if (mediaInfo.playing) {
            c.drawRect(15, 28, 21, 46, p);
            c.drawRect(25, 28, 31, 46, p);
        } else {
            for (int i = 0; i < 9; i++) {
                c.drawRect(16 + i * 2, 28 + i, 18 + i * 2, 46 - i, p);
            }
        }

        // 8-bar tactical CRT equalizer visualizer
        long tick = System.currentTimeMillis() / 180L;
        for (int i = 0; i < 8; i++) {
            int bx = 42 + i * 9;
            int bars = mediaInfo.playing ? (1 + (int) (((tick + i * 3) * 7 + i * 11) % 4)) : 1;
            for (int b = 0; b < 4; b++) {
                int by = 44 - b * 5;
                boolean on = b < bars;
                p.setColor(on ? (b == 3 ? acc : ink) : (isEsc ? 0xFF0A2413 : muted));
                c.drawRect(bx, by, bx + 6, by + 3.5f, p);
            }
        }

        // Framed terminal track readout (y: 59..97)
        strokeP.setColor(muted); strokeP.setStrokeWidth(1f);
        c.drawRect(6, 59, 122, 97, strokeP);
        tp.setTypeface(monoP.getTypeface());
        tp.setColor(isEsc ? 0xFFC8FFD8 : ink); tp.setFakeBoldText(true); tp.setTextSize(11.5f);
        tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip("> " + mediaInfo.title, tp, 108), 10, 75, tp);
        tp.setColor(ink); tp.setFakeBoldText(false); tp.setTextSize(9.5f);
        c.drawText(clip("// " + mediaInfo.artist, tp, 108), 10, 91, tp);
        tp.setTypeface(Typeface.DEFAULT);

        drawEscapeActionBar(c, 6, 103, 122, 120, selBg, selTxt, acc, "VOL+ ⏮   ● ▶/❚❚   ⏭ VOL−");
    }

    /** Kitchen Countdown Timer (MM:SS) in Snake Plissken 7-Segment CRT style! */
    private void drawStopwatchBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        final boolean en = AppConfig.isEn(getContext());
        long remMs = CoverModules.getTimerRemainingMs(getContext());
        long totalMs = Math.max(1000L, CoverModules.timerPresetSec * 1000L);
        int mins = (int) ((remMs + 999L) / 60000L);
        int secs = (int) (((remMs + 999L) / 1000L) % 60L);
        if (remMs <= 0L) { mins = 0; secs = 0; }

        boolean ringFlash = CoverModules.timerRinging && ((System.currentTimeMillis() / 250L) & 1L) == 0;
        drawCornerBrackets(c, 5, 20, 123, 70, ringFlash ? 0xFFFF2A2A : ink, 8);
        int digCol = ringFlash ? 0xFFFF2A2A : (CoverModules.timerRunning ? (isEsc ? 0xFFFF2A2A : acc) : ink);
        int ghostCol = isEsc ? 0xFF280606 : muted;

        String tStr = String.format(Locale.US, "%02d%02d", Math.min(99, mins), secs);
        draw7Seg(c, tStr.charAt(0), 14, 27, 19, 30, 3, digCol, ghostCol);
        draw7Seg(c, tStr.charAt(1), 37, 27, 19, 30, 3, digCol, ghostCol);
        boolean colonOn = !CoverModules.timerRunning || ((remMs / 500L) & 1L) == 0;
        p.setColor(colonOn ? digCol : ghostCol);
        c.drawRect(61, 35, 65, 39, p);
        c.drawRect(61, 46, 65, 50, p);
        draw7Seg(c, tStr.charAt(2), 70, 27, 19, 30, 3, digCol, ghostCol);
        draw7Seg(c, tStr.charAt(3), 93, 27, 19, 30, 3, digCol, ghostCol);

        // 10-segment remaining progress rail (y: 62..66)
        int segs = Math.round(10f * (remMs / (float) totalMs));
        for (int i = 0; i < 10; i++) {
            int sx = 11 + i * 11;
            p.setColor(i < segs ? (CoverModules.timerRunning ? acc : ink) : (isEsc ? 0xFF0A2413 : muted));
            c.drawRect(sx, 62, sx + 8, 66, p);
        }

        monoP.setFakeBoldText(true); monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.CENTER);
        if (CoverModules.timerRinging) {
            monoP.setColor(0xFFFF2A2A);
            c.drawText(en ? "!! TIME UP !!" : "!! KONIEC CZASU !!", 64, 83, monoP);
            drawEscapeActionBar(c, 6, 89, 122, 106, 0xFFFF2A2A, 0xFFFFFFFF, 0xFFFACC15,
                    en ? "● STOP ALARM" : "● WYŁĄCZ");
        } else {
            monoP.setColor(CoverModules.timerRunning ? acc : muted);
            String st = CoverModules.timerRunning
                    ? (en ? "// COUNTING DOWN" : "// ODLICZANIE...")
                    : ((en ? "PRESET: " : "USTAW: ") + (CoverModules.timerPresetSec / 60) + " MIN");
            c.drawText(st, 64, 83, monoP);
            drawEscapeActionBar(c, 6, 89, 122, 106, selBg, selTxt, acc,
                    CoverModules.timerRunning ? (en ? "● PAUSE" : "● PAUZA") : "● START");
        }

        monoP.setColor(muted); monoP.setTextSize(7.8f); monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(CoverModules.timerRunning
                ? (en ? "HOLD ● MENU" : "DŁUGI ● MENU")
                : (en ? "VOL± ±1m  |  HOLD ● MENU" : "VOL± ±1m  |  DŁUGI ● MENU"), 64, 121, monoP);
    }

    /** USPF-97 Interactive System Settings Terminal (Themes, PL/EN, Road Snap, Timeout, Info)! */
    private void drawToolsBody(Canvas c, int bg, int ink, int acc, int muted, int selBg, int selTxt) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        final boolean en = AppConfig.isEn(getContext());
        final int cur = Math.max(0, Math.min(4, CoverModules.sysMenuCursor));

        String themeShort = AppConfig.THEME_NAMES[AppConfig.getTheme(getContext())];
        if (themeShort.length() > 11) themeShort = themeShort.substring(0, 11);
        boolean snapOn = CoverGpsEngine.snapToRoadEnabled;
        int durSec = AppConfig.getDurationSec(getContext());

        String[] labels = en
                ? new String[]{"THEME", "LANG", "ROAD SNAP", "SCREEN", "INFO"}
                : new String[]{"MOTYW", "JĘZYK", "ROAD SNAP", "EKRAN", "INFO"};
        String[] vals = new String[]{
                themeShort,
                en ? "EN" : "PL",
                snapOn ? (en ? "ON" : "WŁ") : (en ? "OFF" : "WYŁ"),
                durSec + "s",
                Math.max(0, batInfo.pct) + "% " + Math.round(batInfo.tempC) + "°"
        };

        // 5 spacious rows (y: 21..106, 17px each!)
        for (int i = 0; i < 5; i++) {
            float top = 21f + i * 17f;
            boolean sel = (i == cur);
            if (sel) {
                p.setColor(isEsc ? 0xFF0A2E17 : selBg);
                c.drawRect(3, top, 125, top + 15, p);
                p.setColor(acc);
                c.drawRect(3, top, 6, top + 15, p);
            }
            monoP.setFakeBoldText(true); monoP.setTextSize(8.5f);
            monoP.setTextAlign(Paint.Align.LEFT);
            monoP.setColor(sel ? (isEsc ? 0xFFC8FFD8 : selTxt) : ink);
            c.drawText(labels[i], 9, top + 11.2f, monoP);

            monoP.setTextAlign(Paint.Align.RIGHT);
            monoP.setColor(sel ? (isEsc ? 0xFFFACC15 : selTxt) : muted);
            c.drawText(clip(vals[i], monoP, 62), 122, top + 11.2f, monoP);
        }

        // Bottom hint bar
        p.setColor(muted); c.drawRect(4, 111, 124, 112, p);
        monoP.setColor(muted); monoP.setTextSize(7.6f); monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(en ? "VOL± MOVE · ● SET · HOLD MENU" : "VOL± WYBÓR · ● ZMIEŃ · MENU", 64, 123, monoP);
    }

    /** Shared Escape '97 CRT corner targeting brackets helper. */
    private void drawCornerBrackets(Canvas c, float l, float t, float r, float b, int col, float len) {
        p.setColor(col);
        c.drawRect(l, t, l + len, t + 1.4f, p); c.drawRect(l, t, l + 1.4f, t + len, p);
        c.drawRect(r - len, t, r, t + 1.4f, p); c.drawRect(r - 1.4f, t, r, t + len, p);
        c.drawRect(l, b - 1.4f, l + len, b, p); c.drawRect(l, b - len, l + 1.4f, b, p);
        c.drawRect(r - len, b - 1.4f, r, b, p); c.drawRect(r - 1.4f, b - len, r, b, p);
    }

    /** Shared Escape '97 inverted tactical command bar with crimson left notch. */
    private void drawEscapeActionBar(Canvas c, float l, float t, float r, float b,
                                     int barBg, int barTxt, int notchCol, String label) {
        p.setColor(barBg); c.drawRect(l, t, r, b, p);
        p.setColor(notchCol); c.drawRect(l, t, l + 3.5f, b, p);
        monoP.setColor(barTxt); monoP.setFakeBoldText(true); monoP.setTextSize(9.2f);
        monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(clip(label, monoP, (r - l) - 10), (l + r) * 0.5f + 1.5f, b - 4.2f, monoP);
    }

    // =========================================================================
    // 1. NOKIA 3310 1-BIT LCD
    // =========================================================================
    private void renderNokia(Canvas c) {
        final int BG = 0xFF98B57C, BG2 = 0xFF8AA86E, INK = 0xFF162412;
        boolean hasWp = drawThemeWallpaperBg(c, BG, true);
        if (!hasWp) {
            p.setColor(BG2);
            for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, p);
        }

        // Top bar
        p.setColor(INK);
        c.drawRect(4, 11, 6, 14, p);
        c.drawRect(7, 9, 9, 14, p);
        c.drawRect(10, 7, 12, 14, p);
        c.drawRect(13, 5, 15, 14, p);

        monoP.setColor(INK); monoP.setFakeBoldText(true); monoP.setTextSize(10f); monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(timeFmt.format(new Date()), 64, 12, monoP);
        drawMiniBattery(c, 106, 5, INK, INK, batteryPct);
        c.drawRect(3, 16, 125, 18, p);

        if (emptyMode) {
            drawDotClock(c, timeFmt.format(new Date()), 64, 44, 4, 1, INK, false);
            monoP.setTextAlign(Paint.Align.CENTER); monoP.setTextSize(10f);
            c.drawText(dateFmt.format(new Date()), 64, 84, monoP);
            c.drawRect(22, 95, 106, 96, p);
            c.drawText(AppConfig.tr(getContext(), "BRAK NOWYCH", "NO ALERTS"), 64, 110, monoP);
            return;
        }

        // Inverted ribbon + app icon
        c.drawRect(4, 21, 114, 35, p);
        drawAppIcon(c, 6, 22, 12, true, BG);
        monoP.setColor(BG); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(9.5f);
        c.drawText(clip(appName.toUpperCase(Locale.getDefault()), monoP, 90), 21, 31, monoP);

        monoP.setColor(INK); monoP.setTextSize(11.5f);
        c.drawText(clip(sender, monoP, 108), 5, 49, monoP);

        monoP.setFakeBoldText(false); monoP.setTextSize(10.5f);
        drawLines(c, wrap(message, monoP, 108, 4), 5, 64, 13, monoP);
        monoP.setFakeBoldText(true);

        if (total > 1) {
            p.setColor(INK);
            c.drawRect(120, 21, 121, 113, p);
            int sh = Math.max(8, 92 / total);
            int sy = 21 + (index * (92 - sh)) / Math.max(1, total - 1);
            c.drawRect(118, sy, 123, sy + sh, p);

            drawDitherLine(c, 4, 117, 120, INK);
            drawSquarePips(c, 120, INK, INK, 4, 4);
        }
    }

    // =========================================================================
    // 2. CASIO F-91W / G-SHOCK SILVER LCD
    // =========================================================================
    private void renderCasio(Canvas c) {
        final int LCD = 0xFFC5CBBD, GHOST = 0xFFB3BAAB, INK = 0xFF1A1E1A, BLUE = 0xFF1D3C78, RED = 0xFFB91C1C;
        drawThemeWallpaperBg(c, LCD, true);
        strokeP.setColor(BLUE); strokeP.setStrokeWidth(1f);
        c.drawRect(2, 2, 125, 125, strokeP);

        monoP.setFakeBoldText(true); monoP.setTextSize(8.5f);
        monoP.setColor(INK); monoP.setTextAlign(Paint.Align.LEFT); c.drawText("24H", 5, 12, monoP);
        monoP.setColor(RED); c.drawText("●", 24, 12, monoP);
        monoP.setColor(INK); monoP.setTextAlign(Paint.Align.CENTER); c.drawText(timeFmt.format(new Date()), 64, 12, monoP);
        monoP.setTextAlign(Paint.Align.RIGHT); c.drawText("B:" + Math.max(0, batteryPct), 122, 12, monoP);
        p.setColor(INK); c.drawRect(4, 15, 124, 16, p);

        if (emptyMode) {
            String t = timeFmt.format(new Date());
            if (t.length() >= 5) {
                draw7Seg(c, t.charAt(0), 14, 40, 20, 38, 4, INK, GHOST);
                draw7Seg(c, t.charAt(1), 38, 40, 20, 38, 4, INK, GHOST);
                p.setColor(INK); c.drawRect(62, 50, 66, 54, p); c.drawRect(62, 64, 66, 68, p);
                draw7Seg(c, t.charAt(3), 70, 40, 20, 38, 4, INK, GHOST);
                draw7Seg(c, t.charAt(4), 94, 40, 20, 38, 4, INK, GHOST);
            }
            p.setColor(INK); c.drawRect(10, 88, 118, 89, p);
            monoP.setTextAlign(Paint.Align.CENTER); monoP.setTextSize(10f); monoP.setColor(INK);
            c.drawText(dateFmt.format(new Date()), 64, 104, monoP);
            monoP.setColor(GHOST); monoP.setTextSize(8.5f);
            c.drawText("ALM  SIG  MSG", 64, 117, monoP);
            return;
        }

        strokeP.setColor(INK); c.drawRect(6, 19, 113, 34, strokeP);
        p.setColor(INK); c.drawRect(6, 19, 23, 34, p);
        drawAppIcon(c, 8, 20, 13, true, LCD);

        monoP.setColor(INK); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(10f);
        c.drawText(clip(sender, monoP, 84), 27, 30, monoP);

        monoP.setFakeBoldText(false); monoP.setTextSize(10.5f);
        drawLines(c, wrap(message, monoP, 106, 4), 7, 49, 14, monoP);
        monoP.setFakeBoldText(true);

        if (total > 1) {
            int maxBars = Math.min(total, 5);
            int act = (total <= 5) ? index : (index * maxBars) / total;
            for (int i = 0; i < maxBars; i++) {
                p.setColor(i == act ? INK : GHOST);
                c.drawRect(118, 20 + i * 18, 123, 34 + i * 18, p);
            }
            p.setColor(INK); c.drawRect(5, 113, 123, 114, p);
            int segW = 112 / maxBars;
            for (int i = 0; i < maxBars; i++) {
                p.setColor(i == act ? INK : GHOST);
                c.drawRect(8 + i * segW, 117, 8 + (i + 1) * segW - 3, 122, p);
            }
        }
    }

    // =========================================================================
    // 3. CLASSIC MAC OS 1984 (SYSTEM 7)
    // =========================================================================
    private void renderMac84(Canvas c) {
        final int WHITE = 0xFFF3F3F0, BLACK = 0xFF111111;
        boolean hasWp = drawThemeWallpaperBg(c, WHITE, true);
        if (!hasWp) drawDitherRect(c, 0, 15, 128, 113, BLACK);

        // Classic Mac menu bar
        p.setColor(WHITE); c.drawRect(0, 0, 128, 15, p);
        p.setColor(BLACK); c.drawRect(0, 15, 128, 16, p);
        monoP.setColor(BLACK); monoP.setFakeBoldText(true); monoP.setTextSize(9.5f);
        monoP.setTextAlign(Paint.Align.LEFT); c.drawText(timeFmt.format(new Date()), 5, 11, monoP);
        monoP.setTextAlign(Paint.Align.RIGHT); c.drawText(Math.max(0, batteryPct) + "%", 123, 11, monoP);

        // Hard drop-shadowed window
        int wx = 5, wy = 20, ww = 116, wh = 101;
        p.setColor(BLACK); c.drawRect(wx + 2, wy + 2, wx + ww + 2, wy + wh + 2, p);
        p.setColor(WHITE); c.drawRect(wx, wy, wx + ww, wy + wh, p);
        strokeP.setColor(BLACK); strokeP.setStrokeWidth(1f); c.drawRect(wx, wy, wx + ww, wy + wh, strokeP);

        // Iconic horizontal striped title bar
        int th = 14;
        p.setColor(BLACK);
        for (int sy = wy + 3; sy < wy + th - 2; sy += 2) c.drawRect(wx + 3, sy, wx + ww - 3, sy + 1, p);
        p.setColor(WHITE); c.drawRect(wx + 5, wy + 2, wx + 15, wy + 12, p);
        c.drawRect(wx + 6, wy + 3, wx + 13, wy + 10, strokeP);

        String titleStr = emptyMode ? "Clock" : appName;
        monoP.setTextSize(9f); monoP.setTextAlign(Paint.Align.CENTER);
        float tw = Math.min(76f, monoP.measureText(titleStr) + 8f);
        p.setColor(WHITE); c.drawRect(wx + (ww - tw) / 2f, wy + 2, wx + (ww + tw) / 2f, wy + 12, p);
        c.drawText(clip(titleStr, monoP, 70), wx + ww / 2f, wy + 10, monoP);
        p.setColor(BLACK); c.drawRect(wx, wy + th, wx + ww, wy + th + 1, p);

        if (emptyMode) {
            monoP.setTextSize(22f); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(timeFmt.format(new Date()), wx + ww / 2f, wy + 55, monoP);
            monoP.setTextSize(10f);
            c.drawText(dateFmt.format(new Date()), wx + ww / 2f, wy + 73, monoP);
            monoP.setTextSize(9f);
            c.drawText("0 unread", wx + ww / 2f, wy + 90, monoP);
            return;
        }

        int contentW = ww - (total > 1 ? 15 : 8);
        if (total > 1) {
            int sbx = wx + ww - 11;
            p.setColor(BLACK); c.drawRect(sbx, wy + th, sbx + 1, wy + wh, p);
            drawDitherRect(c, sbx + 1, wy + th + 1, 9, wh - th - 2, BLACK);
            int trackH = wh - th - 6;
            int thumbH = Math.max(12, trackH / total);
            int ty = wy + th + 3 + (index * (trackH - thumbH)) / Math.max(1, total - 1);
            p.setColor(WHITE); c.drawRect(sbx + 2, ty, sbx + 9, ty + thumbH, p);
            c.drawRect(sbx + 1, ty, sbx + 9, ty + thumbH, strokeP);
        }

        drawAppIcon(c, wx + 5, wy + th + 4, 13, false, BLACK);
        tp.setColor(BLACK); tp.setFakeBoldText(true); tp.setTextSize(11.5f); tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(sender, tp, contentW - 18), wx + 21, wy + th + 14, tp);
        p.setColor(BLACK); c.drawRect(wx + 4, wy + th + 19, wx + contentW + 2, wy + th + 20, p);

        tp.setFakeBoldText(false); tp.setTextSize(10.5f);
        drawLines(c, wrap(message, tp, contentW - 4, 4), wx + 5, wy + th + 33, 13, tp);
    }

    // =========================================================================
    // 4. NOTHING / TEENAGE ENGINEERING DOT-MATRIX
    // =========================================================================
    private void renderNothing(Canvas c) {
        final int BG = 0xFF000000, FG = 0xFFFFFFFF, MUTED = 0xFF737373, RED = 0xFFFF2D20;
        drawThemeWallpaperBg(c, BG, false);

        p.setColor(emptyMode ? MUTED : RED);
        c.drawCircle(8, 9, 3, p);

        monoP.setColor(FG); monoP.setFakeBoldText(true); monoP.setTextSize(10f); monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(timeFmt.format(new Date()), 16, 12, monoP);

        int bars = batteryPct >= 80 ? 4 : (batteryPct >= 50 ? 3 : (batteryPct >= 25 ? 2 : 1));
        for (int i = 0; i < 4; i++) {
            p.setColor(i < bars ? FG : 0xFF333333);
            c.drawCircle(103 + i * 6, 9, 2, p);
        }
        drawDitherLine(c, 4, 17, 120, 0xFF444444);

        if (emptyMode) {
            drawDotClock(c, timeFmt.format(new Date()), 64, 44, 4, 2, FG, true);
            monoP.setColor(MUTED); monoP.setTextSize(9.5f); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(dateFmt.format(new Date()), 64, 88, monoP);
            monoP.setColor(0xFF444444);
            c.drawText("CLEAR", 64, 108, monoP);
            return;
        }

        drawAppIcon(c, 6, 22, 13, false, FG);
        monoP.setColor(MUTED); monoP.setTextSize(9f); monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(appName.toUpperCase(Locale.getDefault()), monoP, 98), 23, 32, monoP);

        tp.setColor(FG); tp.setFakeBoldText(true); tp.setTextSize(13.5f); tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(sender, tp, 114), 6, 51, tp);

        tp.setColor(0xFFD4D4D4); tp.setFakeBoldText(false); tp.setTextSize(11f);
        drawLines(c, wrap(message, tp, 114, 3), 6, 68, 14, tp);

        if (total > 1) {
            drawDitherLine(c, 4, 113, 120, 0xFF333333);
            int maxD = Math.min(total, 8);
            int act = (total <= 8) ? index : (index * maxD) / total;
            float sx = 64f - ((maxD - 1) * 10f) / 2f;
            for (int i = 0; i < maxD; i++) {
                p.setColor(i == act ? RED : 0xFF444444);
                c.drawCircle(sx + i * 10f, 121, i == act ? 3f : 2f, p);
            }
        }
    }

    // =========================================================================
    // 5. PAGER AMBER VFD
    // =========================================================================
    private void renderPager(Canvas c) {
        final int BG = 0xFF080500, AMB = 0xFFFF9F1C, BRIGHT = 0xFFFFD166, DIM = 0xFF6E4106;
        drawThemeWallpaperBg(c, BG, false);

        monoP.setColor(AMB); monoP.setFakeBoldText(true); monoP.setTextSize(10f);
        monoP.setTextAlign(Paint.Align.LEFT); c.drawText(timeFmt.format(new Date()), 5, 12, monoP);
        monoP.setTextAlign(Paint.Align.RIGHT); c.drawText("BAT:" + Math.max(0, batteryPct) + "%", 123, 12, monoP);
        p.setColor(DIM); c.drawRect(4, 16, 124, 17, p);

        if (emptyMode) {
            drawDotClock(c, timeFmt.format(new Date()), 64, 42, 4, 1, AMB, false);
            p.setColor(DIM); c.drawRect(16, 76, 112, 77, p);
            monoP.setColor(AMB); monoP.setTextAlign(Paint.Align.CENTER); monoP.setTextSize(9.5f);
            c.drawText("[ STANDBY · 0 MSG ]", 64, 94, monoP);
            return;
        }

        drawAppIcon(c, 5, 21, 13, false, AMB);
        monoP.setColor(BRIGHT); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(10f);
        c.drawText(clip(appName.toUpperCase(Locale.getDefault()) + " · " + sender, monoP, 95), 21, 31, monoP);
        p.setColor(DIM); c.drawRect(4, 37, 115, 38, p);

        monoP.setColor(AMB); monoP.setFakeBoldText(false); monoP.setTextSize(10.8f);
        drawLines(c, wrap(message, monoP, 110, 4), 5, 53, 14, monoP);
        monoP.setFakeBoldText(true);

        if (total > 1) {
            int maxB = Math.min(total, 5);
            int act = (total <= 5) ? index : (index * maxB) / total;
            for (int i = 0; i < maxB; i++) {
                p.setColor(i == act ? BRIGHT : DIM);
                c.drawRect(120, 22 + i * 18, 124, 36 + i * 18, p);
            }
            p.setColor(DIM); c.drawRect(4, 116, 124, 117, p);
            int sw = 114 / maxB;
            for (int i = 0; i < maxB; i++) {
                p.setColor(i == act ? BRIGHT : DIM);
                c.drawRect(7 + i * sw, 120, 7 + (i + 1) * sw - 4, 123, p);
            }
        }
    }

    // =========================================================================
    // 6. PLAYDATE / KEITAI 1-BIT PAPER
    // =========================================================================
    private void renderPlaydate(Canvas c) {
        final int PAPER = 0xFFE5E1D4, INK = 0xFF161614;
        drawThemeWallpaperBg(c, PAPER, true);

        monoP.setColor(INK); monoP.setFakeBoldText(true); monoP.setTextSize(10f);
        monoP.setTextAlign(Paint.Align.LEFT); c.drawText(timeFmt.format(new Date()), 5, 11, monoP);
        monoP.setTextAlign(Paint.Align.RIGHT); c.drawText(Math.max(0, batteryPct) + "%", 123, 11, monoP);
        p.setColor(INK); c.drawRect(0, 15, 128, 17, p);

        if (emptyMode) {
            drawDitherRect(c, 14, 34, 102, 62, INK);
            p.setColor(PAPER); c.drawRect(10, 30, 112, 92, p);
            strokeP.setColor(INK); strokeP.setStrokeWidth(2f); c.drawRect(10, 30, 112, 92, strokeP);
            drawDotClock(c, timeFmt.format(new Date()), 61, 44, 4, 1, INK, false);
            monoP.setTextAlign(Paint.Align.CENTER); monoP.setTextSize(9f);
            c.drawText("NO NEW MAIL", 61, 84, monoP);
            return;
        }

        // Dithered shadow + crisp black-bordered card
        drawDitherRect(c, 8, 24, 108, 86, INK);
        p.setColor(PAPER); c.drawRect(5, 21, 113, 107, p);
        strokeP.setColor(INK); strokeP.setStrokeWidth(2f); c.drawRect(5, 21, 113, 107, strokeP);

        p.setColor(INK); c.drawRect(5, 21, 113, 36, p);
        drawAppIcon(c, 8, 22, 12, true, PAPER);
        monoP.setColor(PAPER); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(9.5f);
        c.drawText(clip(appName, monoP, 86), 23, 32, monoP);

        tp.setColor(INK); tp.setFakeBoldText(true); tp.setTextSize(12f); tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(sender, tp, 98), 10, 50, tp);

        tp.setFakeBoldText(false); tp.setTextSize(11f);
        drawLines(c, wrap(message, tp, 98, 3), 10, 65, 13, tp);

        if (total > 1) {
            drawDitherRect(c, 120, 22, 3, 86, INK);
            int ph = Math.max(10, 86 / total);
            int py = 22 + (index * (86 - ph)) / Math.max(1, total - 1);
            p.setColor(INK); c.drawRect(119, py, 124, py + ph, p);
            drawSquarePips(c, 118, INK, INK, 5, 5);
        }
    }

    // =========================================================================
    // 7. LEICA / BRAUN MINIMAL
    // =========================================================================
    private void renderLeica(Canvas c) {
        final int BG = 0xFF000000, IVORY = 0xFFF5F0E6, MUTED = 0xFF78736A, BRASS = 0xFFD4A359;
        drawThemeWallpaperBg(c, BG, false);

        tp.setTypeface(Typeface.SERIF); tp.setFakeBoldText(false); tp.setTextSize(10f); tp.setColor(MUTED);
        tp.setTextAlign(Paint.Align.LEFT); c.drawText(timeFmt.format(new Date()), 8, 13, tp);
        tp.setTextAlign(Paint.Align.RIGHT); c.drawText(String.valueOf(Math.max(0, batteryPct)), 120, 13, tp);
        p.setColor(0xFF24221E); c.drawRect(8, 17, 120, 18, p);

        if (emptyMode) {
            tp.setColor(IVORY); tp.setTextSize(30f); tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(timeFmt.format(new Date()), 64, 68, tp);
            p.setColor(BRASS); c.drawRect(54, 77, 74, 78, p);
            tp.setColor(MUTED); tp.setTextSize(10f);
            c.drawText(dateFmt.format(new Date()), 64, 95, tp);
            tp.setTypeface(Typeface.DEFAULT);
            return;
        }

        p.setColor(BRASS); c.drawCircle(11, 30, 2.2f, p);
        tp.setTypeface(Typeface.DEFAULT); tp.setColor(MUTED); tp.setTextSize(9f); tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(appName.toUpperCase(Locale.getDefault()), tp, 100), 18, 33, tp);

        tp.setTypeface(Typeface.SERIF); tp.setColor(IVORY); tp.setFakeBoldText(true); tp.setTextSize(13.5f);
        c.drawText(clip(sender, tp, 112), 8, 53, tp);

        tp.setTypeface(Typeface.DEFAULT); tp.setColor(0xFFCFC9BE); tp.setFakeBoldText(false); tp.setTextSize(11f);
        drawLines(c, wrap(message, tp, 112, 3), 8, 71, 14, tp);

        if (total > 1) {
            p.setColor(0xFF24221E); c.drawRect(8, 119, 120, 121, p);
            float seg = 112f / total;
            p.setColor(BRASS); c.drawRect(8 + index * seg, 119, 8 + (index + 1) * seg, 121, p);
        }
    }

    // =========================================================================
    // 8. JAPANESE KEITAI 2004 (DOCOMO CYAN VFD)
    // =========================================================================
    private void renderKeitai(Canvas c) {
        final int BG = 0xFF000408, CYAN = 0xFF38E8FF, DIM = 0xFF0D4A57, PINK = 0xFFFF4D94;
        drawThemeWallpaperBg(c, BG, false);

        // Keitai antenna + bars
        p.setColor(CYAN);
        c.drawRect(5, 5, 6, 13, p); c.drawRect(4, 5, 7, 7, p);
        c.drawRect(8, 10, 10, 13, p); c.drawRect(11, 8, 13, 13, p); c.drawRect(14, 6, 16, 13, p);

        monoP.setColor(CYAN); monoP.setFakeBoldText(true); monoP.setTextSize(10f); monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText(timeFmt.format(new Date()), 64, 12, monoP);

        if (!emptyMode) {
            p.setColor(PINK); c.drawRect(91, 6, 99, 12, p);
            p.setColor(BG); c.drawRect(93, 7, 97, 9, p);
        }
        drawMiniBattery(c, 105, 5, CYAN, CYAN, batteryPct);
        p.setColor(DIM); c.drawRect(4, 16, 124, 17, p);

        if (emptyMode) {
            monoP.setColor(CYAN); monoP.setTextSize(26f); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(timeFmt.format(new Date()), 64, 64, monoP);
            p.setColor(DIM); c.drawRect(20, 73, 108, 74, p);
            monoP.setTextSize(10f); c.drawText(dateFmt.format(new Date()), 64, 89, monoP);
            monoP.setColor(PINK); monoP.setTextSize(9f); c.drawText("0 MAIL", 64, 107, monoP);
            return;
        }

        p.setColor(0xFF051E26); c.drawRect(4, 21, 115, 37, p);
        p.setColor(PINK); c.drawRect(4, 21, 7, 37, p);
        drawAppIcon(c, 10, 23, 12, false, CYAN);
        monoP.setColor(CYAN); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(9.5f);
        c.drawText(clip(appName.toUpperCase(Locale.getDefault()), monoP, 88), 25, 33, monoP);

        tp.setColor(Color.WHITE); tp.setFakeBoldText(true); tp.setTextSize(12f); tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(sender, tp, 108), 6, 52, tp);

        tp.setColor(CYAN); tp.setFakeBoldText(false); tp.setTextSize(11f);
        drawLines(c, wrap(message, tp, 108, 4), 6, 67, 13, tp);

        if (total > 1) {
            int maxB = Math.min(total, 5);
            int act = (total <= 5) ? index : (index * maxB) / total;
            for (int i = 0; i < maxB; i++) {
                p.setColor(i == act ? PINK : DIM);
                c.drawRect(120, 22 + i * 18, 124, 36 + i * 18, p);
            }
            p.setColor(DIM); c.drawRect(4, 116, 124, 117, p);
            int sw = 114 / maxB;
            for (int i = 0; i < maxB; i++) {
                p.setColor(i == act ? CYAN : DIM);
                c.drawRect(7 + i * sw, 120, 7 + (i + 1) * sw - 4, 123, p);
            }
        }
    }

    // =========================================================================
    // 9. ESCAPE FROM NEW YORK (1981 / USPF-97 MANHATTAN CRT)
    // =========================================================================
    private void renderEscape97(Canvas c) {
        final int BG = 0xFF000502, SCAN = 0xFF05180B, GREEN = 0xFF33FF66,
                BRIGHT = 0xFFB8FFCC, DIM = 0xFF0E5A27, RED = 0xFFFF2A2A, GHOST_RED = 0xFF280606;
        boolean hasWp = drawThemeWallpaperBg(c, BG, false);
        if (!hasWp) {
            p.setColor(SCAN);
            for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, p);
        }

        // Top tactical CRT header with unmistakable Sound Profile badge (DZWONEK / WIBRACJE / CICHY)
        monoP.setFakeBoldText(true); monoP.setTextSize(8.5f);
        monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText(emptyMode ? "USPF·97" : timeFmt.format(new Date()), 4, 11, monoP);

        if (!emptyMode) {
            // Crisp weather icon + temperature right in the notification top bar!
            if (CoverWeather.hasData) {
                int wt = CoverWeather.getCurrentIconType();
                int wCol = (wt == CoverWeather.ICON_SUN) ? 0xFFFACC15
                        : ((wt == CoverWeather.ICON_RAIN || wt == CoverWeather.ICON_SNOW) ? 0xFF38E8FF : GREEN);
                drawWeatherGlyph(c, wt, 42, 4, 1, wCol, 0xFF38E8FF);
                monoP.setColor(BRIGHT); monoP.setTextAlign(Paint.Align.LEFT);
                c.drawText(CoverWeather.tempC + "°", 52, 11, monoP);
            } else {
                monoP.setColor(RED); monoP.setTextAlign(Paint.Align.CENTER);
                c.drawText("ALERT", 60, 11, monoP);
            }
        } else {
            // Unmistakable live ringer status pill (compact so exact battery % fits cleanly on right!)
            boolean isSil = "CICHY".equals(ringerLabel) || "SILENT".equals(ringerLabel);
            boolean isVib = "WIBRACJE".equals(ringerLabel) || "VIBRATE".equals(ringerLabel);
            if (isSil) {
                p.setColor(RED); c.drawRect(44, 2.5f, 88, 13, p);
                monoP.setColor(0xFFFFFFFF); monoP.setTextAlign(Paint.Align.CENTER);
                c.drawText("✕ " + Lang.t(getContext(), "tools", "ringer_short_sil"), 66, 10.8f, monoP);
            } else if (isVib) {
                p.setColor(0xFF423200); c.drawRect(44, 2.5f, 88, 13, p);
                strokeP.setColor(0xFFFACC15); strokeP.setStrokeWidth(0.9f);
                c.drawRect(44, 2.5f, 88, 13, strokeP);
                monoP.setColor(0xFFFACC15); monoP.setTextAlign(Paint.Align.CENTER);
                c.drawText("≋ " + Lang.t(getContext(), "tools", "ringer_short_vib"), 66, 10.8f, monoP);
            } else {
                p.setColor(0xFF072B14); c.drawRect(44, 2.5f, 88, 13, p);
                strokeP.setColor(GREEN); strokeP.setStrokeWidth(0.8f);
                c.drawRect(44, 2.5f, 88, 13, strokeP);
                monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.CENTER);
                c.drawText("♪ " + Lang.t(getContext(), "tools", "ringer_short_ring"), 66, 10.8f, monoP);
            }
        }
        drawMiniBattery(c, 105, 4, GREEN, GREEN, batteryPct);
        p.setColor(DIM); c.drawRect(3, 15, 125, 16, p);

        if (emptyMode) {
            // Corner targeting brackets around Snake Plissken 7-segment red wrist clock!
            p.setColor(GREEN);
            c.drawRect(8, 22, 18, 24, p); c.drawRect(8, 22, 10, 32, p);
            c.drawRect(110, 22, 120, 24, p); c.drawRect(118, 22, 120, 32, p);
            c.drawRect(8, 66, 18, 68, p); c.drawRect(8, 58, 10, 68, p);
            c.drawRect(110, 66, 120, 68, p); c.drawRect(118, 58, 120, 68, p);

            String now = timeFmt.format(new Date());
            draw7Seg(c, now.charAt(0), 16, 30, 17, 30, 3, RED, GHOST_RED);
            draw7Seg(c, now.charAt(1), 37, 30, 17, 30, 3, RED, GHOST_RED);
            p.setColor(RED); c.drawRect(62, 37, 66, 41, p); c.drawRect(62, 49, 66, 53, p);
            draw7Seg(c, now.charAt(3), 73, 30, 17, 30, 3, RED, GHOST_RED);
            draw7Seg(c, now.charAt(4), 94, 30, 17, 30, 3, RED, GHOST_RED);

            // Wireframe Manhattan '97 skyline silhouette (replaced by user's custom wallpaper/GIF/video when set!)
            if (!hasWp) {
                strokeP.setColor(GREEN); strokeP.setStrokeWidth(1f);
                int baseY = 104;
                int[][] bldgs = {
                        {8, 92, 16, baseY}, {18, 86, 28, baseY}, {30, 94, 39, baseY},
                        {43, 74, 53, baseY}, {56, 74, 66, baseY}, // Iconic Twin Towers silhouette
                        {70, 88, 82, baseY}, {84, 80, 93, baseY}, {95, 91, 106, baseY}, {108, 85, 118, baseY}
                };
                for (int[] b : bldgs) {
                    p.setColor(0xFF062210);
                    c.drawRect(b[0], b[1], b[2], b[3], p);
                    c.drawRect(b[0], b[1], b[2], b[3], strokeP);
                }
                // Twin tower spire + horizon vector line
                p.setColor(GREEN);
                c.drawRect(47, 69, 49, 74, p);
                c.drawRect(4, baseY, 124, baseY + 1, p);
                // Perspective grid lines beneath horizon
                strokeP.setColor(DIM);
                c.drawLine(64, baseY, 12, 127, strokeP);
                c.drawLine(64, baseY, 44, 127, strokeP);
                c.drawLine(64, baseY, 84, 127, strokeP);
                c.drawLine(64, baseY, 116, 127, strokeP);
            }

            // Conditional Alarm Bell icon + time ONLY when Alarm is armed (hidden when OFF!)
            if (CoverAlarm.enabled) {
                drawAlarmBellGlyph(c, 74, 71, 1, 0xFFFACC15);
                monoP.setColor(0xFFFACC15); monoP.setFakeBoldText(true); monoP.setTextSize(8f);
                monoP.setTextAlign(Paint.Align.LEFT);
                c.drawText(CoverAlarm.getTimeString(), 84, 77.5f, monoP);
            }

            if (CoverWeather.hasData) {
                int wt = CoverWeather.getCurrentIconType();
                int wCol = (wt == CoverWeather.ICON_SUN) ? 0xFFFACC15
                        : ((wt == CoverWeather.ICON_RAIN || wt == CoverWeather.ICON_SNOW) ? 0xFF38E8FF : GREEN);
                drawWeatherGlyph(c, wt, 12, 113, 1, wCol, 0xFF38E8FF);
                monoP.setColor(BRIGHT); monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.LEFT);
                c.drawText(CoverWeather.tempC + "°C", 23, 121, monoP);
                monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.RIGHT);
                c.drawText(dateFmt.format(new Date()), 120, 121, monoP);
            } else {
                monoP.setColor(BRIGHT); monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.CENTER);
                c.drawText("NY-97 · " + dateFmt.format(new Date()), 64, 121, monoP);
            }
            return;
        }

        // Notification terminal frame with crimson header tag
        strokeP.setColor(DIM); strokeP.setStrokeWidth(1f);
        c.drawRect(4, 20, 116, 118, strokeP);
        // Corner bright brackets
        p.setColor(GREEN);
        c.drawRect(4, 20, 11, 21.5f, p); c.drawRect(4, 20, 5.5f, 27, p);
        c.drawRect(109, 20, 116, 21.5f, p); c.drawRect(114.5f, 20, 116, 27, p);
        c.drawRect(4, 116.5f, 11, 118, p); c.drawRect(4, 111, 5.5f, 118, p);
        c.drawRect(109, 116.5f, 116, 118, p); c.drawRect(114.5f, 111, 116, 118, p);

        p.setColor(0xFF2E0606); c.drawRect(5, 21, 115, 36, p);
        p.setColor(RED); c.drawRect(5, 21, 8, 36, p);
        drawAppIcon(c, 11, 22.5f, 12, true, GREEN);
        monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(9.5f);
        c.drawText(clip("// " + appName.toUpperCase(Locale.getDefault()), monoP, 86), 25, 32, monoP);

        tp.setTypeface(monoP.getTypeface()); tp.setColor(BRIGHT); tp.setFakeBoldText(true); tp.setTextSize(12f);
        tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(clip(sender, tp, 102), 8, 51, tp);

        tp.setColor(GREEN); tp.setFakeBoldText(false); tp.setTextSize(11f);
        drawLines(c, wrap(message, tp, 102, 4), 8, 66, 13, tp);
        tp.setTypeface(Typeface.DEFAULT);

        if (total > 1) {
            int maxB = Math.min(total, 6);
            int act = (total <= 6) ? index : (index * maxB) / total;
            for (int i = 0; i < maxB; i++) {
                p.setColor(i == act ? RED : DIM);
                c.drawRect(120, 22 + i * 16, 124, 34 + i * 16, p);
            }
        }
    }

    // =========================================================================
    // ESCAPE FROM NEW YORK (1981) OFFLINE VECTOR GPS HUD (128x128)
    // =========================================================================
    private void renderGpsScreen(Canvas c) {
        final int BG = 0xFF000603, SCAN = 0xFF04140A, GRID = 0xFF05180C,
                GREEN = 0xFF33FF66, BRIGHT = 0xFFC8FFD8, DIM = 0xFF105C28,
                RED = 0xFFFF2A2A, AMBER = 0xFFFACC15;

        p.setColor(BG); c.drawRect(0, 0, 128, 128, p);

        final boolean enGps = AppConfig.isEn(getContext());
        if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_OFFLINE) {
            p.setColor(SCAN);
            for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, p);
            p.setColor(0xFF072111); c.drawRect(0, 0, 128, 15, p);
            monoP.setFakeBoldText(true); monoP.setTextSize(9f);
            monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(enGps ? "OFFLINE MAPS" : "MAPY OFFLINE", 4, 11, monoP);
            p.setColor(DIM); c.drawRect(0, 15, 128, 16, p);

            java.util.List<OfflineVectorMap.MapRegion> regs = OfflineVectorMap.getUserRegions(getContext());
            OfflineVectorMap.MapRegion here = OfflineVectorMap.findRegionFor(getContext(), CoverGpsEngine.lat, CoverGpsEngine.lon);
            monoP.setTextSize(8f); monoP.setColor(BRIGHT);
            c.drawText((enGps ? "Loaded: " : "Wgrane: ") + regs.size() + (enGps ? " maps" : " map"), 5, 27, monoP);
            monoP.setColor(here != null ? GREEN : RED);
            c.drawText(clip((enGps ? "Here: " : "Tu: ") + (here != null ? here.name : (enGps ? "NO MAP" : "BRAK MAPY")), monoP, 118), 5, 38, monoP);

            strokeP.setColor(CoverGpsEngine.downloadBusy ? AMBER : GREEN); strokeP.setStrokeWidth(1f);
            c.drawRect(4, 44, 124, 64, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER); monoP.setColor(CoverGpsEngine.downloadBusy ? AMBER : BRIGHT);
            monoP.setTextSize(8.6f);
            c.drawText(CoverGpsEngine.downloadBusy ? (enGps ? "DOWNLOADING..." : "POBIERAM...")
                    : (enGps ? "Vol+  GET LOCAL MAP" : "Vol+  POBIERZ OKOLICĘ"), 64, 53, monoP);
            monoP.setTextSize(7.4f); monoP.setColor(GREEN);
            c.drawText(enGps ? "5 km radius around you" : "promień 5 km wokół Ciebie", 64, 61, monoP);

            strokeP.setColor(GREEN);
            c.drawRect(4, 68, 124, 88, strokeP);
            monoP.setTextSize(8.6f); monoP.setColor(BRIGHT);
            c.drawText(enGps ? "Vol−  BROWSE MAP" : "Vol−  PRZEGLĄDAJ MAPĘ", 64, 77, monoP);
            monoP.setTextSize(7.4f); monoP.setColor(GREEN);
            c.drawText(enGps ? "Vol± pan · ● axis/zoom" : "Vol± przesuw · ● oś/zoom", 64, 85, monoP);

            String msg = CoverGpsEngine.downloadMsg;
            monoP.setColor(CoverGpsEngine.downloadBusy ? AMBER : GREEN);
            if (msg != null && !msg.isEmpty()) c.drawText(clip(msg, monoP, 120), 64, 100, monoP);
            monoP.setColor(DIM);
            c.drawText(enGps ? "● back to map" : "● wróć do mapy", 64, 120, monoP);
            return;
        }

        if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_TELEMETRY) {
            // CRT scanlines
            p.setColor(SCAN);
            for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, p);

            // Header
            p.setColor(0xFF072111); c.drawRect(0, 0, 128, 15, p);
            monoP.setFakeBoldText(true); monoP.setTextSize(9f);
            monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText("USPF·GPS", 4, 11, monoP);
            monoP.setColor(CoverGpsEngine.isGpsLocked ? BRIGHT : RED);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText("SAT " + CoverGpsEngine.satsUsed + "/" + CoverGpsEngine.satsVisible, 124, 11, monoP);
            p.setColor(DIM); c.drawRect(0, 15, 128, 16, p);

            // Coordinates block
            strokeP.setColor(DIM); strokeP.setStrokeWidth(1f);
            c.drawRect(4, 20, 124, 52, strokeP);
            monoP.setTextAlign(Paint.Align.LEFT); monoP.setTextSize(10.5f);
            monoP.setColor(BRIGHT);
            String latStr = String.format(Locale.US, "N %8.5f", CoverGpsEngine.lat);
            String lonStr = String.format(Locale.US, "E %8.5f", CoverGpsEngine.lon);
            c.drawText(latStr, 8, 33, monoP);
            c.drawText(lonStr, 8, 47, monoP);

            // Accuracy, Speed, Altitude, Snap-to-Road
            monoP.setTextSize(9.5f); monoP.setColor(GREEN);
            String accTxt = CoverGpsEngine.hasFix ? ("±" + Math.round(CoverGpsEngine.accuracyM) + "m") : (enGps ? "NO FIX" : "BRAK FIX");
            c.drawText((enGps ? "ACC: " : "DOKŁ: ") + accTxt, 5, 65, monoP);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(CoverGpsEngine.snapToRoadEnabled ? (enGps ? "SNAP:ON" : "SNAP:WŁ") : (enGps ? "SNAP:OFF" : "SNAP:WYŁ"), 123, 65, monoP);

            monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(String.format(Locale.US, "SPD %.1fkm/h", CoverGpsEngine.speedKmh), 5, 78, monoP);
            monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(CoverGpsEngine.compassCardinal(CoverGpsEngine.headingDeg) + " " + Math.round(CoverGpsEngine.headingDeg) + "°", 123, 78, monoP);

            // Map / Street status
            monoP.setTextAlign(Paint.Align.LEFT); monoP.setColor(CoverGpsEngine.usingDemoMap ? AMBER : GREEN);
            monoP.setTextSize(9f);
            String infoLine = (CoverGpsEngine.nearestStreet != null && !CoverGpsEngine.nearestStreet.isEmpty())
                    ? CoverGpsEngine.nearestStreet : CoverGpsEngine.activeRegionName;
            c.drawText(clip("MAP: " + infoLine, monoP, 118), 5, 92, monoP);

            // Red Plissken Target Beacon panel
            strokeP.setColor(CoverGpsEngine.hasWaypoint ? RED : DIM);
            c.drawRect(4, 96, 124, 125, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER);
            if (CoverGpsEngine.hasWaypoint) {
                float dM = CoverGpsEngine.getWaypointDistanceM();
                float brg = CoverGpsEngine.getWaypointBearingDeg();
                monoP.setColor(RED); monoP.setTextSize(9.5f);
                c.drawText("◆ " + CoverGpsEngine.formatDistance(dM) + " " + CoverGpsEngine.compassCardinal(brg), 64, 108, monoP);
                monoP.setColor(GREEN); monoP.setTextSize(7.8f);
                c.drawText(enGps ? "Vol+ picker · Vol- clear" : "Vol+ celownik · Vol- usuń", 64, 120, monoP);
            } else {
                monoP.setColor(GREEN); monoP.setTextSize(9f);
                c.drawText(enGps ? "◆ SET TARGET (3-BTN)" : "◆ USTAW CEL (3 PRZYC.)", 64, 108, monoP);
                monoP.setColor(BRIGHT); monoP.setTextSize(7.8f);
                c.drawText(enGps ? "Vol+ map X/Y · Vol- here" : "Vol+ mapa X/Y · Vol- tu", 64, 120, monoP);
            }
            return;
        }

        // --- MAP VIEW (ALWAYS NORTH-UP + Unlimited Panning Browse & Crosshair Picker!) ---
        boolean pickingX = (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_X);
        boolean pickingY = (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_Y);
        boolean pickingConfirm = (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_CONFIRM);
        boolean pickingTarget = pickingX || pickingY || pickingConfirm;
        boolean browsing = (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_BROWSE);
        float radiusM = CoverGpsEngine.getZoomRadiusM();

        double camLat = (pickingTarget || browsing) ? CoverGpsEngine.pickCamLat : CoverGpsEngine.lat;
        double camLon = (pickingTarget || browsing) ? CoverGpsEngine.pickCamLon : CoverGpsEngine.lon;
        double cosCam = Math.max(0.15, Math.cos(Math.toRadians(camLat)));
        float pxPerM = 64f / Math.max(20f, radiusM);
        int camLaE6 = (int) Math.round(camLat * 1_000_000.0);
        int camLoE6 = (int) Math.round(camLon * 1_000_000.0);
        float scaleX = (float) (0.111320 * cosCam * pxPerM);
        float scaleY = (float) (-0.111320 * pxPerM);

        // Subtle tactical military CRT grid behind buildings & roads
        p.setColor(GRID);
        for (int g = 16; g < 128; g += 24) {
            c.drawRect(g, 14, g + 1, 114, p);
            c.drawRect(0, g, 128, g + 1, p);
        }

        OfflineVectorMap.MapRegion region = null;
        java.util.List<OfflineVectorMap.MapRegion> viewRegs =
                OfflineVectorMap.getRegionsForView(getContext(), camLat, camLon, radiusM);
        if (!viewRegs.isEmpty()) {
            for (int ri = 0; ri < viewRegs.size(); ri++) {
                OfflineVectorMap.renderWireframe(c, viewRegs.get(ri), camLat, camLon, radiusM, p, gpsLineP, monoP);
            }
        } else {
            gpsLineP.setColor(DIM); gpsLineP.setStrokeWidth(1f);
            c.drawCircle(64, 64, 24, gpsLineP);
            c.drawCircle(64, 64, 46, gpsLineP);
            c.drawLine(64, 16, 64, 112, gpsLineP);
            c.drawLine(16, 64, 112, 64, gpsLineP);
            monoP.setColor(AMBER); monoP.setTextSize(8.5f); monoP.setTextAlign(Paint.Align.CENTER);
            if (OfflineVectorMap.isLoading()) {
                c.drawText(enGps ? "LOADING MAPS..." : "WCZYTUJĘ MAPY...", 64, 102, monoP);
            } else {
                c.drawText(enGps ? "NO MAP HERE" : "BRAK MAPY TUTAJ", 64, 94, monoP);
                c.drawText(enGps ? "2×● → GET LOCAL MAP" : "2×● → POBIERZ OKOLICĘ", 64, 104, monoP);
            }
        }
        if (CoverGpsEngine.downloadBusy || (CoverGpsEngine.downloadMsg != null && !CoverGpsEngine.downloadMsg.isEmpty()
                && System.currentTimeMillis() - CoverGpsEngine.downloadMsgAt < 6000L)) {
            p.setColor(0xDD000804); c.drawRect(2, 100, 126, 113, p);
            monoP.setColor(CoverGpsEngine.downloadBusy ? AMBER : GREEN);
            monoP.setTextSize(7.6f); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(clip(CoverGpsEngine.downloadMsg, monoP, 120), 64, 110, monoP);
        } else if (!pickingTarget && !browsing && (!CoverGpsEngine.hasFix || CoverGpsEngine.waitingFreshFix || CoverGpsEngine.accuracyM > 80f)) {
            boolean coarse = CoverGpsEngine.hasFix && !CoverGpsEngine.waitingFreshFix && CoverGpsEngine.accuracyM > 80f;
            boolean pulseFix = !coarse && (((System.currentTimeMillis() / 500L) & 1L) == 0);
            p.setColor(0xE608120B); c.drawRect(3, 97, 125, 112, p);
            strokeP.setColor(pulseFix ? AMBER : DIM); strokeP.setStrokeWidth(0.9f);
            c.drawRect(3.5f, 97.5f, 124.5f, 111.5f, strokeP);
            monoP.setColor(AMBER);
            monoP.setFakeBoldText(true); monoP.setTextSize(7.6f); monoP.setTextAlign(Paint.Align.CENTER);
            String fixLbl;
            if (coarse) {
                fixLbl = (enGps ? "◎ WEAK GPS (±" : "◎ SZUKAM GPS (±") + Math.round(CoverGpsEngine.accuracyM) + "m)";
            } else if (CoverGpsEngine.satsVisible > 0) {
                fixLbl = (enGps ? "◎ FIXING… SAT " : "◎ USTALAM… SAT ")
                        + CoverGpsEngine.satsUsed + "/" + CoverGpsEngine.satsVisible;
            } else {
                fixLbl = enGps ? "◎ ACQUIRING GPS..." : "◎ USTALAM POZYCJĘ...";
            }
            c.drawText(clip(fixLbl, monoP, 118), 64, 107.5f, monoP);
        }

        // Live walking breadcrumb trail (amber glowing footsteps behind you!)
        if (CoverGpsEngine.trailCount >= 2) {
            gpsLineP.setColor(0xCCFACC15);
            gpsLineP.setStrokeWidth(1.4f);
            int nT = CoverGpsEngine.trailCount;
            float tx0 = 64f + (CoverGpsEngine.trailLonE6[0] - camLoE6) * scaleX;
            float ty0 = 64f + (CoverGpsEngine.trailLatE6[0] - camLaE6) * scaleY;
            for (int i = 1; i < nT; i++) {
                float tx1 = 64f + (CoverGpsEngine.trailLonE6[i] - camLoE6) * scaleX;
                float ty1 = 64f + (CoverGpsEngine.trailLatE6[i] - camLaE6) * scaleY;
                c.drawLine(tx0, ty0, tx1, ty1, gpsLineP);
                tx0 = tx1;
                ty0 = ty1;
            }
        }

        // Real Offline A* Walking Route along actual streets & footpaths (glowing crimson CRT!)
        if (CoverGpsEngine.hasWaypoint) {
            OfflineRouter.RouteResult route = CoverGpsEngine.activeRoute;
            if (route != null && route.latE6 != null && route.latE6.length >= 2) {
                // Pass 1: Crimson glow halo
                gpsLineP.setColor(0x99FF2A2A);
                gpsLineP.setStrokeWidth(3.4f);
                float rx0 = 64f + (route.lonE6[0] - camLoE6) * scaleX;
                float ry0 = 64f + (route.latE6[0] - camLaE6) * scaleY;
                for (int i = 1; i < route.latE6.length; i++) {
                    float rx1 = 64f + (route.lonE6[i] - camLoE6) * scaleX;
                    float ry1 = 64f + (route.latE6[i] - camLaE6) * scaleY;
                    c.drawLine(rx0, ry0, rx1, ry1, gpsLineP);
                    rx0 = rx1; ry0 = ry1;
                }
                // Pass 2: Sharp bright red-white navigation core
                gpsLineP.setColor(0xFFFF5A5A);
                gpsLineP.setStrokeWidth(1.5f);
                rx0 = 64f + (route.lonE6[0] - camLoE6) * scaleX;
                ry0 = 64f + (route.latE6[0] - camLaE6) * scaleY;
                for (int i = 1; i < route.latE6.length; i++) {
                    float rx1 = 64f + (route.lonE6[i] - camLoE6) * scaleX;
                    float ry1 = 64f + (route.latE6[i] - camLaE6) * scaleY;
                    c.drawLine(rx0, ry0, rx1, ry1, gpsLineP);
                    rx0 = rx1; ry0 = ry1;
                }
            }

            // Target endpoint pulsing crimson diamond (clamped to rim if off-screen so direction is always clear!)
            float dx = (float) ((CoverGpsEngine.wpLon - camLon) * 111320.0 * cosCam * pxPerM);
            float dy = (float) (-(CoverGpsEngine.wpLat - camLat) * 111320.0 * pxPerM);
            float distPx = (float) Math.hypot(dx, dy);
            float tx = 64f + dx, ty = 64f + dy;
            boolean clamped = false;
            if (distPx > 46f) {
                tx = 64f + (dx / distPx) * 46f;
                ty = 64f + (dy / distPx) * 46f;
                clamped = true;
            }
            if (route == null || !route.routed) {
                gpsLineP.setColor(0x99FF2A2A); gpsLineP.setStrokeWidth(1.2f);
                c.drawLine(64, 64, tx, ty, gpsLineP);
            }
            boolean pulse = ((System.currentTimeMillis() / 450L) & 1L) == 0;
            float sz = pulse ? 4.8f : 3.6f;
            gpsLineP.setColor(RED); gpsLineP.setStrokeWidth(1.7f);
            c.drawLine(tx, ty - sz, tx + sz, ty, gpsLineP);
            c.drawLine(tx + sz, ty, tx, ty + sz, gpsLineP);
            c.drawLine(tx, ty + sz, tx - sz, ty, gpsLineP);
            c.drawLine(tx - sz, ty, tx, ty - sz, gpsLineP);
            if (clamped) {
                p.setColor(0xFFFFFFFF);
                c.drawCircle(tx, ty, 1.4f, p);
            }
        }

        // User's live position marker (at center normally, or at relative offset while panning!)
        float ux = 64f + (float) ((CoverGpsEngine.lon - camLon) * 111320.0 * cosCam * pxPerM);
        float uy = 64f + (float) (-(CoverGpsEngine.lat - camLat) * 111320.0 * pxPerM);

        if (!pickingTarget && CoverGpsEngine.hasFix && CoverGpsEngine.accuracyM < 150f) {
            float accPx = Math.max(5f, Math.min(26f, (CoverGpsEngine.accuracyM / radiusM) * 64f));
            gpsLineP.setColor(0x6633FF66); gpsLineP.setStrokeWidth(1f);
            c.drawCircle(ux, uy, accPx, gpsLineP);
        }

        if (ux >= 4f && ux <= 124f && uy >= 16f && uy <= 112f) {
            c.save();
            c.translate(ux, uy);
            c.rotate(CoverGpsEngine.headingDeg);
            gpsLineP.setColor(BRIGHT); gpsLineP.setStrokeWidth(1.4f);
            c.drawLine(0f, -7f, 4.5f, 4.5f, gpsLineP);
            c.drawLine(4.5f, 4.5f, 0f, 2f, gpsLineP);
            c.drawLine(0f, 2f, -4.5f, 4.5f, gpsLineP);
            c.drawLine(-4.5f, 4.5f, 0f, -7f, gpsLineP);
            p.setColor(CoverGpsEngine.isCurrentlySnapped ? 0xFF33FF66 : RED);
            c.drawCircle(0f, 0f, 1.7f, p);
            c.restore();
        }

        // Compact Tactical CRT Mini-Compass OR Panning Radar Crosshair X -> Y
        if (!pickingTarget) {
            drawMiniCompass(c, 113f, 30f, 10f);
        } else {
            float pxC = CoverGpsEngine.pickX;
            float pyC = CoverGpsEngine.pickY;
            gpsLineP.setColor(pickingX ? RED : 0xAAFF2A2A);
            gpsLineP.setStrokeWidth(pickingX ? 1.5f : 1.0f);
            c.drawLine(pxC, 15f, pxC, 113f, gpsLineP);
            if (pickingY || pickingConfirm) {
                gpsLineP.setColor(pickingConfirm ? 0xAAFF2A2A : RED);
                gpsLineP.setStrokeWidth(pickingConfirm ? 1.0f : 1.5f);
                c.drawLine(0f, pyC, 128f, pyC, gpsLineP);
                strokeP.setColor(0xFFFFFFFF);
                strokeP.setStrokeWidth(1.2f);
                c.drawRect(pxC - 5f, pyC - 5f, pxC + 5f, pyC + 5f, strokeP);
                p.setColor(RED);
                c.drawCircle(pxC, pyC, 2f, p);
            } else {
                p.setColor(RED);
                c.drawRect(pxC - 3f, 17f, pxC + 3f, 20f, p);
                c.drawRect(pxC - 3f, 108f, pxC + 3f, 111f, p);
            }
        }

        // Subtle CRT scanline sheen over map
        p.setColor(0x20000000);
        for (int y = 14; y < 114; y += 2) c.drawRect(0, y, 128, y + 1, p);

        // Top translucent CRT HUD bar
        p.setColor(0xCC000804); c.drawRect(0, 0, 128, 15, p);
        p.setColor(pickingTarget ? RED : DIM); c.drawRect(0, 14, 128, 15, p);
        monoP.setFakeBoldText(true); monoP.setTextSize(8.2f);

        if (browsing) {
            monoP.setColor(0xFFFACC15); monoP.setTextAlign(Paint.Align.CENTER);
            int ax = CoverGpsEngine.browseAxis;
            String hdr = ax == 0 ? "↔ W-E  ●→Y" : (ax == 1 ? "↕ N-S  ●→ZOOM" : (enGps ? "ZOOM ±  ●→EXIT" : "ZOOM ±  ●→WYJDŹ"));
            c.drawText(hdr + " " + CoverGpsEngine.getZoomLabel(), 64, 10.5f, monoP);
            // center crosshair
            gpsLineP.setColor(0xCCFACC15); gpsLineP.setStrokeWidth(1f);
            c.drawLine(58, 64, 62, 64, gpsLineP); c.drawLine(66, 64, 70, 64, gpsLineP);
            c.drawLine(64, 58, 64, 62, gpsLineP); c.drawLine(64, 66, 64, 70, gpsLineP);
        } else if (pickingConfirm) {
            monoP.setColor(0xFFFACC15); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(enGps ? "●SET  +MORE  -BACK" : "●CEL  +DALEJ  -WRÓĆ", 64, 10.5f, monoP);
        } else if (pickingTarget) {
            monoP.setColor(RED); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(pickingX ? (enGps ? "← X (PAN) ●OK" : "← X (PRZEWIJAJ) ●OK")
                    : (enGps ? "↑ Y (PAN) ●OK" : "↑ Y (PRZEWIJAJ) ●OK"), 64, 10.5f, monoP);
        } else {
            monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText("N↑ " + CoverGpsEngine.getZoomLabel(), 3, 10.5f, monoP);

            monoP.setTextAlign(Paint.Align.RIGHT);
            if (CoverGpsEngine.hasFix && CoverGpsEngine.accuracyM <= 80f) {
                monoP.setColor(CoverGpsEngine.isGpsLocked ? BRIGHT : GREEN);
                c.drawText(CoverGpsEngine.fixSource + " ±" + Math.round(CoverGpsEngine.accuracyM) + "m", 125, 10.5f, monoP);
            } else if (CoverGpsEngine.hasFix) {
                monoP.setColor(AMBER);
                c.drawText(CoverGpsEngine.fixSource + " ±" + Math.round(CoverGpsEngine.accuracyM) + "m", 125, 10.5f, monoP);
            } else if (CoverGpsEngine.usingDemoMap) {
                boolean blink = ((System.currentTimeMillis() / 600L) & 1L) == 0;
                monoP.setColor(blink ? AMBER : RED);
                c.drawText("NY97·S" + CoverGpsEngine.satsVisible, 125, 10.5f, monoP);
            } else {
                boolean blink = ((System.currentTimeMillis() / 500L) & 1L) == 0;
                monoP.setColor(blink ? RED : DIM);
                c.drawText((enGps ? "SEARCH S" : "SZUKAM S") + CoverGpsEngine.satsVisible, 125, 10.5f, monoP);
            }
        }

        // Bottom translucent CRT HUD bar
        p.setColor(0xCC000804); c.drawRect(0, 113, 128, 128, p);
        p.setColor(pickingTarget ? RED : DIM); c.drawRect(0, 113, 128, 114, p);
        monoP.setTextSize(8.5f);
        if (pickingTarget) {
            double tLa = CoverGpsEngine.getPickTargetLat();
            double tLo = CoverGpsEngine.getPickTargetLon();
            float[] dRes = new float[2];
            android.location.Location.distanceBetween(CoverGpsEngine.lat, CoverGpsEngine.lon, tLa, tLo, dRes);
            String dStr = CoverGpsEngine.formatDistance(dRes[0]);
            String st = CoverGpsEngine.pickStreetName;
            String line = (st != null && !st.isEmpty())
                    ? (st.toUpperCase(Locale.getDefault()) + " · " + dStr)
                    : ("CEL " + dStr + " " + CoverGpsEngine.compassCardinal((dRes[1] + 360f) % 360f));
            monoP.setColor(BRIGHT); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(clip(line, monoP, 122), 64, 124, monoP);
        } else if (CoverGpsEngine.hasWaypoint && ((System.currentTimeMillis() / 2400L) & 1L) == 1) {
            monoP.setColor(RED); monoP.setTextAlign(Paint.Align.CENTER);
            if (CoverGpsEngine.routeComputing) {
                c.drawText(enGps ? "◆ ROUTING WALK..." : "◆ LICZĘ TRASĘ PIESZĄ...", 64, 124, monoP);
            } else {
                float dM = CoverGpsEngine.getWaypointDistanceM();
                boolean routed = CoverGpsEngine.activeRoute != null && CoverGpsEngine.activeRoute.routed;
                int etaMin = Math.max(1, Math.round(dM / 78f));
                String txt = routed
                        ? ((enGps ? "◆ ROUTE " : "◆ TRASA ") + CoverGpsEngine.formatDistance(dM) + " · ~" + etaMin + "m")
                        : ((enGps ? "◆ TGT " : "◆ CEL ") + CoverGpsEngine.formatDistance(dM) + " " + CoverGpsEngine.compassCardinal(CoverGpsEngine.getWaypointBearingDeg()));
                c.drawText(txt, 64, 124, monoP);
            }
        } else {
            monoP.setColor(BRIGHT); monoP.setTextAlign(Paint.Align.LEFT);
            String bot = (CoverGpsEngine.nearestStreet != null && !CoverGpsEngine.nearestStreet.isEmpty())
                    ? CoverGpsEngine.nearestStreet.toUpperCase(Locale.getDefault())
                    : CoverGpsEngine.activeRegionName;
            c.drawText(clip(bot, monoP, 90), 3, 124, monoP);
            monoP.setColor(GREEN); monoP.setTextAlign(Paint.Align.RIGHT);
            c.drawText(String.format(Locale.US, "%.0fkm/h", CoverGpsEngine.speedKmh), 125, 124, monoP);
        }
    }

    /** Crisp 20x20 CRT tactical mini-compass showing N (red), live travel heading needle, and optional target pip. */
    private void drawMiniCompass(Canvas c, float cx, float cy, float r) {
        // Dark translucent CRT dial
        p.setColor(0xDD000B05);
        c.drawCircle(cx, cy, r + 1.5f, p);
        gpsLineP.setColor(0xFF1F9E4A);
        gpsLineP.setStrokeWidth(1.0f);
        c.drawCircle(cx, cy, r, gpsLineP);

        // Cardinal rim ticks (E/S/W in dim green)
        p.setColor(0xFF146630);
        c.drawRect(cx - 0.6f, cy + r - 2f, cx + 0.6f, cy + r + 0.5f, p);
        c.drawRect(cx - r - 0.5f, cy - 0.6f, cx - r + 2f, cy + 0.6f, p);
        c.drawRect(cx + r - 2f, cy - 0.6f, cx + r + 0.5f, cy + 0.6f, p);

        // Crisp crimson 'N' seated cleanly on top of the compass bezel
        p.setColor(0xEE000B05);
        c.drawRect(cx - 3.5f, cy - r - 3.5f, cx + 3.5f, cy - r + 3.0f, p);
        monoP.setColor(0xFFFF3333);
        monoP.setTextSize(6.5f);
        monoP.setFakeBoldText(true);
        monoP.setTextAlign(Paint.Align.CENTER);
        c.drawText("N", cx, cy - r + 2.2f, monoP);

        // Heading needle (points along live GPS Course-Over-Ground)
        double rad = Math.toRadians(CoverGpsEngine.headingDeg - 90f);
        float nx = (float) Math.cos(rad);
        float ny = (float) Math.sin(rad);
        gpsLineP.setColor(0xFFC8FFD8);
        gpsLineP.setStrokeWidth(1.4f);
        c.drawLine(cx, cy, cx + nx * (r - 2.8f), cy + ny * (r - 2.8f), gpsLineP);
        gpsLineP.setColor(0xFF146630);
        gpsLineP.setStrokeWidth(1.0f);
        c.drawLine(cx, cy, cx - nx * (r - 4.5f), cy - ny * (r - 4.5f), gpsLineP);
        p.setColor(0xFF33FF66);
        c.drawCircle(cx, cy, 1.3f, p);

        // Red waypoint bearing dot on outer rim if Target Beacon is active
        if (CoverGpsEngine.hasWaypoint) {
            double wRad = Math.toRadians(CoverGpsEngine.getWaypointBearingDeg() - 90f);
            float wx = cx + (float) Math.cos(wRad) * r;
            float wy = cy + (float) Math.sin(wRad) * r;
            p.setColor(0xFFFF2A2A);
            c.drawCircle(wx, wy, 1.8f, p);
        }
    }

    // =========================================================================
    // SHARED PIXEL HELPERS
    // =========================================================================
    private void drawAppIcon(Canvas c, float x, float y, float sz, boolean monochrome, int fallbackColor) {
        if (appIcon != null && !appIcon.isRecycled()) {
            if (monochrome) {
                ColorMatrix cm = new ColorMatrix();
                cm.setSaturation(0f);
                iconP.setColorFilter(new ColorMatrixColorFilter(cm));
            } else {
                iconP.setColorFilter(null);
            }
            c.drawBitmap(appIcon, null, new RectF(x, y, x + sz, y + sz), iconP);
            iconP.setColorFilter(null);
        } else {
            p.setColor(fallbackColor);
            c.drawRect(x + 2, y + 2, x + sz - 2, y + sz - 2, p);
        }
    }

    /** Compact battery icon (11x7) + tiny exact percentage readout right beside it (e.g. "82% [██ ]"). */
    private void drawMiniBattery(Canvas c, int x, int y, int frameColor, int fillColor, int pct) {
        int clamped = Math.max(0, Math.min(100, pct < 0 ? 75 : pct));
        boolean lowDark = clamped <= 20 && (theme == AppConfig.THEME_ESCAPE97 || theme == AppConfig.THEME_NOTHING
                || theme == AppConfig.THEME_PAGER || theme == AppConfig.THEME_LEICA || theme == AppConfig.THEME_KEITAI);
        int textCol = lowDark ? 0xFFFF2A2A : frameColor;
        int barCol = lowDark ? 0xFFFF2A2A : fillColor;

        int bx = Math.min(114, x + 8);
        // Tiny exact percentage right beside the battery icon
        monoP.setColor(textCol);
        monoP.setFakeBoldText(true);
        monoP.setTextSize(7.4f);
        monoP.setTextAlign(Paint.Align.RIGHT);
        c.drawText(clamped + "%", bx - 2, y + 6.8f, monoP);

        // Crisp 10x7 battery shell + positive nub
        strokeP.setColor(textCol); strokeP.setStrokeWidth(1f);
        c.drawRect(bx, y + 0.5f, bx + 10, y + 7.5f, strokeP);
        p.setColor(textCol); c.drawRect(bx + 10, y + 2.5f, bx + 12, y + 5.5f, p);

        // Smooth proportional fill inside (0..7 px) + retro animated charging wave & pixel bolt!
        if (batteryCharging || batteryPlugged) {
            int phase = (int) ((System.currentTimeMillis() / 320L) % 4L);
            boolean darkTheme = (theme == AppConfig.THEME_ESCAPE97 || theme == AppConfig.THEME_NOTHING
                    || theme == AppConfig.THEME_PAGER || theme == AppConfig.THEME_LEICA || theme == AppConfig.THEME_KEITAI);
            int boltCol = darkTheme ? 0xFFFACC15 : frameColor;
            int chgCol = darkTheme ? 0xFF33FF66 : fillColor;

            // Animated sweeping fill bars inside battery shell
            int animW;
            if (batteryCharging) {
                int baseW = Math.min(5, Math.round((clamped / 100f) * 6f));
                animW = Math.min(7, baseW + phase);
                if (animW < 2 && phase > 0) animW = phase * 2;
            } else {
                // Plugged in at 100%: full bar with subtle pulsing highlight
                animW = 7;
            }
            if (animW > 0) {
                p.setColor(chgCol);
                c.drawRect(bx + 1.5f, y + 2f, bx + 1.5f + animW, y + 6f, p);
            }

            // Crisp 4x7 pixel lightning bolt pulsing right beside the battery nub (or pulsing over shell)
            if (phase % 2 == 0 || !batteryCharging) {
                int lx = bx + 3;
                int ly = y;
                // Subtle dark backing for readability on dark themes
                if (darkTheme) {
                    p.setColor(0xFF000703);
                    c.drawRect(lx, ly + 1, lx + 5, ly + 7, p);
                }
                p.setColor(boltCol);
                c.drawRect(lx + 2, ly + 1, lx + 4, ly + 2, p);
                c.drawRect(lx + 1, ly + 2, lx + 3, ly + 3, p);
                c.drawRect(lx + 1, ly + 3, lx + 5, ly + 4, p);
                c.drawRect(lx + 2, ly + 4, lx + 4, ly + 5, p);
                c.drawRect(lx + 1, ly + 5, lx + 3, ly + 7, p);
            }
        } else {
            int fillW = Math.round((clamped / 100f) * 7f);
            if (fillW > 0) {
                p.setColor(barCol);
                c.drawRect(bx + 1.5f, y + 2f, bx + 1.5f + fillW, y + 6f, p);
            }
        }
    }

    private void drawDitherRect(Canvas c, int x, int y, int w, int h, int color) {
        p.setColor(color);
        for (int py = y; py < y + h; py++) {
            for (int px = x + (py & 1); px < x + w; px += 2) {
                c.drawRect(px, py, px + 1, py + 1, p);
            }
        }
    }

    private void drawDitherLine(Canvas c, int x, int y, int w, int color) {
        p.setColor(color);
        for (int px = x; px < x + w; px += 2) c.drawRect(px, y, px + 1, y + 1, p);
    }

    private void drawSquarePips(Canvas c, int y, int activeColor, int outlineColor, int sz, int gap) {
        int maxP = Math.min(total, 8);
        int act = (total <= 8) ? index : (index * maxP) / total;
        int totalW = maxP * sz + (maxP - 1) * gap;
        int sx = (128 - totalW) / 2;
        for (int i = 0; i < maxP; i++) {
            int px = sx + i * (sz + gap);
            if (i == act) {
                p.setColor(activeColor);
                c.drawRect(px, y, px + sz, y + sz, p);
            } else {
                strokeP.setColor(outlineColor); strokeP.setStrokeWidth(1f);
                c.drawRect(px, y, px + sz, y + sz, strokeP);
            }
        }
    }

    private void drawDotClock(Canvas c, String str, int cx, int y, int dotSz, int gap, int color, boolean round) {
        int totalW = 0;
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            int cols = (ch == ':') ? 1 : 3;
            totalW += cols * (dotSz + gap) + gap * 2;
        }
        totalW -= gap * 2;
        int x = cx - totalW / 2;
        p.setColor(color);
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            String[] g = (ch == ':') ? new String[]{"0","1","0","1","0"}
                    : (ch >= '0' && ch <= '9' ? DIGITS_3X5[ch - '0'] : DIGITS_3X5[0]);
            for (int r = 0; r < g.length; r++) {
                for (int col = 0; col < g[r].length(); col++) {
                    if (g[r].charAt(col) == '1') {
                        int px = x + col * (dotSz + gap);
                        int py = y + r * (dotSz + gap);
                        if (round) c.drawCircle(px + dotSz / 2f, py + dotSz / 2f, dotSz / 2f, p);
                        else c.drawRect(px, py, px + dotSz, py + dotSz, p);
                    }
                }
            }
            x += g[0].length() * (dotSz + gap) + gap * 2;
        }
    }

    private void draw7Seg(Canvas c, char ch, int x, int y, int w, int h, int th, int onCol, int ghostCol) {
        int d = (ch >= '0' && ch <= '9') ? (ch - '0') : 0;
        int[] m = SEG7[d];
        int mid = h / 2;
        int[][] r = {
                {x + th, y, w - th * 2, th},
                {x + w - th, y + th, th, mid - th},
                {x + w - th, y + mid + 1, th, h - mid - th - 1},
                {x + th, y + h - th, w - th * 2, th},
                {x, y + mid + 1, th, h - mid - th - 1},
                {x, y + th, th, mid - th},
                {x + th, y + mid - th / 2, w - th * 2, th}
        };
        for (int i = 0; i < 7; i++) {
            p.setColor(m[i] == 1 ? onCol : ghostCol);
            c.drawRect(r[i][0], r[i][1], r[i][0] + r[i][2], r[i][1] + r[i][3], p);
        }
    }

    private String clip(String s, TextPaint paint, float maxW) {
        return TextUtils.ellipsize(s == null ? "" : s, paint, maxW, TextUtils.TruncateAt.END).toString();
    }

    private void drawLines(Canvas c, List<String> lines, float x, float y, float lh, TextPaint paint) {
        for (int i = 0; i < lines.size(); i++) c.drawText(lines.get(i), x, y + i * lh, paint);
    }

    private List<String> wrap(String text, TextPaint paint, float maxWidth, int maxLines) {
        List<String> out = new ArrayList<String>();
        if (text == null || text.trim().isEmpty()) return out;
        String clean = text.replace('\n', ' ').replaceAll("\\s+", " ").trim();
        String[] words = clean.split(" ");
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            String cand = current.length() == 0 ? w : current.toString() + " " + w;
            if (paint.measureText(cand) <= maxWidth) {
                current.setLength(0); current.append(cand);
            } else {
                if (current.length() > 0) {
                    out.add(current.toString()); current.setLength(0);
                    if (out.size() == maxLines - 1) {
                        StringBuilder rest = new StringBuilder(w);
                        for (int j = i + 1; j < words.length; j++) rest.append(' ').append(words[j]);
                        out.add(clip(rest.toString(), paint, maxWidth));
                        return out;
                    }
                    current.append(w);
                } else {
                    out.add(clip(w, paint, maxWidth));
                    if (out.size() >= maxLines) return out;
                }
            }
        }
        if (current.length() > 0 && out.size() < maxLines) out.add(clip(current.toString(), paint, maxWidth));
        return out;
    }

    /** USPF-97 / Escape '97 CRT Incoming & Active Hands-Free Speakerphone Call HUD (128x128). */
    private void renderCallScreen(Canvas c) {
        boolean en = AppConfig.isEn(getContext());
        boolean ringing = (CoverCallController.callState == CoverCallController.STATE_RINGING);
        boolean blink = ((System.currentTimeMillis() / 420L) % 2L) == 0L;

        int bg = 0xFF000703;
        int green = 0xFF2CFF68;
        int greenDim = 0xFF0F4A24;
        int greenDark = 0xFF062010;
        int red = 0xFFFF3344;
        int redDark = 0xFF3A070D;
        int amber = 0xFFFFCC33;
        int cyan = 0xFF38BDF8;

        // 1. CRT phosphor background + scanlines
        p.setColor(bg);
        c.drawRect(0, 0, 128, 128, p);
        p.setColor(0xFF04140A);
        for (int sy = 16; sy < 126; sy += 3) {
            c.drawRect(0, sy, 128, sy + 1, p);
        }

        // Outer tactical frame
        strokeP.setColor(ringing ? (blink ? red : green) : green);
        strokeP.setStrokeWidth(1f);
        c.drawRect(0.5f, 0.5f, 127.5f, 127.5f, strokeP);

        // 2. Top status header bar (y = 0..16)
        int hdrBg = ringing ? (blink ? red : greenDark) : greenDark;
        int hdrFg = ringing ? (blink ? 0xFF000000 : green) : green;
        p.setColor(hdrBg);
        c.drawRect(1, 1, 127, 16, p);
        p.setColor(ringing ? red : green);
        c.drawRect(1, 16, 127, 17, p);

        monoP.setColor(hdrFg);
        monoP.setFakeBoldText(true);
        monoP.setTextSize(8.5f);
        if (ringing) {
            monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(en ? "!! INCOMING CALL !!" : "!! POŁĄCZENIE !!", 64, 12, monoP);
        } else {
            monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(en ? "● IN CALL" : "● ROZMOWA", 5, 12, monoP);
            long sec = CoverCallController.getCallElapsedSec();
            String tStr = String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L);
            monoP.setTextAlign(Paint.Align.RIGHT);
            monoP.setColor(amber);
            c.drawText(tStr, 123, 12, monoP);
        }

        // 3. Pixel handset icon (centered top-mid when ringing) + Caller ID block
        String displayName = CoverCallController.getDisplayCaller(getContext());
        String rawNum = CoverCallController.callerNumber != null ? CoverCallController.callerNumber : "";
        boolean showSubNum = !rawNum.isEmpty() && !rawNum.equals(displayName);

        if (ringing) {
            // Retro pixel phone icon pulsing slightly left/right
            int ox = blink ? 55 : 57;
            int oy = 21;
            p.setColor(blink ? green : amber);
            c.drawRect(ox, oy + 2, ox + 4, oy + 8, p);
            c.drawRect(ox + 12, oy + 2, ox + 16, oy + 8, p);
            c.drawRect(ox + 2, oy, ox + 14, oy + 4, p);
            // Sound wave arcs
            p.setColor(blink ? amber : greenDim);
            c.drawRect(ox - 4, oy + 1, ox - 2, oy + 6, p);
            c.drawRect(ox + 18, oy + 1, ox + 20, oy + 6, p);

            // Caller name (bold, centered, wraps up to 2 lines)
            monoP.setColor(0xFFFFFFFF);
            monoP.setFakeBoldText(true);
            monoP.setTextSize(12f);
            monoP.setTextAlign(Paint.Align.CENTER);
            List<String> lines = wrap(displayName, monoP, 118f, 2);
            if (lines.size() == 1) {
                c.drawText(lines.get(0), 64, showSubNum ? 48 : 54, monoP);
            } else {
                c.drawText(lines.get(0), 64, 44, monoP);
                c.drawText(lines.get(1), 64, 58, monoP);
            }
            if (showSubNum) {
                monoP.setColor(green);
                monoP.setFakeBoldText(false);
                monoP.setTextSize(8.2f);
                c.drawText(clip(rawNum, monoP, 118f), 64, lines.size() > 1 ? 70 : 64, monoP);
            }

            // Primary Yellow action bar: ANSWER ON SPEAKERPHONE
            p.setColor(blink ? green : greenDim);
            c.drawRect(5, 79, 123, 102, p);
            strokeP.setColor(green);
            strokeP.setStrokeWidth(1f);
            c.drawRect(5.5f, 79.5f, 122.5f, 101.5f, strokeP);

            // Yellow dot indicator + label
            p.setColor(amber);
            c.drawCircle(14, 90.5f, 3.5f, p);
            monoP.setColor(blink ? 0xFF000000 : 0xFFFFFFFF);
            monoP.setFakeBoldText(true);
            monoP.setTextSize(9f);
            monoP.setTextAlign(Paint.Align.LEFT);
            c.drawText(en ? "ANSWER SPEAKER" : "ODBIERZ GŁOŚN.", 22, 94, monoP);

            // Bottom key hints: Vol+ Silence | Vol- Decline
            p.setColor(0xFF07160C);
            c.drawRect(1, 108, 127, 127, p);
            p.setColor(greenDim);
            c.drawRect(1, 108, 127, 109, p);

            monoP.setTextSize(7.8f);
            monoP.setFakeBoldText(true);
            monoP.setTextAlign(Paint.Align.LEFT);
            monoP.setColor(CoverCallController.ringerSilenced ? greenDim : amber);
            String vUp = CoverCallController.ringerSilenced
                    ? (en ? "V+ SILENT" : "V+ CICHO")
                    : (en ? "V+ SILENCE" : "V+ CISZA");
            c.drawText(vUp, 5, 121, monoP);

            monoP.setTextAlign(Paint.Align.RIGHT);
            monoP.setColor(red);
            c.drawText(en ? "V- DECLINE" : "V- ODRZUĆ", 123, 121, monoP);
        } else {
            // ACTIVE CALL HUD
            monoP.setColor(0xFFFFFFFF);
            monoP.setFakeBoldText(true);
            monoP.setTextSize(11.5f);
            monoP.setTextAlign(Paint.Align.CENTER);
            List<String> lines = wrap(displayName, monoP, 118f, 2);
            if (lines.size() == 1) {
                c.drawText(lines.get(0), 64, 36, monoP);
            } else {
                c.drawText(lines.get(0), 64, 31, monoP);
                c.drawText(lines.get(1), 64, 44, monoP);
            }

            // Two live audio status badges: SPEAKER & MIC
            boolean spk = CoverCallController.speakerOn;
            boolean muted = CoverCallController.micMuted;

            // Left badge: SPEAKER
            p.setColor(spk ? greenDark : 0xFF0D1410);
            c.drawRect(5, 52, 62, 72, p);
            strokeP.setColor(spk ? green : greenDim);
            strokeP.setStrokeWidth(1f);
            c.drawRect(5.5f, 52.5f, 61.5f, 71.5f, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER);
            monoP.setTextSize(7.6f);
            monoP.setFakeBoldText(true);
            monoP.setColor(spk ? green : 0xFF88AA94);
            c.drawText(en ? "SPEAKER" : "GŁOŚNIK", 33.5f, 60.5f, monoP);
            monoP.setColor(spk ? 0xFFFFFFFF : greenDim);
            c.drawText(spk ? (en ? "ON" : "WŁ") : (en ? "OFF" : "WYŁ"), 33.5f, 69.5f, monoP);

            // Right badge: MIC
            p.setColor(muted ? redDark : greenDark);
            c.drawRect(66, 52, 123, 72, p);
            strokeP.setColor(muted ? red : greenDim);
            c.drawRect(66.5f, 52.5f, 122.5f, 71.5f, strokeP);
            monoP.setColor(muted ? red : cyan);
            c.drawText("MIC", 94.5f, 60.5f, monoP);
            monoP.setColor(muted ? 0xFFFFFFFF : green);
            c.drawText(muted ? (en ? "MUTE" : "WYCISZ") : "OK", 94.5f, 69.5f, monoP);

            // Primary Yellow action bar: HANG UP
            p.setColor(redDark);
            c.drawRect(5, 79, 123, 102, p);
            strokeP.setColor(red);
            c.drawRect(5.5f, 79.5f, 122.5f, 101.5f, strokeP);

            p.setColor(amber);
            c.drawCircle(16, 90.5f, 3.5f, p);
            monoP.setColor(0xFFFFFFFF);
            monoP.setFakeBoldText(true);
            monoP.setTextSize(9.5f);
            monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText(en ? "END CALL" : "ROZŁĄCZ", 68, 94, monoP);

            // Bottom key hints: Vol+ Speaker | Vol- Mic
            p.setColor(0xFF07160C);
            c.drawRect(1, 108, 127, 127, p);
            p.setColor(greenDim);
            c.drawRect(1, 108, 127, 109, p);

            monoP.setTextSize(7.8f);
            monoP.setFakeBoldText(true);
            monoP.setTextAlign(Paint.Align.LEFT);
            monoP.setColor(green);
            c.drawText(en ? "V+ SPEAKER" : "V+ GŁOŚNIK", 5, 121, monoP);

            monoP.setTextAlign(Paint.Align.RIGHT);
            monoP.setColor(muted ? red : cyan);
            c.drawText(en ? "V- MUTE" : "V- MIC", 123, 121, monoP);
        }
        monoP.setTextAlign(Paint.Align.LEFT);
    }
}
