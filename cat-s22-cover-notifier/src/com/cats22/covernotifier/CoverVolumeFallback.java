package com.cats22.covernotifier;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Opt-in Volume-Broadcast Control Fallback for flip phones (e.g. ALT MIVE Style Folder 2)
 * whose ROM intercepts Vol+/Vol- in PhoneWindowManager before AccessibilityService.onKeyEvent()
 * whenever the flip is closed!
 *
 * Smart Music-Friendly Behavior:
 * - While phone is OPEN: completely inactive (100% normal volume).
 * - While CLOSED & music is playing & on idle clock: normal single Vol+/Vol- adjusts music volume!
 *   Pressing a quick Vol+ then Vol- (< 450ms) switches into Menu Control Mode (opens Menu and
 *   restores volume). Once you exit back to idle clock or screen sleeps, volume control resumes!
 * - While CLOSED & silent (or inside Menu/App):
 *     1x Vol+ -> Up / Prev
 *     2x Vol+ -> OK / Action / Shutter (< 360ms)
 *     1x Vol- -> Down / Next
 *     2x Vol- -> Menu / Back (< 360ms)
 */
public class CoverVolumeFallback {
    private static final String ACTION_VOL_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String EXTRA_VAL = "android.media.EXTRA_VOLUME_STREAM_VALUE";
    private static final String EXTRA_PREV = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";
    private static final long DOUBLE_TAP_MS = 360L;
    private static final long MUSIC_COMBO_MS = 450L;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static BroadcastReceiver receiver = null;
    private static long ignoreSelfUntilMs = 0L;
    private static int pendingDir = 0; // -1 = Vol+, +1 = Vol-, 0 = none
    private static long lastMusicUpMs = 0L;
    private static int lastMusicUpPrevVol = -1;
    private static Context lastAppCtx = null;

    private static final Runnable singleTapTask = new Runnable() {
        @Override
        public void run() {
            int dir = pendingDir;
            pendingDir = 0;
            if (dir != 0 && lastAppCtx != null) {
                CoverPopupController.onVolumeKey(lastAppCtx, dir);
            }
        }
    };

    public static synchronized void register(Context ctx) {
        if (ctx == null || receiver != null) return;
        final Context app = ctx.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || !ACTION_VOL_CHANGED.equals(intent.getAction())) return;
                if (!AppConfig.isEnabled(app) || !AppConfig.isVolumeBroadcastMode(app) || AppConfig.isDisplayOnlyMode(app)) {
                    return;
                }
                long now = SystemClock.elapsedRealtime();
                if (now < ignoreSelfUntilMs) return;
                if (!CoverPopupController.isLidClosed(app)) return;
                if (CoverCallController.isCallScreenActive()) return;

                AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
                if (am == null) return;

                int stream = intent.getIntExtra(EXTRA_STREAM, -1);
                if (stream != AudioManager.STREAM_RING && stream != AudioManager.STREAM_MUSIC
                        && stream != AudioManager.STREAM_NOTIFICATION && stream != AudioManager.STREAM_SYSTEM) {
                    return;
                }
                int cur = intent.getIntExtra(EXTRA_VAL, -1);
                int prev = intent.getIntExtra(EXTRA_PREV, -1);
                if (cur < 0 || prev < 0) return;

                int max = Math.max(1, am.getStreamMaxVolume(stream));
                int dir = 0; // -1 = Vol+ (up), +1 = Vol- (down)
                if (cur > prev) dir = -1;
                else if (cur < prev) dir = 1;
                else if (cur == max) dir = -1;
                else if (cur == 0) dir = 1;
                else return;

                boolean musicPlaying = am.isMusicActive();
                boolean inCoverApp = CoverPopupController.isInMenuOrApp();

                // Smart Music Mode: when music is playing and we're NOT inside Menu/App yet,
                // let single Vol+/Vol- adjust volume normally, and listen for quick Vol+ -> Vol- combo!
                if (musicPlaying && !inCoverApp) {
                    if (dir < 0) {
                        lastMusicUpMs = now;
                        lastMusicUpPrevVol = prev;
                        return; // Let normal volume-up pass through!
                    } else if (dir > 0 && (now - lastMusicUpMs) <= MUSIC_COMBO_MS) {
                        // Quick Vol+ -> Vol- combo detected! Open Menu & restore volume!
                        lastMusicUpMs = 0L;
                        CoverLogger.log("VOL_FB", "Music combo Vol+->Vol- -> opening Menu!");
                        if (lastMusicUpPrevVol >= 0 && lastMusicUpPrevVol != cur) {
                            ignoreSelfUntilMs = now + 260L;
                            try { am.setStreamVolume(stream, lastMusicUpPrevVol, 0); } catch (Throwable ignored) {}
                        }
                        RetroSound.hapticTick(app);
                        CoverPopupController.onYellowLongPress(app);
                        return;
                    } else {
                        lastMusicUpMs = 0L;
                        return; // Let normal volume-down pass through!
                    }
                }

                CoverLogger.log("VOL_FB", "stream=" + stream + " " + prev + "->" + cur + " (max=" + max + ") dir=" + (dir < 0 ? "UP" : "DOWN"));

                // Restore volume silently so it stays responsive and never hits 0/max wall
                int restoreTo = prev;
                if (restoreTo <= 0 && max >= 2) restoreTo = 1;
                else if (restoreTo >= max && max >= 2) restoreTo = max - 1;
                if (restoreTo != cur) {
                    ignoreSelfUntilMs = now + 260L;
                    try { am.setStreamVolume(stream, restoreTo, 0); } catch (Throwable ignored) {}
                }

                lastAppCtx = app;
                if (pendingDir == dir) {
                    // Double tap!
                    handler.removeCallbacks(singleTapTask);
                    pendingDir = 0;
                    RetroSound.hapticTick(app);
                    if (dir < 0) {
                        CoverPopupController.onYellowShortPress(app);
                    } else {
                        CoverPopupController.onYellowLongPress(app);
                    }
                } else {
                    if (pendingDir != 0) {
                        handler.removeCallbacks(singleTapTask);
                        CoverPopupController.onVolumeKey(app, pendingDir);
                    }
                    pendingDir = dir;
                    handler.postDelayed(singleTapTask, DOUBLE_TAP_MS);
                }
            }
        };
        try {
            IntentFilter f = new IntentFilter(ACTION_VOL_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    java.lang.reflect.Method m = Context.class.getMethod(
                            "registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class);
                    m.invoke(app, receiver, f, 2); // Context.RECEIVER_EXPORTED = 2
                } catch (Throwable ignored) {
                    app.registerReceiver(receiver, f);
                }
            } else {
                app.registerReceiver(receiver, f);
            }
        } catch (Throwable t) {
            CoverLogger.logError("VOL_FB", "register failed", t);
            receiver = null;
        }
    }

    public static synchronized void unregister(Context ctx) {
        handler.removeCallbacks(singleTapTask);
        pendingDir = 0;
        if (ctx != null && receiver != null) {
            try {
                ctx.getApplicationContext().unregisterReceiver(receiver);
            } catch (Throwable ignored) {
            }
            receiver = null;
        }
    }
}
