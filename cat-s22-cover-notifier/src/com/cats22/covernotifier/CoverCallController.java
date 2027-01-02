package com.cats22.covernotifier;

import android.content.Context;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;

/**
 * Hands-Free Cover Call Controller for Cat S22 Flip:
 * - Resolves incoming caller name via ContactsContract.PhoneLookup (+ Dialer notification fallback)
 * - Answers ringing call directly onto SPEAKERPHONE without opening the flip lid!
 * - Supports Silence Ringer, Decline/Hang Up, Speaker toggle, and Mic Mute via the 3 side buttons.
 */
public class CoverCallController {
    public static final int STATE_IDLE = 0;
    public static final int STATE_RINGING = 1;
    public static final int STATE_ACTIVE = 2;

    public static volatile int callState = STATE_IDLE;
    public static volatile String callerName = "";
    public static volatile String callerNumber = "";
    public static volatile boolean speakerOn = false;
    public static volatile boolean micMuted = false;
    public static volatile boolean ringerSilenced = false;
    public static volatile long callStartElapsedMs = 0L;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static volatile boolean wantSpeakerOnConnect = false;

    public static boolean isCallScreenActive() {
        return callState != STATE_IDLE;
    }

    public static void onPhoneStateChanged(Context ctx, String stateStr, String number) {
        if (ctx == null || stateStr == null) return;
        Context app = ctx.getApplicationContext();

        if (number != null && !number.trim().isEmpty()) {
            callerNumber = number.trim();
            String resolved = lookupContactName(app, callerNumber);
            if (resolved != null && !resolved.isEmpty()) {
                callerName = resolved;
            } else if (callerName.isEmpty()) {
                callerName = callerNumber;
            }
        }

        if ("RINGING".equals(stateStr)) {
            callState = STATE_RINGING;
            ringerSilenced = false;
            micMuted = false;
            speakerOn = false;
            wantSpeakerOnConnect = false;
            callStartElapsedMs = 0L;
            CoverPopupController.onCallStateUpdated(app);
        } else if ("OFFHOOK".equals(stateStr)) {
            if (callState != STATE_ACTIVE) {
                callStartElapsedMs = SystemClock.elapsedRealtime();
            }
            callState = STATE_ACTIVE;
            if (wantSpeakerOnConnect) {
                enforceSpeakerphone(app, true);
            } else {
                syncAudioFlags(app);
            }
            CoverPopupController.onCallStateUpdated(app);
        } else if ("IDLE".equals(stateStr)) {
            callState = STATE_IDLE;
            callerName = "";
            callerNumber = "";
            speakerOn = false;
            micMuted = false;
            ringerSilenced = false;
            wantSpeakerOnConnect = false;
            callStartElapsedMs = 0L;
            CoverPopupController.onCallStateUpdated(app);
        }
    }

