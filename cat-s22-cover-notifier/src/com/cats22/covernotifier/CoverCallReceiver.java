package com.cats22.covernotifier;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

/**
 * Listens for Android PHONE_STATE transitions (RINGING / OFFHOOK / IDLE) so the 128x128 cover screen
 * immediately shows the Escape '97 Incoming Call HUD with 1-button Speakerphone Answer!
 */
public class CoverCallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        CoverCallController.onPhoneStateChanged(context, state, number);
    }
}
