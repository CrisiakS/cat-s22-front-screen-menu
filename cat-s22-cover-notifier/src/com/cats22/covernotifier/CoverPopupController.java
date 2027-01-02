package com.cats22.covernotifier;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;

import java.util.ArrayList;
import java.util.List;

public class CoverPopupController {
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static CoverWindowHost activePresentation;
    private static CoverWindowHost activityHost;
    private static PowerManager.WakeLock activeWakeLock;

    public static void attachActivityHost(final Context ctx, final CoverWindowHost host) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                lastAppCtx = appCtx;
                activityHost = host;
                activePresentation = host;
                interactiveSession = true;
                refreshNotifList(appCtx);
                renderCurrentScreen(appCtx);
                mainHandler.removeCallbacks(sleepCoverTask);
            }
        });
    }

    public static void detachActivityHost(final CoverWindowHost host) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (activityHost == host) {
                    activityHost = null;
                }
                if (activePresentation == host) {
                    activePresentation = null;
                    interactiveSession = false;
                    mainHandler.removeCallbacks(liveRefreshTask);
                    stopSelfieCameraIfActive();
                    CoverSandEngine.stop();
                    CoverGpsEngine.stop(lastAppCtx);
                    CoverTetrisEngine.pause();
                    CoverPlatformerEngine.pause();
                    CoverMazeEngine.stop();
                }
            }
        });
    }

    private static final List<NotifItem> currentItems = new ArrayList<NotifItem>();
    private static int currentIndex = 0;
    private static boolean animatingDismiss = false;
    private static boolean confirmDismissArmed = false;
    private static boolean interactiveSession = false;
    private static boolean hiddenForCall = false;
    private static volatile long forceTestUntilMs = 0L;

    public static boolean isForceTestActive() {
        return SystemClock.elapsedRealtime() < forceTestUntilMs;
    }

    private static final Runnable disarmDismissTask = new Runnable() {
        @Override
        public void run() {
            if (confirmDismissArmed) {
                confirmDismissArmed = false;
                if (lastAppCtx != null) renderCurrentScreen(lastAppCtx);
            }
        }
    };

    private static void disarmConfirm() {
        mainHandler.removeCallbacks(disarmDismissTask);
        confirmDismissArmed = false;
    }

    // Mini-OS state
    private static int currentMode = CoverNotifView.MODE_NOTIFS;
    private static int menuIndex = 0;
    private static int walkFrame = 0;
    private static Context lastAppCtx = null;
    private static int selfieCountdown = 0;
    private static String selfieBanner = null;
    private static boolean selfieShutterBlink = false;

    // Throttled system IPC cache (prevents 180 Binder IPCs/sec during 60fps cover games -> zero ANR on Android Go!)
    private static long lastSysPollMs = 0L;
    private static CoverModules.BatteryInfo cachedBatInfo = null;
    private static String cachedRingerLabel = "DZWONEK";

    public static volatile String lastStatus = "Ready";

    /** Releases WakeLock + KEEP_SCREEN_ON after timeout WITHOUT dismissing Presentation -> zero stock-clock flash! */
    private static final Runnable sleepCoverTask = new Runnable() {
        @Override
        public void run() {
            if (CoverCallController.isCallScreenActive()) return;
            if (activityHost != null && activityHost.isShowing()) return;
            interactiveSession = false;
            disarmConfirm();
            mainHandler.removeCallbacks(liveRefreshTask);
            stopSelfieCameraIfActive();
            CoverSandEngine.stop();
            CoverGpsEngine.stop(lastAppCtx);
            CoverTetrisEngine.pause();
            CoverPlatformerEngine.pause();
            CoverMazeEngine.stop();
            if (currentMode == CoverNotifView.MODE_SELFIE || currentMode == CoverNotifView.MODE_SAND
                    || currentMode == CoverNotifView.MODE_GPS || currentMode == CoverNotifView.MODE_TETRIS
                    || currentMode == CoverNotifView.MODE_PLATFORMER || currentMode == CoverNotifView.MODE_MAZE) {
                currentMode = CoverNotifView.MODE_NOTIFS;
                if (lastAppCtx != null) renderCurrentScreen(lastAppCtx);
            }
            if (activePresentation != null && activePresentation.isShowing()) {
                activePresentation.setKeepAwake(false);
            }
            releaseWakeLock();
            CoverModules.releaseSensorsIfIdle();
        }
    };

    /** Periodic refresh ONLY while cover screen is actively lit inside Walk/Stopwatch/Music/Tools. */
    private static final Runnable liveRefreshTask = new Runnable() {
        @Override
        public void run() {
            if (!interactiveSession || activePresentation == null || !activePresentation.isShowing() || lastAppCtx == null) {
                return;
            }
            if (currentMode == CoverNotifView.MODE_WALK) {
                walkFrame++;
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, CoverModules.walkActive ? 500L : 1500L);
            } else if (currentMode == CoverNotifView.MODE_STOPWATCH) {
                CoverModules.getTimerRemainingMs(lastAppCtx);
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, (CoverModules.timerRunning || CoverModules.timerRinging) ? 250L : 1000L);
            } else if (currentMode == CoverNotifView.MODE_TOOLS || currentMode == CoverNotifView.MODE_MUSIC) {
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, 1000L);
            } else if (currentMode == CoverNotifView.MODE_RECORDER) {
                CoverModules.sampleRecAmplitude();
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, CoverModules.recording ? 140L : 1000L);
            } else if (currentMode == CoverNotifView.MODE_GPS) {
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, 450L);
            } else if (currentMode == CoverNotifView.MODE_TETRIS) {
                CoverTetrisEngine.tick();
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, 80L);
            } else if (currentMode == CoverNotifView.MODE_ALARM && CoverAlarm.ringing) {
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, 300L);
            } else if (currentMode == CoverNotifView.MODE_CALL) {
                renderCurrentScreen(lastAppCtx);
                mainHandler.postDelayed(this, 500L);
            } else if (currentMode == CoverNotifView.MODE_NOTIFS || currentMode == CoverNotifView.MODE_MENU) {
                boolean animWp = (currentMode == CoverNotifView.MODE_NOTIFS && CoverWallpaper.isAnimated(lastAppCtx));
                if (animWp) {
                    renderCurrentScreen(lastAppCtx);
                    mainHandler.postDelayed(this, CoverWallpaper.getTickIntervalMs(lastAppCtx));
                } else if (CoverModules.readBatteryInfo(lastAppCtx).plugged) {
                    renderCurrentScreen(lastAppCtx);
                    mainHandler.postDelayed(this, 320L);
                }
            } else if (currentMode == CoverNotifView.MODE_SAND) {
                CoverSandEngine.stepPhysics();
                renderCurrentScreen(lastAppCtx);
                activePresentation.getNotifView().postOnAnimation(this);
            } else if (currentMode == CoverNotifView.MODE_PLATFORMER) {
                CoverPlatformerEngine.step();
                renderCurrentScreen(lastAppCtx);
                activePresentation.getNotifView().postOnAnimation(this);
            } else if (currentMode == CoverNotifView.MODE_MAZE) {
                CoverMazeEngine.step();
                renderCurrentScreen(lastAppCtx);
                activePresentation.getNotifView().postOnAnimation(this);
            }
        }
    };

    public static boolean isInteractiveSession() {
        return interactiveSession && activePresentation != null && activePresentation.isShowing();
    }

    public static boolean isInMenuOrApp() {
        return isInteractiveSession() && currentMode != CoverNotifView.MODE_NOTIFS;
    }

    public static boolean isTetrisActive() {
        return isInteractiveSession() && currentMode == CoverNotifView.MODE_TETRIS;
    }

    public static boolean isPlatformerActive() {
        return isInteractiveSession() && currentMode == CoverNotifView.MODE_PLATFORMER;
    }

    public static void onPlatformerMove(final Context ctx, final boolean left, final boolean down) {
        CoverPlatformerEngine.setMoveInput(left, down);
        if (down && ctx != null) {
            final Context appCtx = ctx.getApplicationContext();
            mainHandler.post(new Runnable() {
                @Override public void run() {
                    if (isPlatformerActive()) {
                        mainHandler.removeCallbacks(sleepCoverTask);
                        mainHandler.postDelayed(sleepCoverTask, 60000L);
                    }
                }
            });
        }
    }

    public static void onPlatformerJumpDown(final Context ctx) {
        final Context appCtx = ctx != null ? ctx.getApplicationContext() : lastAppCtx;
        CoverPlatformerEngine.onJumpPressed(appCtx);
        mainHandler.post(new Runnable() {
            @Override public void run() {
                if (isPlatformerActive()) {
                    mainHandler.removeCallbacks(sleepCoverTask);
                    mainHandler.postDelayed(sleepCoverTask, 60000L);
                }
            }
        });
    }

    public static void onPlatformerJumpUp() {
        CoverPlatformerEngine.onJumpReleased();
    }

    public static void onPlatformerFire(final Context ctx, final boolean firing) {
        final Context appCtx = ctx != null ? ctx.getApplicationContext() : lastAppCtx;
        CoverPlatformerEngine.setFireHeld(appCtx, firing);
        if (firing) {
            mainHandler.post(new Runnable() {
                @Override public void run() {
                    if (isPlatformerActive()) {
                        mainHandler.removeCallbacks(sleepCoverTask);
                        mainHandler.postDelayed(sleepCoverTask, 60000L);
                    }
                }
            });
        }
    }

    public static void onTetrisHardDrop(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!isTetrisActive() || hiddenForCall) return;
                CoverTetrisEngine.hardDrop(appCtx);
                ensureAttachedAndDraw(appCtx, true, 60000L);
            }
        });
    }

    public static boolean isLidClosed(Context ctx) {
        DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            Display main = dm.getDisplay(Display.DEFAULT_DISPLAY);
            if (main != null) return main.getState() != Display.STATE_ON;
        }
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        return pm == null || !pm.isInteractive();
    }

    public static void setCallActive(final Context ctx, final boolean active) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                hiddenForCall = active;
                if (active) {
                    fullDismiss();
                } else if (AppConfig.isEnabled(appCtx) && isLidClosed(appCtx)) {
                    attachSilentForClosedLid(appCtx);
                }
            }
        });
    }

    /** Called by CoverCallController whenever telephony call state or Caller ID changes. */
    public static void onCallStateUpdated(final Context ctx) {
        if (ctx == null) return;
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!AppConfig.isEnabled(appCtx)) return;
                if (CoverCallController.isCallScreenActive()) {
                    if (!isLidClosed(appCtx)) return;
                    hiddenForCall = false;
                    disarmConfirm();
                    stopSelfieCameraIfActive();
                    CoverSandEngine.stop();
                    CoverGpsEngine.stop(appCtx);
                    CoverTetrisEngine.pause();
                    CoverPlatformerEngine.pause();
                    CoverMazeEngine.stop();
                    currentMode = CoverNotifView.MODE_CALL;
                    ensureAttachedAndDraw(appCtx, true, 120000L);
                } else if (currentMode == CoverNotifView.MODE_CALL) {
                    hiddenForCall = false;
                    currentMode = CoverNotifView.MODE_NOTIFS;
                    if (isLidClosed(appCtx)) {
                        refreshNotifList(appCtx);
                        ensureAttachedAndDraw(appCtx, true, AppConfig.getDurationSec(appCtx) * 1000L);
                    } else {
                        fullDismiss();
                    }
                }
            }
        });
    }

    /** Handles 3-button side key presses while MODE_CALL is active. btn: 0=Yellow, -1=Vol+, 1=Vol-. */
    public static void onCallButton(final Context ctx, final int btn) {
        if (ctx == null) return;
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!CoverCallController.isCallScreenActive()) return;
                if (CoverCallController.callState == CoverCallController.STATE_RINGING) {
                    if (btn == 0) {
                        RetroSound.hapticDismiss(appCtx);
                        CoverCallController.answerOnSpeaker(appCtx);
                    } else if (btn == -1) {
                        RetroSound.hapticTick(appCtx);
                        CoverCallController.silenceRinger(appCtx);
                    } else if (btn == 1) {
                        RetroSound.hapticDismiss(appCtx);
                        CoverCallController.endOrDeclineCall(appCtx);
                    }
                } else if (CoverCallController.callState == CoverCallController.STATE_ACTIVE) {
                    if (btn == 0) {
                        RetroSound.hapticDismiss(appCtx);
                        CoverCallController.endOrDeclineCall(appCtx);
                    } else if (btn == -1) {
                        RetroSound.hapticTick(appCtx);
                        CoverCallController.toggleSpeaker(appCtx);
                    } else if (btn == 1) {
                        RetroSound.hapticTick(appCtx);
                        CoverCallController.toggleMute(appCtx);
                    }
                }
                ensureAttachedAndDraw(appCtx, true, 120000L);
            }
        });
    }

    public static void attachSilentForClosedLid(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (hiddenForCall || !AppConfig.isEnabled(appCtx) || !isLidClosed(appCtx)) return;
                CoverAlarm.load(appCtx);
                CoverWeather.loadCached(appCtx);
                CoverWeather.refreshIfNeeded(appCtx, false, new CoverWeather.Callback() {
                    @Override public void onUpdated(boolean ok) {
                        if (ok) mainHandler.post(new Runnable() {
                            @Override public void run() { renderCurrentScreen(appCtx); }
                        });
                    }
                });
                refreshNotifList(appCtx);
                ensureAttachedAndDraw(appCtx, false, 0L);
            }
        });
    }

    /** Instantly sleeps the cover screen & releases all hardware (triggered by long-press Vol- in ANY cover app). */
    public static void sleepImmediately(final Context ctx) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                mainHandler.removeCallbacks(sleepCoverTask);
                sleepCoverTask.run();
            }
        });
    }

    public static void onAlarmTriggered(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                currentMode = CoverNotifView.MODE_ALARM;
                ensureAttachedAndDraw(appCtx, true, 120000L);
            }
        });
    }

    public static void onAlarmSilenced(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                currentMode = CoverNotifView.MODE_NOTIFS;
                ensureAttachedAndDraw(appCtx, true, 6000L);
            }
        });
    }

    public static void onCoverDisplayTurnedOn(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (hiddenForCall || !AppConfig.isEnabled(appCtx) || !isLidClosed(appCtx)) return;
                CoverAlarm.load(appCtx);
                CoverWeather.loadCached(appCtx);
                CoverWeather.refreshIfNeeded(appCtx, false, new CoverWeather.Callback() {
                    @Override public void onUpdated(boolean ok) {
                        if (ok) mainHandler.post(new Runnable() {
                            @Override public void run() { renderCurrentScreen(appCtx); }
                        });
                    }
                });
                refreshNotifList(appCtx);
                interactiveSession = true;
                long dur = (currentMode == CoverNotifView.MODE_NOTIFS && currentItems.isEmpty())
                        ? 5000L : Math.max(8000L, AppConfig.getDurationSec(appCtx) * 1000L);
                ensureAttachedAndDraw(appCtx, false, dur);
            }
        });
    }

    public static void showIncoming(final Context ctx, final NotifItem incoming, final boolean forceEvenIfOpen) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (hiddenForCall) return;
                if (!forceEvenIfOpen && !isLidClosed(appCtx)) return;

                currentMode = CoverNotifView.MODE_NOTIFS;
                refreshNotifList(appCtx);
                int found = -1;
                if (incoming != null) {
                    for (int i = 0; i < currentItems.size(); i++) {
                        if (incoming.key != null && incoming.key.equals(currentItems.get(i).key)) {
                            found = i;
                            break;
                        }
                    }
                    if (found < 0) {
                        currentItems.add(0, incoming);
                        found = 0;
                    }
                }
                currentIndex = Math.max(0, found);

                boolean shouldWake = forceEvenIfOpen || !AppConfig.isManualOnlyMode(appCtx) || interactiveSession;
                long dur = shouldWake ? (AppConfig.getDurationSec(appCtx) * 1000L) : 0L;
                if (forceEvenIfOpen) {
                    forceTestUntilMs = SystemClock.elapsedRealtime() + Math.max(6000L, dur);
                }
                ensureAttachedAndDraw(appCtx, shouldWake, dur);
            }
        });
    }

    // --- 3-BUTTON MINI-OS DISPATCHERS ---

    public static void onVolumeKey(final Context ctx, final int delta) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (animatingDismiss || hiddenForCall) return;
                if (!isInteractiveSession()) {
                    refreshNotifList(appCtx);
                    long dur = Math.max(8000L, AppConfig.getDurationSec(appCtx) * 1000L);
                    ensureAttachedAndDraw(appCtx, true, dur);
                    return;
                }

                RetroSound.hapticTick(appCtx);
                disarmConfirm();
                if (currentMode == CoverNotifView.MODE_MENU) {
                    int n = CoverNotifView.getActiveFolderItems().length;
                    menuIndex = ((menuIndex + delta) % n + n) % n;
                    ensureAttachedAndDraw(appCtx, true, 12000L);
                } else if (currentMode == CoverNotifView.MODE_NOTIFS) {
                    if (currentItems.isEmpty()) {
                        refreshNotifList(appCtx);
                    } else {
                        int n = currentItems.size();
                        currentIndex = ((currentIndex + delta) % n + n) % n;
                    }
                    ensureAttachedAndDraw(appCtx, true, AppConfig.getDurationSec(appCtx) * 1000L);
                } else if (currentMode == CoverNotifView.MODE_WALK) {
                    CoverModules.walkPage = (CoverModules.walkPage == 0) ? 1 : 0;
                    CoverModules.ensureSensorsActive(appCtx, true);
                    ensureAttachedAndDraw(appCtx, true, 15000L);
                } else if (currentMode == CoverNotifView.MODE_WEATHER) {
                    CoverWeather.weatherPage = (CoverWeather.weatherPage == 0) ? 1 : 0;
                    ensureAttachedAndDraw(appCtx, true, 18000L);
                } else if (currentMode == CoverNotifView.MODE_ALARM) {
                    CoverAlarm.stepEdit(appCtx, delta);
                    ensureAttachedAndDraw(appCtx, true, 20000L);
                    if (CoverAlarm.editField == CoverAlarm.EDIT_IDLE) {
                        // Re-sync live next alarm from Google Clock after dismissing!
                        mainHandler.postDelayed(new Runnable() {
                            @Override public void run() {
                                CoverAlarm.syncFromSystem(appCtx);
                                renderCurrentScreen(appCtx);
                            }
                        }, 650L);
                    }
                } else if (currentMode == CoverNotifView.MODE_MUSIC) {
                    // Volume + = previous track, Volume - = next track
                    CoverModules.mediaSkip(appCtx, delta > 0);
                    ensureAttachedAndDraw(appCtx, true, 12000L);
                    mainHandler.postDelayed(new Runnable() {
                        @Override public void run() { renderCurrentScreen(appCtx); }
                    }, 350L);
                } else if (currentMode == CoverNotifView.MODE_STOPWATCH) {
                    if (CoverModules.timerRinging) {
                        CoverModules.silenceTimer();
                    } else if (!CoverModules.timerRunning && CoverModules.timerRemainingMs < CoverModules.timerPresetSec * 1000L && delta > 0) {
                        CoverModules.resetTimer();
                    } else if (delta != 0) {
                        CoverModules.adjustTimer(delta);
                    }
                    ensureAttachedAndDraw(appCtx, true, 25000L);
                } else if (currentMode == CoverNotifView.MODE_TOOLS) {
                    if (delta != 0) {
                        CoverModules.sysMenuCursor = (CoverModules.sysMenuCursor + delta + 5) % 5;
                    }
                    CoverModules.ensureSensorsActive(appCtx, true);
                    ensureAttachedAndDraw(appCtx, true, 20000L);
                } else if (currentMode == CoverNotifView.MODE_RECORDER) {
                    ensureAttachedAndDraw(appCtx, true, 20000L);
                } else if (currentMode == CoverNotifView.MODE_SELFIE) {
                    if (delta < 0) {
                        // Volume + : toggle 0s / 3s timer
                        CoverCameraController.timerSec = (CoverCameraController.timerSec == 0) ? 3 : 0;
                    } else {
                        // Volume - : toggle flash OFF / ON
                        CoverCameraController.flashEnabled = !CoverCameraController.flashEnabled;
                    }
                    ensureAttachedAndDraw(appCtx, true, 30000L);
                } else if (currentMode == CoverNotifView.MODE_SAND) {
                    CoverSandEngine.cycleDensity(delta);
                    ensureAttachedAndDraw(appCtx, true, 30000L);
                } else if (currentMode == CoverNotifView.MODE_GPS) {
                    if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_TELEMETRY) {
                        if (delta < 0) {
                            // Vol+ on Telemetry launches unlimited panning 3-button Radar Crosshair Picker!
                            CoverGpsEngine.beginRadarTargetPick(appCtx);
                            RetroSound.hapticMenu(appCtx);
                        } else {
                            // Vol- toggles "Drop Here" / "Clear Target & Trail"
                            if (CoverGpsEngine.hasWaypoint) {
                                CoverGpsEngine.clearWaypoint(appCtx);
                            } else {
                                CoverGpsEngine.dropWaypointHere(appCtx);
                                RetroSound.hapticMenu(appCtx);
                            }
                        }
                    } else if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_CONFIRM) {
                        if (delta < 0) {
                            CoverGpsEngine.continueBrowsingFromCurrentSpot(appCtx);
                        } else {
                            CoverGpsEngine.cancelBrowseBackToMe();
                        }
                    } else if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_OFFLINE) {
                        if (delta < 0) {
                            CoverGpsEngine.downloadAroundMe(appCtx);
                        } else {
                            CoverGpsEngine.beginBrowse();
                        }
                        RetroSound.hapticMenu(appCtx);
                    } else if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_BROWSE) {
                        CoverGpsEngine.stepBrowse(delta);
                    } else if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_X
                            || CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_Y) {
                        CoverGpsEngine.stepRadarPick(appCtx, delta);
                    } else {
                        CoverGpsEngine.zoomStep(delta);
                    }
                    ensureAttachedAndDraw(appCtx, true, 45000L);
                } else if (currentMode == CoverNotifView.MODE_TETRIS) {
                    CoverTetrisEngine.moveHorizontal(delta);
                    ensureAttachedAndDraw(appCtx, true, 60000L);
                } else if (currentMode == CoverNotifView.MODE_MAZE) {
                    if (delta != 0) CoverMazeEngine.changeLevel(delta);
                    ensureAttachedAndDraw(appCtx, true, 60000L);
                }
            }
        });
    }

    public static void onYellowShortPress(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (animatingDismiss || hiddenForCall) return;
                if (!isInteractiveSession()) {
                    // First click while cover screen is dark -> ALWAYS wake onto main screen (never jump into Menu!)
                    currentMode = CoverNotifView.MODE_NOTIFS;
                    disarmConfirm();
                    refreshNotifList(appCtx);
                    ensureAttachedAndDraw(appCtx, true, Math.max(8000L, AppConfig.getDurationSec(appCtx) * 1000L));
                    return;
                }

                if (currentMode == CoverNotifView.MODE_MENU) {
                    RetroSound.hapticDismiss(appCtx);
                    openMenuSelection(appCtx);
                } else if (currentMode == CoverNotifView.MODE_NOTIFS) {
                    if (currentItems.isEmpty()) {
                        // Short yellow on main idle screen keeps main screen lit (only long press opens Menu!)
                        disarmConfirm();
                        RetroSound.hapticTick(appCtx);
                        ensureAttachedAndDraw(appCtx, true, Math.max(8000L, AppConfig.getDurationSec(appCtx) * 1000L));
                    } else if (!confirmDismissArmed) {
                        // First press arms confirmation for 2.2s (prevents accidental deletes!)
                        confirmDismissArmed = true;
                        RetroSound.hapticTick(appCtx);
                        mainHandler.removeCallbacks(disarmDismissTask);
                        mainHandler.postDelayed(disarmDismissTask, 2200L);
                        ensureAttachedAndDraw(appCtx, true, Math.max(5000L, AppConfig.getDurationSec(appCtx) * 1000L));
                    } else {
                        // Second press within 2.2s -> disintegrate & dismiss!
                        disarmConfirm();
                        dismissCurrentNotification(appCtx);
                    }
                } else if (currentMode == CoverNotifView.MODE_WALK) {
                    RetroSound.hapticDismiss(appCtx);
                    if (CoverModules.walkPage == 0) {
                        CoverModules.toggleWalk(appCtx);
                    } else {
                        CoverModules.resetWalk();
                        CoverModules.walkPage = 0;
                    }
                    ensureAttachedAndDraw(appCtx, true, 15000L);
                } else if (currentMode == CoverNotifView.MODE_WEATHER) {
                    RetroSound.hapticDismiss(appCtx);
                    CoverWeather.refreshIfNeeded(appCtx, true, new CoverWeather.Callback() {
                        @Override public void onUpdated(boolean ok) {
                            mainHandler.post(new Runnable() {
                                @Override public void run() { renderCurrentScreen(appCtx); }
                            });
                        }
                    });
                    ensureAttachedAndDraw(appCtx, true, 18000L);
                } else if (currentMode == CoverNotifView.MODE_ALARM) {
                    RetroSound.hapticDismiss(appCtx);
                    boolean added = CoverAlarm.onYellowPress(appCtx);
                    ensureAttachedAndDraw(appCtx, true, 20000L);
                    if (added) {
                        // Wait ~650ms for Google Clock to register the new alarm in AlarmManager, then refresh!
                        mainHandler.postDelayed(new Runnable() {
                            @Override public void run() {
                                CoverAlarm.syncFromSystem(appCtx);
                                renderCurrentScreen(appCtx);
                            }
                        }, 650L);
                    }
                } else if (currentMode == CoverNotifView.MODE_MUSIC) {
                    RetroSound.hapticDismiss(appCtx);
                    CoverModules.mediaPlayPause(appCtx);
                    ensureAttachedAndDraw(appCtx, true, 12000L);
                    mainHandler.postDelayed(new Runnable() {
                        @Override public void run() { renderCurrentScreen(appCtx); }
                    }, 300L);
                } else if (currentMode == CoverNotifView.MODE_STOPWATCH) {
                    RetroSound.hapticDismiss(appCtx);
                    CoverModules.toggleTimer();
                    ensureAttachedAndDraw(appCtx, true, CoverModules.timerRunning ? 60000L : 20000L);
                } else if (currentMode == CoverNotifView.MODE_TOOLS) {
                    RetroSound.hapticDismiss(appCtx);
                    handleSystemSettingClick(appCtx);
                } else if (currentMode == CoverNotifView.MODE_SELFIE) {
                    triggerSelfieCapture(appCtx);
                } else if (currentMode == CoverNotifView.MODE_SAND) {
                    RetroSound.hapticDismiss(appCtx);
                    CoverSandEngine.toggleGrainSize();
                    ensureAttachedAndDraw(appCtx, true, 30000L);
                } else if (currentMode == CoverNotifView.MODE_RECORDER) {
                    RetroSound.hapticDismiss(appCtx);
                    CoverModules.toggleRecording(appCtx);
                    ensureAttachedAndDraw(appCtx, true, CoverModules.recording ? 120000L : 10000L);
                } else if (currentMode == CoverNotifView.MODE_GPS) {
                    if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_X
                            || CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_Y
                            || CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_CONFIRM) {
                        boolean lockingFinal = (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_PICK_CONFIRM);
                        CoverGpsEngine.confirmRadarPickStep(appCtx);
                        if (lockingFinal) RetroSound.hapticMenu(appCtx);
                        else RetroSound.hapticDismiss(appCtx);
                    } else if (CoverGpsEngine.viewPage == CoverGpsEngine.PAGE_BROWSE) {
                        RetroSound.hapticDismiss(appCtx);
                        CoverGpsEngine.browseNextAxis();
                    } else {
                        RetroSound.hapticDismiss(appCtx);
                        CoverGpsEngine.nextPage();
                    }
                    ensureAttachedAndDraw(appCtx, true, 45000L);
                } else if (currentMode == CoverNotifView.MODE_TETRIS) {
                    RetroSound.hapticTick(appCtx);
                    CoverTetrisEngine.rotateOrRestart(appCtx);
                    ensureAttachedAndDraw(appCtx, true, 60000L);
                } else if (currentMode == CoverNotifView.MODE_MAZE) {
                    RetroSound.hapticDismiss(appCtx);
                    CoverMazeEngine.calibrateAndReset(appCtx);
                    ensureAttachedAndDraw(appCtx, true, 60000L);
                }
            }
        });
    }

    public static void onYellowLongPress(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (animatingDismiss || hiddenForCall) return;
                RetroSound.hapticMenu(appCtx);
                disarmConfirm();
                stopSelfieCameraIfActive();
                CoverSandEngine.stop();
                CoverGpsEngine.stop(appCtx);
                CoverTetrisEngine.pause();
                CoverPlatformerEngine.pause();
                CoverMazeEngine.stop();
                refreshNotifList(appCtx);
                if (currentMode == CoverNotifView.MODE_MENU) {
                    if (CoverNotifView.activeFolder != CoverNotifView.FOLDER_ROOT) {
                        CoverNotifView.activeFolder = CoverNotifView.FOLDER_ROOT;
                        menuIndex = 0;
                    } else {
                        currentMode = CoverNotifView.MODE_NOTIFS;
                    }
                } else {
                    currentMode = CoverNotifView.MODE_MENU;
                    int n = CoverNotifView.getActiveFolderItems().length;
                    if (menuIndex < 0 || menuIndex >= n) menuIndex = 0;
                }
                ensureAttachedAndDraw(appCtx, true, 12000L);
            }
        });
    }

    private static void handleSystemSettingClick(final Context appCtx) {
        int cur = CoverModules.sysMenuCursor;
        if (cur == 0) {
            int nextT = (AppConfig.getTheme(appCtx) + 1) % AppConfig.THEME_NAMES.length;
            AppConfig.setTheme(appCtx, nextT);
        } else if (cur == 1) {
            AppConfig.setEn(appCtx, !AppConfig.isEn(appCtx));
        } else if (cur == 2) {
            CoverGpsEngine.setSnapToRoad(appCtx, !CoverGpsEngine.snapToRoadEnabled);
        } else if (cur == 3) {
            int d = AppConfig.getDurationSec(appCtx);
            int nextD = (d < 10) ? 10 : (d < 15 ? 15 : (d < 30 ? 30 : 6));
            AppConfig.setDurationSec(appCtx, nextD);
        }
        ensureAttachedAndDraw(appCtx, true, 20000L);
    }

    private static void openMenuSelection(final Context appCtx) {
        int[] items = CoverNotifView.getActiveFolderItems();
        int safePos = Math.max(0, Math.min(items.length - 1, menuIndex));
        int itemId = items[safePos];

        // Subfolder & quick-toggle navigation!
        if (itemId == CoverNotifView.ID_SOUND_TOGGLE) {
            CoverModules.cycleRingerMode(appCtx);
            RetroSound.hapticTick(appCtx);
            ensureAttachedAndDraw(appCtx, true, 12000L);
            return;
        }
        if (itemId == CoverNotifView.ID_UPDATE_CHECK) {
            final boolean en = AppConfig.isEn(appCtx);
            CoverUpdater.coverStatus = en ? "CHECKING..." : "SPRAWDZAM...";
            RetroSound.hapticTick(appCtx);
            ensureAttachedAndDraw(appCtx, true, 15000L);
            CoverUpdater.checkForUpdate(appCtx, true, new CoverUpdater.Callback() {
                @Override
                public void onResult(CoverUpdater.ReleaseInfo info) {
                    if (info == null || info.error != null) {
                        CoverUpdater.coverStatus = en ? "OFFLINE" : "BRAK SIECI";
                    } else if (info.updateAvailable) {
                        CoverUpdater.coverStatus = "★ " + info.tag;
                        CoverUpdater.coverUpdateReady = true;
                        CoverUpdater.postUpdateNotification(appCtx, info);
                        RetroSound.hapticMenu(appCtx);
                    } else {
                        CoverUpdater.coverStatus = (en ? "UP TO DATE v" : "AKTUALNA v") + CoverUpdater.getCurrentVersion(appCtx);
                        CoverUpdater.coverUpdateReady = false;
                    }
                    renderCurrentScreen(appCtx);
                }
            });
            return;
        }
        if (itemId == CoverNotifView.ID_BACK) {
            CoverNotifView.activeFolder = CoverNotifView.FOLDER_ROOT;
            menuIndex = 0;
            ensureAttachedAndDraw(appCtx, true, 12000L);
            return;
        }
        if (itemId == CoverNotifView.ID_FOLDER_GAMES) {
            CoverNotifView.activeFolder = CoverNotifView.FOLDER_GAMES;
            menuIndex = 1; // Land directly on first game (← BACK is 1 click up!)
            ensureAttachedAndDraw(appCtx, true, 12000L);
            return;
        }
        if (itemId == CoverNotifView.ID_FOLDER_TOOLS) {
            CoverNotifView.activeFolder = CoverNotifView.FOLDER_TOOLS;
            menuIndex = 1;
            ensureAttachedAndDraw(appCtx, true, 12000L);
            return;
        }
        if (itemId == CoverNotifView.ID_FOLDER_MEDIA) {
            CoverNotifView.activeFolder = CoverNotifView.FOLDER_MEDIA;
            menuIndex = 1;
            ensureAttachedAndDraw(appCtx, true, 12000L);
            return;
        }

        stopSelfieCameraIfActive();
        CoverSandEngine.stop();
        CoverGpsEngine.stop(appCtx);
        CoverTetrisEngine.pause();
        CoverPlatformerEngine.pause();
        CoverMazeEngine.stop();
        switch (itemId) {
            case 0:
                currentMode = CoverNotifView.MODE_NOTIFS;
                refreshNotifList(appCtx);
                ensureAttachedAndDraw(appCtx, true, AppConfig.getDurationSec(appCtx) * 1000L);
                break;
            case 1:
                currentMode = CoverNotifView.MODE_GPS;
                CoverGpsEngine.viewPage = CoverGpsEngine.PAGE_MAP_NORTH;
                CoverGpsEngine.start(appCtx);
                ensureAttachedAndDraw(appCtx, true, 45000L);
                break;
            case 2:
                currentMode = CoverNotifView.MODE_WEATHER;
                CoverWeather.weatherPage = 0;
                CoverModules.ensureSensorsActive(appCtx, true);
                CoverWeather.refreshIfNeeded(appCtx, false, new CoverWeather.Callback() {
                    @Override public void onUpdated(boolean ok) {
                        mainHandler.post(new Runnable() {
                            @Override public void run() { renderCurrentScreen(appCtx); }
                        });
                    }
                });
                ensureAttachedAndDraw(appCtx, true, 18000L);
                break;
            case 3:
                currentMode = CoverNotifView.MODE_ALARM;
                CoverAlarm.load(appCtx);
                CoverAlarm.editField = CoverAlarm.EDIT_IDLE;
                ensureAttachedAndDraw(appCtx, true, 20000L);
                break;
            case 4:
                currentMode = CoverNotifView.MODE_STOPWATCH;
                ensureAttachedAndDraw(appCtx, true, 25000L);
                break;
            case 5:
                currentMode = CoverNotifView.MODE_TETRIS;
                CoverTetrisEngine.startOrResume(appCtx);
                ensureAttachedAndDraw(appCtx, true, 60000L);
                break;
            case 6:
                currentMode = CoverNotifView.MODE_PLATFORMER;
                CoverPlatformerEngine.startOrResume(appCtx);
                ensureAttachedAndDraw(appCtx, true, 60000L);
                break;
            case 7:
                currentMode = CoverNotifView.MODE_WALK;
                CoverModules.walkPage = 0;
                CoverModules.ensureSensorsActive(appCtx, true);
                ensureAttachedAndDraw(appCtx, true, 15000L);
                break;
            case 8:
                currentMode = CoverNotifView.MODE_SELFIE;
                selfieCountdown = 0;
                selfieBanner = AppConfig.tr(appCtx, "Łączę kamerę...", "Starting camera...");
                selfieShutterBlink = false;
                ensureAttachedAndDraw(appCtx, true, 30000L);
                if (activePresentation != null) {
                    activePresentation.setCameraPreviewVisible(true);
                    CoverCameraController.start(appCtx, activePresentation.getCameraPreview(), new CoverCameraController.Callback() {
                        @Override
                        public void onCameraStatus(String status) {
                            selfieBanner = "LIVE".equals(status) ? null : status;
                            renderCurrentScreen(appCtx);
                        }

                        @Override
                        public void onPhotoSaved(boolean ok, String label) {
                            RetroSound.hapticMenu(appCtx);
                            selfieBanner = label;
                            renderCurrentScreen(appCtx);
                            mainHandler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    if (currentMode == CoverNotifView.MODE_SELFIE) {
                                        selfieBanner = null;
                                        renderCurrentScreen(appCtx);
                                    }
                                }
                            }, 1300L);
                        }
                    });
                }
                break;
            case 9:
                currentMode = CoverNotifView.MODE_RECORDER;
                ensureAttachedAndDraw(appCtx, true, 20000L);
                break;
            case 10:
                currentMode = CoverNotifView.MODE_SAND;
                CoverSandEngine.start(appCtx);
                ensureAttachedAndDraw(appCtx, true, 30000L);
                break;
            case 11:
                currentMode = CoverNotifView.MODE_TOOLS;
                CoverModules.ensureSensorsActive(appCtx, true);
                ensureAttachedAndDraw(appCtx, true, 20000L);
                break;
            case 12:
                currentMode = CoverNotifView.MODE_MAZE;
                CoverMazeEngine.start(appCtx);
                ensureAttachedAndDraw(appCtx, true, 60000L);
                break;
        }
    }

    private static void triggerSelfieCapture(final Context appCtx) {
        if (selfieCountdown > 0) return;
        ensureAttachedAndDraw(appCtx, true, 30000L);
        if (CoverCameraController.timerSec <= 0) {
            snapNow(appCtx);
        } else {
            selfieCountdown = CoverCameraController.timerSec;
            RetroSound.hapticTick(appCtx);
            renderCurrentScreen(appCtx);
            Runnable tick = new Runnable() {
                @Override
                public void run() {
                    if (currentMode != CoverNotifView.MODE_SELFIE) {
                        selfieCountdown = 0;
                        return;
                    }
                    selfieCountdown--;
                    if (selfieCountdown > 0) {
                        RetroSound.hapticTick(appCtx);
                        renderCurrentScreen(appCtx);
                        mainHandler.postDelayed(this, 1000L);
                    } else {
                        snapNow(appCtx);
                    }
                }
            };
            mainHandler.postDelayed(tick, 1000L);
        }
    }

    private static void snapNow(final Context appCtx) {
        RetroSound.hapticDismiss(appCtx);
        selfieShutterBlink = true;
        renderCurrentScreen(appCtx);
        CoverCameraController.takePhoto();
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                selfieShutterBlink = false;
                renderCurrentScreen(appCtx);
            }
        }, 120L);
    }

    private static void stopSelfieCameraIfActive() {
        selfieCountdown = 0;
        selfieBanner = null;
        selfieShutterBlink = false;
        CoverCameraController.stop(lastAppCtx);
        if (activePresentation != null) {
            activePresentation.setCameraPreviewVisible(false);
        }
    }

    private static void dismissCurrentNotification(final Context appCtx) {
        if (activePresentation == null || !activePresentation.isShowing() || currentItems.isEmpty()) return;
        if (currentIndex < 0 || currentIndex >= currentItems.size()) currentIndex = 0;

        NotifItem item = currentItems.remove(currentIndex);
        if (item != null && item.key != null && !item.key.startsWith("TEST_")) {
            CoverNotifListener.dismissByKey(item.key);
        }

        // Clean crisp haptic pulse ONLY (no harsh "kszsz" sound!)
        RetroSound.hapticDismiss(appCtx);

        final boolean hasMore = !currentItems.isEmpty();
        if (hasMore && currentIndex >= currentItems.size()) currentIndex = 0;
        lastStatus = "Usunięto: " + (item != null ? item.appName : "");

        animatingDismiss = true;
        mainHandler.removeCallbacks(sleepCoverTask);
        mainHandler.removeCallbacks(liveRefreshTask);
        final CoverNotifView view = activePresentation.getNotifView();
        view.beginDustSnap();

        final long startMs = SystemClock.uptimeMillis();
        final long totalDurMs = 460L;

        Runnable vsyncStep = new Runnable() {
            @Override
            public void run() {
                if (activePresentation == null || !activePresentation.isShowing()) {
                    animatingDismiss = false;
                    return;
                }
                long elapsed = SystemClock.uptimeMillis() - startMs;
                float t = Math.min(1.02f, (float) elapsed / (float) totalDurMs);
                view.updateDustSnap(t);

                if (elapsed < totalDurMs) {
                    view.postOnAnimation(this);
                } else {
                    view.endDustSnap();
                    animatingDismiss = false;
                    if (hasMore && !currentItems.isEmpty()) {
                        ensureAttachedAndDraw(appCtx, true, AppConfig.getDurationSec(appCtx) * 1000L);
                        playSlideIn(view);
                    } else {
                        ensureAttachedAndDraw(appCtx, false, 2000L);
                        playSlideIn(view);
                    }
                }
            }
        };
        view.postOnAnimation(vsyncStep);
    }

    private static void playSlideIn(final CoverNotifView view) {
        final long start = SystemClock.uptimeMillis();
        final long dur = 140L;
        view.setSlideInOffset(22f);
        view.postOnAnimation(new Runnable() {
            @Override
            public void run() {
                long el = SystemClock.uptimeMillis() - start;
                float p = Math.min(1f, (float) el / dur);
                float ease = 1f - (1f - p) * (1f - p) * (1f - p);
                view.setSlideInOffset(22f * (1f - ease));
                if (el < dur) view.postOnAnimation(this);
                else view.setSlideInOffset(0f);
            }
        });
    }

    private static void refreshNotifList(Context appCtx) {
        List<NotifItem> fresh = CoverNotifListener.getCurrentWatchedNotifications(appCtx);
        currentItems.clear();
        currentItems.addAll(fresh);
        if (currentIndex >= currentItems.size()) currentIndex = 0;
    }

    private static void ensureAttachedAndDraw(Context appCtx, boolean wakeScreen, long awakeDurMs) {
        lastAppCtx = appCtx;
        boolean usingActivity = (activityHost != null && activityHost.isShowing());
        Display cover = null;
        if (usingActivity) {
            activePresentation = activityHost;
        } else {
            if (!Settings.canDrawOverlays(appCtx)) {
                lastStatus = Lang.t(appCtx, "menu", "status_no_ovr");
                return;
            }
            cover = findCoverDisplay(appCtx);
            if (cover == null) {
                lastStatus = Lang.t(appCtx, "menu", "status_no_disp");
                return;
            }
        }

        if (wakeScreen && awakeDurMs > 0) {
            releaseWakeLock();
            PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                try {
                    @SuppressWarnings("deprecation")
                    PowerManager.WakeLock wl = pm.newWakeLock(
                            PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                            "CoverNotifier:Wake"
                    );
                    wl.setReferenceCounted(false);
                    wl.acquire(awakeDurMs + 400L);
                    activeWakeLock = wl;
                } catch (Exception ignored) {
                }
            }
        }

        try {
            if (activePresentation == null || !activePresentation.isShowing()) {
                dismissPresentation();
                activePresentation = createAndShowPresentation(appCtx, cover);
            }

            if (awakeDurMs > 0) {
                interactiveSession = true;
                activePresentation.setKeepAwake(true);
                mainHandler.removeCallbacks(sleepCoverTask);
                mainHandler.postDelayed(sleepCoverTask, awakeDurMs);
            } else {
                interactiveSession = false;
                activePresentation.setKeepAwake(false);
            }

            renderCurrentScreen(appCtx);

            mainHandler.removeCallbacks(liveRefreshTask);
            if (activePresentation != null && activePresentation.getNotifView() != null) {
                activePresentation.getNotifView().removeCallbacks(liveRefreshTask);
            }
            if (interactiveSession && (currentMode == CoverNotifView.MODE_SAND
                    || currentMode == CoverNotifView.MODE_PLATFORMER
                    || currentMode == CoverNotifView.MODE_MAZE) && activePresentation != null) {
                activePresentation.getNotifView().postOnAnimation(liveRefreshTask);
            } else if (interactiveSession && currentMode != CoverNotifView.MODE_NOTIFS && currentMode != CoverNotifView.MODE_MENU && currentMode != CoverNotifView.MODE_SELFIE) {
                long interval = (currentMode == CoverNotifView.MODE_STOPWATCH && (CoverModules.timerRunning || CoverModules.timerRinging)) ? 250L : 500L;
                mainHandler.postDelayed(liveRefreshTask, interval);
            } else if (interactiveSession && (currentMode == CoverNotifView.MODE_NOTIFS || currentMode == CoverNotifView.MODE_MENU)) {
                if (currentMode == CoverNotifView.MODE_NOTIFS && CoverWallpaper.isAnimated(appCtx)) {
                    mainHandler.postDelayed(liveRefreshTask, CoverWallpaper.getTickIntervalMs(appCtx));
                } else if (CoverModules.readBatteryInfo(appCtx).plugged) {
                    mainHandler.postDelayed(liveRefreshTask, 320L);
                }
            }
        } catch (Exception e) {
            lastStatus = Lang.tf(appCtx, "menu", "status_disp_err", e.getClass().getSimpleName());
            CoverLogger.logError("COVER", "ensureAttachedAndDraw failed on Display", e);
            fullDismiss();
            // Tier 5 last-resort fallback: if all overlay/Presentation tiers failed on an exotic ROM,
            // try launching CoverScreenActivity directly onto the external Display ID (Android 8.0+ API 26)!
            if (cover != null && launchCoverActivityOnExternalDisplay(appCtx)) {
                CoverLogger.log("COVER", "Fallback Tier5(CoverScreenActivity) launched on Display #" + cover.getDisplayId());
            }
        }
    }

    /** Launches standalone CoverScreenActivity directly onto the external display (no ADB required!). */
    public static boolean launchCoverActivityOnExternalDisplay(Context ctx) {
        if (ctx == null) return false;
        Display cover = findCoverDisplay(ctx);
        if (cover == null) return false;
        try {
            android.content.Intent i = new android.content.Intent(ctx, CoverScreenActivity.class);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.ActivityOptions opts = android.app.ActivityOptions.makeBasic();
            opts.setLaunchDisplayId(cover.getDisplayId());
            ctx.startActivity(i, opts.toBundle());
            CoverLogger.log("COVER", "Launched CoverScreenActivity on Display #" + cover.getDisplayId() + " (" + cover.getName() + ")");
            return true;
        } catch (Throwable t) {
            CoverLogger.logError("COVER", "launchCoverActivityOnExternalDisplay failed on Display #" + cover.getDisplayId(), t);
            return false;
        }
    }

    private static void renderCurrentScreen(Context appCtx) {
        if (activePresentation == null || !activePresentation.isShowing()) return;
        CoverNotifView v = activePresentation.getNotifView();
        int theme = AppConfig.getTheme(appCtx);

        long nowMs = SystemClock.elapsedRealtime();
        boolean needSysPoll = (cachedBatInfo == null)
                || (nowMs - lastSysPollMs >= 2000L)
                || currentMode == CoverNotifView.MODE_NOTIFS
                || currentMode == CoverNotifView.MODE_MENU
                || currentMode == CoverNotifView.MODE_ALARM
                || currentMode == CoverNotifView.MODE_TOOLS;
        if (needSysPoll) {
            lastSysPollMs = nowMs;
            cachedBatInfo = CoverModules.readBatteryInfo(appCtx);
            CoverAlarm.syncFromSystem(appCtx);
            cachedRingerLabel = CoverModules.getRingerLabel(appCtx);
        }
        CoverModules.BatteryInfo bi = cachedBatInfo;
        v.setRingerLabel(cachedRingerLabel);
        v.setConfirmDismissArmed(confirmDismissArmed);
        v.setBatteryCharging(bi.charging, bi.plugged);

        switch (currentMode) {
            case CoverNotifView.MODE_MENU:
                int[] fItems = CoverNotifView.getActiveFolderItems();
                if (menuIndex < 0 || menuIndex >= fItems.length) menuIndex = 0;
                v.setMenuState(theme, menuIndex, currentItems.size(), bi.pct);
                lastStatus = CoverNotifView.getActiveFolderHeader(appCtx);
                break;
            case CoverNotifView.MODE_WALK:
                v.setWalkState(theme, walkFrame, bi.pct);
                lastStatus = Lang.tf(appCtx, "tools", "walk_status", CoverModules.walkSteps);
                break;
            case CoverNotifView.MODE_MUSIC:
                v.setMusicState(theme, CoverModules.getMediaInfo(appCtx), bi.pct);
                lastStatus = Lang.t(appCtx, "menu", "status_music");
                break;
            case CoverNotifView.MODE_STOPWATCH:
                v.setStopwatchState(theme, bi.pct);
                lastStatus = Lang.t(appCtx, "menu", "status_timer");
                break;
            case CoverNotifView.MODE_TOOLS:
                v.setToolsState(theme, bi, CoverModules.getRingerLabel(appCtx));
                lastStatus = CoverModules.getRingerLabel(appCtx);
                break;
            case CoverNotifView.MODE_RECORDER:
                v.setRecorderState(theme, bi.pct);
                lastStatus = Lang.tf(appCtx, "menu", "status_recorder", CoverModules.recStatus);
                break;
            case CoverNotifView.MODE_SELFIE:
                v.setSelfieHud(theme, selfieCountdown, selfieBanner, selfieShutterBlink);
                lastStatus = "Selfie 5MP: " + CoverCameraController.statusMsg;
                break;
            case CoverNotifView.MODE_SAND:
                v.setSandState(theme, bi.pct);
                lastStatus = "Sand 360°: " + CoverSandEngine.getHeaderLabel();
                break;
            case CoverNotifView.MODE_GPS:
                v.setGpsState(theme, bi.pct);
                lastStatus = "GPS '97: " + CoverGpsEngine.statusMsg;
                break;
            case CoverNotifView.MODE_WEATHER:
                v.setWeatherState(theme, bi.pct);
                lastStatus = Lang.tf(appCtx, "menu", "status_weather", CoverWeather.hasData ? (CoverWeather.tempC + "°C " + CoverWeather.getConditionLabel(appCtx)) : "...");
                break;
            case CoverNotifView.MODE_TETRIS:
                v.setTetrisState(theme, bi.pct);
                lastStatus = "Tetris '97: " + CoverTetrisEngine.score;
                break;
            case CoverNotifView.MODE_PLATFORMER:
                v.setPlatformerState(theme, bi.pct);
                lastStatus = "Escape '97: S" + CoverPlatformerEngine.sector + " · " + CoverPlatformerEngine.score;
                break;
            case CoverNotifView.MODE_MAZE:
                v.setMazeState(theme, bi.pct);
                lastStatus = "Maze '97: " + CoverMazeEngine.level + "/" + CoverMazeEngine.NUM_LEVELS;
                break;
            case CoverNotifView.MODE_ALARM:
                v.setAlarmState(theme, bi.pct);
                lastStatus = Lang.tf(appCtx, "menu", "status_alarm", CoverAlarm.enabled ? CoverAlarm.getTimeString() : Lang.t(appCtx, "tools", "sys_off"));
                break;
            case CoverNotifView.MODE_CALL:
                v.setCallState(theme, bi.pct);
                lastStatus = Lang.tf(appCtx, "menu",
                        CoverCallController.callState == CoverCallController.STATE_RINGING ? "status_call_ring" : "status_call_act",
                        CoverCallController.getDisplayCaller(appCtx));
                break;
            default:
                if (currentItems.isEmpty()) {
                    v.setEmptyState(theme, bi.pct);
                    lastStatus = Lang.tf(appCtx, "menu", "status_standby", AppConfig.THEME_NAMES[theme]);
                } else {
                    if (currentIndex < 0 || currentIndex >= currentItems.size()) currentIndex = 0;
                    NotifItem it = currentItems.get(currentIndex);
                    v.setNotification(theme, it.appName, it.color, it.icon, it.sender, it.message,
                            currentIndex, currentItems.size(), bi.pct);
                    lastStatus = (currentIndex + 1) + "/" + currentItems.size() + " · " + it.appName;
                }
                break;
        }
    }

    public static void fullDismiss() {
        animatingDismiss = false;
        interactiveSession = false;
        mainHandler.removeCallbacksAndMessages(null);
        stopSelfieCameraIfActive();
        CoverSandEngine.stop();
        CoverGpsEngine.stop(lastAppCtx);
        CoverTetrisEngine.pause();
        CoverPlatformerEngine.pause();
        CoverMazeEngine.stop();
        if (currentMode == CoverNotifView.MODE_SELFIE || currentMode == CoverNotifView.MODE_SAND
                || currentMode == CoverNotifView.MODE_GPS || currentMode == CoverNotifView.MODE_TETRIS
                || currentMode == CoverNotifView.MODE_PLATFORMER || currentMode == CoverNotifView.MODE_MAZE) {
            currentMode = CoverNotifView.MODE_NOTIFS;
        }
        dismissPresentation();
        releaseWakeLock();
        CoverModules.releaseSensorsIfIdle();
    }

    private static void dismissPresentation() {
        if (activePresentation != null) {
            if (activePresentation == activityHost && activityHost.isShowing()) {
                return; // Never dismiss user-opened standalone CoverScreenActivity from background lid/screen events
            }
            try { activePresentation.dismiss(); } catch (Exception ignored) {}
            activePresentation = null;
        }
    }

    private static void releaseWakeLock() {
        if (activeWakeLock != null) {
            try { if (activeWakeLock.isHeld()) activeWakeLock.release(); } catch (Exception ignored) {}
            activeWakeLock = null;
        }
    }

    /**
     * Multi-tier cover window attachment across Android 8-17 & different OEM display drivers:
     * - Android 12-17 (API 31+, e.g. ALT MIVE Folder 2, Android 14-17 GSIs):
     *   Tier 1: DirectOverlayHost via createWindowContext(cover, TYPE_APPLICATION_OVERLAY=2038) + WindowManager.addView()
     *           (avoids Android 14+ Presentation's internal 2037 vs 2038 IllegalArgumentException!)
     *   Tier 2: CoverNotifPresentation keeping native TYPE_PRESENTATION (2037)
     * - Android 8-11 (API 26-30, e.g. stock Cat S22 Flip):
     *   Tier 1: CoverNotifPresentation(dispCtx / appCtx, cover, TYPE_APPLICATION_OVERLAY)
     */
    private static CoverWindowHost createAndShowPresentation(Context appCtx, Display cover) throws Exception {
        Exception lastErr = null;
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                CoverWindowHost host = new CoverWindowHost.DirectOverlayHost(appCtx, cover);
                CoverLogger.log("COVER", "Attached via Tier1(DirectOverlay API31+) on Display #" + cover.getDisplayId() + " (" + cover.getName() + ")");
                return host;
            } catch (Exception e) {
                lastErr = e;
                CoverLogger.log("COVER", "Tier1(DirectOverlay) failed: " + e.getClass().getSimpleName() + ": " + e.getMessage() + ", trying Tier2");
            }
            try {
                CoverNotifPresentation p = new CoverNotifPresentation(appCtx, cover, false);
                p.show();
                CoverLogger.log("COVER", "Attached via Tier2(NativePresentation 2037) on Display #" + cover.getDisplayId() + " (" + cover.getName() + ")");
                return p;
            } catch (Exception e) {
                lastErr = e;
                CoverLogger.log("COVER", "Tier2(NativePresentation) failed: " + e.getClass().getSimpleName() + ": " + e.getMessage() + ", trying Tier3");
            }
        }
        try {
            Context dispCtx = appCtx.createDisplayContext(cover);
            CoverNotifPresentation p = new CoverNotifPresentation(dispCtx, cover, true);
            p.show();
            CoverLogger.log("COVER", "Attached via Tier3(DisplayCtx Overlay) on Display #" + cover.getDisplayId() + " (" + cover.getName() + ")");
            return p;
        } catch (Exception e) {
            lastErr = e;
            CoverLogger.log("COVER", "Tier3(DisplayCtx Overlay) failed: " + e.getClass().getSimpleName() + ", trying Tier4");
        }
        try {
            CoverNotifPresentation p = new CoverNotifPresentation(appCtx, cover, true);
            p.show();
            CoverLogger.log("COVER", "Attached via Tier4(AppCtx Overlay) on Display #" + cover.getDisplayId() + " (" + cover.getName() + ")");
            return p;
        } catch (Exception e) {
            if (lastErr != null) CoverLogger.logError("COVER", "All attach tiers failed on Display #" + cover.getDisplayId(), e);
            throw e;
        }
    }

    /**
     * Discovers all non-default displays across all Android versions & OEM drivers:
     * - DISPLAY_CATEGORY_PRESENTATION
     * - Default getDisplays()
     * - ALL_INCLUDING_DISABLED (catches Samsung Z Flip / Motorola Razr / Android 12-17 cover screens while off/folded!)
     * - BUILTIN (Android 14+ built-in secondary display category)
     */
    public static List<Display> getAllCandidateDisplays(Context ctx) {
        List<Display> result = new ArrayList<Display>();
        if (ctx == null) return result;
        DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) return result;

        String[] categories = new String[]{
                DisplayManager.DISPLAY_CATEGORY_PRESENTATION,
                null,
                "android.hardware.display.category.ALL_INCLUDING_DISABLED",
                "android.hardware.display.category.BUILTIN"
        };
        for (String cat : categories) {
            try {
                Display[] arr = (cat == null) ? dm.getDisplays() : dm.getDisplays(cat);
                if (arr == null) continue;
                for (Display d : arr) {
                    if (d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
                    boolean dup = false;
                    for (Display ex : result) {
                        if (ex.getDisplayId() == d.getDisplayId()) { dup = true; break; }
                    }
                    if (!dup) result.add(d);
                }
            } catch (Throwable ignored) {
            }
        }
        return result;
    }

    private static boolean isLikelyVirtualDisplay(Display d) {
        String name = d.getName();
        if (name == null) return false;
        String low = name.toLowerCase(java.util.Locale.US);
        return low.contains("virtual") || low.contains("recorder") || low.contains("cast")
                || low.contains("miracast") || low.contains("overlay") || low.contains("scrcpy");
    }

    public static Display findCoverDisplay(Context ctx) {
        List<Display> candidates = getAllCandidateDisplays(ctx);
        if (candidates.isEmpty()) return null;

        int manualId = AppConfig.getTargetDisplayId(ctx);
        if (manualId >= 0) {
            for (Display d : candidates) {
                if (d.getDisplayId() == manualId) return d;
            }
        }
        // Prefer non-virtual physical built-in / presentation display
        for (Display d : candidates) {
            if (!isLikelyVirtualDisplay(d)) return d;
        }
        return candidates.get(0);
    }
}
