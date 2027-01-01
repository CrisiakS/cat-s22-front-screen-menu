package com.cats22.covernotifier;

import android.content.Context;
import android.media.AudioManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

public class RetroSound {
    /** Clean, crisp short haptic pulse on notification dismiss / confirm (no harsh audio!). */
    public static void hapticDismiss(Context ctx) {
        if (!AppConfig.isSoundEnabled(ctx)) return;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
        vibrate(ctx, 22, 220);
    }

    /** Ultra-short subtle tactile tick when scrolling / navigating menu. */
    public static void hapticTick(Context ctx) {
        if (!AppConfig.isSoundEnabled(ctx)) return;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
        vibrate(ctx, 9, 130);
    }

    /** Double micro-pulse when opening Menu via long-press yellow button. */
    public static void hapticMenu(Context ctx) {
        if (!AppConfig.isSoundEnabled(ctx)) return;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createWaveform(new long[]{0, 14, 30, 14}, new int[]{0, 180, 0, 220}, -1));
            }
        } catch (Exception ignored) {
        }
    }

    private static void vibrate(Context ctx, long ms, int amp) {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(ms, amp));
            }
        } catch (Exception ignored) {
        }
    }
}
