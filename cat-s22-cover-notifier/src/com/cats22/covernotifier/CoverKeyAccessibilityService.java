package com.cats22.covernotifier;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

public class CoverKeyAccessibilityService extends AccessibilityService {
    public static volatile boolean isConnected = false;
    public static volatile String lastKeySeen = "-";
    private static volatile CoverKeyAccessibilityService instance = null;

    private static final int SCAN_PTT = 525;
    private static final int KEYCODE_PTT_CAT = KeyEvent.keyCodeFromString("KEYCODE_PTT");
    private static final long LONG_PRESS_MS = 420L;
    private static final long VOL_UP_ACTION_MS = 380L;
    private static final long VOL_SLEEP_MS = 460L;
    private static final long TETRIS_DROP_MS = 220L;
    private static final long TETRIS_MENU_MS = 850L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean yellowDown = false;
    private boolean yellowDropFired = false;
    private boolean yellowLongFired = false;

    private boolean volUpHeld = false;
    private boolean volUpActionFired = false;
    private boolean volDownHeld = false;
    private boolean volSleepFired = false;
    private boolean chordMenuFired = false;

    private boolean platFireActive = false;
    private long platTap1Ms = 0L;
    private long platTap2Ms = 0L;

    private final Runnable platFireStartTask = new Runnable() {
        @Override
        public void run() {
            if (yellowDown && CoverPopupController.isPlatformerActive()) {
                platFireActive = true;
                CoverPopupController.onPlatformerFire(CoverKeyAccessibilityService.this, true);
            }
        }
    };

    private final Runnable tetrisDropTask = new Runnable() {
        @Override
        public void run() {
            if (yellowDown && CoverPopupController.isTetrisActive()) {
                yellowDropFired = true;
                CoverPopupController.onTetrisHardDrop(CoverKeyAccessibilityService.this);
            }
        }
    };

    private final Runnable yellowLongTask = new Runnable() {
        @Override
        public void run() {
            if (yellowDown) {
                yellowLongFired = true;
                CoverPopupController.onYellowLongPress(CoverKeyAccessibilityService.this);
            }
        }
    };

    /** 2-Button Mode: Long Vol+ (~380ms) acts as OK / Action / Answer Call! */
    private final Runnable volUpActionTask = new Runnable() {
        @Override
        public void run() {
            if (volUpHeld && !chordMenuFired) {
                volUpActionFired = true;
                RetroSound.hapticTick(CoverKeyAccessibilityService.this);
                if (CoverCallController.isCallScreenActive()) {
                    CoverPopupController.onCallButton(CoverKeyAccessibilityService.this, 0);
                } else {
                    CoverPopupController.onYellowShortPress(CoverKeyAccessibilityService.this);
                }
            }
        }
    };

