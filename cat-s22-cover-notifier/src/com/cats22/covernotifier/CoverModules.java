package com.cats22.covernotifier;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaRecorder;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Hardware-backed mini-app modules for the 128x128 Cover Mini-OS:
 * - Walk / Trek tracker (QTI hardware Step Counter + ICP-10100 Barometer, 0% GPS!)
 * - Media remote (ReVanced YT Music / Spotify via MediaSessionManager)
 * - Stopwatch
 * - Rear LED Flashlight + Battery/Barometer telemetry
 */
public class CoverModules {
    // --- Walk / Trek state ---
    public static volatile boolean walkActive = false;
    public static volatile long walkStartElapsedMs = 0L;
    public static volatile long walkAccumulatedMs = 0L;
    public static volatile int walkSteps = 0;
    public static volatile int walkPage = 0; // 0 = Steps/Walker/km/Time, 1 = Barometer/Elev/kcal

    private static float baselineStepSensor = -1f;
    private static float lastStepSensor = -1f;
    public static volatile float currentPressureHpa = 0f;
    private static float walkStartPressureHpa = 0f;
    public static volatile float elevationDeltaM = 0f;

    // --- Stopwatch state ---
    public static volatile boolean swRunning = false;
    public static volatile int sysMenuCursor = 0;
    public static volatile long swStartElapsedMs = 0L;
    public static volatile long swAccumulatedMs = 0L;

    // --- Flashlight state ---
    public static volatile boolean torchOn = false;

    // --- Voice Recorder state ---
    public static volatile boolean recording = false;
    public static volatile long recStartElapsedMs = 0L;
    public static volatile String recStatus = "OK";
    public static volatile int recAmpLevel = 0; // 0..8 VU bars
    private static MediaRecorder mediaRecorder = null;
    private static ParcelFileDescriptor recPfd = null;
    private static Uri recUri = null;

    // --- Sensor listener (only registered when walkActive or viewing Walk/Tools!) ---
    private static boolean sensorsRegistered = false;
    private static SensorManager sensorManager;

