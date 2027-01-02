package com.cats22.covernotifier;

import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.LruCache;
import android.view.Display;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class CoverNotifListener extends NotificationListenerService {
    public static volatile boolean isConnected = false;
    private static volatile CoverNotifListener instance;
    private static final LruCache<String, Bitmap> iconCache = new LruCache<String, Bitmap>(24);

    private DisplayManager displayManager;
    private int lastMainState = Display.STATE_ON;
    private int lastCoverState = Display.STATE_OFF;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int displayId) {}
        @Override public void onDisplayRemoved(int displayId) {}

        @Override
        public void onDisplayChanged(int displayId) {
            if (displayManager == null || !AppConfig.isEnabled(CoverNotifListener.this)) return;
            Display d = displayManager.getDisplay(displayId);
            if (d == null) return;
            int st = d.getState();

            if (displayId == Display.DEFAULT_DISPLAY) {
                int prev = lastMainState;
                lastMainState = st;
                boolean wasOff = (prev == Display.STATE_OFF || prev == Display.STATE_DOZE || prev == Display.STATE_DOZE_SUSPEND);
                if (st == Display.STATE_ON && wasOff) {
                    // Lid opened: cleanly remove cover overlay
                    CoverPopupController.fullDismiss();
                } else if (st != Display.STATE_ON && prev == Display.STATE_ON) {
                    // Lid closed: immediately attach silent cover Presentation so waking never flashes stock clock!
                    CoverPopupController.attachSilentForClosedLid(CoverNotifListener.this);
                }
            } else {
                int prev = lastCoverState;
                lastCoverState = st;
                if (st == Display.STATE_ON && prev != Display.STATE_ON) {
                    // Outer cover screen woke up -> immediately refresh time/battery/unread alerts!
                    CoverPopupController.onCoverDisplayTurnedOn(CoverNotifListener.this);
                }
            }
        }
    };

    private final BroadcastReceiver pttReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // AccessibilityService handles short/long press cleanly; keep receiver only as fallback if Accessibility disconnected
            if (CoverKeyAccessibilityService.isConnected || !AppConfig.isEnabled(context)) return;
            if (CoverPopupController.isLidClosed(context) && CoverPopupController.isInteractiveSession()) {
                CoverPopupController.onYellowShortPress(context);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        if (displayManager != null) {
            try {
                Display main = displayManager.getDisplay(Display.DEFAULT_DISPLAY);
                if (main != null) lastMainState = main.getState();
                Display[] all = displayManager.getDisplays();
                if (all != null) {
                    for (Display d : all) {
                        if (d.getDisplayId() != Display.DEFAULT_DISPLAY) {
                            lastCoverState = d.getState();
                            break;
                        }
                    }
                }
                displayManager.registerDisplayListener(displayListener, handler);
            } catch (Exception ignored) {
            }
        }
        try {
            IntentFilter f = new IntentFilter();
            f.addAction("android.intent.action.PTT.down");
            f.addAction("com.kodiak.intent.action.PTT_BUTTON");
            registerReceiver(pttReceiver, f);
        } catch (Exception ignored) {
        }
        CoverVolumeFallback.register(this);
        // If lid is already closed when service starts, attach silently right away
        if (AppConfig.isEnabled(this) && CoverPopupController.isLidClosed(this)) {
            CoverPopupController.attachSilentForClosedLid(this);
        }
    }

    @Override
    public void onDestroy() {
        if (displayManager != null) {
            try { displayManager.unregisterDisplayListener(displayListener); } catch (Exception ignored) {}
        }
        try { unregisterReceiver(pttReceiver); } catch (Exception ignored) {}
        CoverVolumeFallback.unregister(this);
        instance = null;
        isConnected = false;
        CoverPopupController.fullDismiss();
        super.onDestroy();
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        isConnected = true;
        instance = this;
        if (AppConfig.isEnabled(this) && CoverPopupController.isLidClosed(this)) {
            CoverPopupController.attachSilentForClosedLid(this);
        }
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        isConnected = false;
        CoverPopupController.fullDismiss();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !AppConfig.isEnabled(this)) return;
        Notification n = sbn.getNotification();
        if (n != null && Notification.CATEGORY_CALL.equals(n.category)) {
            String title = "";
            String text = "";
            if (n.extras != null) {
                CharSequence csT = n.extras.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence csB = n.extras.getCharSequence(Notification.EXTRA_TEXT);
                if (csT != null) title = csT.toString();
                if (csB != null) text = csB.toString();
            }
            CoverCallController.onCallNotification(this, title, text, true);
            return;
        }
        NotifItem item = parseSbn(this, sbn);
        if (item == null) return;
        CoverPopupController.showIncoming(this, item, false);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        Notification n = sbn.getNotification();
        if (n != null && Notification.CATEGORY_CALL.equals(n.category)) {
            CoverCallController.onCallNotification(this, "", "", false);
        }
    }

    public static List<NotifItem> getCurrentWatchedNotifications(Context ctx) {
        List<NotifItem> result = new ArrayList<NotifItem>();
        CoverNotifListener inst = instance;
        if (inst == null) return result;
        try {
            StatusBarNotification[] active = inst.getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    NotifItem item = parseSbn(ctx, sbn);
                    if (item != null) result.add(item);
                }
            }
        } catch (Exception ignored) {
        }
        Collections.sort(result, new Comparator<NotifItem>() {
            @Override
            public int compare(NotifItem a, NotifItem b) {
                return Long.compare(b.postTime, a.postTime);
            }
        });
        return result;
    }

    public static void dismissByKey(String key) {
        CoverNotifListener inst = instance;
        if (inst != null && key != null) {
            try {
                inst.cancelNotification(key);
            } catch (Exception ignored) {
            }
        }
    }

    public static Bitmap loadAppIcon(Context ctx, String pkg, Notification n) {
        if (pkg != null) {
            Bitmap cached = iconCache.get(pkg);
            if (cached != null && !cached.isRecycled()) return cached;
        }
        Drawable d = null;
        if (pkg != null) {
            try { d = ctx.getPackageManager().getApplicationIcon(pkg); } catch (Exception ignored) {}
        }
        if (d == null && n != null && n.getSmallIcon() != null) {
            try { d = n.getSmallIcon().loadDrawable(ctx); } catch (Exception ignored) {}
        }
        if (d == null) return null;
        try {
            int sz = 32;
            Bitmap bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            d.setBounds(0, 0, sz, sz);
            d.draw(c);
            if (pkg != null) iconCache.put(pkg, bmp);
            return bmp;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static NotifItem parseSbn(Context ctx, StatusBarNotification sbn) {
        if (sbn == null) return null;
        String pkg = sbn.getPackageName();
        if (ctx.getPackageName().equals(pkg)) return null;

        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return null;
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return null;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return null;

        AppConfig.AppEntry entry = AppConfig.matchPackage(ctx, pkg);
        if (entry == null) return null;

        Bundle extras = n.extras;
        String title = str(extras.getCharSequence(Notification.EXTRA_TITLE));
        String bigText = str(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        String text = str(extras.getCharSequence(Notification.EXTRA_TEXT));
        String body = (bigText != null && !bigText.isEmpty()) ? bigText : text;
        if (body == null || body.isEmpty()) {
            CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null && lines.length > 0) body = str(lines[lines.length - 1]);
        }
        if ((title == null || title.isEmpty()) && (body == null || body.isEmpty())) return null;

        String label = entry.label;
        int color = entry.color;
        String iconPkg = pkg;

        if ("com.android.shell".equals(pkg) && title != null) {
            String low = title.toLowerCase(Locale.ROOT);
            if (low.contains("whatsapp")) {
                label = "WhatsApp"; color = 0xFF22C55E; iconPkg = "com.whatsapp";
            } else if (low.contains("mbank")) {
                label = "mBank"; color = 0xFFEF4444; iconPkg = "pl.mbank";
            } else if (low.contains("messenger")) {
                label = "Messenger"; color = 0xFF3B82F6; iconPkg = "com.facebook.orca";
            } else if (low.contains("teams")) {
                label = "Teams"; color = 0xFF818CF8; iconPkg = "com.microsoft.teams";
            }
        }

        String sender = (title != null && !title.isEmpty()) ? title : label;
        String message = (body != null && !body.isEmpty()) ? body : "Nowe powiadomienie";
        Bitmap icon = loadAppIcon(ctx, iconPkg, n);
        return new NotifItem(sbn.getKey(), pkg, label, color, sender, message, sbn.getPostTime(), icon);
    }

    private static String str(CharSequence cs) {
        return cs == null ? null : cs.toString().trim();
    }
}
