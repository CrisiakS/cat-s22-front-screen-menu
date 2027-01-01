package com.cats22.covernotifier;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Fires when the scheduled Escape '97 Alarm Clock triggers — wakes cover screen,
 * plays alarm audio & pulsing vibration until dismissed with any side button.
 */
public class CoverAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        CoverAlarm.load(context);
        CoverAlarm.startRinging(context);
    }
}
