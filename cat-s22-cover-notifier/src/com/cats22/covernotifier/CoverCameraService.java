package com.cats22.covernotifier;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Ephemeral ForegroundService (camera | microphone | location) that ONLY runs while
 * the user is actively inside Cover Selfie, Voice Recorder, or Cover GPS mode,
 * so Android 11 allows Camera2 / Mic / GNSS cleanly while the flip lid is closed.
 * Stops immediately on exit/sleep -> 0% background drain!
 */
public class CoverCameraService extends Service {
    public static final String ACTION_CAMERA = "com.cats22.covernotifier.ACT_CAMERA";
    public static final String ACTION_MIC = "com.cats22.covernotifier.ACT_MIC";
    public static final String ACTION_GPS = "com.cats22.covernotifier.ACT_GPS";

    private static final String CH_ID = "cover_hw_active";
    private static final int NOTIF_ID = 808;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = (intent != null && intent.getAction() != null) ? intent.getAction() : ACTION_CAMERA;

        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CH_ID) == null) {
            NotificationChannel ch = new NotificationChannel(CH_ID, "Cover Hardware", NotificationManager.IMPORTANCE_LOW);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }

        String title = Lang.t(this, "camera", "fgs_cam_title");
        String text = Lang.t(this, "camera", "fgs_cam_text");
        int icon = android.R.drawable.ic_menu_camera;
        int fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;

        if (ACTION_GPS.equals(action)) {
            title = Lang.t(this, "camera", "fgs_gps_title");
            text = Lang.t(this, "camera", "fgs_gps_text");
            icon = android.R.drawable.ic_menu_mylocation;
            fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        } else if (ACTION_MIC.equals(action)) {
            title = Lang.t(this, "camera", "fgs_mic_title");
            text = Lang.t(this, "camera", "fgs_mic_text");
            icon = android.R.drawable.ic_btn_speak_now;
            fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }

        Notification n = new Notification.Builder(this, CH_ID)
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(icon)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= 29) {
            try {
                startForeground(NOTIF_ID, n, fgType);
            } catch (Throwable e) {
                try {
                    startForeground(NOTIF_ID, n);
                } catch (Throwable e2) {
                    CoverLogger.log("FGS", "startForeground blocked on API " + Build.VERSION.SDK_INT + ": " + e2.getClass().getSimpleName());
                    stopSelf();
                }
            }
        } else {
            try {
                startForeground(NOTIF_ID, n);
            } catch (Throwable e) {
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