    /** Enriches caller display name from the system Dialer's CATEGORY_CALL notification if available. */
    public static void onCallNotification(Context ctx, String title, String text, boolean posted) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        if (posted) {
            if (title != null && !title.trim().isEmpty()) {
                String t = title.trim();
                if (!t.equalsIgnoreCase("Telefon") && !t.equalsIgnoreCase("Phone")) {
                    callerName = t;
                }
            }
            if (callerNumber.isEmpty() && text != null && text.matches(".*\\d{3,}.*")) {
                callerNumber = text.trim();
            }
            if (callState == STATE_IDLE) {
                // Fallback if PHONE_STATE broadcast hasn't arrived yet
                boolean ongoing = text != null && (text.toLowerCase().contains("trwa")
                        || text.toLowerCase().contains("ongoing") || text.contains(":"));
                callState = ongoing ? STATE_ACTIVE : STATE_RINGING;
                if (ongoing && callStartElapsedMs == 0L) callStartElapsedMs = SystemClock.elapsedRealtime();
            }
            CoverPopupController.onCallStateUpdated(app);
        } else if (callState != STATE_IDLE) {
            boolean stillInCall = false;
            try {
                TelephonyManager tm = (TelephonyManager) app.getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null && tm.getCallState() != TelephonyManager.CALL_STATE_IDLE) {
                    stillInCall = true;
                }
            } catch (Exception ignored) {
            }
            if (!stillInCall) {
                callState = STATE_IDLE;
                callerName = "";
                callerNumber = "";
                speakerOn = false;
                micMuted = false;
                ringerSilenced = false;
                wantSpeakerOnConnect = false;
                callStartElapsedMs = 0L;
                CoverPopupController.onCallStateUpdated(app);
            }
        }
    }

    /** Answers the ringing call AND automatically routes audio straight to SPEAKERPHONE! */
    public static void answerOnSpeaker(final Context ctx) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext();
        wantSpeakerOnConnect = true;
        speakerOn = true;
        try {
            TelecomManager tm = (TelecomManager) app.getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) {
                tm.acceptRingingCall();
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }
        // Re-assert speakerphone across the Qualcomm audio HAL handoff so it stays on loudspeaker!
        enforceSpeakerphone(app, true);
        handler.postDelayed(new Runnable() { @Override public void run() { if (callState != STATE_IDLE) enforceSpeakerphone(app, true); } }, 300L);
        handler.postDelayed(new Runnable() { @Override public void run() { if (callState != STATE_IDLE) enforceSpeakerphone(app, true); } }, 800L);
        handler.postDelayed(new Runnable() { @Override public void run() { if (callState != STATE_IDLE) enforceSpeakerphone(app, true); } }, 1500L);
    }

    public static void silenceRinger(Context ctx) {
        if (ctx == null) return;
        ringerSilenced = true;
        try {
            TelecomManager tm = (TelecomManager) ctx.getApplicationContext().getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) tm.silenceRinger();
        } catch (Exception ignored) {
        }
    }

    public static void endOrDeclineCall(Context ctx) {
        if (ctx == null) return;
        wantSpeakerOnConnect = false;
        if (android.os.Build.VERSION.SDK_INT < 28) return;
        try {
            TelecomManager tm = (TelecomManager) ctx.getApplicationContext().getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) tm.endCall();
        } catch (Throwable ignored) {
        }
    }

    public static void toggleSpeaker(Context ctx) {
        if (ctx == null) return;
        wantSpeakerOnConnect = !speakerOn;
        enforceSpeakerphone(ctx.getApplicationContext(), wantSpeakerOnConnect);
    }

    public static void toggleMute(Context ctx) {
        if (ctx == null) return;
        try {
            AudioManager am = (AudioManager) ctx.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                micMuted = !am.isMicrophoneMute();
                am.setMicrophoneMute(micMuted);
            }
        } catch (Exception ignored) {
        }
    }

    private static void enforceSpeakerphone(Context app, boolean on) {
        try {
            AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.setSpeakerphoneOn(on);
                speakerOn = am.isSpeakerphoneOn() || on;
            }
        } catch (Exception ignored) {
        }
    }

    private static void syncAudioFlags(Context app) {
        try {
            AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                speakerOn = am.isSpeakerphoneOn();
                micMuted = am.isMicrophoneMute();
            }
        } catch (Exception ignored) {
        }
    }

    public static long getCallElapsedSec() {
        if (callState != STATE_ACTIVE || callStartElapsedMs <= 0L) return 0L;
        return Math.max(0L, (SystemClock.elapsedRealtime() - callStartElapsedMs) / 1000L);
    }

    public static String getDisplayCaller(Context ctx) {
        if (callerName != null && !callerName.isEmpty()) return callerName;
        if (callerNumber != null && !callerNumber.isEmpty()) return callerNumber;
        return AppConfig.tr(ctx, "NIEZNANY NUMER", "UNKNOWN CALLER");
    }

    private static String lookupContactName(Context ctx, String phone) {
        Cursor c = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phone));
            c = ctx.getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
        return null;
    }
}
