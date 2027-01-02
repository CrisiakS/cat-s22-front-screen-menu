package com.cats22.covernotifier;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Standalone fullscreen Cover Screen Activity!
 * - Can be opened directly from MainActivity on the main screen (preview / test / single-screen use).
 * - Can also be launched directly onto any external display via ADB:
 *     adb shell am start --display 1 -n com.cats22.covernotifier/.CoverScreenActivity
 * - Works WITHOUT SYSTEM_ALERT_WINDOW / Presentation restrictions on any Android 8-17 flip phone!
 */
public class CoverScreenActivity extends Activity implements CoverWindowHost {
    private TextureView cameraPreview;
    private CoverNotifView notifView;
    private boolean alive = false;
    private boolean actionLongHandled = false;
    private float touchDownY = 0f;
    private long touchDownMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        cameraPreview = new TextureView(this);
        cameraPreview.setVisibility(View.GONE);
        notifView = new CoverNotifView(this);
        notifView.setBackgroundColor(Color.TRANSPARENT);

        FrameLayout.LayoutParams fullLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(cameraPreview, fullLp);
        root.addView(notifView, fullLp);

        // Touch zones for touch-capable displays (top 28% = Up/Prev, bottom 28% = Down/Next, center tap = OK, center long-press = Menu)
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    touchDownY = ev.getY();
                    touchDownMs = System.currentTimeMillis();
                    return true;
                } else if (ev.getAction() == MotionEvent.ACTION_UP) {
                    long held = System.currentTimeMillis() - touchDownMs;
                    int h = Math.max(1, v.getHeight());
                    float relY = touchDownY / (float) h;
                    if (relY < 0.28f) {
                        CoverPopupController.onVolumeKey(CoverScreenActivity.this, -1);
                    } else if (relY > 0.72f) {
                        CoverPopupController.onVolumeKey(CoverScreenActivity.this, 1);
                    } else if (held >= 480L) {
                        CoverPopupController.onYellowLongPress(CoverScreenActivity.this);
                    } else {
                        CoverPopupController.onYellowShortPress(CoverScreenActivity.this);
                    }
                    return true;
                }
                return false;
            }
        });

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        alive = true;
        CoverPopupController.attachActivityHost(this, this);
    }

    @Override
    protected void onPause() {
        alive = false;
        CoverPopupController.detachActivityHost(this);
        super.onPause();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        int mappedAction = AppConfig.getMappedActionCode(this);
        int mappedUp = AppConfig.getMappedUpCode(this);
        int mappedDown = AppConfig.getMappedDownCode(this);

        boolean isAction = (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_CAMERA
                || keyCode == 285
                || (mappedAction > 0 && keyCode == mappedAction));
        boolean isUp = (keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_UP
                || (mappedUp > 0 && keyCode == mappedUp));
        boolean isDown = (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || (mappedDown > 0 && keyCode == mappedDown));

        if (isAction) {
            if (event.getRepeatCount() == 0) {
                actionLongHandled = false;
                event.startTracking();
            }
            return true;
        }
        if (isUp) {
            CoverPopupController.onVolumeKey(this, -1);
            return true;
        }
        if (isDown) {
            CoverPopupController.onVolumeKey(this, 1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            CoverPopupController.onYellowLongPress(this);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        int mappedAction = AppConfig.getMappedActionCode(this);
        boolean isAction = (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_CAMERA
                || keyCode == 285
                || (mappedAction > 0 && keyCode == mappedAction));
        if (isAction) {
            actionLongHandled = true;
            CoverPopupController.onYellowLongPress(this);
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        int mappedAction = AppConfig.getMappedActionCode(this);
        boolean isAction = (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_CAMERA
                || keyCode == 285
                || (mappedAction > 0 && keyCode == mappedAction));
        if (isAction) {
            if (!actionLongHandled) {
                CoverPopupController.onYellowShortPress(this);
            }
            actionLongHandled = false;
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    // --- CoverWindowHost implementation ---
    @Override
    public boolean isShowing() {
        return alive && !isFinishing() && !isDestroyed();
    }

    @Override
    public void dismiss() {
        // Standalone fullscreen activity stays open until the user explicitly presses Back / closes it.
    }

    @Override
    public void setKeepAwake(final boolean awake) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (awake) {
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            }
        });
    }

    @Override
    public void setCameraPreviewVisible(final boolean visible) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (cameraPreview != null) {
                    cameraPreview.setVisibility(visible ? View.VISIBLE : View.GONE);
                }
            }
        });
    }

    @Override
    public TextureView getCameraPreview() {
        return cameraPreview;
    }

    @Override
    public CoverNotifView getNotifView() {
        return notifView;
    }
}
