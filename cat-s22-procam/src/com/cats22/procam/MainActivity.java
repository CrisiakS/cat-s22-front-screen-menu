package com.cats22.procam;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int KEYCODE_PTT = KeyEvent.keyCodeFromString("KEYCODE_PTT");

    private ProCameraEngine engine;
    private TextureView mainTv;
    private ViewfinderOverlayView overlay;
    private CoverMirrorPresentation coverMirror;
    private boolean coverMirrorOn = false;

    private int currentMode = PhotoProcessor.MODE_HQ;
    private final Button[] modeBtns = new Button[PhotoProcessor.MODE_LABELS.length];

    private Button flashBtn;
    private Button camBtn;
    private Button coverBtn;
    private Button gridBtn;
    private TextView evText;
    private TextView statusPill;
    private TextView zoomPill;
    private ImageView thumbView;
    private Uri lastPhotoUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        engine = new ProCameraEngine(this, new ProCameraEngine.Listener() {
            @Override
            public void onStatus(String msg) {
                statusPill.setText(msg);
            }

            @Override
            public void onShutterFlash() {
                vibrate(18);
                overlay.triggerShutterBlink();
            }

            @Override
            public void onPhotoReady(PhotoProcessor.SaveResult res, String modeLabel) {
                if (res != null && res.uri != null) {
                    lastPhotoUri = res.uri;
                    if (res.thumb != null) thumbView.setImageBitmap(res.thumb);
                    statusPill.setText("Zapisano (" + modeLabel + ") ✓");
                    vibrate(12);
                } else {
                    statusPill.setText("Błąd zapisu");
                }
            }

            @Override
            public void onCameraSpecs(boolean isBack, float zoom, int evSteps, float evStepSize) {
                camBtn.setText(isBack ? "5MP" : "2MP");
                zoomPill.setText(String.format(Locale.US, "%.1fx", zoom));
                float ev = evSteps * evStepSize;
                evText.setText(String.format(Locale.US, "%+.1f", ev));
            }
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        // --- TOP CONTROL BAR ---
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xFF0E0F12);
        topBar.setPadding(dp(4), dp(4), dp(4), dp(4));

        flashBtn = makeMiniBtn("⚡AUTO");
        flashBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                engine.cycleFlash();
                int fm = engine.getFlashMode();
                flashBtn.setText(fm == ProCameraEngine.FLASH_AUTO ? "⚡AUTO" : (fm == ProCameraEngine.FLASH_ON ? "⚡WŁ" : "⚡WYŁ"));
            }
        });

        camBtn = makeMiniBtn("5MP");
        camBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                engine.toggleCamera(mainTv, coverMirror != null ? coverMirror.getTextureView() : null);
            }
        });

        Button evMinus = makeMiniBtn("−");
        evMinus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { engine.adjustEv(-1); }
        });

        evText = new TextView(this);
        evText.setText("+0.0");
        evText.setTextColor(0xFFE5E7EB);
        evText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        evText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        evText.setGravity(Gravity.CENTER);
        evText.setPadding(dp(3), 0, dp(3), 0);

        Button evPlus = makeMiniBtn("+");
        evPlus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { engine.adjustEv(1); }
        });

        coverBtn = makeMiniBtn("KLAPKA");
        coverBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleCoverMirror(); }
        });

        topBar.addView(flashBtn, new LinearLayout.LayoutParams(0, dp(30), 1.3f));
        topBar.addView(camBtn, new LinearLayout.LayoutParams(0, dp(30), 1.0f));
        topBar.addView(evMinus, new LinearLayout.LayoutParams(0, dp(30), 0.7f));
        topBar.addView(evText, new LinearLayout.LayoutParams(0, dp(30), 0.9f));
        topBar.addView(evPlus, new LinearLayout.LayoutParams(0, dp(30), 0.7f));
        topBar.addView(coverBtn, new LinearLayout.LayoutParams(0, dp(30), 1.4f));
        root.addView(topBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // --- LIVE VIEWFINDER AREA ---
        FrameLayout vfBox = new FrameLayout(this);
        mainTv = new TextureView(this);
        overlay = new ViewfinderOverlayView(this);
        vfBox.addView(mainTv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        vfBox.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Status pill top-left + Zoom pill top-right
        statusPill = new TextView(this);
        statusPill.setText("5 MP · LEVEL_3");
        statusPill.setTextColor(Color.WHITE);
        statusPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        statusPill.setBackgroundColor(0x88000000);
        statusPill.setPadding(dp(6), dp(2), dp(6), dp(2));
        FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
        spLp.leftMargin = dp(6); spLp.topMargin = dp(6);
        vfBox.addView(statusPill, spLp);

        zoomPill = new TextView(this);
        zoomPill.setText("1.0x");
        zoomPill.setTextColor(0xFFFFCD11);
        zoomPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        zoomPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        zoomPill.setBackgroundColor(0x88000000);
        zoomPill.setPadding(dp(6), dp(2), dp(6), dp(2));
        FrameLayout.LayoutParams zpLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
        zpLp.rightMargin = dp(6); zpLp.topMargin = dp(6);
        vfBox.addView(zoomPill, zpLp);

        vfBox.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    overlay.showFocusAt(e.getX(), e.getY());
                    engine.tapToFocus(e.getX(), e.getY(), v.getWidth(), v.getHeight());
                    vibrate(8);
                    return true;
                }
                return false;
            }
        });

        root.addView(vfBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // --- MODE SELECTOR STRIP ---
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setBackgroundColor(0xFF0E0F12);
        modeRow.setPadding(dp(4), dp(4), dp(4), dp(2));
        for (int i = 0; i < PhotoProcessor.MODE_LABELS.length; i++) {
            final int mIdx = i;
            Button b = makeMiniBtn(PhotoProcessor.MODE_LABELS[i]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { setMode(mIdx); }
            });
            modeBtns[i] = b;
            modeRow.addView(b, new LinearLayout.LayoutParams(0, dp(28), 1f));
        }
        root.addView(modeRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // --- BOTTOM SHUTTER BAR ---
        LinearLayout botBar = new LinearLayout(this);
        botBar.setOrientation(LinearLayout.HORIZONTAL);
        botBar.setGravity(Gravity.CENTER_VERTICAL);
        botBar.setBackgroundColor(0xFF0A0B0D);
        botBar.setPadding(dp(12), dp(6), dp(12), dp(8));

        // Last photo thumbnail
        thumbView = new ImageView(this);
        thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable tBg = new GradientDrawable();
        tBg.setColor(0xFF1F2329);
        tBg.setStroke(dp(1), 0xFF4B5563);
        tBg.setCornerRadius(dp(4));
        thumbView.setBackground(tBg);
        thumbView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (lastPhotoUri != null) {
                    try {
                        Intent viewInt = new Intent(Intent.ACTION_VIEW);
                        viewInt.setDataAndType(lastPhotoUri, "image/jpeg");
                        viewInt.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(viewInt);
                    } catch (Exception ignored) {}
                }
            }
        });
        botBar.addView(thumbView, new LinearLayout.LayoutParams(dp(42), dp(42)));

        // Spacer + Big crisp Shutter Circle + Spacer
        View sp1 = new View(this);
        botBar.addView(sp1, new LinearLayout.LayoutParams(0, 1, 1f));

        Button shutter = new Button(this);
        GradientDrawable shBg = new GradientDrawable();
        shBg.setShape(GradientDrawable.OVAL);
        shBg.setColor(Color.WHITE);
        shBg.setStroke(dp(3), 0xFFFFCD11);
        shutter.setBackground(shBg);
        shutter.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { engine.triggerCapture(currentMode); }
        });
        botBar.addView(shutter, new LinearLayout.LayoutParams(dp(50), dp(50)));

        View sp2 = new View(this);
        botBar.addView(sp2, new LinearLayout.LayoutParams(0, 1, 1f));

        gridBtn = makeMiniBtn("SIATKA");
        gridBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                overlay.toggleGrid();
                refreshToggleStyles();
            }
        });
        botBar.addView(gridBtn, new LinearLayout.LayoutParams(dp(48), dp(34)));

        root.addView(botBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        setMode(PhotoProcessor.MODE_HQ);
        refreshToggleStyles();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 100);
            return;
        }
        startWhenReady();
    }

    @Override
    protected void onPause() {
        closeCoverMirror();
        engine.close();
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == 100 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            startWhenReady();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        int scan = event != null ? event.getScanCode() : 0;
        boolean isYellow = (scan == 525) || (KEYCODE_PTT != KeyEvent.KEYCODE_UNKNOWN && keyCode == KEYCODE_PTT) || keyCode == 285;
        if (isYellow || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_CAMERA) {
            engine.triggerCapture(currentMode);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            engine.adjustZoom(0.35f);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            engine.adjustZoom(-0.35f);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            setMode((currentMode + 1) % PhotoProcessor.MODE_LABELS.length);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            setMode((currentMode - 1 + PhotoProcessor.MODE_LABELS.length) % PhotoProcessor.MODE_LABELS.length);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void startWhenReady() {
        if (mainTv.isAvailable()) {
            engine.open(mainTv, coverMirror != null ? coverMirror.getTextureView() : null);
        } else {
            mainTv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture surface, int w, int h) {
                    engine.open(mainTv, coverMirror != null ? coverMirror.getTextureView() : null);
                }
                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
            });
        }
    }

    private void toggleCoverMirror() {
        if (coverMirrorOn) {
            closeCoverMirror();
            engine.updateCoverPreview(mainTv, null);
        } else {
            DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
            Display cover = null;
            if (dm != null) {
                Display[] pres = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
                if (pres != null && pres.length > 0) cover = pres[0];
            }
            if (cover == null) {
                statusPill.setText("Brak ekraniku klapki");
                return;
            }
            try {
                coverMirror = new CoverMirrorPresentation(this, cover);
                coverMirror.show();
                coverMirrorOn = true;
                final TextureView ctv = coverMirror.getTextureView();
                if (ctv.isAvailable()) {
                    engine.updateCoverPreview(mainTv, ctv);
                } else {
                    ctv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                        @Override
                        public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
                            engine.updateCoverPreview(mainTv, ctv);
                        }
                        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
                        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
                        @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
                    });
                }
            } catch (Exception e) {
                closeCoverMirror();
            }
        }
        refreshToggleStyles();
    }

    private void closeCoverMirror() {
        coverMirrorOn = false;
        if (coverMirror != null) {
            try { coverMirror.dismiss(); } catch (Exception ignored) {}
            coverMirror = null;
        }
    }

    private void setMode(int m) {
        currentMode = m;
        for (int i = 0; i < modeBtns.length; i++) {
            boolean active = (i == m);
            styleMiniBtn(modeBtns[i], active ? 0xFFFFCD11 : 0xFF1A1D24, active ? Color.BLACK : 0xFFD1D5DB);
        }
        String hint = m == PhotoProcessor.MODE_NR4 ? "NR 4x · 4 klatki (mniej szumu)"
                : (m == PhotoProcessor.MODE_HDR ? "HDR · 3 ekspozycje"
                : (m == PhotoProcessor.MODE_FILM ? "FILM · ciepły analog"
                : (m == PhotoProcessor.MODE_BW ? "B&W · monochromia Leica" : "HQ · pełny ISP LEVEL_3")));
        statusPill.setText(hint);
    }

    private void refreshToggleStyles() {
        styleMiniBtn(coverBtn, coverMirrorOn ? 0xFFFFCD11 : 0xFF1A1D24, coverMirrorOn ? Color.BLACK : Color.WHITE);
        styleMiniBtn(gridBtn, overlay.isGridOn() ? 0xFF334155 : 0xFF1A1D24, Color.WHITE);
    }

    private Button makeMiniBtn(String txt) {
        Button b = new Button(this);
        b.setText(txt);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        b.setAllCaps(false);
        b.setPadding(dp(2), 0, dp(2), 0);
        styleMiniBtn(b, 0xFF1A1D24, Color.WHITE);
        return b;
    }

    private void styleMiniBtn(Button b, int bg, int fg) {
        b.setTextColor(fg);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(4));
        gd.setStroke(dp(1), 0xFF2D333E);
        b.setBackground(gd);
    }

    private void vibrate(long ms) {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, 200));
        } catch (Exception ignored) {}
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
