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
    private CoverNotifView preview;
    private Button previewModeBtn;
    private Button themeBtn;
    private Button masterBtn;
    private Button testBtn;
    private Button durBtn;
    private Button updateBtn;
    private Button dlPosBtn;
    private Button dlCityBtn;
    private TextView mapStatusText;
    private LinearLayout mapsListBox;
    private TextView statusText;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int testCountdown = 0;
    private int previewMode = 1; // 0 = Notif, 1 = Idle Clock, 2 = Escape '97 Menu, 3 = GPS '97 Map
    private boolean downloadingMap = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        OfflineVectorMap.ensureLoaded(this);
        CoverGpsEngine.loadSettings(this);
        CoverAlarm.load(this);
        CoverWeather.loadCached(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF060B08);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(10);
        root.setPadding(pad, dp(10), pad, dp(18));

        // --- TOP HEADER BAR (Title + 1-click EN/PL language toggle!) ---
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topBarLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        topBarLp.bottomMargin = dp(8);

        TextView title = new TextView(this);
        title.setText("CAT S22 · FRONT-SCREEN");
        title.setTextColor(0xFF33FF66);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(title, titleLp);

        Button langBtn = makeButton(AppConfig.isEn(this) ? "LANG: EN ↻" : "JĘZYK: PL ↻", 0xFF102A18, 0xFFFACC15);
        styleBtn(langBtn, 0xFF102A18, 0xFFFACC15, 0xFF287340);
        langBtn.setPadding(dp(10), 0, dp(10), 0);
        langBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppConfig.setEn(MainActivity.this, !AppConfig.isEn(MainActivity.this));
                recreate();
            }
        });
        topBar.addView(langBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)));
        root.addView(topBar, topBarLp);

        // Prominent opt-in Updates & Changelog bar right at the top (immediately visible without scrolling!)
        updateBtn = makeButton(AppConfig.tr(this,
                "↻ AKTUALIZACJE & CHANGELOG (v" + CoverUpdater.getCurrentVersion(this) + ")",
                "↻ CHECK UPDATES & CHANGELOG (v" + CoverUpdater.getCurrentVersion(this) + ")"),
                0xFF0E2217, 0xFF8CFFAA);
        styleBtn(updateBtn, 0xFF0E2217, 0xFF8CFFAA, 0xFF287340);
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
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        updLp.bottomMargin = dp(8);
        root.addView(updateBtn, updLp);

        LinearLayout.LayoutParams fullLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        fullLp.bottomMargin = dp(6);

        // --- CARD 1: COVER DISPLAY PREVIEW & CORE CONTROLS ---
        LinearLayout heroCard = makeCard(0xFF0A140E, 0xFF1D5C34);
        heroCard.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout frame = new LinearLayout(this);
        frame.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable frameBg = new GradientDrawable();
        frameBg.setColor(0xFF020604);
        frameBg.setCornerRadius(dp(6));
        frameBg.setStroke(dp(1), 0xFF33FF66);
        frame.setBackground(frameBg);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(dp(138), dp(138));
        frameLp.topMargin = dp(2);
        frameLp.bottomMargin = dp(8);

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
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));
        heroCard.addView(frame, frameLp);

        // Master toggle
        masterBtn = makeButton("", 0xFF1E293B, Color.WHITE);
        masterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !AppConfig.isEnabled(MainActivity.this);
                AppConfig.setEnabled(MainActivity.this, next);
                if (!next) CoverPopupController.fullDismiss();
                refreshUi();
            }
        });
        heroCard.addView(masterBtn, fullLp);

        // 2-column row: Theme + Screen Timeout
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        row1Lp.bottomMargin = dp(6);

        themeBtn = makeButton("", 0xFF132218, 0xFFC8FFD8);
        styleBtn(themeBtn, 0xFF132218, 0xFFC8FFD8, 0xFF287340);
        themeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = (AppConfig.getTheme(MainActivity.this) + 1) % AppConfig.THEME_NAMES.length;
                AppConfig.setTheme(MainActivity.this, next);
                if (previewMode == 3) previewMode = 1;
                refreshUi();
            }
        });
        LinearLayout.LayoutParams halfLeft = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f);
        halfLeft.rightMargin = dp(5);
        row1.addView(themeBtn, halfLeft);

        durBtn = makeButton("", 0xFF141B17, Color.WHITE);
        styleBtn(durBtn, 0xFF141B17, Color.WHITE, 0xFF2C4035);
        durBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = AppConfig.getDurationSec(MainActivity.this);
                int next = (cur == 6) ? 10 : (cur == 10 ? 15 : (cur == 15 ? 30 : 6));
                AppConfig.setDurationSec(MainActivity.this, next);
                refreshUi();
            }
        });
        LinearLayout.LayoutParams halfRight = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.85f);
        row1.addView(durBtn, halfRight);
        heroCard.addView(row1, row1Lp);

        // Preview mode + Test on Cover row
        previewModeBtn = makeButton("", 0xFF101D15, 0xFF8CFFAA);
        styleBtn(previewModeBtn, 0xFF101D15, 0xFF8CFFAA, 0xFF215233);
        previewModeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                previewMode = (previewMode + 1) % 4;
                refreshUi();
            }
        });
        heroCard.addView(previewModeBtn, fullLp);

        testBtn = makeButton(AppConfig.tr(this, "TESTUJ NA KLAPCE (zamknij w 4 s)", "TEST ON COVER (close lid in 4s)"),
                0xFF1B1F26, Color.WHITE);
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
        LinearLayout.LayoutParams testLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
        heroCard.addView(testBtn, testLp);
        root.addView(heroCard, makeCardLp());

        // --- CARD 2: QUICK OPTIONS & KEYMAPPER MODE ---
        LinearLayout optCard = makeCard(0xFF0C1012, 0xFF26333B);
        optCard.addView(makeSectionHeader(AppConfig.tr(this, "USTAWIENIA I TRYBY", "OPTIONS & CONTROLS"), 0xFFFACC15));

        CheckBox displayOnlyCb = new CheckBox(this);
        displayOnlyCb.setText(AppConfig.tr(this,
                "Tryb samego ekranu (wyłącz przyciski/menu pod KeyMapper)",
                "Display-only mode (disable side buttons/menus for KeyMapper)"));
        displayOnlyCb.setTextColor(0xFFFACC15);
        displayOnlyCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        displayOnlyCb.setChecked(AppConfig.isDisplayOnlyMode(this));
        displayOnlyCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setDisplayOnlyMode(MainActivity.this, isChecked);
                refreshUi();
            }
        });
        optCard.addView(displayOnlyCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        CheckBox soundCb = new CheckBox(this);
        soundCb.setText(AppConfig.tr(this,
                "Krótka wibracja przy odhaczeniu i w menu",
                "Short haptic feedback on dismiss & menu"));
        soundCb.setTextColor(Color.WHITE);
        soundCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        soundCb.setChecked(AppConfig.isSoundEnabled(this));
        soundCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setSoundEnabled(MainActivity.this, isChecked);
                if (isChecked) RetroSound.hapticDismiss(MainActivity.this);
            }
        });
        optCard.addView(soundCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        CheckBox manualCb = new CheckBox(this);
        manualCb.setText(AppConfig.tr(this,
                "Max bateria (nie budź sam przy nowych powiadomieniach)",
                "Max battery (don't auto-wake on new notifications)"));
        manualCb.setTextColor(0xFFD1D5DB);
        manualCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        manualCb.setChecked(AppConfig.isManualOnlyMode(this));
        manualCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setManualOnlyMode(MainActivity.this, isChecked);
            }
        });
        optCard.addView(manualCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        statusText = new TextView(this);
        statusText.setTextColor(0xFF86EFAC);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        statusText.setPadding(dp(2), dp(6), dp(2), 0);
        optCard.addView(statusText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(optCard, makeCardLp());

        // --- CARD 3: OFFLINE GPS '97, WEATHER & ALARMS ---
        LinearLayout mapBox = makeCard(0xFF0A140E, 0xFF19522C);
        mapBox.addView(makeSectionHeader(AppConfig.tr(this, "GPS '97 OFFLINE, POGODA I BUDZIKI", "GPS '97 OFFLINE, WEATHER & ALARMS"), 0xFF33FF66));

        mapsListBox = new LinearLayout(this);
        mapsListBox.setOrientation(LinearLayout.VERTICAL);
        mapsListBox.setPadding(0, dp(2), 0, dp(4));
        mapBox.addView(mapsListBox);

        Button browseMapBtn = makeButton(AppConfig.tr(this, "⊕ PRZEGLĄDAJ MAPĘ OFFLINE", "⊕ BROWSE OFFLINE MAP"),
                0xFF0A2E18, 0xFF33FF66);
        styleBtn(browseMapBtn, 0xFF0A2E18, 0xFF33FF66, 0xFF33FF66);
        browseMapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CoverMapBrowserActivity.class));
            }
        });
        mapBox.addView(browseMapBtn, fullLp);

        dlCityBtn = makeButton(AppConfig.tr(this, "POBIERZ MIASTO / REGION (do 44 km)", "DOWNLOAD CITY / REGION (up to 44 km)"),
                0xFF132D1B, 0xFF8CFFAA);
        styleBtn(dlCityBtn, 0xFF132D1B, 0xFF8CFFAA, 0xFF288044);
        dlCityBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!downloadingMap) showCityDownloadDialog();
            }
        });
        mapBox.addView(dlCityBtn, fullLp);

        dlPosBtn = makeButton(AppConfig.tr(this, "POBIERZ OKOLICĘ (3.5 km)", "DOWNLOAD MY AREA (3.5 km)"),
                0xFF161D18, 0xFFD1FAE5);
        styleBtn(dlPosBtn, 0xFF161D18, 0xFFD1FAE5, 0xFF28593A);
        dlPosBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!downloadingMap) downloadAroundCurrentGps();
            }
        });
        mapBox.addView(dlPosBtn, fullLp);

        Button setTargetBtn = makeButton(AppConfig.tr(this, "◆ USTAW CEL SPACERU (ADRES)", "◆ SET WALKING TARGET (ADDRESS)"),
                0xFF291214, 0xFFFCA5A5);
        styleBtn(setTargetBtn, 0xFF291214, 0xFFFCA5A5, 0xFF991B1B);
        setTargetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSetTargetDialog();
            }
        });
        mapBox.addView(setTargetBtn, fullLp);

        Button weatherLocBtn = makeButton(AppConfig.tr(this, "☀ POGODA: ZMIEŃ MIASTO / ODŚWIEŻ", "☀ WEATHER: SET CITY / REFRESH"),
                0xFF0E2228, 0xFF7DD3FC);
        styleBtn(weatherLocBtn, 0xFF0E2228, 0xFF7DD3FC, 0xFF0369A1);
        weatherLocBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showWeatherLocationDialog();
            }
        });
        mapBox.addView(weatherLocBtn, fullLp);

        Button alarmBtn = makeButton(AppConfig.tr(this, "⏰ BUDZIKI (ZEGAR SYSTEMOWY)", "⏰ ALARMS (SYSTEM CLOCK)"),
                0xFF28200A, 0xFFFDE047);
        styleBtn(alarmBtn, 0xFF28200A, 0xFFFDE047, 0xFF854D0E);
        alarmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAlarmTimeDialog();
            }
        });
        mapBox.addView(alarmBtn, fullLp);

        CheckBox snapCb = new CheckBox(this);
        snapCb.setText(AppConfig.tr(this, "Snap do dróg i ścieżek (przyciąga GPS)", "Snap to roads & footpaths"));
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
        mapBox.addView(snapCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        mapStatusText = new TextView(this);
        mapStatusText.setTextColor(0xFF86EFAC);
        mapStatusText.setTypeface(Typeface.MONOSPACE);
        mapStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        mapStatusText.setText(AppConfig.tr(this, "100% offline · Zero kluczy API", "100% offline · Zero API keys"));
        mapBox.addView(mapStatusText);
        root.addView(mapBox, makeCardLp());

        // --- CARD 4: WATCHED APPS ---
        LinearLayout appsCard = makeCard(0xFF0C1012, 0xFF26333B);
        appsCard.addView(makeSectionHeader(AppConfig.tr(this, "POWIADOMIENIA Z APLIKACJI", "NOTIFICATION APPS"), 0xFF9CA3AF));

        CheckBox allCb = new CheckBox(this);
        allCb.setText(AppConfig.tr(this, "Wszystkie aplikacje (zalecane)", "All apps (recommended)"));
        allCb.setTextColor(0xFF86EFAC);
        allCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        allCb.setChecked(AppConfig.isAllApps(this));
        allCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setAllApps(MainActivity.this, isChecked);
            }
        });
        appsCard.addView(allCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        for (final AppConfig.AppEntry entry : AppConfig.WATCHED_APPS) {
            CheckBox cb = new CheckBox(this);
            cb.setText(entry.label);
            cb.setTextColor(Color.WHITE);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            cb.setChecked(AppConfig.isAppEnabled(this, entry));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    AppConfig.setAppEnabled(MainActivity.this, entry, isChecked);
                }
            });
            appsCard.addView(cb, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        root.addView(appsCard, makeCardLp());

        scroll.addView(root);
        setContentView(scroll);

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
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
        OfflineVectorMap.ensureLoadedAsync(this, new Runnable() {
            @Override
            public void run() {
                runOnUiThread(new Runnable() {
                    @Override public void run() { refreshUi(); }
                });
            }
        });
    }

    private void showCityDownloadDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));

        final EditText input = new EditText(this);
        input.setHint("np. Kraków, Warszawa, Gdańsk");
        input.setSingleLine(true);
        box.addView(input);

        final String[] radiiLabels = new String[]{
                "3.5 km (ULTRA spacer — budynki, parki, ścieżki)",
                "7 km (Dzielnica / las — ścieżki, parki, budynki)",
                "14 km (Duże miasto — drogi, parki, ścieżki)",
                "22 km (CAŁY REGION 44×44 km — 4 sektory 2×2!)"
        };
        final double[] radiiKm = new double[]{3.5, 7.0, 14.0, 22.0};
        final int[] chosen = new int[]{0};

        new AlertDialog.Builder(this)
                .setTitle("Pobierz mapę offline")
                .setView(box)
                .setSingleChoiceItems(radiiLabels, 0, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { chosen[0] = which; }
                })
                .setPositiveButton("POBIERZ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String q = input.getText().toString().trim();
                        if (q.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Wpisz nazwę miejscowości", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        startDownloadUi("Szukam " + q + "...");
                        OfflineMapDownloader.downloadByCityName(MainActivity.this, q, radiiKm[chosen[0]], mapDlCallback);
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void showAlarmTimeDialog() {
        CoverAlarm.syncFromSystem(this);
        String msg = CoverAlarm.enabled
                ? ("Następny budzik w Zegarze: " + CoverAlarm.getTimeString() + " (" + CoverAlarm.nextDayTag + ")\nMożesz dodać kolejny albo otworzyć pełną listę w Zegarze.")
                : "Brak aktywnych budzików w Zegarze systemowym (ikona na klapce jest ukryta).";
        new AlertDialog.Builder(this)
                .setTitle("Budziki systemowe (Zegar)")
                .setMessage(msg)
                .setPositiveButton("+ DODAJ BUDZIK", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        int initH = CoverAlarm.enabled ? CoverAlarm.nextHour : 7;
                        int initM = CoverAlarm.enabled ? CoverAlarm.nextMinute : 0;
                        new android.app.TimePickerDialog(MainActivity.this,
                                new android.app.TimePickerDialog.OnTimeSetListener() {
                                    @Override
                                    public void onTimeSet(android.widget.TimePicker view, int h, int m) {
                                        CoverAlarm.addSystemAlarm(MainActivity.this, h, m);
                                        mapStatusText.setText("⏰ Dodano budzik " + String.format(Locale.US, "%02d:%02d", h, m) + " do Zegara!");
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
                .setNeutralButton("Otwórz Zegar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        CoverAlarm.openStockClockAlarms(MainActivity.this);
                    }
                })
                .setNegativeButton("Zamknij", null)
                .show();
    }

    private void showWeatherLocationDialog() {
        final EditText input = new EditText(this);
        input.setHint("Wpisz miasto (puste = AUTO z GPS)");
        input.setSingleLine(true);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String cur = CoverWeather.hasData
                ? ("Teraz: " + CoverWeather.tempC + "°C · " + CoverWeather.conditionLabel + " (" + CoverWeather.locationName + ")")
                : "Brak zapisanej pogody";

        new AlertDialog.Builder(this)
                .setTitle("Pogoda Meteo '97")
                .setMessage(cur)
                .setView(box)
                .setPositiveButton("USTAW / ODŚWIEŻ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        final String q = input.getText().toString().trim();
                        if (q.isEmpty()) {
                            CoverWeather.useAutoLocation(MainActivity.this);
                            mapStatusText.setText("Pobieram pogodę (AUTO)...");
                            CoverWeather.refreshIfNeeded(MainActivity.this, true, new CoverWeather.Callback() {
                                @Override public void onUpdated(final boolean ok) {
                                    runOnUiThread(new Runnable() {
                                        @Override public void run() {
                                            mapStatusText.setText(ok
                                                    ? ("Pogoda: " + CoverWeather.tempC + "°C · " + CoverWeather.conditionLabel)
                                                    : ("Błąd pogody: " + CoverWeather.lastError));
                                            refreshUi();
                                        }
                                    });
                                }
                            });
                        } else {
                            mapStatusText.setText("Szukam miasta pogody: " + q + "...");
                            OfflineMapDownloader.geocodeTarget(q, new OfflineMapDownloader.TargetCallback() {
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
                                                            ? ("Pogoda " + CoverWeather.locationName + ": " + CoverWeather.tempC + "°C · " + CoverWeather.conditionLabel)
                                                            : ("Błąd pogody: " + CoverWeather.lastError));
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
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void showSetTargetDialog() {
        final EditText input = new EditText(this);
        input.setHint("np. Park Poniatowskiego, ul. Piotrkowska...");
        input.setSingleLine(true);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(16), dp(10), dp(16), dp(4));
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Ustaw cel na mapie GPS '97")
                .setView(box)
                .setPositiveButton("USTAW CEL", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        final String q = input.getText().toString().trim();
                        if (q.isEmpty()) return;
                        mapStatusText.setText("Szukam celu: " + q + "...");
                        OfflineMapDownloader.geocodeTarget(q, new OfflineMapDownloader.TargetCallback() {
                            @Override
                            public void onResult(final boolean ok, final double tLat, final double tLon, final String msg) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (ok) {
                                            CoverGpsEngine.setWaypoint(MainActivity.this, tLat, tLon, q);
                                            mapStatusText.setText("◆ CEL USTAWIONY: " + q);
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
                .setNeutralButton("Usuń cel", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CoverGpsEngine.clearWaypoint(MainActivity.this);
                        mapStatusText.setText("Cel usunięty.");
                        refreshUi();
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void downloadAroundCurrentGps() {
        final LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) {
            mapStatusText.setText("Brak modułu GPS.");
            return;
        }
        try {
            Location loc = CoverGpsEngine.getBestLastKnownLocation(this);
            if (loc != null && loc.getAccuracy() <= 150f) {
                startDownloadUi(String.format(Locale.US, "Pobieram mapę spacerową 3.5 km (±%.0fm)...", loc.getAccuracy()));
                OfflineMapDownloader.downloadAroundPoint(this, "MOJA OKOLICA", loc.getLatitude(), loc.getLongitude(), 3.5, mapDlCallback);
                return;
            }
            startDownloadUi("Ustalam dokładną pozycję GPS + Fused...");
            final boolean[] handled = new boolean[]{false};
            LocationListener oneShot = new LocationListener() {
                @Override
                public void onLocationChanged(Location fresh) {
                    if (handled[0] || fresh == null) return;
                    if (fresh.hasAccuracy() && fresh.getAccuracy() > 250f) return;
                    handled[0] = true;
                    try { lm.removeUpdates(this); } catch (Exception ignored) {}
                    OfflineMapDownloader.downloadAroundPoint(MainActivity.this, "MOJA OKOLICA",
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
                            OfflineMapDownloader.downloadAroundPoint(MainActivity.this, "MOJA OKOLICA",
                                    fallback.getLatitude(), fallback.getLongitude(), 3.5, mapDlCallback);
                        } else {
                            finishDownloadUi("Brak pozycji GPS — użyj opcji WPISZ MIASTO.");
                        }
                    }
                }
            }, 10000L);
        } catch (SecurityException se) {
            mapStatusText.setText("Brak uprawnienia lokalizacji — włącz GPS dla Cover Notifier.");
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
            tv.setText("• MANHATTAN '97 (wbudowane demo · drogi + 1762 budynki)\n  Pobierz swoje miasto poniżej!");
            tv.setTextColor(0xFF9CA3AF);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            mapsListBox.addView(tv);
        } else {
            for (final OfflineVectorMap.MapRegion r : regs) {
                TextView tv = new TextView(this);
                long kb = Math.max(1L, r.fileSizeBytes / 1024L);
                tv.setText("✓ " + r.name + " · " + r.wayCount + " dróg · " + kb + " KB  [usuń]");
                tv.setTextColor(0xFF4ADE80);
                tv.setTypeface(Typeface.MONOSPACE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tv.setPadding(0, dp(3), 0, dp(3));
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (r.filePath == null) return;
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Usunąć mapę " + r.name + "?")
                                .setPositiveButton("Usuń", new DialogInterface.OnClickListener() {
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
                                .setNegativeButton("Anuluj", null)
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
                            "ZAMKNIJ KLAPKĘ! Test za " + testCountdown + " s...",
                            "CLOSE LID! Test in " + testCountdown + "s..."));
                    testCountdown--;
                    handler.postDelayed(this, 1000L);
                } else {
                    testBtn.setText(AppConfig.tr(MainActivity.this,
                            "TESTUJ NA KLAPCE (zamknij w 4 s)",
                            "TEST ON COVER (close lid in 4s)"));
                    NotifItem demo = new NotifItem(
                            "TEST_1", "com.whatsapp", "WhatsApp", 0xFF22C55E,
                            "Plissken", "Cel zlokalizowany. Czekam przy moście 69!",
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
                ? new String[]{
                "Preview: Notification (tap ↻)",
                "Preview: Idle Clock & Sound (tap ↻)",
                "Preview: Escape '97 Menu (tap ↻)",
                "Preview: Offline GPS '97 (tap ↻)"
        }
                : new String[]{
                "Podgląd: Powiadomienie (kliknij ↻)",
                "Podgląd: Zegar + Dźwięk (kliknij ↻)",
                "Podgląd: Menu Escape '97 (kliknij ↻)",
                "Podgląd: Mapa GPS '97 (kliknij ↻)"
        };
        previewModeBtn.setText(pmLabels[previewMode % pmLabels.length]);

        boolean on = AppConfig.isEnabled(this);
        masterBtn.setText(on
                ? (en ? "● ACTIVE (tap to disable)" : "● AKTYWNE (kliknij, aby wyłączyć)")
                : (en ? "○ DISABLED (tap to enable)" : "○ WYŁĄCZONE (kliknij, aby włączyć)"));
        styleBtn(masterBtn, on ? 0xFF143521 : 0xFF262930, Color.WHITE, on ? 0xFF33FF66 : 0xFF3A3E47);
        durBtn.setText((en ? "TIME: " : "CZAS: ") + AppConfig.getDurationSec(this) + "s");

        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        int bat = bm != null ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) : 80;
        preview.setRingerLabel(CoverModules.getRingerLabel(this));

        if (previewMode == 0) {
            preview.setNotification(theme, "WhatsApp", 0xFF22C55E,
                    CoverNotifListener.loadAppIcon(this, "com.whatsapp", null),
                    "Plissken", "Cel zlokalizowany. Czekam przy moście 69!", 0, 4, bat);
        } else if (previewMode == 1) {
            preview.setEmptyState(theme, bat);
        } else if (previewMode == 2) {
            preview.setMenuState(theme, 2, 3, bat);
        } else {
            // Center preview on user's first downloaded map if present, else Manhattan '97!
            List<OfflineVectorMap.MapRegion> uRegs = OfflineVectorMap.getUserRegions(this);
            if (!CoverGpsEngine.hasFix && !uRegs.isEmpty()) {
                CoverGpsEngine.lat = uRegs.get(0).centerLat();
                CoverGpsEngine.lon = uRegs.get(0).centerLon();
            }
            preview.setGpsState(theme, bat);
        }

        refreshMapsList();

        statusText.setText(
                "NOTIF:" + (CoverNotifListener.isConnected ? "OK" : "OFF")
                        + "  KEYS:" + (CoverKeyAccessibilityService.isConnected ? "OK" : "OFF")
                        + "  OVR:" + (Settings.canDrawOverlays(this) ? "OK" : "OFF") + "\n"
                        + "STAN: " + CoverPopupController.lastStatus
        );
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
        tv.setText((en ? "Installed: v" : "Zainstalowana: v") + cur
                + "\n" + (en ? "Latest:    " : "Najnowsza: ") + info.tag
                + "\n\n--- CHANGELOG ---\n" + body);
        sv.addView(tv);
        b.setView(sv);

        if (info.updateAvailable) {
            b.setPositiveButton(en ? "Install " + info.tag : "Zainstaluj " + info.tag, new DialogInterface.OnClickListener() {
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
}
