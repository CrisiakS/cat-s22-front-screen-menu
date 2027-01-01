package com.cats22.covernotifier;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.provider.AlarmClock;

import java.util.Calendar;
import java.util.Locale;

/**
 * 100% native integration with the phone's built-in Google Clock (com.google.android.deskclock):
 * - Reads the exact next upcoming system alarm via AlarmManager.getNextAlarmClock() (supports multiple alarms!).
 * - Adds new alarms directly into Google Clock via AlarmClock.ACTION_SET_ALARM (EXTRA_SKIP_UI = true).
 * - Dismisses/disables the next upcoming alarm via AlarmClock.ACTION_DISMISS_ALARM.
 * - Zero duplicate alarm engine, zero overlapping alarms!
 */
public class CoverAlarm {
    public static final int EDIT_IDLE = 0; // Shows live next system alarm (Vol+ = add new, Vol- = dismiss next)
    public static final int EDIT_HOUR = 1; // Picking HH for new alarm
    public static final int EDIT_MIN = 2;  // Picking MM (5-min step) for new alarm

    // Live state read from Android's AlarmManager.getNextAlarmClock()
    public static volatile boolean enabled = false;
    public static volatile long nextTriggerMs = 0L;
    public static volatile int nextHour = 7;
    public static volatile int nextMinute = 0;
    public static volatile String nextDayTag = "";

    // Picker state for adding a new alarm to Google Clock
    public static volatile int editHour = 7;
    public static volatile int editMinute = 0;
    public static volatile int editField = EDIT_IDLE;
    public static volatile String feedbackMsg = "";

    // Legacy flag kept false (native Clock handles ringing UI & audio!)
    public static volatile boolean ringing = false;

    private static boolean legacyCancelled = false;

    /** Reads the live next scheduled alarm from Android's AlarmManager (Google Clock / any system alarm). */
    public static void syncFromSystem(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();

        // One-time cleanup of any old v3.3 standalone CoverAlarmReceiver alarm so two alarms never overlap!
        if (!legacyCancelled) {
            legacyCancelled = true;
            try {
                AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
                if (am != null) {
                    Intent oldI = new Intent(app, CoverAlarmReceiver.class);
                    PendingIntent oldPi = PendingIntent.getBroadcast(app, 7797, oldI,
                            PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                    if (oldPi != null) {
                        am.cancel(oldPi);
                        oldPi.cancel();
                    }
                }
            } catch (Exception ignored) {
            }
        }

        try {
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                enabled = false;
                return;
            }
            AlarmManager.AlarmClockInfo info = am.getNextAlarmClock();
            if (info != null && info.getTriggerTime() > System.currentTimeMillis() - 60_000L) {
                nextTriggerMs = info.getTriggerTime();
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(nextTriggerMs);
                nextHour = cal.get(Calendar.HOUR_OF_DAY);
                nextMinute = cal.get(Calendar.MINUTE);
                nextDayTag = formatDayTag(app, cal);
                enabled = true;
            } else {
                enabled = false;
                nextTriggerMs = 0L;
                nextDayTag = "";
            }
        } catch (Exception e) {
            enabled = false;
        }
    }

    /** Alias kept for callers. */
    public static void load(Context ctx) {
        syncFromSystem(ctx);
    }

    public static String getTimeString() {
        return String.format(Locale.US, "%02d:%02d", nextHour, nextMinute);
    }

    public static String getEditTimeString() {
        return String.format(Locale.US, "%02d:%02d", editHour, editMinute);
    }

    /** Adds a real alarm directly into the stock Google Clock app (silently, supports multiple alarms!). */
    public static boolean addSystemAlarm(Context ctx, int h, int m) {
        if (ctx == null) return false;
        int hh = ((h % 24) + 24) % 24;
        int mm = ((m % 60) + 60) % 60;
        try {
            Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
            i.putExtra(AlarmClock.EXTRA_HOUR, hh);
            i.putExtra(AlarmClock.EXTRA_MINUTES, mm);
            i.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.getApplicationContext().startActivity(i);
            feedbackMsg = AppConfig.tr(ctx, "DODANO ", "ADDED ") + String.format(Locale.US, "%02d:%02d", hh, mm) + " ✓";
            editField = EDIT_IDLE;
            return true;
        } catch (Exception e) {
            feedbackMsg = AppConfig.tr(ctx, "BŁĄD ZEGARA", "CLOCK ERROR");
            return false;
        }
    }