    /** Universal instant screen-off across ALL cover apps via long-press Vol- (~460ms)! */
    private final Runnable volSleepTask = new Runnable() {
        @Override
        public void run() {
            if (volDownHeld) {
                volSleepFired = true;
                RetroSound.hapticTick(CoverKeyAccessibilityService.this);
                CoverPopupController.sleepImmediately(CoverKeyAccessibilityService.this);
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
                        } catch (Exception ignored) {
                        }
                    }
                }, 40L);
            }
        }
    };

    public static void requestLockScreen() {
        CoverKeyAccessibilityService svc = instance;
        if (svc != null) {
            try {
                svc.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        isConnected = true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!CoverPopupController.isLidClosed(this) && CoverPopupController.isInteractiveSession()
                && !CoverPopupController.isForceTestActive()) {
            CoverPopupController.fullDismiss();
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        instance = null;
        isConnected = false;
        super.onDestroy();
    }

    public interface KeyCaptureListener {
        void onKeyCaptured(int keyCode, int scanCode);
    }

    public static volatile KeyCaptureListener keyCaptureListener = null;

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;

        int code = event.getKeyCode();
        int scan = event.getScanCode();
        int action = event.getAction();

        // Live hardware key-learning mode triggered from MainActivity Button Remapper!
        KeyCaptureListener cap = keyCaptureListener;
        if (cap != null) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                    && code != KeyEvent.KEYCODE_BACK && code != KeyEvent.KEYCODE_HOME) {
                keyCaptureListener = null;
                cap.onKeyCaptured(code, scan);
                return true;
            }
            return false;
        }

        if (!AppConfig.isEnabled(this)) return false;
        if (AppConfig.isDisplayOnlyMode(this)) return false;
        if (!CoverPopupController.isLidClosed(this)) return false;

        DeviceProfiles.Profile prof = DeviceProfiles.getActiveProfile(this);
        int customUpC = AppConfig.getMappedUpCode(this);
        int customUpS = AppConfig.getMappedUpScan(this);
        int customDnC = AppConfig.getMappedDownCode(this);
        int customDnS = AppConfig.getMappedDownScan(this);
        int customActC = AppConfig.getMappedActionCode(this);
        int customActS = AppConfig.getMappedActionScan(this);

        boolean isVolUp = matchesKey(code, scan, customUpC, customUpS, prof.upKeyCode, 0, false);
        boolean isVolDown = matchesKey(code, scan, customDnC, customDnS, prof.downKeyCode, 0, false);
        boolean isYellowPtt = matchesKey(code, scan, customActC, customActS, prof.actionKeyCode, prof.actionScanCode, true);

        if (!isVolUp && !isVolDown && !isYellowPtt) return false;
        lastKeySeen = "code=" + code + " scan=" + scan;

        // If Alarm or Kitchen Timer is currently ringing, ANY side button silences it immediately!
        if (CoverAlarm.ringing || CoverModules.timerRinging) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (CoverAlarm.ringing) {
                    CoverAlarm.stopRinging(this);
                    RetroSound.hapticDismiss(this);
                    CoverPopupController.onAlarmSilenced(this);
                } else {
                    CoverModules.silenceTimer();
                    RetroSound.hapticDismiss(this);
                    CoverPopupController.onVolumeKey(this, 0);
                }
            }
            return true;
        }

        final boolean twoBtn = AppConfig.isTwoButtonMode(this);

        // If a phone call is RINGING or ACTIVE on the cover screen:
        // 3-Btn: Yellow = Answer/End, Vol+ = Silence/Speaker, Vol- = Decline/Mute
        // 2-Btn: Long Vol+ = Answer/End, Short Vol+ = Silence/Speaker, Short Vol- = Decline/Mute
        if (CoverCallController.isCallScreenActive()) {
            if (twoBtn && isVolUp) {
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    volUpHeld = true;
                    volUpActionFired = false;
                    handler.removeCallbacks(volUpActionTask);
                    handler.postDelayed(volUpActionTask, VOL_UP_ACTION_MS);
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(volUpActionTask);
                    if (volUpHeld && !volUpActionFired) {
                        CoverPopupController.onCallButton(this, -1);
                    }
                    volUpHeld = false;
                    volUpActionFired = false;
                }
                return true;
            }
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (isYellowPtt) {
                    CoverPopupController.onCallButton(this, 0);
                } else if (isVolUp) {
                    CoverPopupController.onCallButton(this, -1);
                } else if (isVolDown) {
                    CoverPopupController.onCallButton(this, 1);
                }
            }
            return true;
        }

        // ESCAPE '97 Platformer (crisp v1 controls):
        // Vol- (Top-Left) = hold LEFT, Vol+ (Top-Right) = hold RIGHT (no screen sleep!),
        // Yellow (Bottom) = instant JUMP on ACTION_DOWN (hold 750ms = return to Menu).
        // In 2-Button Mode: pressing Vol+ and Vol- together triggers JUMP (hold 750ms = Menu)!
        if (CoverPopupController.isPlatformerActive()) {
            if (isVolUp) {
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    volUpHeld = true;
                    if (twoBtn && volDownHeld) {
                        CoverPopupController.onPlatformerJumpDown(this);
                        handler.removeCallbacks(yellowLongTask);
                        handler.postDelayed(yellowLongTask, 750L);
                    } else {
                        CoverPopupController.onPlatformerMove(this, false, true);
                    }
                } else if (action == KeyEvent.ACTION_UP) {
                    volUpHeld = false;
                    handler.removeCallbacks(yellowLongTask);
                    CoverPopupController.onPlatformerJumpUp();
                    CoverPopupController.onPlatformerMove(this, false, false);
                }
                return true;
            }
            if (isVolDown) {
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    volDownHeld = true;
                    if (twoBtn && volUpHeld) {
                        CoverPopupController.onPlatformerJumpDown(this);
                        handler.removeCallbacks(yellowLongTask);
                        handler.postDelayed(yellowLongTask, 750L);
                    } else {
                        CoverPopupController.onPlatformerMove(this, true, true);
                    }
                } else if (action == KeyEvent.ACTION_UP) {
                    volDownHeld = false;
                    handler.removeCallbacks(yellowLongTask);
                    CoverPopupController.onPlatformerJumpUp();
                    CoverPopupController.onPlatformerMove(this, true, false);
                }
                return true;
            }
            if (isYellowPtt) {
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    yellowDown = true;
                    yellowLongFired = false;
                    handler.removeCallbacks(yellowLongTask);
                    CoverPopupController.onPlatformerJumpDown(this);
                    handler.postDelayed(yellowLongTask, 750L);
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(yellowLongTask);
                    CoverPopupController.onPlatformerJumpUp();
                    yellowDown = false;
                    yellowLongFired = false;
                }
                return true;
            }
        }

        // --- 2-BUTTON MODE (Vol+ / Vol- only, for phones without a 3rd PTT/Side key) ---
        // Short Vol+ = Up/Prev (or wake), Long Vol+ (380ms) = OK/Action,
        // Short Vol- = Down/Next, Long Vol- (460ms) = Instant Screen Off,
        // Vol+ & Vol- pressed TOGETHER = Open/Back Menu!
        if (twoBtn && (isVolUp || isVolDown)) {
            if (isVolUp) {
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    volUpHeld = true;
                    volUpActionFired = false;
                    if (volDownHeld) {
                        // CHORD: Vol+ + Vol- together -> Menu / Back!
                        chordMenuFired = true;
                        handler.removeCallbacks(volUpActionTask);
                        handler.removeCallbacks(volSleepTask);
                        RetroSound.hapticDismiss(this);
                        CoverPopupController.onYellowLongPress(this);
                    } else {
                        chordMenuFired = false;
                        handler.removeCallbacks(volUpActionTask);
                        if (CoverPopupController.isInteractiveSession()) {
                            handler.postDelayed(volUpActionTask, VOL_UP_ACTION_MS);
                        }
                    }
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(volUpActionTask);
                    if (volUpHeld && !volUpActionFired && !chordMenuFired) {
                        if (!CoverPopupController.isInteractiveSession()) {
                            CoverPopupController.onYellowShortPress(this);
                        } else {
                            CoverPopupController.onVolumeKey(this, -1);
                        }
                    }
                    volUpHeld = false;
                    volUpActionFired = false;
                    if (!volDownHeld) chordMenuFired = false;
                }
                return true;
            }
            if (isVolDown) {
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    volDownHeld = true;
                    volSleepFired = false;
                    if (volUpHeld) {
                        // CHORD: Vol+ + Vol- together -> Menu / Back!
                        chordMenuFired = true;
                        handler.removeCallbacks(volUpActionTask);
                        handler.removeCallbacks(volSleepTask);
                        RetroSound.hapticDismiss(this);
                        CoverPopupController.onYellowLongPress(this);
                    } else {
                        chordMenuFired = false;
                        handler.removeCallbacks(volSleepTask);
                        if (CoverPopupController.isInteractiveSession()) {
                            handler.postDelayed(volSleepTask, VOL_SLEEP_MS);
                        }
                    }
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(volSleepTask);
                    if (volDownHeld && !volSleepFired && !chordMenuFired) {
                        if (!CoverPopupController.isInteractiveSession()) {
                            CoverPopupController.onYellowShortPress(this);
                        } else {
                            CoverPopupController.onVolumeKey(this, 1);
                        }
                    }
                    volDownHeld = false;
                    volSleepFired = false;
                    if (!volUpHeld) chordMenuFired = false;
                }
                return true;
            }
        }

        if (isVolUp) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                CoverPopupController.onVolumeKey(this, -1);
            }
            return true;
        }

        // Vol- : short click = normal Vol- action; hold (~460ms) = INSTANT SCREEN OFF in ANY cover app!
        if (isVolDown) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                volDownHeld = true;
                volSleepFired = false;
                handler.removeCallbacks(volSleepTask);
                if (CoverPopupController.isInteractiveSession()) {
                    handler.postDelayed(volSleepTask, VOL_SLEEP_MS);
                }
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(volSleepTask);
                if (volDownHeld && !volSleepFired) {
                    CoverPopupController.onVolumeKey(this, 1);
                }
                volDownHeld = false;
                volSleepFired = false;
            }
            return true;
        }

        // Yellow PTT button: short click = wake main screen / action / rotate;
        // short-hold (220ms) in Tetris = HARD DROP; long press = Open/Close Menu!
        if (isYellowPtt) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                yellowDown = true;
                yellowDropFired = false;
                yellowLongFired = false;
                handler.removeCallbacks(tetrisDropTask);
                handler.removeCallbacks(yellowLongTask);
                if (CoverPopupController.isTetrisActive()) {
                    handler.postDelayed(tetrisDropTask, TETRIS_DROP_MS);
                    handler.postDelayed(yellowLongTask, TETRIS_MENU_MS);
                } else {
                    handler.postDelayed(yellowLongTask, LONG_PRESS_MS);
                }
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(tetrisDropTask);
                handler.removeCallbacks(yellowLongTask);
                if (yellowDown && !yellowDropFired && !yellowLongFired) {
                    CoverPopupController.onYellowShortPress(this);
                }
                yellowDown = false;
                yellowDropFired = false;
                yellowLongFired = false;
            }
            return true;
        }
        return false;
    }

    private static boolean matchesKey(int code, int scan, int customCode, int customScan,
                                      int defCode, int defScan, boolean isActionSlot) {
        if (customCode > 0 || customScan > 0) {
            if (customCode > 0 && code == customCode) return true;
            if (customScan > 0 && scan == customScan) return true;
            return false;
        }
        if (defCode > 0 && code == defCode) return true;
        if (defScan > 0 && scan == defScan) return true;
        if (isActionSlot) {
            // Standard rugged flip PTT fallbacks (Cat S22, Sonim, Kyocera)
            if (scan == SCAN_PTT || code == 285 || code == 228) return true;
            if (KEYCODE_PTT_CAT != KeyEvent.KEYCODE_UNKNOWN && code == KEYCODE_PTT_CAT) return true;
        }
        return false;
    }
}
