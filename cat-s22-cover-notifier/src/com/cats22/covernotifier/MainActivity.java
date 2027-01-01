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
    private Button dlPosBtn;
    private Button dlCityBtn;
    private TextView mapStatusText;
    private LinearLayout mapsListBox;
    private TextView statusText;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int testCountdown = 0;
    private int previewMode = 2; // 0 = Notif, 1 = Idle Clock, 2 = Escape '97 Menu, 3 = GPS '97 Map
    private boolean downloadingMap = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        OfflineVectorMap.ensureLoaded(this);
        CoverGpsEngine.loadSettings(this);
        CoverAlarm.load(this);
        CoverWeather.loadCached(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0D100E);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(12);
        root.setPadding(pad, dp(10), pad, dp(18));

        TextView title = new TextView(this);
        title.setText("COVER NOTIFIER · ESCAPE '97");
        title.setTextColor(0xFF33FF66);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        root.addView(title);

        // Live 128x128 preview (tap plays dust snap in Notif mode, or cycles GPS zoom in GPS preview!)
        LinearLayout frame = new LinearLayout(this);
        frame.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable frameBg = new GradientDrawable();
        frameBg.setColor(0xFF050A07);
        frameBg.setCornerRadius(dp(6));
        frameBg.setStroke(dp(1), 0xFF1F5C33);
        frame.setBackground(frameBg);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(dp(142), dp(142));
        frameLp.topMargin = dp(8);
        frameLp.bottomMargin = dp(6);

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
        root.addView(frame, frameLp);

        LinearLayout.LayoutParams fullLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        fullLp.bottomMargin = dp(6);

        // Preview mode switcher
        previewModeBtn = makeButton("", 0xFF132218, 0xFF33FF66);
        previewModeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                previewMode = (previewMode + 1) % 4;
                refreshUi();
            }
        });
        root.addView(previewModeBtn, fullLp);

        // Theme switcher button (cycles all 9 styles including Escape '97 NY!)
        themeBtn = makeButton("", 0xFF1E2228, Color.WHITE);
        themeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = (AppConfig.getTheme(MainActivity.this) + 1) % AppConfig.THEME_NAMES.length;
                AppConfig.setTheme(MainActivity.this, next);
                refreshUi();
            }
        });
        root.addView(themeBtn, fullLp);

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
        root.addView(masterBtn, fullLp);

        // --- OFFLINE GPS MAPS PANEL ---
        LinearLayout mapBox = new LinearLayout(this);
        mapBox.setOrientation(LinearLayout.VERTICAL);
        mapBox.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable mapBg = new GradientDrawable();
        mapBg.setColor(0xFF0A140E);
        mapBg.setCornerRadius(dp(6));
        mapBg.setStroke(dp(1), 0xFF19522C);
        mapBox.setBackground(mapBg);
        LinearLayout.LayoutParams mapBoxLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mapBoxLp.topMargin = dp(4);
        mapBoxLp.bottomMargin = dp(8);

        TextView mapHdr = new TextView(this);
        mapHdr.setText("MAPY OFFLINE GPS '97 (.c22map)");
        mapHdr.setTextColor(0xFF33FF66);
        mapHdr.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mapHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        mapBox.addView(mapHdr);

        mapsListBox = new LinearLayout(this);
        mapsListBox.setOrientation(LinearLayout.VERTICAL);
        mapsListBox.setPadding(0, dp(4), 0, dp(4));
        mapBox.addView(mapsListBox);

        Button browseMapBtn = makeButton("⊕ PRZEGLĄDAJ MAPĘ OFFLINE (DOTYK / D-PAD)", 0xFF0A2E18, 0xFF33FF66);
        styleBtn(browseMapBtn, 0xFF0A2E18, 0xFF33FF66, 0xFF33FF66);
        browseMapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CoverMapBrowserActivity.class));
            }
        });
        mapBox.addView(browseMapBtn, fullLp);

        dlCityBtn = makeButton("POBIERZ MIASTO / REGION OFFLINE (do 44 km!)", 0xFF132D1B, 0xFF8CFFAA);
        styleBtn(dlCityBtn, 0xFF132D1B, 0xFF8CFFAA, 0xFF288044);
        dlCityBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!downloadingMap) showCityDownloadDialog();
            }
        });
        mapBox.addView(dlCityBtn, fullLp);

        dlPosBtn = makeButton("POBIERZ OKOLICĘ NA SPACER (3.5 km)", 0xFF161D18, 0xFFD1FAE5);
        styleBtn(dlPosBtn, 0xFF161D18, 0xFFD1FAE5, 0xFF28593A);
        dlPosBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!downloadingMap) downloadAroundCurrentGps();
            }
        });
        mapBox.addView(dlPosBtn, fullLp);

        Button setTargetBtn = makeButton("◆ USTAW CEL SPACERU (ADRES / MIEJSCE)", 0xFF291214, 0xFFFCA5A5);
        styleBtn(setTargetBtn, 0xFF291214, 0xFFFCA5A5, 0xFF991B1B);
        setTargetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSetTargetDialog();
            }
        });
        mapBox.addView(setTargetBtn, fullLp);

        Button weatherLocBtn = makeButton("☀ POGODA: ZMIEŃ MIASTO / ODŚWIEŻ", 0xFF0E2228, 0xFF7DD3FC);
        styleBtn(weatherLocBtn, 0xFF0E2228, 0xFF7DD3FC, 0xFF0369A1);
        weatherLocBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showWeatherLocationDialog();
            }
        });
        mapBox.addView(weatherLocBtn, fullLp);

        Button alarmBtn = makeButton("⏰ BUDZIKI (ORYGINALNY ZEGAR)", 0xFF28200A, 0xFFFDE047);
        styleBtn(alarmBtn, 0xFF28200A, 0xFFFDE047, 0xFF854D0E);
        alarmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAlarmTimeDialog();
            }
        });
        mapBox.addView(alarmBtn, fullLp);

        CheckBox snapCb = new CheckBox(this);
        snapCb.setText("Snap do dróg i ścieżek (lekko przyciąga GPS)");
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
        mapStatusText.setText("Tryb 100% offline w terenie · Zero kluczy API");
        mapBox.addView(mapStatusText);

        root.addView(mapBox, mapBoxLp);

        // Test button
        testBtn = makeButton("TESTUJ NA KLAPCE (zamknij w 4 s)", 0xFF1C1E24, Color.WHITE);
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
        root.addView(testBtn, fullLp);

        // Duration button
        durBtn = makeButton("", 0xFF1C1E24, Color.WHITE);
        durBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = AppConfig.getDurationSec(MainActivity.this);
                int next = (cur == 5) ? 8 : (cur == 8 ? 12 : 5);
                AppConfig.setDurationSec(MainActivity.this, next);
                refreshUi();
            }
        });
        root.addView(durBtn, fullLp);

        // Options
        CheckBox displayOnlyCb = new CheckBox(this);
        displayOnlyCb.setText(AppConfig.tr(this,
                "Tryb samego ekranu (wyłącz przyciski/menu pod KeyMapper)",
                "Display-only mode (disable side buttons/menus for KeyMapper)"));
        displayOnlyCb.setTextColor(0xFFFACC15);
        displayOnlyCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        displayOnlyCb.setChecked(AppConfig.isDisplayOnlyMode(this));
        displayOnlyCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setDisplayOnlyMode(MainActivity.this, isChecked);
                refreshUi();
            }
        });
        root.addView(displayOnlyCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        CheckBox soundCb = new CheckBox(this);
        soundCb.setText("Krótka wibracja przy odhaczeniu i w menu");
        soundCb.setTextColor(Color.WHITE);
        soundCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        soundCb.setChecked(AppConfig.isSoundEnabled(this));
        soundCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setSoundEnabled(MainActivity.this, isChecked);
                if (isChecked) RetroSound.hapticDismiss(MainActivity.this);
            }
        });
        root.addView(soundCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView menuHelp = new TextView(this);
        menuHelp.setText("Klapka: długi ŻÓŁTY = Menu (Powiadomienia · GPS '97 · Spacer · Selfie · Dyktafon · Piasek · Muzyka · Stoper · Narzędzia). W GPS (zawsze N↑): Vol± = zoom / cel, Żółty = Mapa / Telemetria.");
        menuHelp.setTextColor(0xFF9CA3AF);
        menuHelp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        menuHelp.setPadding(dp(2), dp(4), dp(2), dp(4));
        root.addView(menuHelp, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        CheckBox manualCb = new CheckBox(this);
        manualCb.setText("Max bateria (nie budź sam przy nowych)");
        manualCb.setTextColor(0xFFD1D5DB);
        manualCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        manualCb.setChecked(AppConfig.isManualOnlyMode(this));
        manualCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setManualOnlyMode(MainActivity.this, isChecked);
            }
        });
        root.addView(manualCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Watched apps list
        TextView appsHdr = new TextView(this);
        appsHdr.setText("APLIKACJE:");
        appsHdr.setTextColor(0xFF9CA3AF);
        appsHdr.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        appsHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        appsHdr.setPadding(0, dp(8), 0, dp(2));
        root.addView(appsHdr, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        for (final AppConfig.AppEntry entry : AppConfig.WATCHED_APPS) {
            CheckBox cb = new CheckBox(this);
            cb.setText(entry.label);
            cb.setTextColor(Color.WHITE);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            cb.setChecked(AppConfig.isAppEnabled(this, entry));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    AppConfig.setAppEnabled(MainActivity.this, entry, isChecked);
                }
            });
            root.addView(cb, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        CheckBox allCb = new CheckBox(this);
        allCb.setText("Wszystkie inne aplikacje");
        allCb.setTextColor(0xFF9CA3AF);
        allCb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        allCb.setChecked(AppConfig.isAllApps(this));
        allCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppConfig.setAllApps(MainActivity.this, isChecked);
            }
        });
        root.addView(allCb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        statusText = new TextView(this);
        statusText.setTextColor(0xFF8B93A1);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusText.setPadding(dp(2), dp(8), dp(2), 0);
        root.addView(statusText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        scroll.addView(root);
        setContentView(scroll);

        // Safe to refresh weather only AFTER all UI widgets are constructed!
        CoverWeather.refreshIfNeeded(this, false, new CoverWeather.Callback() {
            @Override public void onUpdated(boolean ok) {
                runOnUiThread(new Runnable() {
                    @Override public void run() { refreshUi(); }
                });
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
                    testBtn.setText("ZAMKNIJ KLAPKĘ! Test za " + testCountdown + " s...");
                    testCountdown--;
                    handler.postDelayed(this, 1000L);
                } else {
                    testBtn.setText("TESTUJ NA KLAPCE (zamknij w 4 s)");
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
        themeBtn.setText("Styl: " + AppConfig.THEME_NAMES[theme] + "  ↻");

        String[] pmLabels = {
                "Podgląd: Powiadomienie (kliknij ↻)",
                "Podgląd: Zegar + Tryb dźwięku (kliknij ↻)",
                "Podgląd: Nowe Menu Escape '97 (kliknij ↻)",
                "Podgląd: Mapa GPS '97 (kliknij ↻)"
        };
        previewModeBtn.setText(pmLabels[previewMode % pmLabels.length]);

        boolean on = AppConfig.isEnabled(this);
        masterBtn.setText(on ? "AKTYWNE (kliknij, aby wyłączyć)" : "WYŁĄCZONE (kliknij, aby włączyć)");
        styleBtn(masterBtn, on ? 0xFF1F3A28 : 0xFF262930, Color.WHITE, on ? 0xFF34D399 : 0xFF3A3E47);
        durBtn.setText("Czas świecenia: " + AppConfig.getDurationSec(this) + " s");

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
}
