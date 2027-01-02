package com.cats22.covernotifier;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static int activeTab = 0; // Persisted across recreate() on language switch

    private CoverNotifView preview;
    private Button previewModeBtn;
    private Button themeBtn;
    private Button masterBtn;
    private Button testBtn;
    private Button durBtn;
    private Button updateBtn;
    private Button permOvrBtn;
    private Button permNotifBtn;
    private Button permKeysBtn;

    private TextView deviceTitleText;
    private TextView deviceMetaText;
    private View deviceIconView;
    private Button displayCfgBtn;
    private Button keyMapBtn;
    private TextView deviceTipText;
    private Button wpModeBtn;
    private Button wpSmoothBtn;
    private LinearLayout wpCustomControlsBox;
    private LinearLayout wpAnimBox;
    private TextView wpStatusText;
    private static final int REQ_PICK_WALLPAPER = 4041;

    private final Runnable wpPreviewTicker = new Runnable() {
        @Override
        public void run() {
            if (preview != null && (previewMode == 0 || previewMode == 1) && CoverWallpaper.isAnimated(MainActivity.this)) {
                preview.invalidate();
                handler.postDelayed(this, CoverWallpaper.getTickIntervalMs(MainActivity.this));
            }
        }
    };

    private Button dlPosBtn;
    private Button dlCityBtn;
    private TextView mapStatusText;
    private LinearLayout mapsListBox;
    private TextView statusText;

    private final TextView[] tabButtons = new TextView[4];
    private final LinearLayout[] tabPanels = new LinearLayout[4];
    private LinearLayout stickyPreviewBar;
    private ScrollView contentScroll;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int testCountdown = 0;
    private int previewMode = 1; // 0 = Notif, 1 = Idle Clock, 2 = Escape '97 Menu, 3 = GPS '97 Map
    private boolean downloadingMap = false;
    private android.graphics.Bitmap cachedDemoIcon = null;
    private boolean demoIconLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CoverLogger.init(this);
        OfflineVectorMap.ensureLoaded(this);
        CoverGpsEngine.loadSettings(this);
        CoverAlarm.load(this);
        CoverWeather.loadCached(this);

        final boolean en = AppConfig.isEn(this);

        // --- ROOT SHELL (Sticky Header + Sticky 4-Tab Bar + Scrollable Tab Content) ---
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(0xFF050907);

        // 1. STICKY TOP HEADER BAR
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xFF09130D);
        topBar.setPadding(dp(10), dp(7), dp(10), dp(7));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("CAT S22 MENU");
        title.setTextColor(0xFF33FF66);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        titleCol.addView(title);

        TextView verSub = new TextView(this);
        verSub.setText("v" + CoverUpdater.getCurrentVersion(this) + " · FRONT-SCREEN");
        verSub.setTextColor(0xFF5A8F6B);
        verSub.setTypeface(Typeface.MONOSPACE);
        verSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        titleCol.addView(verSub);
        topBar.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button langBtn = makeCompactBtn(en ? "EN ↻" : "PL ↻", 0xFF102A18, 0xFFFACC15, 0xFF287340);
        langBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppConfig.setEn(MainActivity.this, !AppConfig.isEn(MainActivity.this));
                recreate();
            }
        });
        LinearLayout.LayoutParams langLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
        langLp.rightMargin = dp(6);
        topBar.addView(langBtn, langLp);

        masterBtn = makeCompactBtn("● ON", 0xFF143521, Color.WHITE, 0xFF33FF66);
        masterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !AppConfig.isEnabled(MainActivity.this);
                AppConfig.setEnabled(MainActivity.this, next);
                if (!next) CoverPopupController.fullDismiss();
                refreshUi();
            }
        });
        topBar.addView(masterBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)));
        shell.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Subtle divider line
        View topDiv = new View(this);
        topDiv.setBackgroundColor(0xFF1B452A);
        shell.addView(topDiv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        // 2. STICKY 4-TAB BAR
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundColor(0xFF070F0A);
        String[] tabNames = en
                ? new String[]{"HOME", "DEVICE", "GPS", "APPS"}
                : new String[]{"GŁÓWNA", "TELEFON", "GPS", "APKI"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView tb = new TextView(this);
            tb.setText(tabNames[i]);
            tb.setGravity(Gravity.CENTER);
            tb.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tb.setFocusable(true);
            tb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTab(idx);
                }
            });
            tabButtons[i] = tb;
            tabBar.addView(tb, new LinearLayout.LayoutParams(0, dp(36), 1f));
        }
        shell.addView(tabBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View tabDiv = new View(this);
        tabDiv.setBackgroundColor(0xFF153420);
        shell.addView(tabDiv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        // 2.5 STICKY LIVE PREVIEW BAR (pinned above scroll on HOME tab so sliders & crop controls update live in view!)
        stickyPreviewBar = new LinearLayout(this);
        stickyPreviewBar.setOrientation(LinearLayout.VERTICAL);
        stickyPreviewBar.setGravity(Gravity.CENTER_HORIZONTAL);
        stickyPreviewBar.setBackgroundColor(0xFF040806);
        stickyPreviewBar.setPadding(dp(8), dp(6), dp(8), dp(4));

        LinearLayout frame = new LinearLayout(this);
        frame.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable frameBg = new GradientDrawable();
        frameBg.setColor(0xFF020604);
        frameBg.setCornerRadius(dp(8));
        frameBg.setStroke(dp(1), 0xFF33FF66);
        frame.setBackground(frameBg);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(dp(112), dp(112));
        frameLp.bottomMargin = dp(2);

        preview = new CoverNotifView(this);
        preview.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (previewMode == 0) {
                    playPreviewDustSnap();
                } else if (previewMode == 3) {
                    CoverGpsEngine.zoomIndex = (CoverGpsEngine.zoomIndex + 1) % CoverGpsEngine.ZOOM_RADII_M.length;
                    refreshUi();
                } else {
                    previewMode = (previewMode + 1) % 4;
                    refreshUi();
                }
            }
        });
        frame.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        stickyPreviewBar.addView(frame, frameLp);

        TextView previewHint = new TextView(this);
        previewHint.setText(en ? "Tap screen to cycle preview ↻" : "Dotknij ekraniku, aby zmienić podgląd ↻");
        previewHint.setTextColor(0xFF5D876C);
        previewHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        previewHint.setGravity(Gravity.CENTER);
        stickyPreviewBar.addView(previewHint, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View prevDiv = new View(this);
        prevDiv.setBackgroundColor(0xFF153420);
        LinearLayout.LayoutParams pdLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        pdLp.topMargin = dp(4);
        stickyPreviewBar.addView(prevDiv, pdLp);

        shell.addView(stickyPreviewBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 3. SCROLLABLE TAB CONTENT CONTAINER
        contentScroll = new ScrollView(this);
        contentScroll.setBackgroundColor(0xFF050907);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(10), dp(8), dp(10), dp(14));

        // ============================================================
        // TAB 0: HOME (2x2 Quick Grid + Wallpaper + Cover Activity + Updates + Permissions)
        // ============================================================
        LinearLayout tabHome = new LinearLayout(this);
        tabHome.setOrientation(LinearLayout.VERTICAL);
        tabHome.setGravity(Gravity.CENTER_HORIZONTAL);

        // 2x2 Quick Controls Grid
        themeBtn = makeGridBtn("", 0xFF102418, 0xFFC8FFD8, 0xFF287340);
        themeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = (AppConfig.getTheme(MainActivity.this) + 1) % AppConfig.THEME_NAMES.length;
                AppConfig.setTheme(MainActivity.this, next);
                if (previewMode == 3) previewMode = 1;
                refreshUi();
            }
        });

        durBtn = makeGridBtn("", 0xFF121B16, Color.WHITE, 0xFF2C4035);
        durBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = AppConfig.getDurationSec(MainActivity.this);
                int next = (cur == 6) ? 10 : (cur == 10 ? 15 : (cur == 15 ? 30 : 6));
                AppConfig.setDurationSec(MainActivity.this, next);
                refreshUi();
            }
        });
        tabHome.addView(makeTwoColRow(themeBtn, 1.3f, durBtn, 0.75f), makeRowLp(dp(6)));

        previewModeBtn = makeGridBtn("", 0xFF0E1D15, 0xFF8CFFAA, 0xFF215233);
        previewModeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                previewMode = (previewMode + 1) % 4;
                refreshUi();
            }
        });

        testBtn = makeGridBtn(en ? "▶ TEST (4s)" : "▶ TEST (4s)", 0xFF17202B, 0xFFE2E8F0, 0xFF3B4D61);
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    return;
                }
                startDelayedTest();
            }
        });
        tabHome.addView(makeTwoColRow(previewModeBtn, 1.15f, testBtn, 0.9f), makeRowLp(dp(6)));

        // Custom Cover Wallpaper Card right below Preview so sliders update live while watching!
        LinearLayout wpCard = makeCard(0xFF0E111A, 0xFF334155);
        wpCard.addView(makeSectionHeader(Lang.t(this, "main", "wp_header"), 0xFF93C5FD));

        Button wpPickBtn = makeCompactBtn(Lang.t(this, "main", "wp_btn_pick"), 0xFF152538, 0xFF7DD3FC, 0xFF2B6B94);
        wpPickBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
                    startActivityForResult(i, REQ_PICK_WALLPAPER);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, Lang.t(MainActivity.this, "main", "wp_err_decode"), Toast.LENGTH_SHORT).show();
                }
            }
        });
        Button wpResetBtn = makeCompactBtn(Lang.t(this, "main", "wp_btn_reset"), 0xFF26171A, 0xFFFCA5A5, 0xFF6B2D38);
        wpResetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CoverWallpaper.clear(MainActivity.this);
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
                Toast.makeText(MainActivity.this, Lang.t(MainActivity.this, "main", "wp_reset_ok"), Toast.LENGTH_SHORT).show();
                refreshUi();
            }
        });
        wpCard.addView(makeTwoColRow(wpPickBtn, 1.25f, wpResetBtn, 0.85f), makeRowLp(dp(4)));

        // Helpful lightweight-file tip
        TextView wpTipText = new TextView(this);
        wpTipText.setText(Lang.t(this, "main", "wp_tip_light"));
        wpTipText.setTextColor(0xFF94A3B8);
        wpTipText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        wpTipText.setPadding(dp(2), 0, dp(2), dp(4));
        wpCard.addView(wpTipText);

        // Controls shown only when a custom wallpaper is active
        wpCustomControlsBox = new LinearLayout(this);
        wpCustomControlsBox.setOrientation(LinearLayout.VERTICAL);

        Button wpRefreshBtn = makeCompactBtn(Lang.t(this, "main", "wp_btn_refresh"), 0xFF0E2217, 0xFF8CFFAA, 0xFF287340);
        wpRefreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
                refreshUi();
                Toast.makeText(MainActivity.this, Lang.t(MainActivity.this, "main", "wp_refreshed"), Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams refLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30));
        refLp.bottomMargin = dp(5);
        wpCustomControlsBox.addView(wpRefreshBtn, refLp);

        final TextView wpOpLbl = new TextView(this);
        wpOpLbl.setText(Lang.tf(this, "main", "wp_opacity_lbl", AppConfig.getWallpaperOpacityPct(this)));
        wpOpLbl.setTextColor(0xFFCBD5E1);
        wpOpLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpCustomControlsBox.addView(wpOpLbl);

        android.widget.SeekBar wpOpSeek = new android.widget.SeekBar(this);
        wpOpSeek.setMax(100);
        wpOpSeek.setProgress(AppConfig.getWallpaperOpacityPct(this));
        wpOpSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                AppConfig.setWallpaperOpacityPct(MainActivity.this, progress);
                wpOpLbl.setText(Lang.tf(MainActivity.this, "main", "wp_opacity_lbl", progress));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
            }
        });
        wpCustomControlsBox.addView(wpOpSeek, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Slider 1.5: Theme Color Tint Filter (0% = original colors, 100% = full theme tint)
        final TextView wpTintLbl = new TextView(this);
        wpTintLbl.setText(Lang.tf(this, "main", "wp_tint_lbl", AppConfig.getWallpaperTintPct(this)));
        wpTintLbl.setTextColor(0xFFCBD5E1);
        wpTintLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpTintLbl.setPadding(0, dp(3), 0, 0);
        wpCustomControlsBox.addView(wpTintLbl);

        android.widget.SeekBar wpTintSeek = new android.widget.SeekBar(this);
        wpTintSeek.setMax(100);
        wpTintSeek.setProgress(AppConfig.getWallpaperTintPct(this));
        wpTintSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                AppConfig.setWallpaperTintPct(MainActivity.this, progress);
                wpTintLbl.setText(Lang.tf(MainActivity.this, "main", "wp_tint_lbl", progress));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
            }
        });
        wpCustomControlsBox.addView(wpTintSeek, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final TextView hudBgLbl = new TextView(this);
        hudBgLbl.setText(Lang.tf(this, "main", "wp_hud_bg_lbl", AppConfig.getHudBackdropPct(this)));
        hudBgLbl.setTextColor(0xFFCBD5E1);
        hudBgLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        hudBgLbl.setPadding(0, dp(3), 0, 0);
        wpCustomControlsBox.addView(hudBgLbl);

        android.widget.SeekBar hudBgSeek = new android.widget.SeekBar(this);
        hudBgSeek.setMax(100);
        hudBgSeek.setProgress(AppConfig.getHudBackdropPct(this));
        hudBgSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                AppConfig.setHudBackdropPct(MainActivity.this, progress);
                hudBgLbl.setText(Lang.tf(MainActivity.this, "main", "wp_hud_bg_lbl", progress));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
            }
        });
        wpCustomControlsBox.addView(hudBgSeek, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Animation-only controls (shown ONLY when an animated GIF/WebM/MP4 is loaded!)
        wpAnimBox = new LinearLayout(this);
        wpAnimBox.setOrientation(LinearLayout.VERTICAL);
        wpAnimBox.setPadding(0, dp(4), 0, 0);

        wpModeBtn = makeCompactBtn("", 0xFF141D29, 0xFFE2E8F0, 0xFF3B4D61);
        wpModeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !AppConfig.isWallpaperPingPong(MainActivity.this);
                AppConfig.setWallpaperPingPong(MainActivity.this, next);
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
                refreshUi();
            }
        });
        wpAnimBox.addView(wpModeBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30)));

        final TextView wpFpsLbl = new TextView(this);
        wpFpsLbl.setText(Lang.tf(this, "main", "wp_fps_lbl", AppConfig.getWallpaperFps(this)));
        wpFpsLbl.setTextColor(0xFFCBD5E1);
        wpFpsLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpFpsLbl.setPadding(0, dp(4), 0, 0);
        wpAnimBox.addView(wpFpsLbl);

        android.widget.SeekBar wpFpsSeek = new android.widget.SeekBar(this);
        wpFpsSeek.setMax(22); // 0..22 -> 2..24 FPS
        wpFpsSeek.setProgress(Math.max(0, AppConfig.getWallpaperFps(this) - 2));
        wpFpsSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                int fps = progress + 2;
                AppConfig.setWallpaperFps(MainActivity.this, fps);
                wpFpsLbl.setText(Lang.tf(MainActivity.this, "main", "wp_fps_lbl", fps));
                handler.removeCallbacks(wpPreviewTicker);
                if ((previewMode == 0 || previewMode == 1) && CoverWallpaper.isAnimated(MainActivity.this)) {
                    handler.post(wpPreviewTicker);
                }
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
            }
        });
        wpAnimBox.addView(wpFpsSeek, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        wpSmoothBtn = makeCompactBtn("", 0xFF141D29, 0xFFDDD6FE, 0xFF4C3F7A);
        wpSmoothBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !AppConfig.isWallpaperSmooth(MainActivity.this);
                AppConfig.setWallpaperSmooth(MainActivity.this, next);
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
                refreshUi();
            }
        });
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30));
        smLp.topMargin = dp(4);
        wpAnimBox.addView(wpSmoothBtn, smLp);
        wpCustomControlsBox.addView(wpAnimBox);

        // Collapsible Position & Size panel (Width / Height / Offset X / Offset Y + Center)
        final LinearLayout wpCropBox = new LinearLayout(this);
        wpCropBox.setOrientation(LinearLayout.VERTICAL);
        wpCropBox.setVisibility(View.GONE);
        wpCropBox.setPadding(0, dp(4), 0, dp(2));

        Button wpCropToggleBtn = makeCompactBtn(Lang.t(this, "main", "wp_crop_toggle"), 0xFF101B26, 0xFF93C5FD, 0xFF284B6E);
        wpCropToggleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                wpCropBox.setVisibility(wpCropBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        LinearLayout.LayoutParams ctLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30));
        ctLp.topMargin = dp(4);
        wpCustomControlsBox.addView(wpCropToggleBtn, ctLp);

        // Width (25..250%)
        final TextView wpWLbl = new TextView(this);
        wpWLbl.setText(Lang.tf(this, "main", "wp_scale_w_lbl", AppConfig.getWallpaperScaleW(this)));
        wpWLbl.setTextColor(0xFFCBD5E1); wpWLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpCropBox.addView(wpWLbl);
        final android.widget.SeekBar wpWSeek = new android.widget.SeekBar(this);
        wpWSeek.setMax(225); // +25 -> 25..250%
        wpWSeek.setProgress(AppConfig.getWallpaperScaleW(this) - 25);
        wpWSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean u) {
                if (!u) return;
                int v = p + 25;
                AppConfig.setWallpaperScaleW(MainActivity.this, v);
                wpWLbl.setText(Lang.tf(MainActivity.this, "main", "wp_scale_w_lbl", v));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this); }
        });
        wpCropBox.addView(wpWSeek);

        // Height (25..250%)
        final TextView wpHLbl = new TextView(this);
        wpHLbl.setText(Lang.tf(this, "main", "wp_scale_h_lbl", AppConfig.getWallpaperScaleH(this)));
        wpHLbl.setTextColor(0xFFCBD5E1); wpHLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpCropBox.addView(wpHLbl);
        final android.widget.SeekBar wpHSeek = new android.widget.SeekBar(this);
        wpHSeek.setMax(225);
        wpHSeek.setProgress(AppConfig.getWallpaperScaleH(this) - 25);
        wpHSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean u) {
                if (!u) return;
                int v = p + 25;
                AppConfig.setWallpaperScaleH(MainActivity.this, v);
                wpHLbl.setText(Lang.tf(MainActivity.this, "main", "wp_scale_h_lbl", v));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this); }
        });
        wpCropBox.addView(wpHSeek);

        // Offset X (-64..+64)
        final TextView wpXLbl = new TextView(this);
        wpXLbl.setText(Lang.tf(this, "main", "wp_off_x_lbl", AppConfig.getWallpaperOffsetX(this)));
        wpXLbl.setTextColor(0xFFCBD5E1); wpXLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpCropBox.addView(wpXLbl);
        final android.widget.SeekBar wpXSeek = new android.widget.SeekBar(this);
        wpXSeek.setMax(128);
        wpXSeek.setProgress(AppConfig.getWallpaperOffsetX(this) + 64);
        wpXSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean u) {
                if (!u) return;
                int v = p - 64;
                AppConfig.setWallpaperOffsetX(MainActivity.this, v);
                wpXLbl.setText(Lang.tf(MainActivity.this, "main", "wp_off_x_lbl", v));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this); }
        });
        wpCropBox.addView(wpXSeek);

        // Offset Y (-64..+64)
        final TextView wpYLbl = new TextView(this);
        wpYLbl.setText(Lang.tf(this, "main", "wp_off_y_lbl", AppConfig.getWallpaperOffsetY(this)));
        wpYLbl.setTextColor(0xFFCBD5E1); wpYLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        wpCropBox.addView(wpYLbl);
        final android.widget.SeekBar wpYSeek = new android.widget.SeekBar(this);
        wpYSeek.setMax(128);
        wpYSeek.setProgress(AppConfig.getWallpaperOffsetY(this) + 64);
        wpYSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean u) {
                if (!u) return;
                int v = p - 64;
                AppConfig.setWallpaperOffsetY(MainActivity.this, v);
                wpYLbl.setText(Lang.tf(MainActivity.this, "main", "wp_off_y_lbl", v));
                if (preview != null) preview.invalidate();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this); }
        });
        wpCropBox.addView(wpYSeek);

        Button wpCenterBtn = makeCompactBtn(Lang.t(this, "main", "wp_btn_center"), 0xFF14241A, 0xFF8CFFAA, 0xFF287340);
        wpCenterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppConfig.resetWallpaperTransform(MainActivity.this);
                wpWSeek.setProgress(75); wpHSeek.setProgress(75);
                wpXSeek.setProgress(64); wpYSeek.setProgress(64);
                wpWLbl.setText(Lang.tf(MainActivity.this, "main", "wp_scale_w_lbl", 100));
                wpHLbl.setText(Lang.tf(MainActivity.this, "main", "wp_scale_h_lbl", 100));
                wpXLbl.setText(Lang.tf(MainActivity.this, "main", "wp_off_x_lbl", 0));
                wpYLbl.setText(Lang.tf(MainActivity.this, "main", "wp_off_y_lbl", 0));
                if (preview != null) preview.invalidate();
                CoverPopupController.onCoverDisplayTurnedOn(MainActivity.this);
            }
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28));
        cLp.topMargin = dp(4);
        wpCropBox.addView(wpCenterBtn, cLp);
        wpCustomControlsBox.addView(wpCropBox);
        wpCard.addView(wpCustomControlsBox);

        wpStatusText = new TextView(this);
        wpStatusText.setTextColor(0xFF94A3B8);
        wpStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        wpStatusText.setPadding(dp(2), dp(4), dp(2), 0);
        wpCard.addView(wpStatusText);
        tabHome.addView(wpCard, makeCardLp());

        LinearLayout fullCard = makeCard(0xFF0A141D, 0xFF1E4D6B);
        Button fullCoverBtn = makeGridBtn(Lang.t(this, "main", "btn_open_fullscreen"), 0xFF10202C, 0xFF7DD3FC, 0xFF2B6B94);
        fullCoverBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CoverScreenActivity.class));
            }
        });
        Button extCoverBtn = makeGridBtn(Lang.t(this, "main", "btn_open_ext_display"), 0xFF0F261F, 0xFF6EE7B7, 0xFF1D6B53);
        extCoverBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean ok = CoverPopupController.launchCoverActivityOnExternalDisplay(MainActivity.this);
                Toast.makeText(MainActivity.this,
                        Lang.t(MainActivity.this, "main", ok ? "toast_launched_ext" : "toast_no_ext_display"),
                        Toast.LENGTH_SHORT).show();
            }
        });
        fullCard.addView(makeTwoColRow(fullCoverBtn, 1f, extCoverBtn, 1f), makeRowLp(dp(2)));

        TextView fullHint = new TextView(this);
        fullHint.setText(Lang.t(this, "main", "hint_open_fullscreen"));
        fullHint.setTextColor(0xFF8AB4D0);
        fullHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        fullHint.setPadding(dp(2), dp(5), dp(2), 0);
        fullCard.addView(fullHint);
        tabHome.addView(fullCard, makeCardLp());

        // Updates & Changelog bar
        updateBtn = makeGridBtn(
                en ? ("↻ UPDATES & CHANGELOG (v" + CoverUpdater.getCurrentVersion(this) + ")")
                        : ("↻ AKTUALIZACJE & CHANGELOG (v" + CoverUpdater.getCurrentVersion(this) + ")"),
                0xFF0E2217, 0xFF8CFFAA, 0xFF287340);
        updateBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateBtn.setText(AppConfig.tr(MainActivity.this, "SPRAWDZAM GITHUB...", "CHECKING GITHUB..."));
                CoverUpdater.checkForUpdate(MainActivity.this, true, new CoverUpdater.Callback() {
                    @Override
                    public void onResult(CoverUpdater.ReleaseInfo info) {
                        refreshUpdateButton(info);
                        showUpdateDialog(info);
                    }
                });
            }
        });
        LinearLayout.LayoutParams updLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
        updLp.bottomMargin = dp(8);
        tabHome.addView(updateBtn, updLp);

        // Permissions 3-Pill Bar (tappable!)
        LinearLayout permCard = makeCard(0xFF09110D, 0xFF1A3A26);
        permCard.addView(makeSectionHeader(en ? "PERMISSIONS (TAP TO FIX)" : "UPRAWNIENIA (KLIKNIJ)", 0xFF6FA884));

        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        permOvrBtn = makeCompactBtn("OVR", 0xFF12281B, 0xFF86EFAC, 0xFF22663B);
        permOvrBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    boolean isEn = AppConfig.isEn(MainActivity.this);
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(isEn ? "Overlay Permission (Android Go Tip)" : "Uprawnienie Nakładki (Android Go)")
                            .setMessage(isEn
                                    ? "Tap 'Open Settings' to enable Display over other apps.\n\nOn Android Go flip phones (Cat S22, Vortex V3, TCL) where Settings disables this toggle, grant it once via PC ADB:\n\nadb shell appops set com.cats22.covernotifier SYSTEM_ALERT_WINDOW allow"
                                    : "Kliknij 'Otwórz ustawienia', aby włączyć Wyświetlanie nad innymi aplikacjami.\n\nNa telefonach Android Go (Cat S22, Vortex V3, TCL), gdzie system blokuje ten przełącznik, nadaj go raz przez ADB:\n\nadb shell appops set com.cats22.covernotifier SYSTEM_ALERT_WINDOW allow")
                            .setPositiveButton(isEn ? "Open Settings" : "Otwórz ustawienia", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int w) {
                                    try {
                                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:" + getPackageName())));
                                    } catch (Exception ignored) {}
                                }
                            })
                            .setNegativeButton(isEn ? "Close" : "Zamknij", null)
                            .show();
                } else {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                }
            }
        });
        permNotifBtn = makeCompactBtn("NOTIF", 0xFF12281B, 0xFF86EFAC, 0xFF22663B);
        permNotifBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (Exception ignored) {}
            }
        });
        permKeysBtn = makeCompactBtn("KEYS", 0xFF12281B, 0xFF86EFAC, 0xFF22663B);
        permKeysBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Exception ignored) {}
            }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(30), 1f);
        p1.rightMargin = dp(5);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(30), 1f);
        p2.rightMargin = dp(5);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, dp(30), 1f);
        permRow.addView(permOvrBtn, p1);
        permRow.addView(permNotifBtn, p2);
        permRow.addView(permKeysBtn, p3);
        permCard.addView(permRow);

        statusText = new TextView(this);
        statusText.setTextColor(0xFF6B9479);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        statusText.setPadding(dp(2), dp(6), dp(2), 0);
        permCard.addView(statusText);
        tabHome.addView(permCard, makeCardLp());

        // About & GitHub Card
        LinearLayout aboutCard = makeCard(0xFF0A0F14, 0xFF263847);
        aboutCard.addView(makeSectionHeader(Lang.t(this, "main", "about_header")
                + " · v" + CoverUpdater.getCurrentVersion(this), 0xFF94A3B8));

        TextView aboutBody = new TextView(this);
        aboutBody.setText(Lang.t(this, "main", "about_body"));
        aboutBody.setTextColor(0xFFCBD5E1);
        aboutBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        aboutBody.setPadding(dp(2), 0, dp(2), dp(6));
        aboutCard.addView(aboutBody);

        Button ghBtn = makeCompactBtn(Lang.t(this, "main", "about_btn_github"), 0xFF14202B, 0xFF7DD3FC, 0xFF2B5B78);
        ghBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/CrisiakS/cat-s22-front-screen-menu")));
                } catch (Exception ignored) {}
            }
        });
        Button issueBtn = makeCompactBtn(Lang.t(this, "main", "about_btn_issue"), 0xFF24161A, 0xFFFCA5A5, 0xFF6B2D38);
        issueBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/CrisiakS/cat-s22-front-screen-menu/issues/new/choose")));
                } catch (Exception ignored) {}
            }
        });
        aboutCard.addView(makeTwoColRow(ghBtn, 1.15f, issueBtn, 1f), makeRowLp(0));
        tabHome.addView(aboutCard, makeCardLp());

        // ============================================================
        // TAB 1: DEVICE (Phone Picker Card + Screen & Keys Grid + Tip + Logs)
        // ============================================================
        LinearLayout tabDevice = new LinearLayout(this);
        tabDevice.setOrientation(LinearLayout.VERTICAL);

        // Visual Active Phone Hero Card (tappable -> opens visual 22-phone picker!)
        LinearLayout phoneCard = makeCard(0xFF0A1620, 0xFF0284C7);
        phoneCard.setOrientation(LinearLayout.HORIZONTAL);
        phoneCard.setGravity(Gravity.CENTER_VERTICAL);
        phoneCard.setFocusable(true);
        phoneCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDeviceProfileDialog();
            }
        });

        DeviceProfiles.Profile initProf = DeviceProfiles.getActiveProfile(this);
        deviceIconView = makeDevicePhotoView(initProf.id, initProf.formFactor);
        LinearLayout.LayoutParams dIconLp = new LinearLayout.LayoutParams(dp(54), dp(54));
        dIconLp.rightMargin = dp(10);
        phoneCard.addView(deviceIconView, dIconLp);

        LinearLayout dInfoCol = new LinearLayout(this);
        dInfoCol.setOrientation(LinearLayout.VERTICAL);

        TextView dLbl = new TextView(this);
        dLbl.setText(en ? "ACTIVE FLIP PHONE · TAP TO CHANGE ›" : "AKTYWNY TELEFON · KLIKNIJ ABY ZMIENIĆ ›");
        dLbl.setTextColor(0xFF38BDF8);
        dLbl.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        dLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        dInfoCol.addView(dLbl);

        deviceTitleText = new TextView(this);
        deviceTitleText.setTextColor(Color.WHITE);
        deviceTitleText.setTypeface(Typeface.DEFAULT_BOLD);
        deviceTitleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        dInfoCol.addView(deviceTitleText);

        deviceMetaText = new TextView(this);
        deviceMetaText.setTextColor(0xFF93C5FD);
        deviceMetaText.setTypeface(Typeface.MONOSPACE);
        deviceMetaText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        dInfoCol.addView(deviceMetaText);

        phoneCard.addView(dInfoCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tabDevice.addView(phoneCard, makeCardLp());

        // 2-Column Hardware Settings Row: Screen/Resolution + Button Mapping
        displayCfgBtn = makeGridBtn("", 0xFF0D1D28, 0xFFBAE6FD, 0xFF0369A1);
        displayCfgBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDisplayConfigDialog();
            }
        });

        keyMapBtn = makeGridBtn("", 0xFF1F1B0D, 0xFFFDE047, 0xFF854D0E);
        keyMapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showButtonMappingDialog();
            }
        });
        tabDevice.addView(makeTwoColRow(displayCfgBtn, 1f, keyMapBtn, 1f), makeRowLp(dp(8)));

        // Device Setup Tip Card
        LinearLayout tipCard = makeCard(0xFF0A1218, 0xFF1E3A52);
        deviceTipText = new TextView(this);
        deviceTipText.setTextColor(0xFFBAE6FD);
        deviceTipText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tipCard.addView(deviceTipText);
        tabDevice.addView(tipCard, makeCardLp());

        // KeyMapper Display-Only Mode Card
        LinearLayout kmCard = makeCard(0xFF0E1210, 0xFF33413B);
        CheckBox displayOnlyCb = new CheckBox(this);
        displayOnlyCb.setText(en
                ? "Display-only mode (disable side buttons/menus for KeyMapper)"
                : "Tryb samego ekranu (wyłącz przyciski/menu pod KeyMapper)");
        displayOnlyCb.setTextColor(0xFFFACC15);
        displayOnlyCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        displayOnlyCb.setChecked(AppConfig.isDisplayOnlyMode(this));
        displayOnlyCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setDisplayOnlyMode(MainActivity.this, isChecked);
                refreshUi();
            }
        });
        kmCard.addView(displayOnlyCb);
        tabDevice.addView(kmCard, makeCardLp());

        // Diagnostics & Log Export Button
        Button exportLogsBtn = makeGridBtn(
                en ? "📄 EXPORT DIAGNOSTIC LOGS (.TXT)" : "📄 EKSPORTUJ LOGI BŁĘDÓW (.TXT)",
                0xFF1C1214, 0xFFFCA5A5, 0xFF7F1D1D);
        exportLogsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportDiagnosticLogs();
            }
        });
        tabDevice.addView(exportLogsBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)));

        // ============================================================
        // TAB 2: GPS (Maps Status + 3x2 Action Grid + Snap Option)
        // ============================================================
        LinearLayout tabGps = new LinearLayout(this);
        tabGps.setOrientation(LinearLayout.VERTICAL);

        LinearLayout mapsCard = makeCard(0xFF0A140E, 0xFF19522C);
        mapsCard.addView(makeSectionHeader(en ? "OFFLINE MAPS INSTALLED" : "ZAINSTALOWANE MAPY OFFLINE", 0xFF33FF66));
        mapsListBox = new LinearLayout(this);
        mapsListBox.setOrientation(LinearLayout.VERTICAL);
        mapsCard.addView(mapsListBox);

        mapStatusText = new TextView(this);
        mapStatusText.setTextColor(0xFF86EFAC);
        mapStatusText.setTypeface(Typeface.MONOSPACE);
        mapStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        mapStatusText.setPadding(0, dp(4), 0, 0);
        mapStatusText.setText(en ? "100% offline · Zero API keys" : "100% offline · Zero kluczy API");
        mapsCard.addView(mapStatusText);
        tabGps.addView(mapsCard, makeCardLp());

        // Row 1: Browse Map | Set Target
        Button browseMapBtn = makeGridBtn(en ? "⊕ BROWSE MAP" : "⊕ PRZEGLĄDAJ MAPĘ", 0xFF0A2E18, 0xFF33FF66, 0xFF33FF66);
        browseMapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CoverMapBrowserActivity.class));
            }
        });
        Button setTargetBtn = makeGridBtn(en ? "◆ SET TARGET" : "◆ USTAW CEL", 0xFF291214, 0xFFFCA5A5, 0xFF991B1B);
        setTargetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSetTargetDialog();
            }
        });
        tabGps.addView(makeTwoColRow(browseMapBtn, 1f, setTargetBtn, 1f), makeRowLp(dp(6)));

        // Row 2: Download City | Download My Area
        dlCityBtn = makeGridBtn(en ? "⬇ CITY / REGION" : "⬇ MIASTO / REGION", 0xFF132D1B, 0xFF8CFFAA, 0xFF288044);
        dlCityBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!downloadingMap) showCityDownloadDialog();
            }
        });
        dlPosBtn = makeGridBtn(en ? "◎ MY AREA 3.5km" : "◎ OKOLICA 3.5km", 0xFF161D18, 0xFFD1FAE5, 0xFF28593A);
        dlPosBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!downloadingMap) downloadAroundCurrentGps();
            }
        });
        tabGps.addView(makeTwoColRow(dlCityBtn, 1f, dlPosBtn, 1f), makeRowLp(dp(6)));

        // Row 3: Weather | Alarms
        Button weatherLocBtn = makeGridBtn(en ? "☀ WEATHER" : "☀ POGODA", 0xFF0E2228, 0xFF7DD3FC, 0xFF0369A1);
        weatherLocBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showWeatherLocationDialog();
            }
        });
        Button alarmBtn = makeGridBtn(en ? "⏰ ALARMS" : "⏰ BUDZIKI", 0xFF28200A, 0xFFFDE047, 0xFF854D0E);
        alarmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAlarmTimeDialog();
            }
        });
        tabGps.addView(makeTwoColRow(weatherLocBtn, 1f, alarmBtn, 1f), makeRowLp(dp(8)));

        // Snap to Roads Card
        LinearLayout snapCard = makeCard(0xFF0A140E, 0xFF19522C);
        CheckBox snapCb = new CheckBox(this);
        snapCb.setText(en ? "Snap GPS dot to roads & footpaths" : "Snap do dróg i ścieżek (przyciąga GPS)");
        snapCb.setTextColor(0xFFA7F3D0);
        snapCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        snapCb.setChecked(CoverGpsEngine.snapToRoadEnabled);
        snapCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                CoverGpsEngine.setSnapToRoad(MainActivity.this, isChecked);
                refreshUi();
            }
        });
        snapCard.addView(snapCb);

        CheckBox autoMapCb = new CheckBox(this);
        autoMapCb.setText(en
                ? "Auto-update offline maps (>30 days; off = manual only)"
                : "Auto-aktualizacja map offline (>30 dni; wył = ręcznie)");
        autoMapCb.setTextColor(0xFF93C5FD);
        autoMapCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        autoMapCb.setChecked(AppConfig.isAutoUpdateMaps(this));
        autoMapCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setAutoUpdateMaps(MainActivity.this, isChecked);
            }
        });
        snapCard.addView(autoMapCb);
        tabGps.addView(snapCard, makeCardLp());

        // ============================================================
        // TAB 3: APPS (Haptic & Battery Options + 2-Col Watched Apps Grid)
        // ============================================================
        LinearLayout tabApps = new LinearLayout(this);
        tabApps.setOrientation(LinearLayout.VERTICAL);

        LinearLayout behCard = makeCard(0xFF0B120E, 0xFF21422E);
        behCard.addView(makeSectionHeader(en ? "BEHAVIOR & BATTERY" : "ZACHOWANIE I BATERIA", 0xFF86EFAC));

        CheckBox soundCb = new CheckBox(this);
        soundCb.setText(en ? "Short haptic feedback on dismiss & menu" : "Krótka wibracja przy odhaczeniu i w menu");
        soundCb.setTextColor(Color.WHITE);
        soundCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        soundCb.setChecked(AppConfig.isSoundEnabled(this));
        soundCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setSoundEnabled(MainActivity.this, isChecked);
                if (isChecked) RetroSound.hapticDismiss(MainActivity.this);
            }
        });
        behCard.addView(soundCb);

        CheckBox manualCb = new CheckBox(this);
        manualCb.setText(en ? "Max battery (manual wake only)" : "Max bateria (nie budź sam przy powiadomieniach)");
        manualCb.setTextColor(0xFFD1D5DB);
        manualCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        manualCb.setChecked(AppConfig.isManualOnlyMode(this));
        manualCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setManualOnlyMode(MainActivity.this, isChecked);
            }
        });
        behCard.addView(manualCb);
        tabApps.addView(behCard, makeCardLp());

        // Watched Apps Card (2-column grid!)
        LinearLayout appsCard = makeCard(0xFF0C1012, 0xFF26333B);
        appsCard.addView(makeSectionHeader(en ? "NOTIFICATION APPS" : "POWIADOMIENIA Z APLIKACJI", 0xFF9CA3AF));

        CheckBox allCb = new CheckBox(this);
        allCb.setText(en ? "All apps (recommended)" : "Wszystkie aplikacje (zalecane)");
        allCb.setTextColor(0xFF86EFAC);
        allCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        allCb.setChecked(AppConfig.isAllApps(this));
        allCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setAllApps(MainActivity.this, isChecked);
            }
        });
        appsCard.addView(allCb);

        // 2-column grid for individual apps
        for (int i = 0; i < AppConfig.WATCHED_APPS.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 2; c++) {
                int idx = i + c;
                if (idx < AppConfig.WATCHED_APPS.length) {
                    final AppConfig.AppEntry entry = AppConfig.WATCHED_APPS[idx];
                    CheckBox cb = new CheckBox(this);
                    cb.setText(entry.label);
                    cb.setTextColor(Color.WHITE);
                    cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    cb.setSingleLine(true);
                    cb.setChecked(AppConfig.isAppEnabled(this, entry));
                    cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                        @Override
                        public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                            AppConfig.setAppEnabled(MainActivity.this, entry, isChecked);
                        }
                    });
                    row.addView(cb, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
            appsCard.addView(row);
        }
        tabApps.addView(appsCard, makeCardLp());

        // Assemble 4 tab panels
        tabPanels[0] = tabHome;
        tabPanels[1] = tabDevice;
        tabPanels[2] = tabGps;
        tabPanels[3] = tabApps;
        for (int i = 0; i < 4; i++) {
            container.addView(tabPanels[i], new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        contentScroll.addView(container);
        shell.addView(contentScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(shell);
        selectTab(activeTab);

        // Safe to refresh weather & check for GitHub updates only AFTER all UI widgets are constructed!
        CoverWeather.refreshIfNeeded(this, false, new CoverWeather.Callback() {
            @Override public void onUpdated(boolean ok) {
                runOnUiThread(new Runnable() {
                    @Override public void run() { refreshUi(); }
                });
            }
        });
        final boolean openUpd = getIntent() != null && getIntent().getBooleanExtra("open_update_dialog", false);
        CoverUpdater.checkForUpdate(this, openUpd, new CoverUpdater.Callback() {
            @Override public void onResult(CoverUpdater.ReleaseInfo info) {
                refreshUpdateButton(info);
                if (openUpd && info != null) showUpdateDialog(info);
            }
        });
        OfflineMapDownloader.maybeAutoRefreshStaleMaps(this);
    }

    private void selectTab(int idx) {
        if (idx < 0 || idx >= 4) idx = 0;
        activeTab = idx;
        if (stickyPreviewBar != null) {
            stickyPreviewBar.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        }
        for (int i = 0; i < 4; i++) {
            boolean sel = (i == idx);
            if (tabPanels[i] != null) {
                tabPanels[i].setVisibility(sel ? View.VISIBLE : View.GONE);
            }
            if (tabButtons[i] != null) {
                tabButtons[i].setTextColor(sel ? 0xFF33FF66 : 0xFF6B8A75);
                GradientDrawable gd = new GradientDrawable();
                gd.setColor(sel ? 0xFF102A1A : 0xFF070F0A);
                if (sel) gd.setStroke(dp(1), 0xFF287340);
                tabButtons[i].setBackground(gd);
            }
        }
        if (contentScroll != null) contentScroll.scrollTo(0, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
        handler.removeCallbacks(wpPreviewTicker);
        if ((previewMode == 0 || previewMode == 1) && CoverWallpaper.isAnimated(this)) {
            handler.postDelayed(wpPreviewTicker, CoverWallpaper.getTickIntervalMs(this));
        }
        OfflineVectorMap.ensureLoadedAsync(this, new Runnable() {
            @Override
            public void run() {
                runOnUiThread(new Runnable() {
                    @Override public void run() { refreshUi(); }
                });
            }
        });
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(wpPreviewTicker);
        super.onPause();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            if (wpStatusText != null) wpStatusText.setText(Lang.t(this, "main", "wp_importing"));
            Toast.makeText(this, Lang.t(this, "main", "wp_importing"), Toast.LENGTH_SHORT).show();
            CoverWallpaper.importFromUriAsync(this, uri, new CoverWallpaper.ImportCallback() {
                @Override
                public void onDone(final boolean ok, final String summary) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(MainActivity.this, summary, Toast.LENGTH_SHORT).show();
                            if (ok) previewMode = 1;
                            refreshUi();
                        }
                    });
                }
            });
        }
    }

    private void showCityDownloadDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));

        final EditText input = new EditText(this);
        input.setHint(Lang.t(this, "main", "city_hint"));
        input.setSingleLine(true);
        box.addView(input);

        final String[] radiiLabels = new String[]{
                Lang.t(this, "main", "city_r1"),
                Lang.t(this, "main", "city_r2"),
                Lang.t(this, "main", "city_r3"),
                Lang.t(this, "main", "city_r4")
        };
        final double[] radiiKm = new double[]{3.5, 7.0, 14.0, 22.0};
        final int[] chosen = new int[]{0};

        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "main", "city_title"))
                .setView(box)
                .setSingleChoiceItems(radiiLabels, 0, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { chosen[0] = which; }
                })
                .setPositiveButton(Lang.t(this, "main", "city_btn_dl"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String q = input.getText().toString().trim();
                        if (q.isEmpty()) {
                            Toast.makeText(MainActivity.this, Lang.t(MainActivity.this, "main", "city_empty"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        startDownloadUi(Lang.tf(MainActivity.this, "main", "city_searching", q));
                        OfflineMapDownloader.downloadByCityName(MainActivity.this, q, radiiKm[chosen[0]], mapDlCallback);
                    }
                })
                .setNegativeButton(Lang.t(this, "main", "city_btn_cancel"), null)
                .show();
    }

    private void showAlarmTimeDialog() {
        CoverAlarm.syncFromSystem(this);
        String msg = CoverAlarm.enabled
                ? Lang.tf(this, "alarm", "dialog_next", CoverAlarm.getTimeString(), CoverAlarm.nextDayTag)
                : Lang.t(this, "alarm", "dialog_none");
        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "alarm", "dialog_title"))
                .setMessage(msg)
                .setPositiveButton(Lang.t(this, "alarm", "dialog_add"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        int initH = CoverAlarm.enabled ? CoverAlarm.nextHour : 7;
                        int initM = CoverAlarm.enabled ? CoverAlarm.nextMinute : 0;
                        new android.app.TimePickerDialog(MainActivity.this,
                                new android.app.TimePickerDialog.OnTimeSetListener() {
                                    @Override
                                    public void onTimeSet(android.widget.TimePicker view, int h, int m) {
                                        CoverAlarm.addSystemAlarm(MainActivity.this, h, m);
                                        mapStatusText.setText(Lang.tf(MainActivity.this, "alarm", "dialog_added",
                                                String.format(Locale.US, "%02d:%02d", h, m)));
                                        handler.postDelayed(new Runnable() {
                                            @Override public void run() {
                                                CoverAlarm.syncFromSystem(MainActivity.this);
                                                refreshUi();
                                            }
                                        }, 700L);
                                    }
                                }, initH, initM, true).show();
                    }
                })
                .setNeutralButton(Lang.t(this, "alarm", "dialog_open"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        CoverAlarm.openStockClockAlarms(MainActivity.this);
                    }
                })
                .setNegativeButton(Lang.t(this, "alarm", "dialog_close"), null)
                .show();
    }

    private void showWeatherLocationDialog() {
        final EditText input = new EditText(this);
        input.setHint(Lang.t(this, "weather", "dialog_hint"));
        input.setSingleLine(true);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String cur = CoverWeather.hasData
                ? Lang.tf(this, "weather", "dialog_now", CoverWeather.tempC, CoverWeather.getConditionLabel(this), CoverWeather.locationName)
                : Lang.t(this, "weather", "dialog_no_data");

        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "weather", "dialog_title"))
                .setMessage(cur)
                .setView(box)
                .setPositiveButton(Lang.t(this, "weather", "dialog_btn_set"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        final String q = input.getText().toString().trim();
                        if (q.isEmpty()) {
                            CoverWeather.useAutoLocation(MainActivity.this);
                            mapStatusText.setText(Lang.t(MainActivity.this, "weather", "dialog_fetching_auto"));
                            CoverWeather.refreshIfNeeded(MainActivity.this, true, new CoverWeather.Callback() {
                                @Override public void onUpdated(final boolean ok) {
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            mapStatusText.setText(ok
                                                    ? Lang.tf(MainActivity.this, "weather", "dialog_ok",
                                                            CoverWeather.tempC, CoverWeather.getConditionLabel(MainActivity.this))
                                                    : Lang.tf(MainActivity.this, "weather", "dialog_err", CoverWeather.lastError));
                                            refreshUi();
                                        }
                                    });
                                }
                            });
                        } else {
                            mapStatusText.setText(Lang.tf(MainActivity.this, "weather", "dialog_fetching_city", q));
                            OfflineMapDownloader.geocodeTarget(MainActivity.this, q, new OfflineMapDownloader.TargetCallback() {
                                @Override
                                public void onResult(boolean ok, double tLat, double tLon, final String msg) {
                                    if (!ok) {
                                        runOnUiThread(new Runnable() {
                                            @Override public void run() { mapStatusText.setText(msg); }
                                        });
                                        return;
                                    }
                                    CoverWeather.setCustomCity(MainActivity.this, q, tLat, tLon);
                                    CoverWeather.refreshIfNeeded(MainActivity.this, true, new CoverWeather.Callback() {
                                        @Override public void onUpdated(final boolean wOk) {
                                            runOnUiThread(new Runnable() {
                                                @Override public void run() {
                                                    mapStatusText.setText(wOk
                                                            ? Lang.tf(MainActivity.this, "weather", "dialog_ok_city",
                                                                    CoverWeather.locationName, CoverWeather.tempC,
                                                                    CoverWeather.getConditionLabel(MainActivity.this))
                                                            : Lang.tf(MainActivity.this, "weather", "dialog_err", CoverWeather.lastError));
                                                    refreshUi();
                                                }
                                            });
                                        }
                                    });
                                }
                            });
                        }
                    }
                })
                .setNeutralButton("Auto GPS", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CoverWeather.useAutoLocation(MainActivity.this);
                        CoverWeather.refreshIfNeeded(MainActivity.this, true, new CoverWeather.Callback() {
                            @Override public void onUpdated(boolean ok) {
                                runOnUiThread(new Runnable() {
                                    @Override public void run() { refreshUi(); }
                                });
                            }
                        });
                    }
                })
                .setNegativeButton(Lang.t(this, "weather", "dialog_btn_cancel"), null)
                .show();
    }

    private void showSetTargetDialog() {
        final EditText input = new EditText(this);
        input.setHint(Lang.t(this, "main", "target_hint"));
        input.setSingleLine(true);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle(Lang.t(this, "main", "target_title"))
                .setView(box)
                .setPositiveButton(Lang.t(this, "main", "target_btn_set"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        final String q = input.getText().toString().trim();
                        if (q.isEmpty()) return;
                        mapStatusText.setText(Lang.tf(MainActivity.this, "main", "target_searching", q));
                        OfflineMapDownloader.geocodeTarget(MainActivity.this, q, new OfflineMapDownloader.TargetCallback() {
                            @Override
                            public void onResult(final boolean ok, final double tLat, final double tLon, final String msg) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (ok) {
                                            CoverGpsEngine.setWaypoint(MainActivity.this, tLat, tLon, q);
                                            mapStatusText.setText(Lang.tf(MainActivity.this, "main", "target_set_ok", q));
                                            previewMode = 3;
                                            refreshUi();
                                        } else {
                                            mapStatusText.setText(msg);
                                        }
                                    }
                                });
                            }
                        });
                    }
                })
                .setNeutralButton(Lang.t(this, "main", "target_btn_clear"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CoverGpsEngine.clearWaypoint(MainActivity.this);
                        mapStatusText.setText(Lang.t(MainActivity.this, "main", "target_cleared"));
                        refreshUi();
                    }
                })
                .setNegativeButton(Lang.t(this, "main", "city_btn_cancel"), null)
                .show();
    }

    private void downloadAroundCurrentGps() {
        final LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) {
            mapStatusText.setText(Lang.t(this, "main", "gps_no_module"));
            return;
        }
        try {
            final String myArea = Lang.t(this, "main", "gps_my_area");
            Location loc = CoverGpsEngine.getBestLastKnownLocation(this);
            if (loc != null && loc.getAccuracy() <= 150f) {
                startDownloadUi(Lang.tf(this, "main", "gps_dl_walk", loc.getAccuracy()));
                OfflineMapDownloader.downloadAroundPoint(this, myArea, loc.getLatitude(), loc.getLongitude(), 3.5, mapDlCallback);
                return;
            }
            startDownloadUi(Lang.t(this, "main", "gps_fixing"));
            final boolean[] handled = new boolean[]{false};
            LocationListener oneShot = new LocationListener() {
                @Override
                public void onLocationChanged(Location fresh) {
                    if (handled[0] || fresh == null) return;
                    if (fresh.hasAccuracy() && fresh.getAccuracy() > 250f) return;
                    handled[0] = true;
                    try { lm.removeUpdates(this); } catch (Exception ignored) {}
                    OfflineMapDownloader.downloadAroundPoint(MainActivity.this, myArea,
                            fresh.getLatitude(), fresh.getLongitude(), 3.5, mapDlCallback);
                }
                @Override public void onStatusChanged(String p, int s, Bundle e) {}
                @Override public void onProviderEnabled(String p) {}
                @Override public void onProviderDisabled(String p) {}
            };
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, oneShot, Looper.getMainLooper());
            }
            try {
                lm.requestLocationUpdates("fused", 500L, 0f, oneShot, Looper.getMainLooper());
            } catch (Exception ignored) {}
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!handled[0]) {
                        handled[0] = true;
                        try { lm.removeUpdates(oneShot); } catch (Exception ignored) {}
                        Location fallback = CoverGpsEngine.getBestLastKnownLocation(MainActivity.this);
                        if (fallback != null) {
                            OfflineMapDownloader.downloadAroundPoint(MainActivity.this, myArea,
                                    fallback.getLatitude(), fallback.getLongitude(), 3.5, mapDlCallback);
                        } else {
                            finishDownloadUi(Lang.t(MainActivity.this, "main", "gps_no_fix_use_city"));
                        }
                    }
                }
            }, 10000L);
        } catch (SecurityException se) {
            mapStatusText.setText(Lang.t(this, "main", "gps_no_perm"));
        }
    }

    private void startDownloadUi(String msg) {
        downloadingMap = true;
        dlCityBtn.setEnabled(false);
        dlPosBtn.setEnabled(false);
        mapStatusText.setText(msg);
    }

    private void finishDownloadUi(String msg) {
        downloadingMap = false;
        dlCityBtn.setEnabled(true);
        dlPosBtn.setEnabled(true);
        mapStatusText.setText(msg);
        refreshMapsList();
        refreshUi();
    }

    private final OfflineMapDownloader.Callback mapDlCallback = new OfflineMapDownloader.Callback() {
        @Override
        public void onProgress(final String msg) {
            runOnUiThread(new Runnable() {
                @Override public void run() { mapStatusText.setText(msg); }
            });
        }

        @Override
        public void onFinished(final boolean ok, final String msg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    finishDownloadUi(msg);
                    if (ok) {
                        previewMode = 3; // Show the newly downloaded wireframe map immediately!
                        refreshUi();
                    }
                }
            });
        }
    };

    private void refreshMapsList() {
        mapsListBox.removeAllViews();
        List<OfflineVectorMap.MapRegion> regs = OfflineVectorMap.getUserRegions(this);
        if (regs.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText(Lang.t(this, "main", "maps_demo"));
            tv.setTextColor(0xFF9CA3AF);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            mapsListBox.addView(tv);
        } else {
            for (final OfflineVectorMap.MapRegion r : regs) {
                TextView tv = new TextView(this);
                long kb = Math.max(1L, r.fileSizeBytes / 1024L);
                tv.setText(Lang.tf(this, "main", "maps_row", r.name, r.wayCount, kb));
                tv.setTextColor(0xFF4ADE80);
                tv.setTypeface(Typeface.MONOSPACE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tv.setPadding(0, dp(3), 0, dp(3));
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (r.filePath == null) return;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(Lang.tf(MainActivity.this, "main", "maps_del_title", r.name))
                                .setPositiveButton(Lang.t(MainActivity.this, "main", "maps_del_btn"), new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        new File(r.filePath).delete();
                                        OfflineVectorMap.ensureLoadedAsync(MainActivity.this, new Runnable() {
                                            @Override
                                            public void run() {
                                                runOnUiThread(new Runnable() {
                                                    @Override
                                                    public void run() {
                                                        refreshMapsList();
                                                        refreshUi();
                                                    }
                                                });
                                            }
                                        });
                                    }
                                })
                                .setNegativeButton(Lang.t(MainActivity.this, "main", "city_btn_cancel"), null)
                                .show();
                    }
                });
                mapsListBox.addView(tv);
            }
        }
    }

    private void playPreviewDustSnap() {
        RetroSound.hapticDismiss(this);
        preview.beginDustSnap();
        final long start = android.os.SystemClock.uptimeMillis();
        final long dur = 460L;
        preview.postOnAnimation(new Runnable() {
            @Override
            public void run() {
                long el = android.os.SystemClock.uptimeMillis() - start;
                preview.updateDustSnap(Math.min(1.02f, (float) el / dur));
                if (el < dur) {
                    preview.postOnAnimation(this);
                } else {
                    preview.endDustSnap();
                    refreshUi();
                }
            }
        });
    }

    private void startDelayedTest() {
        handler.removeCallbacksAndMessages(null);
        testCountdown = 4;
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (testCountdown > 0) {
                    testBtn.setText(AppConfig.tr(MainActivity.this,
                            "ZAMKNIJ! " + testCountdown + "s...",
                            "CLOSE! " + testCountdown + "s..."));
                    testCountdown--;
                    handler.postDelayed(this, 1000L);
                } else {
                    testBtn.setText("▶ TEST (4s)");
                    NotifItem demo = new NotifItem(
                            "TEST_1", "com.whatsapp", "WhatsApp", 0xFF22C55E,
                            "Plissken", Lang.t(MainActivity.this, "main", "demo_msg"),
                            System.currentTimeMillis(),
                            CoverNotifListener.loadAppIcon(MainActivity.this, "com.whatsapp", null)
                    );
                    CoverPopupController.showIncoming(MainActivity.this, demo, true);
                    refreshUi();
                }
            }
        });
    }

    private void refreshUi() {
        if (themeBtn == null || masterBtn == null || preview == null || previewModeBtn == null) return;
        int theme = AppConfig.getTheme(this);
        boolean en = AppConfig.isEn(this);
        themeBtn.setText(AppConfig.THEME_NAMES[theme] + " ↻");

        String[] pmLabels = en
                ? new String[]{"View: Notif ↻", "View: Clock ↻", "View: Menu ↻", "View: GPS ↻"}
                : new String[]{"Widok: Powiad. ↻", "Widok: Zegar ↻", "Widok: Menu ↻", "Widok: GPS ↻"};
        previewModeBtn.setText(pmLabels[previewMode % pmLabels.length]);

        boolean on = AppConfig.isEnabled(this);
        masterBtn.setText(on ? "● ON" : "○ OFF");
        styleBtn(masterBtn, on ? 0xFF143521 : 0xFF262930, on ? 0xFF33FF66 : 0xFF9CA3AF, on ? 0xFF33FF66 : 0xFF4B5563);
        durBtn.setText((en ? "TIME " : "CZAS ") + AppConfig.getDurationSec(this) + "s");

        DeviceProfiles.Profile prof = DeviceProfiles.getActiveProfile(this);
        int cw = AppConfig.getCustomResW(this), ch = AppConfig.getCustomResH(this);
        String resStr = (cw >= 32 && ch >= 32) ? (cw + "×" + ch) : (prof.width + "×" + prof.height);
        String fitStr = AppConfig.getCoverFitMode(this) == DeviceProfiles.FIT_STRETCH ? "FILL" : "1:1";
        int rot = AppConfig.getCoverRotationDeg(this);

        if (deviceTitleText != null) {
            deviceTitleText.setText(prof.name);
        }
        if (deviceMetaText != null) {
            String tag = DeviceProfiles.isAutoDetected(this) ? "AUTO" : (AppConfig.getDeviceProfileId(this).equals("auto") ? "GENERIC" : "MANUAL");
            deviceMetaText.setText(tag + " · " + resStr + " · " + fitStr + (rot != 0 ? (" · " + rot + "°") : ""));
        }
        if (deviceIconView instanceof PhonePhotoView) {
            ((PhonePhotoView) deviceIconView).setProfile(prof.id, prof.formFactor);
        }
        if (displayCfgBtn != null) {
            displayCfgBtn.setText((en ? "⊞ SCREEN\n" : "⊞ EKRAN\n") + resStr + " · " + fitStr);
        }
        if (keyMapBtn != null) {
            boolean customKeys = AppConfig.getMappedActionCode(this) > 0 || AppConfig.getMappedActionScan(this) > 0
                    || AppConfig.getMappedUpCode(this) > 0 || AppConfig.getMappedDownCode(this) > 0;
            String modeTag = AppConfig.isTwoButtonMode(this) ? "2-BTN" : "3-BTN";
            keyMapBtn.setText(en
                    ? ("⚙ BUTTONS\n" + modeTag + (customKeys ? " · CUSTOM" : ""))
                    : ("⚙ PRZYCISKI\n" + modeTag + (customKeys ? " · WŁASNE" : "")));
        }
        if (deviceTipText != null) {
            deviceTipText.setText("💡 " + prof.getTip(this));
        }
        boolean hasWp = CoverWallpaper.hasWallpaper(this);
        boolean animWp = CoverWallpaper.isAnimated(this);
        if (wpCustomControlsBox != null) {
            wpCustomControlsBox.setVisibility(hasWp ? View.VISIBLE : View.GONE);
        }
        if (wpAnimBox != null) {
            wpAnimBox.setVisibility(animWp ? View.VISIBLE : View.GONE);
        }
        if (wpModeBtn != null) {
            boolean pp = AppConfig.isWallpaperPingPong(this);
            wpModeBtn.setText(Lang.t(this, "main", pp ? "wp_mode_pingpong" : "wp_mode_loop"));
        }
        if (wpSmoothBtn != null) {
            boolean sm = AppConfig.isWallpaperSmooth(this);
            wpSmoothBtn.setText(Lang.t(this, "main", sm ? "wp_smooth_on" : "wp_smooth_off"));
        }
        if (wpStatusText != null) {
            if (!CoverWallpaper.hasWallpaper(this)) {
                wpStatusText.setText(Lang.t(this, "main", "wp_status_default"));
            } else if (CoverWallpaper.isAnimated(this)) {
                wpStatusText.setText(Lang.tf(this, "main", "wp_status_anim",
                        CoverWallpaper.getFrameCount(this),
                        AppConfig.isWallpaperPingPong(this) ? "PING-PONG" : "LOOP"));
            } else {
                wpStatusText.setText(Lang.t(this, "main", "wp_status_static"));
            }
        }
        handler.removeCallbacks(wpPreviewTicker);
        if ((previewMode == 0 || previewMode == 1) && CoverWallpaper.isAnimated(this)) {
            handler.postDelayed(wpPreviewTicker, CoverWallpaper.getTickIntervalMs(this));
        }

        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        int bat = bm != null ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) : 80;
        preview.setRingerLabel(CoverModules.getRingerLabel(this));

        if (previewMode == 0) {
            if (!demoIconLoaded) {
                demoIconLoaded = true;
                cachedDemoIcon = CoverNotifListener.loadAppIcon(this, "com.whatsapp", null);
            }
            preview.setNotification(theme, "WhatsApp", 0xFF22C55E,
                    cachedDemoIcon,
                    "Plissken", Lang.t(this, "main", "demo_msg"), 0, 4, bat);
        } else if (previewMode == 1) {
            preview.setEmptyState(theme, bat);
        } else if (previewMode == 2) {
            preview.setMenuState(theme, 2, 3, bat);
        } else {
            List<OfflineVectorMap.MapRegion> uRegs = OfflineVectorMap.getUserRegions(this);
            if (!CoverGpsEngine.hasFix && !uRegs.isEmpty()) {
                CoverGpsEngine.lat = uRegs.get(0).centerLat();
                CoverGpsEngine.lon = uRegs.get(0).centerLon();
            }
            preview.setGpsState(theme, bat);
        }

        refreshMapsList();

        boolean ovrOk = Settings.canDrawOverlays(this);
        boolean notifOk = CoverNotifListener.isConnected;
        boolean keysOk = CoverKeyAccessibilityService.isConnected;
        updatePermPill(permOvrBtn, "OVR", ovrOk);
        updatePermPill(permNotifBtn, "NOTIF", notifOk);
        updatePermPill(permKeysBtn, "KEYS", keysOk);

        if (statusText != null) {
            statusText.setText((en ? "STATUS: " : "STAN: ") + CoverPopupController.lastStatus);
        }
    }

    private void updatePermPill(Button b, String label, boolean ok) {
        if (b == null) return;
        b.setText(label + (ok ? ": OK" : ": OFF"));
        if (ok) {
            styleBtn(b, 0xFF102A1A, 0xFF86EFAC, 0xFF287340);
        } else {
            styleBtn(b, 0xFF2A1414, 0xFFFCA5A5, 0xFF991B1B);
        }
    }

    private Button makeCompactBtn(String text, int bg, int fg, int border) {
        Button b = new Button(this);
        b.setText(text);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setFocusable(true);
        styleBtn(b, bg, fg, border);
        return b;
    }

    private Button makeGridBtn(String text, int bg, int fg, int border) {
        Button b = new Button(this);
        b.setText(text);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        b.setAllCaps(false);
        b.setPadding(dp(6), dp(2), dp(6), dp(2));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setFocusable(true);
        styleBtn(b, bg, fg, border);
        return b;
    }

    private LinearLayout makeTwoColRow(View left, float wLeft, View right, float wRight) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(0, dp(40), wLeft);
        lpL.rightMargin = dp(6);
        LinearLayout.LayoutParams lpR = new LinearLayout.LayoutParams(0, dp(40), wRight);
        row.addView(left, lpL);
        row.addView(right, lpR);
        return row;
    }

    private LinearLayout.LayoutParams makeRowLp(int bottomMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMarginPx;
        return lp;
    }

    private static final java.util.Map<String, android.graphics.Bitmap> phonePhotoCache = new java.util.HashMap<String, android.graphics.Bitmap>();

    private static android.graphics.Bitmap loadPhonePhoto(android.content.Context ctx, String profileId) {
        if (ctx == null || profileId == null || profileId.isEmpty()) return null;
        if (phonePhotoCache.containsKey(profileId)) return phonePhotoCache.get(profileId);
        android.graphics.Bitmap bmp = null;
        java.io.InputStream is = null;
        try {
            is = ctx.getAssets().open("phone_" + profileId + ".jpg");
            bmp = android.graphics.BitmapFactory.decodeStream(is);
        } catch (Exception ignored) {
        } finally {
            if (is != null) try { is.close(); } catch (Exception ignored) {}
        }
        phonePhotoCache.put(profileId, bmp);
        return bmp;
    }

    private View makeDevicePhotoView(String profileId, int formFactor) {
        return new PhonePhotoView(this, profileId, formFactor);
    }

    private static class PhonePhotoView extends View {
        private String profileId;
        private int formFactor;
        private android.graphics.Bitmap photo;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        private final android.graphics.Path clipPath = new android.graphics.Path();
        private final android.graphics.RectF dstRect = new android.graphics.RectF();

        PhonePhotoView(android.content.Context ctx, String profileId, int formFactor) {
            super(ctx);
            setProfile(profileId, formFactor);
        }

        void setProfile(String id, int ff) {
            this.profileId = id;
            this.formFactor = ff;
            this.photo = loadPhonePhoto(getContext(), id);
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight();
            float r = Math.min(w, h) * 0.14f;
            if (photo != null && !photo.isRecycled()) {
                dstRect.set(1.5f, 1.5f, w - 1.5f, h - 1.5f);
                clipPath.reset();
                clipPath.addRoundRect(dstRect, r, r, android.graphics.Path.Direction.CW);
                c.save();
                c.clipPath(clipPath);
                c.drawBitmap(photo, null, dstRect, paint);
                c.restore();

                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.5f, w * 0.03f));
                paint.setColor(0xFF38BDF8);
                c.drawRoundRect(dstRect, r, r, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                return;
            }
            // Fallback vector silhouette for Generic / Custom profile
            float pad = w * 0.1f;
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(0xFF1E293B);
            c.drawRoundRect(pad, pad * 0.6f, w - pad, h - pad * 0.6f, r, r, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, w * 0.04f));
            paint.setColor(0xFF38BDF8);
            c.drawRoundRect(pad, pad * 0.6f, w - pad, h - pad * 0.6f, r, r, paint);

            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(0xFF33FF66);
            float cx = w * 0.5f;
            float s = w * 0.42f;
            c.drawRect(cx - s / 2f, h * 0.36f, cx + s / 2f, h * 0.36f + s, paint);
        }
    }

    private Button makeButton(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setAllCaps(false);
        b.setFocusable(true);
        styleBtn(b, bg, fg, 0xFF3A3E47);
        return b;
    }

    private void styleBtn(Button b, int bg, int fg, int border) {
        b.setTextColor(fg);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(5));
        gd.setStroke(dp(1), border);
        b.setBackground(gd);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout makeCard(int bgColor, int strokeColor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgColor);
        gd.setCornerRadius(dp(7));
        gd.setStroke(dp(1), strokeColor);
        box.setBackground(gd);
        return box;
    }

    private LinearLayout.LayoutParams makeCardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        return lp;
    }

    private TextView makeSectionHeader(String text, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setPadding(0, 0, 0, dp(6));
        return tv;
    }

    private void refreshUpdateButton(CoverUpdater.ReleaseInfo info) {
        if (updateBtn == null) return;
        String cur = CoverUpdater.getCurrentVersion(this);
        if (info != null && info.error == null && info.updateAvailable) {
            updateBtn.setText(AppConfig.tr(this,
                    "★ NOWA WERSJA: " + info.tag + " (KLIKNIJ!)",
                    "★ UPDATE AVAILABLE: " + info.tag + " (TAP!)"));
            styleBtn(updateBtn, 0xFF143D22, 0xFFFACC15, 0xFF33FF66);
        } else {
            updateBtn.setText(AppConfig.tr(this,
                    "↻ AKTUALIZACJE & CHANGELOG (v" + cur + ")",
                    "↻ UPDATES & CHANGELOG (v" + cur + ")"));
            styleBtn(updateBtn, 0xFF10241A, 0xFF8CFFAA, 0xFF287340);
        }
    }

    private void showUpdateDialog(final CoverUpdater.ReleaseInfo info) {
        boolean en = AppConfig.isEn(this);
        String cur = CoverUpdater.getCurrentVersion(this);
        AlertDialog.Builder b = new AlertDialog.Builder(this);

        if (info == null || info.error != null) {
            b.setTitle(en ? "Update Check" : "Sprawdzanie aktualizacji");
            b.setMessage(en
                    ? ("Could not reach GitHub (" + (info != null ? info.error : "offline") + ").\nInstalled: v" + cur)
                    : ("Nie udało się połączyć z GitHub (" + (info != null ? info.error : "offline") + ").\nZainstalowana: v" + cur));
            b.setPositiveButton("OK", null);
            b.show();
            return;
        }

        b.setTitle(info.updateAvailable
                ? (en ? ("★ New Update: " + info.tag) : ("★ Nowa wersja: " + info.tag))
                : (en ? ("Up to Date (v" + cur + ")") : ("Masz najnowszą wersję (v" + cur + ")")));

        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setPadding(dp(16), dp(12), dp(16), dp(12));
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        String body = (info.changelog != null && !info.changelog.isEmpty())
                ? info.changelog
                : (en ? "No changelog provided for this release." : "Brak opisu zmian dla tej wersji.");
        String installInfo = info.updateAvailable
                ? (en
                ? "\n\n--- HOW IT INSTALLS ---\n• Downloads the official .APK from GitHub Releases.\n• Opens Android's package installer (your settings, themes & offline maps stay intact).\n• Nothing installs automatically without your confirmation.\n\nDo you agree to download & install " + info.tag + "?"
                : "\n\n--- JAK PRZEBIEGA INSTALACJA ---\n• Pobiera oficjalny plik .APK z GitHub Releases.\n• Otwiera systemowy instalator Androida (ustawienia, motywy i mapy offline zostają zachowane).\n• Nic nie instaluje się samo bez Twojej zgody.\n\nCzy zgadzasz się pobrać i zainstalować " + info.tag + "?")
                : "";
        tv.setText((en ? "Installed: v" : "Zainstalowana: v") + cur
                + "\n" + (en ? "Latest:    " : "Najnowsza: ") + info.tag
                + "\n\n--- CHANGELOG ---\n" + body + installInfo);
        sv.addView(tv);
        b.setView(sv);

        if (info.updateAvailable) {
            b.setPositiveButton(en ? "Agree & Install " + info.tag : "Zgadzam się i instaluj " + info.tag, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    CoverUpdater.downloadAndInstall(MainActivity.this, info);
                    Toast.makeText(MainActivity.this,
                            AppConfig.tr(MainActivity.this, "Pobieranie APK " + info.tag + "...", "Downloading APK " + info.tag + "..."),
                            Toast.LENGTH_LONG).show();
                }
            });
        }
        b.setNeutralButton("GitHub", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                CoverUpdater.openUrl(MainActivity.this, info.htmlUrl);
            }
        });
        b.setNegativeButton(info.updateAvailable ? (en ? "Not now" : "Nie teraz") : (en ? "Close" : "Zamknij"), null);
        b.show();
    }

    private void showDeviceProfileDialog() {
        final boolean en = AppConfig.isEn(this);
        final DeviceProfiles.Profile auto = DeviceProfiles.detectHardwareProfile();
        final String curSaved = AppConfig.getDeviceProfileId(this);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF070C0A);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(10), dp(10), dp(10), dp(10));

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(en ? "Select Flip Phone & Setup Tips" : "Wybierz telefon i wskazówki")
                .setView(sv)
                .setNegativeButton(en ? "Close" : "Zamknij", null)
                .create();

        // 0. Auto-Detect Card
        LinearLayout autoCard = makeDeviceRowCard(
                auto != null ? auto.id : "generic_flip",
                auto != null ? auto.formFactor : DeviceProfiles.FORM_RUGGED_SQ,
                (en ? "★ Auto-Detect: " : "★ Auto-wykrywanie: ") + (auto != null ? auto.name : android.os.Build.MODEL),
                auto != null ? (auto.width + "×" + auto.height + " · AUTO") : (en ? "Hardware Display 1 Auto" : "Automat z ekranu"),
                auto != null ? auto.getTip(this) : (en ? "Automatically reads Display 1 resolution." : "Automatycznie odczytuje rozmiar ekranu."),
                "auto".equals(curSaved)
        );
        autoCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppConfig.setDeviceProfileId(MainActivity.this, "auto");
                AppConfig.setCustomRes(MainActivity.this, 0, 0);
                CoverLogger.log("DEVICE", "Selected profile: auto");
                CoverPopupController.fullDismiss();
                refreshUi();
                dlg.dismiss();
            }
        });
        list.addView(autoCard);

        // All 22 flip phone visual cards with real product photos!
        for (final DeviceProfiles.Profile prof : DeviceProfiles.ALL) {
            boolean selected = prof.id.equals(curSaved);
            String meta = prof.width + "×" + prof.height + " · "
                    + (prof.fitMode == DeviceProfiles.FIT_STRETCH ? "FILL" : "1:1");
            LinearLayout card = makeDeviceRowCard(prof.id, prof.formFactor, prof.name, meta, prof.getTip(this), selected);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AppConfig.setDeviceProfileId(MainActivity.this, prof.id);
                    AppConfig.setCustomRes(MainActivity.this, 0, 0);
                    AppConfig.setCoverFitMode(MainActivity.this, prof.fitMode);
                    CoverLogger.log("DEVICE", "Selected profile: " + prof.id + " (" + prof.width + "x" + prof.height + ")");
                    CoverPopupController.fullDismiss();
                    refreshUi();
                    dlg.dismiss();
                }
            });
            list.addView(card);
        }

        sv.addView(list);
        dlg.show();
    }

    private LinearLayout makeDeviceRowCard(final String profileId, final int formFactor, String title, String meta, String tip, boolean selected) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? 0xFF102A1A : 0xFF0E1418);
        bg.setCornerRadius(dp(6));
        bg.setStroke(dp(1), selected ? 0xFF33FF66 : 0xFF213642);
        row.setBackground(bg);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(6);
        row.setLayoutParams(rlp);

        View phonePhoto = makeDevicePhotoView(profileId, formFactor);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(58), dp(58));
        iconLp.rightMargin = dp(10);
        row.addView(phonePhoto, iconLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(selected ? 0xFF33FF66 : Color.WHITE);
        tTv.setTypeface(Typeface.DEFAULT_BOLD);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        textCol.addView(tTv);

        TextView mTv = new TextView(this);
        mTv.setText(meta);
        mTv.setTextColor(0xFF38BDF8);
        mTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        textCol.addView(mTv);

        TextView tipTv = new TextView(this);
        tipTv.setText(tip);
        tipTv.setTextColor(0xFF9CA3AF);
        tipTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tipTv.setPadding(0, dp(2), 0, 0);
        textCol.addView(tipTv);

        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private void exportDiagnosticLogs() {
        final boolean en = AppConfig.isEn(this);
        CoverLogger.log("EXPORT", "User triggered log export from MainActivity");
        final CoverLogger.ExportResult res = CoverLogger.exportToDownloads(this);
        if (!res.ok) {
            Toast.makeText(this, (en ? "Export failed: " : "Błąd eksportu: ") + res.error, Toast.LENGTH_LONG).show();
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(en ? "Logs Exported (.txt)" : "Wyeksportowano logi (.txt)");
        b.setMessage((en ? "Saved to:\n" : "Zapisano w:\n") + res.locationLabel
                + (en ? "\n\nYou can attach this .txt file to a GitHub Issue or share it directly!"
                : "\n\nMożesz wysłać ten plik .txt przy zgłoszeniu błędu na GitHubie lub udostępnić go od razu!"));
        b.setPositiveButton(en ? "Share .txt" : "Udostępnij .txt", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_SUBJECT, "Cat S22 Front-Screen Menu Log (" + android.os.Build.MODEL + ")");
                    if (res.uri != null) {
                        send.putExtra(Intent.EXTRA_STREAM, res.uri);
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } else {
                        send.putExtra(Intent.EXTRA_TEXT, res.reportText);
                    }
                    startActivity(Intent.createChooser(send, en ? "Send diagnostic log" : "Wyślij plik z logami"));
                } catch (Exception ignored) {
                }
            }
        });
        b.setNeutralButton(en ? "Copy Text" : "Kopiuj tekst", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("CatS22Log", res.reportText));
                        Toast.makeText(MainActivity.this, en ? "Copied to clipboard!" : "Skopiowano do schowka!", Toast.LENGTH_SHORT).show();
                    }
                } catch (Exception ignored) {}
            }
        });
        b.setNegativeButton(en ? "Close" : "Zamknij", null);
        b.show();
    }

    private void showDisplayConfigDialog() {
        final boolean en = AppConfig.isEn(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(6));

        TextView hint = new TextView(this);
        hint.setText(en
                ? "Leave W/H at 0 for automatic Display 1 detection, or pick a preset / enter custom pixels:"
                : "Wpisz 0×0 dla automatycznego wykrywania ekranu, wybierz preset lub podaj własne piksele:");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        box.addView(hint);

        LinearLayout whRow = new LinearLayout(this);
        whRow.setOrientation(LinearLayout.HORIZONTAL);
        whRow.setPadding(0, dp(6), 0, dp(6));

        final EditText wEt = new EditText(this);
        wEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        wEt.setHint("Width (e.g. 128)");
        wEt.setText(String.valueOf(AppConfig.getCustomResW(this)));
        whRow.addView(wEt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final EditText hEt = new EditText(this);
        hEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        hEt.setHint("Height (e.g. 128)");
        hEt.setText(String.valueOf(AppConfig.getCustomResH(this)));
        whRow.addView(hEt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(whRow);

        Button presetBtn = new Button(this);
        presetBtn.setText(en ? "Pick Resolution Preset..." : "Wybierz preset rozdzielczości...");
        presetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String[] pLabels = new String[DeviceProfiles.RES_PRESETS.length];
                for (int i = 0; i < DeviceProfiles.RES_PRESETS.length; i++) {
                    int pw = DeviceProfiles.RES_PRESETS[i][0];
                    int ph = DeviceProfiles.RES_PRESETS[i][1];
                    pLabels[i] = (pw == 0) ? (en ? "Auto (Hardware Display 1)" : "Auto (z ekranu telefonu)") : (pw + " × " + ph);
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(en ? "Resolution Presets" : "Presety rozdzielczości")
                        .setItems(pLabels, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int idx) {
                                wEt.setText(String.valueOf(DeviceProfiles.RES_PRESETS[idx][0]));
                                hEt.setText(String.valueOf(DeviceProfiles.RES_PRESETS[idx][1]));
                            }
                        }).show();
            }
        });
        box.addView(presetBtn);

        final CheckBox stretchCb = new CheckBox(this);
        stretchCb.setText(en ? "Stretch to fill full screen (off = crisp 1:1 square)" : "Rozciągnij na cały ekran (wył = ostry kwadrat 1:1)");
        stretchCb.setChecked(AppConfig.getCoverFitMode(this) == DeviceProfiles.FIT_STRETCH);
        box.addView(stretchCb);

        final int[] targetDispHolder = new int[]{AppConfig.getTargetDisplayId(this)};
        final List<android.view.Display> foundDisplays = CoverPopupController.getAllCandidateDisplays(this);
        final Button dispPickBtn = new Button(this);
        dispPickBtn.setText((en ? "Target Display: " : "Docelowy ekran: ")
                + (targetDispHolder[0] < 0 ? ("AUTO (" + foundDisplays.size() + " found)") : ("Display #" + targetDispHolder[0])));
        dispPickBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String[] dLabels = new String[foundDisplays.size() + 1];
                final int[] dIds = new int[foundDisplays.size() + 1];
                dLabels[0] = en ? "★ AUTO (Smart Built-in Detection)" : "★ AUTO (Inteligentne wykrywanie)";
                dIds[0] = -1;
                for (int i = 0; i < foundDisplays.size(); i++) {
                    android.view.Display d = foundDisplays.get(i);
                    android.graphics.Point sz = new android.graphics.Point();
                    try { d.getRealSize(sz); } catch (Exception ignored) {}
                    dLabels[i + 1] = "Display #" + d.getDisplayId() + " · " + d.getName() + " (" + sz.x + "×" + sz.y + ")";
                    dIds[i + 1] = d.getDisplayId();
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(en ? "Select External Display Driver" : "Wybierz ekran zewnętrzny")
                        .setItems(dLabels, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int idx) {
                                targetDispHolder[0] = dIds[idx];
                                dispPickBtn.setText((en ? "Target Display: " : "Docelowy ekran: ")
                                        + (targetDispHolder[0] < 0 ? ("AUTO (" + foundDisplays.size() + " found)") : ("Display #" + targetDispHolder[0])));
                            }
                        }).show();
            }
        });
        box.addView(dispPickBtn);

        final int[] rotHolder = new int[]{AppConfig.getCoverRotationDeg(this)};
        final Button rotBtn = new Button(this);
        rotBtn.setText((en ? "Rotation: " : "Obrót ekranu: ") + rotHolder[0] + "° ↻");
        rotBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                rotHolder[0] = (rotHolder[0] + 90) % 360;
                rotBtn.setText((en ? "Rotation: " : "Obrót ekranu: ") + rotHolder[0] + "° ↻");
            }
        });
        box.addView(rotBtn);

        final int[] camRotHolder = new int[]{AppConfig.getCameraRotationDeg(this)};
        final Button camRotBtn = new Button(this);
        camRotBtn.setText((en ? "Selfie Camera Rot: " : "Obrót kamery Selfie: ")
                + (camRotHolder[0] < 0 ? "AUTO" : (camRotHolder[0] + "°")) + " ↻");
        camRotBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int c = camRotHolder[0];
                camRotHolder[0] = (c < 0) ? 90 : (c == 90 ? 180 : (c == 180 ? 270 : (c == 270 ? 0 : -1)));
                camRotBtn.setText((en ? "Selfie Camera Rot: " : "Obrót kamery Selfie: ")
                        + (camRotHolder[0] < 0 ? "AUTO" : (camRotHolder[0] + "°")) + " ↻");
            }
        });
        box.addView(camRotBtn);

        new AlertDialog.Builder(this)
                .setTitle(en ? "External Display Settings" : "Ustawienia ekraniku zewnętrznego")
                .setView(box)
                .setPositiveButton(en ? "Save" : "Zapisz", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int rw = 0, rh = 0;
                        try { rw = Integer.parseInt(wEt.getText().toString().trim()); } catch (Exception ignored) {}
                        try { rh = Integer.parseInt(hEt.getText().toString().trim()); } catch (Exception ignored) {}
                        AppConfig.setCustomRes(MainActivity.this, rw, rh);
                        AppConfig.setCoverFitMode(MainActivity.this,
                                stretchCb.isChecked() ? DeviceProfiles.FIT_STRETCH : DeviceProfiles.FIT_SQUARE);
                        AppConfig.setCoverRotationDeg(MainActivity.this, rotHolder[0]);
                        AppConfig.setCameraRotationDeg(MainActivity.this, camRotHolder[0]);
                        AppConfig.setTargetDisplayId(MainActivity.this, targetDispHolder[0]);
                        CoverPopupController.fullDismiss();
                        refreshUi();
                    }
                })
                .setNegativeButton(en ? "Cancel" : "Anuluj", null)
                .show();
    }

    private void showButtonMappingDialog() {
        final boolean en = AppConfig.isEn(this);
        DeviceProfiles.Profile prof = DeviceProfiles.getActiveProfile(this);
        int aC = AppConfig.getMappedActionCode(this), aS = AppConfig.getMappedActionScan(this);
        int uC = AppConfig.getMappedUpCode(this), uS = AppConfig.getMappedUpScan(this);
        int dC = AppConfig.getMappedDownCode(this), dS = AppConfig.getMappedDownScan(this);

        String aLbl = (aC > 0 || aS > 0) ? DeviceProfiles.keyCodeLabel(aC, aS) : DeviceProfiles.keyCodeLabel(prof.actionKeyCode, prof.actionScanCode);
        String uLbl = (uC > 0 || uS > 0) ? DeviceProfiles.keyCodeLabel(uC, uS) : DeviceProfiles.keyCodeLabel(prof.upKeyCode, 0);
        String dLbl = (dC > 0 || dS > 0) ? DeviceProfiles.keyCodeLabel(dC, dS) : DeviceProfiles.keyCodeLabel(prof.downKeyCode, 0);

        int cm = AppConfig.getControlMode(this);
        boolean twoBtn = AppConfig.isTwoButtonMode(this);
        String cmLbl = (cm == 0)
                ? ((en ? "AUTO (" : "AUTO (") + (twoBtn ? "2-BTN Vol±" : "3-BTN") + ")")
                : (cm == 2 ? (en ? "2-BTN (Vol+ / Vol− only)" : "2-PRZYCISKI (tylko Vol+ / Vol−)")
                        : (en ? "3-BTN (Vol± + Action)" : "3-PRZYCISKI (Vol± + Akcja)"));

        boolean volFb = AppConfig.isVolumeBroadcastMode(this);
        String volFbLbl = Lang.tf(this, "main", "vol_fb_label", volFb ? "ON" : "OFF");

        String[] items = new String[]{
                (en ? "★ Mode: " : "★ Tryb: ") + cmLbl + " ↻",
                volFbLbl,
                (en ? "1. Action / OK / Menu:  " : "1. Akcja / OK / Menu:  ") + aLbl,
                (en ? "2. Up / Prev / Vol+:   " : "2. Góra / Poprz.:      ") + uLbl,
                (en ? "3. Down / Next / Vol−: " : "3. Dół / Następny:     ") + dLbl,
                en ? "↺ Reset to Device Defaults" : "↺ Przywróć domyślne dla telefonu"
        };

        String title = twoBtn
                ? (en ? "Buttons (2-Btn: Long Vol+=OK · Vol+&−=Menu)" : "Przyciski (2-Btn: Dł.Vol+=OK · Vol+&−=Menu)")
                : (en ? "Map Physical Side Buttons" : "Mapowanie przycisków fizycznych");

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            int next = (AppConfig.getControlMode(MainActivity.this) + 1) % 3;
                            AppConfig.setControlMode(MainActivity.this, next);
                            refreshUi();
                            showButtonMappingDialog();
                        } else if (which == 1) {
                            boolean next = !AppConfig.isVolumeBroadcastMode(MainActivity.this);
                            AppConfig.setVolumeBroadcastMode(MainActivity.this, next);
                            Toast.makeText(MainActivity.this,
                                    Lang.t(MainActivity.this, "main", next ? "vol_fb_toast_on" : "vol_fb_toast_off"),
                                    Toast.LENGTH_LONG).show();
                            refreshUi();
                            showButtonMappingDialog();
                        } else if (which == 5) {
                            AppConfig.resetMappedKeys(MainActivity.this);
                            AppConfig.setControlMode(MainActivity.this, 0);
                            AppConfig.setVolumeBroadcastMode(MainActivity.this, false);
                            Toast.makeText(MainActivity.this,
                                    en ? "Button mappings reset!" : "Przywrócono domyślne przyciski!",
                                    Toast.LENGTH_SHORT).show();
                            refreshUi();
                        } else {
                            startKeyCaptureDialog(which - 2);
                        }
                    }
                })
                .setNegativeButton(en ? "Close" : "Zamknij", null)
                .show();
    }

    private void startKeyCaptureDialog(final int slot) {
        final boolean en = AppConfig.isEn(this);
        String slotName = (slot == 0) ? (en ? "ACTION / OK / MENU" : "AKCJA / OK / MENU")
                : (slot == 1 ? (en ? "UP / PREV" : "GÓRA / POPRZEDNI") : (en ? "DOWN / NEXT" : "DÓŁ / NASTĘPNY"));

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(en ? ("Press Button for " + slotName) : ("Wciśnij przycisk dla: " + slotName))
                .setMessage(en
                        ? "Press any physical button on your phone now (PTT, Camera, Side Key, Vol+, Vol−, etc.)..."
                        : "Wciśnij teraz dowolny fizyczny przycisk na telefonie (PTT, Aparat, Boczny, Vol+, Vol− itp.)...")
                .setNegativeButton(en ? "Cancel" : "Anuluj", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        CoverKeyAccessibilityService.keyCaptureListener = null;
                    }
                })
                .create();

        final CoverKeyAccessibilityService.KeyCaptureListener listener = new CoverKeyAccessibilityService.KeyCaptureListener() {
            @Override
            public void onKeyCaptured(final int keyCode, final int scanCode) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        CoverKeyAccessibilityService.keyCaptureListener = null;
                        AppConfig.setMappedKey(MainActivity.this, slot, keyCode, scanCode);
                        try { dlg.dismiss(); } catch (Exception ignored) {}
                        Toast.makeText(MainActivity.this,
                                (en ? "Mapped: " : "Przypisano: ") + DeviceProfiles.keyCodeLabel(keyCode, scanCode),
                                Toast.LENGTH_SHORT).show();
                        refreshUi();
                        showButtonMappingDialog();
                    }
                });
            }
        };

        CoverKeyAccessibilityService.keyCaptureListener = listener;
        dlg.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface d, int keyCode, android.view.KeyEvent event) {
                if (event != null && event.getAction() == android.view.KeyEvent.ACTION_DOWN
                        && keyCode != android.view.KeyEvent.KEYCODE_BACK
                        && keyCode != android.view.KeyEvent.KEYCODE_HOME) {
                    listener.onKeyCaptured(keyCode, event.getScanCode());
                    return true;
                }
                return false;
            }
        });
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                CoverKeyAccessibilityService.keyCaptureListener = null;
            }
        });
        dlg.show();
    }
}