    /** Disables/dismisses the next upcoming alarm directly inside stock Google Clock. */
    public static boolean dismissNextSystemAlarm(Context ctx) {
        if (ctx == null) return false;
        try {
            Intent i = new Intent(AlarmClock.ACTION_DISMISS_ALARM);
            i.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT);
            i.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.getApplicationContext().startActivity(i);
            feedbackMsg = AppConfig.tr(ctx, "WYŁĄCZONO NASTĘPNY", "NEXT ALARM OFF");
            return true;
        } catch (Exception e) {
            feedbackMsg = AppConfig.tr(ctx, "OTWÓRZ ZEGAR", "OPEN CLOCK");
            return false;
        }
    }

    /** Opens the original Google Clock app's full alarm list on the main screen. */
    public static void openStockClockAlarms(Context ctx) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception ignored) {
        }
    }

    public static void stepEdit(Context ctx, int delta) {
        int dir = -delta; // Vol+ -> +1, Vol- -> -1
        feedbackMsg = "";
        if (editField == EDIT_IDLE) {
            if (delta < 0) {
                // Vol+ starts adding a new alarm (seeded from next alarm or current hour + 1)
                seedPickerFromNowOrNext();
                editField = EDIT_HOUR;
            } else if (enabled) {
                // Vol- turns off the next upcoming alarm in Google Clock
                dismissNextSystemAlarm(ctx);
            } else {
                seedPickerFromNowOrNext();
                editField = EDIT_HOUR;
            }
        } else if (editField == EDIT_HOUR) {
            editHour = ((editHour + dir) % 24 + 24) % 24;
        } else if (editField == EDIT_MIN) {
            int m5 = (editMinute / 5) * 5;
            editMinute = ((m5 + dir * 5) % 60 + 60) % 60;
        }
    }

    public static boolean onYellowPress(Context ctx) {
        feedbackMsg = "";
        if (editField == EDIT_IDLE) {
            seedPickerFromNowOrNext();
            editField = EDIT_HOUR;
            return false;
        } else if (editField == EDIT_HOUR) {
            editField = EDIT_MIN;
            return false;
        } else {
            addSystemAlarm(ctx, editHour, editMinute);
            return true; // Caller should re-sync from AlarmManager after ~500ms!
        }
    }

    private static void seedPickerFromNowOrNext() {
        if (enabled) {
            editHour = nextHour;
            editMinute = (nextMinute / 5) * 5;
        } else {
            Calendar cal = Calendar.getInstance();
            editHour = (cal.get(Calendar.HOUR_OF_DAY) + 1) % 24;
            editMinute = 0;
        }
    }

    private static String formatDayTag(Context ctx, Calendar target) {
        boolean en = AppConfig.isEn(ctx);
        Calendar now = Calendar.getInstance();
        int dNow = now.get(Calendar.DAY_OF_YEAR);
        int yNow = now.get(Calendar.YEAR);
        int dTgt = target.get(Calendar.DAY_OF_YEAR);
        int yTgt = target.get(Calendar.YEAR);
        if (yNow == yTgt && dNow == dTgt) return en ? "TODAY" : "DZIŚ";
        now.add(Calendar.DAY_OF_YEAR, 1);
        if (now.get(Calendar.YEAR) == yTgt && now.get(Calendar.DAY_OF_YEAR) == dTgt) return en ? "TOMORROW" : "JUTRO";
        String[] days = en
                ? new String[]{"", "SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"}
                : new String[]{"", "NDZ", "PON", "WT", "ŚR", "CZW", "PT", "SOB"};
        int dow = target.get(Calendar.DAY_OF_WEEK);
        return (dow >= 1 && dow <= 7) ? days[dow] : "";
    }

    public static void stopRinging(Context ctx) {
        ringing = false;
    }

    public static void startRinging(Context ctx) {
        // Unused: stock Google Clock handles all alarm ringing natively!
    }
}