    private static final SensorEventListener sensorListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.sensor == null) return;
            int type = event.sensor.getType();
            if (type == Sensor.TYPE_STEP_COUNTER && event.values.length > 0) {
                float totalSteps = event.values[0];
                if (lastStepSensor < 0f) {
                    lastStepSensor = totalSteps;
                }
                if (walkActive) {
                    if (baselineStepSensor < 0f) {
                        baselineStepSensor = totalSteps - walkSteps;
                    }
                    int computed = Math.max(0, Math.round(totalSteps - baselineStepSensor));
                    walkSteps = computed;
                }
                lastStepSensor = totalSteps;
            } else if (type == Sensor.TYPE_PRESSURE && event.values.length > 0) {
                float hpa = event.values[0];
                if (hpa > 300f && hpa < 1200f) {
                    currentPressureHpa = hpa;
                    if (walkActive) {
                        if (walkStartPressureHpa <= 0f) {
                            walkStartPressureHpa = hpa;
                        }
                        float altNow = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, hpa);
                        float altStart = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, walkStartPressureHpa);
                        elevationDeltaM = altNow - altStart;
                    }
                }
            }
        }

        @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    };

    public static void ensureSensorsActive(Context ctx, boolean needBarometer) {
        if (sensorsRegistered && !needBarometer) return;
        sensorManager = (SensorManager) ctx.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager == null) return;
        try {
            Sensor step = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
            if (step != null && !sensorsRegistered) {
                // Hardware batching with low power; zero GPS!
                sensorManager.registerListener(sensorListener, step, SensorManager.SENSOR_DELAY_NORMAL, 2000000);
            }
            if (needBarometer) {
                Sensor pres = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE);
                if (pres != null) {
                    sensorManager.registerListener(sensorListener, pres, SensorManager.SENSOR_DELAY_NORMAL);
                }
            }
            sensorsRegistered = true;
        } catch (Exception ignored) {
        }
    }

    public static void releaseSensorsIfIdle() {
        if (walkActive || !sensorsRegistered || sensorManager == null) return;
        try {
            sensorManager.unregisterListener(sensorListener);
        } catch (Exception ignored) {
        }
        sensorsRegistered = false;
    }

    public static void toggleWalk(Context ctx) {
        if (!walkActive) {
            walkActive = true;
            walkStartElapsedMs = SystemClock.elapsedRealtime();
            if (lastStepSensor >= 0f) {
                baselineStepSensor = lastStepSensor - walkSteps;
            } else {
                baselineStepSensor = -1f;
            }
            if (currentPressureHpa > 300f && walkStartPressureHpa <= 0f) {
                walkStartPressureHpa = currentPressureHpa;
            }
            ensureSensorsActive(ctx, true);
        } else {
            walkAccumulatedMs += (SystemClock.elapsedRealtime() - walkStartElapsedMs);
            walkActive = false;
        }
    }

    public static void resetWalk() {
        walkActive = false;
        walkAccumulatedMs = 0L;
        walkStartElapsedMs = 0L;
        walkSteps = 0;
        baselineStepSensor = lastStepSensor;
        walkStartPressureHpa = currentPressureHpa;
        elevationDeltaM = 0f;
        releaseSensorsIfIdle();
    }

    public static long getWalkElapsedMs() {
        if (walkActive) {
            return walkAccumulatedMs + (SystemClock.elapsedRealtime() - walkStartElapsedMs);
        }
        return walkAccumulatedMs;
    }

    public static float getWalkKm() {
        return walkSteps * 0.00074f; // ~74 cm average stride
    }

    public static int getWalkKcal() {
        return Math.round(walkSteps * 0.042f);
    }

    // --- Stopwatch (legacy) & Kitchen Timer ---
    public static volatile int timerPresetSec = 300; // Default 5:00
    public static volatile long timerRemainingMs = 300_000L;
    public static volatile long timerEndElapsedMs = 0L;
    public static volatile boolean timerRunning = false;
    public static volatile boolean timerRinging = false;
    private static long lastTimerVibMs = 0L;

    public static void adjustTimer(int delta) {
        // delta < 0 (Vol+) increases, delta > 0 (Vol-) decreases
        if (timerRinging) {
            silenceTimer();
            return;
        }
        int dir = -delta;
        int step = (timerPresetSec >= 900 || (timerPresetSec == 900 && dir > 0)) ? 300 : 60;
        if (timerPresetSec == 900 && dir < 0) step = 60;
        int next = timerPresetSec + dir * step;
        if (next < 60) next = 60;
        if (next > 5400) next = 5400; // Max 90 min
        timerPresetSec = next;
        if (!timerRunning) {
            timerRemainingMs = timerPresetSec * 1000L;
        }
    }

    public static void toggleTimer() {
        if (timerRinging) {
            silenceTimer();
            return;
        }
        if (!timerRunning) {
            if (timerRemainingMs <= 0L) timerRemainingMs = timerPresetSec * 1000L;
            timerEndElapsedMs = SystemClock.elapsedRealtime() + timerRemainingMs;
            timerRunning = true;
        } else {
            timerRemainingMs = Math.max(0L, timerEndElapsedMs - SystemClock.elapsedRealtime());
            timerRunning = false;
        }
    }

    public static void resetTimer() {
        timerRunning = false;
        timerRinging = false;
        timerRemainingMs = timerPresetSec * 1000L;
    }

    public static void silenceTimer() {
        timerRinging = false;
        timerRunning = false;
        timerRemainingMs = timerPresetSec * 1000L;
    }

    public static long getTimerRemainingMs(Context ctx) {
        if (timerRunning) {
            long rem = timerEndElapsedMs - SystemClock.elapsedRealtime();
            if (rem <= 0L) {
                timerRunning = false;
                timerRemainingMs = 0L;
                timerRinging = true;
                if (ctx != null) RetroSound.hapticMenu(ctx);
                return 0L;
            }
            timerRemainingMs = rem;
            return rem;
        }
        if (timerRinging && ctx != null) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastTimerVibMs > 750L) {
                lastTimerVibMs = now;
                RetroSound.hapticDismiss(ctx);
            }
        }
        return timerRemainingMs;
    }

    public static void toggleStopwatch() {
        toggleTimer();
    }

    public static void resetStopwatch() {
        swRunning = false;
        swAccumulatedMs = 0L;
        swStartElapsedMs = 0L;
    }

    public static long getStopwatchMs() {
        if (swRunning) {
            return swAccumulatedMs + (SystemClock.elapsedRealtime() - swStartElapsedMs);
        }
        return swAccumulatedMs;
    }

    // --- Media Remote (ReVanced YT Music, Spotify, etc.) ---
    public static class MediaInfo {
        public String title = "";
        public String artist = "";
        public boolean playing = false;
        public boolean hasSession = false;
    }

    private static MediaController getActiveController(Context ctx) {
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return null;
            ComponentName cn = new ComponentName(ctx.getApplicationContext(), CoverNotifListener.class);
            List<MediaController> list = msm.getActiveSessions(cn);
            if (list == null || list.isEmpty()) return null;
            for (MediaController mc : list) {
                PlaybackState ps = mc.getPlaybackState();
                if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) return mc;
            }
            return list.get(0);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static MediaInfo getMediaInfo(Context ctx) {
        MediaInfo info = new MediaInfo();
        info.title = Lang.t(ctx, "tools", "media_none");
        info.artist = Lang.t(ctx, "tools", "media_start");
        MediaController mc = getActiveController(ctx);
        if (mc == null) return info;
        info.hasSession = true;
        MediaMetadata md = mc.getMetadata();
        if (md != null) {
            String t = md.getString(MediaMetadata.METADATA_KEY_TITLE);
            String a = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (t != null && !t.trim().isEmpty()) info.title = t.trim();
            if (a != null && !a.trim().isEmpty()) info.artist = a.trim();
        }
        PlaybackState ps = mc.getPlaybackState();
        info.playing = (ps != null && ps.getState() == PlaybackState.STATE_PLAYING);
        return info;
    }

    public static void mediaPlayPause(Context ctx) {
        MediaController mc = getActiveController(ctx);
        if (mc == null) return;
        try {
            PlaybackState ps = mc.getPlaybackState();
            if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                mc.getTransportControls().pause();
            } else {
                mc.getTransportControls().play();
            }
        } catch (Exception ignored) {
        }
    }

    public static void mediaSkip(Context ctx, boolean next) {
        MediaController mc = getActiveController(ctx);
        if (mc == null) return;
        try {
            if (next) mc.getTransportControls().skipToNext();
            else mc.getTransportControls().skipToPrevious();
        } catch (Exception ignored) {
        }
    }

    // --- Rear Flashlight ---
    public static boolean toggleTorch(Context ctx) {
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return torchOn;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lens = cc.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash) && (lens == null || lens == CameraCharacteristics.LENS_FACING_BACK)) {
                    torchOn = !torchOn;
                    cm.setTorchMode(id, torchOn);
                    return torchOn;
                }
            }
        } catch (Exception ignored) {
        }
        return torchOn;
    }

    // --- Quick Ringer Mode Toggle (Ring -> Vibrate -> Silent) ---
    public static String getRingerLabel(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return Lang.t(ctx, "tools", "ringer_ring");
        int m = am.getRingerMode();
        if (m == AudioManager.RINGER_MODE_SILENT) return Lang.t(ctx, "tools", "ringer_silent");
        if (m == AudioManager.RINGER_MODE_VIBRATE) return Lang.t(ctx, "tools", "ringer_vibrate");
        return Lang.t(ctx, "tools", "ringer_ring");
    }

    public static String getRingerShort(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return Lang.t(ctx, "tools", "ringer_short_ring");
        int m = am.getRingerMode();
        if (m == AudioManager.RINGER_MODE_SILENT) return Lang.t(ctx, "tools", "ringer_short_sil");
        if (m == AudioManager.RINGER_MODE_VIBRATE) return Lang.t(ctx, "tools", "ringer_short_vib");
        return Lang.t(ctx, "tools", "ringer_short_ring");
    }

    public static void cycleRingerMode(Context ctx) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            int cur = am.getRingerMode();
            int next = (cur == AudioManager.RINGER_MODE_NORMAL) ? AudioManager.RINGER_MODE_VIBRATE
                    : (cur == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL);
            am.setRingerMode(next);
        } catch (Exception ignored) {
            // If DND policy blocks SILENT, toggle between NORMAL and VIBRATE cleanly
            try {
                AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.setRingerMode(am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL
                            ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
                }
            } catch (Exception ignored2) {}
        }
    }

    // --- Voice Note Recorder (saves .m4a cleanly to Music/CoverNotes via MediaStore) ---
    public static void toggleRecording(Context ctx) {
        if (recording) {
            stopRecording(ctx);
        } else {
            startRecording(ctx);
        }
    }

    private static void startRecording(Context ctx) {
        Context appCtx = ctx.getApplicationContext();
        stopRecording(appCtx);
        try {
            Intent micSvc = new Intent(appCtx, CoverCameraService.class);
            micSvc.setAction(CoverCameraService.ACTION_MIC);
            appCtx.startForegroundService(micSvc);
        } catch (Throwable ignored) {}

        try {
            String name = "NOTE_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".m4a";
            mediaRecorder = new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioEncodingBitRate(96000);
            mediaRecorder.setAudioSamplingRate(44100);

            if (android.os.Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
                cv.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4");
                cv.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/CoverNotes");
                cv.put(MediaStore.Audio.Media.IS_PENDING, 1);

                ContentResolver cr = appCtx.getContentResolver();
                recUri = cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv);
                if (recUri == null) {
                    recStatus = Lang.t(appCtx, "tools", "rec_err_write");
                    cleanupRecorder(appCtx, false);
                    return;
                }
                recPfd = cr.openFileDescriptor(recUri, "w");
                if (recPfd == null) {
                    recStatus = Lang.t(appCtx, "tools", "rec_err_file");
                    cleanupRecorder(appCtx, false);
                    return;
                }
                mediaRecorder.setOutputFile(recPfd.getFileDescriptor());
            } else {
                java.io.File dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                if (dir != null && !dir.exists()) dir.mkdirs();
                java.io.File out = new java.io.File(dir, name);
                mediaRecorder.setOutputFile(out.getAbsolutePath());
            }
            mediaRecorder.prepare();
            mediaRecorder.start();

            recording = true;
            recStartElapsedMs = SystemClock.elapsedRealtime();
            recStatus = Lang.t(appCtx, "tools", "rec_recording");
            recAmpLevel = 1;
        } catch (Exception e) {
            recStatus = Lang.t(appCtx, "tools", "rec_err_mic");
            cleanupRecorder(appCtx, false);
        }
    }

    public static void stopRecording(Context ctx) {
        if (!recording && mediaRecorder == null) return;
        boolean saved = false;
        if (mediaRecorder != null) {
            try {
                mediaRecorder.stop();
                saved = true;
            } catch (Exception ignored) {
            }
        }
        cleanupRecorder(ctx, saved);
        recStatus = saved ? "ZAPISANO .M4A ✓" : "GOTOWY";
    }

    private static void cleanupRecorder(Context ctx, boolean finalizeFile) {
        recording = false;
        recAmpLevel = 0;
        if (mediaRecorder != null) {
            try { mediaRecorder.release(); } catch (Exception ignored) {}
            mediaRecorder = null;
        }
        if (recPfd != null) {
            try { recPfd.close(); } catch (Exception ignored) {}
            recPfd = null;
        }
        if (recUri != null && ctx != null) {
            ContentResolver cr = ctx.getApplicationContext().getContentResolver();
            try {
                if (finalizeFile) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.Audio.Media.IS_PENDING, 0);
                    cr.update(recUri, cv, null, null);
                } else {
                    cr.delete(recUri, null, null);
                }
            } catch (Exception ignored) {}
            recUri = null;
        }
        if (ctx != null && !CoverCameraController.isOpen && !CoverGpsEngine.active) {
            try { ctx.getApplicationContext().stopService(new Intent(ctx.getApplicationContext(), CoverCameraService.class)); }
            catch (Exception ignored) {}
        }
    }

    public static long getRecElapsedMs() {
        return recording ? (SystemClock.elapsedRealtime() - recStartElapsedMs) : 0L;
    }

    public static void sampleRecAmplitude() {
        if (!recording || mediaRecorder == null) { recAmpLevel = 0; return; }
        try {
            int amp = mediaRecorder.getMaxAmplitude();
            recAmpLevel = Math.min(8, Math.max(1, (int) Math.round(Math.sqrt(amp / 32767.0) * 8.5)));
        } catch (Exception ignored) {
        }
    }

    // --- Battery telemetry ---
    public static class BatteryInfo {
        public int pct = -1;
        public float tempC = 0f;
        public float voltV = 0f;
        public boolean charging = false;
        public boolean plugged = false;
    }

    public static BatteryInfo readBatteryInfo(Context ctx) {
        BatteryInfo b = new BatteryInfo();
        try {
            Intent bi = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lvl = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (lvl >= 0 && sc > 0) b.pct = Math.round((lvl * 100f) / sc);
                b.tempC = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
                b.voltV = bi.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f;
                int status = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int plugged = bi.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                b.plugged = (plugged != 0);
                b.charging = (status == BatteryManager.BATTERY_STATUS_CHARGING) || (b.plugged && b.pct < 100);
            }
        } catch (Exception ignored) {
        }
        return b;
    }
}
