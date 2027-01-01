package com.cats22.ny97launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * NY '97 OS — Escape from New York (1981 / USPF-97) CRT Home Launcher for Cat S22 Flip.
 * Full touchscreen + physical D-Pad + T9 numeric keypad (1-9 speed dial, 0 all apps, * torch, # ringer).
 * Zero background battery drain when screen is off or another app is active.
 */
public class HomeActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout rootContainer;
    private LinearLayout homeContainer;
    private LinearLayout drawerContainer;

    private CrtHudBannerView hudBanner;
    private final CrtSlotTileView[] slotTiles = new CrtSlotTileView[9];
    private TextView btnAllApps, btnTorch, btnRinger, btnSettings;

    // All-Apps CRT Drawer
    private TextView drawerTitle;
    private EditText drawerSearch;
    private TextView drawerBackBtn;
    private ListView drawerList;
    private DrawerAdapter drawerAdapter;
    private final List<AppRepo.AppEntry> filteredApps = new ArrayList<AppRepo.AppEntry>();
    private boolean drawerOpen = false;
    private boolean showHiddenInDrawer = false;

    private boolean torchOn = false;
    private String torchCameraId = null;
    private boolean receiverRegistered = false;
    private int tickCounter = 0;

    private final Runnable uiTick = new Runnable() {
        @Override
        public void run() {
            tickCounter++;
            if (hudBanner != null && !drawerOpen) {
                if ((tickCounter % 16) == 0) {
                    hudBanner.refreshTelemetry(true);
                } else if ((tickCounter % 4) == 0) {
                    hudBanner.refreshTelemetry(false);
                }
                hudBanner.advanceRadar();
            }
            handler.postDelayed(this, 250L);
        }
    };

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reloadAppsAsync();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        rootContainer = new FrameLayout(this);
        buildHomeUi();
        buildDrawerUi();
        rootContainer.addView(homeContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootContainer.addView(drawerContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawerContainer.setVisibility(View.GONE);

        setContentView(rootContainer);
        applyThemeColors();
        initTorchCamera();
        registerPkgReceiver();
        reloadAppsAsync();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Pressing physical HOME always returns cleanly from Drawer to Home grid!
        if (drawerOpen) {
            closeDrawer();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyThemeColors();
        if (hudBanner != null) {
            hudBanner.setTorchOn(torchOn);
            hudBanner.refreshTelemetry(true);
        }
        updateBottomBarLabels();
        handler.removeCallbacks(uiTick);
        handler.post(uiTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Zero background battery drain when screen is off or user is inside another app!
        handler.removeCallbacks(uiTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(uiTick);
        if (receiverRegistered) {
            try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
    }

    private void registerPkgReceiver() {
        if (receiverRegistered) return;
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_PACKAGE_ADDED);
            f.addAction(Intent.ACTION_PACKAGE_REMOVED);
            f.addAction(Intent.ACTION_PACKAGE_CHANGED);
            f.addAction(Intent.ACTION_PACKAGE_REPLACED);
            f.addDataScheme("package");
            registerReceiver(pkgReceiver, f);
            receiverRegistered = true;
        } catch (Exception ignored) {
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildHomeUi() {
        homeContainer = new LinearLayout(this);
        homeContainer.setOrientation(LinearLayout.VERTICAL);

        // 1. Top USPF-97 CRT HUD Banner (Clock, Date, Alarm, Battery, Manhattan '97 Wireframe)
        hudBanner = new CrtHudBannerView(this);
        hudBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hapticTick();
                try {
                    Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception ignored) {
                }
            }
        });
        hudBanner.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                hapticTick();
                showSettingsDialog();
                return true;
            }
        });
        LinearLayout.LayoutParams hudLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(136));
        homeContainer.addView(hudBanner, hudLp);

        // 2. 3x3 Tactical Speed-Dial Grid (keys 1..9)
        LinearLayout gridWrap = new LinearLayout(this);
        gridWrap.setOrientation(LinearLayout.VERTICAL);
        gridWrap.setPadding(dp(5), dp(5), dp(5), dp(4));
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);

        int idx = 0;
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (r > 0) rowLp.topMargin = dp(4);

            for (int col = 0; col < 3; col++) {
                final int slotIdx = idx;
                CrtSlotTileView tile = new CrtSlotTileView(this, slotIdx + 1);
                tile.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        launchSlot(slotIdx);
                    }
                });
                tile.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        hapticTick();
                        showAssignSlotDialog(slotIdx);
                        return true;
                    }
                });
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (col > 0) tLp.leftMargin = dp(4);
                row.addView(tile, tLp);
                slotTiles[slotIdx] = tile;
                idx++;
            }
            gridWrap.addView(row, rowLp);
        }
        homeContainer.addView(gridWrap, gridLp);

        // 3. Bottom CRT Command Deck ([0] APKI | [*] LATARKA | [#] DŹWIĘK | [⚙])
        LinearLayout botBar = new LinearLayout(this);
        botBar.setOrientation(LinearLayout.HORIZONTAL);
        botBar.setPadding(dp(5), dp(2), dp(5), dp(5));
        LinearLayout.LayoutParams botLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));

        btnAllApps = makeCmdButton("[0] APKI");
        btnAllApps.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hapticTick(); openDrawer(); }
        });

        btnTorch = makeCmdButton("[*] LAT");
        btnTorch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleTorch(); }
        });

        btnRinger = makeCmdButton("[#] DŹW");
        btnRinger.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleRingerMode(); }
        });

        btnSettings = makeCmdButton("⚙");
        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hapticTick(); showSettingsDialog(); }
        });

        botBar.addView(btnAllApps, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.35f));
        LinearLayout.LayoutParams lpT = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f);
        lpT.leftMargin = dp(4);
        botBar.addView(btnTorch, lpT);
        LinearLayout.LayoutParams lpR = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f);
        lpR.leftMargin = dp(4);
        botBar.addView(btnRinger, lpR);
        LinearLayout.LayoutParams lpS = new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT);
        lpS.leftMargin = dp(4);
        botBar.addView(btnSettings, lpS);

        homeContainer.addView(botBar, botLp);
    }

    private TextView makeCmdButton(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTypeface(LauncherConfig.getPixelFont(this), Typeface.BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setGravity(Gravity.CENTER);
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setSingleLine(true);
        return tv;
    }

    private void buildDrawerUi() {
        drawerContainer = new LinearLayout(this);
        drawerContainer.setOrientation(LinearLayout.VERTICAL);

        // Header bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(6), dp(8), dp(6));

        drawerTitle = new TextView(this);
        drawerTitle.setTypeface(LauncherConfig.getPixelFont(this), Typeface.BOLD);
        drawerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        drawerTitle.setText("USPF·KATALOG");
        top.addView(drawerTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        drawerBackBtn = makeCmdButton("[✕] WRÓĆ");
        drawerBackBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        drawerBackBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hapticTick(); closeDrawer(); }
        });
        top.addView(drawerBackBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        drawerContainer.addView(top);

        // Filter search input
        drawerSearch = new EditText(this);
        drawerSearch.setHint("SZUKAJ APLIKACJI...");
        drawerSearch.setTypeface(LauncherConfig.getPixelFont(this));
        drawerSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        drawerSearch.setSingleLine(true);
        drawerSearch.setPadding(dp(10), dp(7), dp(10), dp(7));
        drawerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshDrawerFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.setMargins(dp(6), dp(2), dp(6), dp(4));
        drawerContainer.addView(drawerSearch, sLp);

        // App list
        drawerList = new ListView(this);
        drawerList.setDividerHeight(dp(1));
        drawerAdapter = new DrawerAdapter();
        drawerList.setAdapter(drawerAdapter);
        drawerList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < filteredApps.size()) {
                    hapticTick();
                    AppRepo.AppEntry e = filteredApps.get(position);
                    closeDrawer();
                    AppRepo.launch(HomeActivity.this, e);
                }
            }
        });
        drawerList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < filteredApps.size()) {
                    hapticTick();
                    showAppActionsDialog(filteredApps.get(position));
                    return true;
                }
                return false;
            }
        });
        drawerContainer.addView(drawerList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void applyThemeColors() {
        LauncherConfig.Palette pal = LauncherConfig.getPalette(this);
        Window w = getWindow();
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(pal.bg);
            w.setNavigationBarColor(pal.bg);
        }
        rootContainer.setBackgroundColor(pal.bg);
        homeContainer.setBackgroundColor(pal.bg);
        drawerContainer.setBackgroundColor(pal.bg);

        styleCmdButton(btnAllApps, pal, false);
        styleCmdButton(btnTorch, pal, torchOn);
        styleCmdButton(btnRinger, pal, false);
        styleCmdButton(btnSettings, pal, false);
        styleCmdButton(drawerBackBtn, pal, false);

        drawerTitle.setTextColor(pal.bright);
        drawerSearch.setTextColor(pal.bright);
        drawerSearch.setHintTextColor(pal.dim);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(pal.panelBg);
        searchBg.setStroke(dp(1), pal.primary);
        drawerSearch.setBackground(searchBg);

        if (hudBanner != null) hudBanner.invalidate();
        for (int i = 0; i < 9; i++) {
            if (slotTiles[i] != null) slotTiles[i].invalidate();
        }
        if (drawerAdapter != null) drawerAdapter.notifyDataSetChanged();
    }

    private void styleCmdButton(TextView tv, LauncherConfig.Palette pal, boolean active) {
        if (tv == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(active ? pal.focusBg : pal.panelBg);
        bg.setStroke(dp(active ? 2 : 1), active ? pal.accent : pal.primary);
        tv.setBackground(bg);
        tv.setTextColor(active ? pal.accent : pal.bright);
    }

    private void reloadAppsAsync() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                AppRepo.reloadSync(HomeActivity.this);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        refreshPinnedSlots();
                        refreshDrawerFilter();
                    }
                });
            }
        }).start();
    }

    private void refreshPinnedSlots() {
        AppRepo.AppEntry[] slots = AppRepo.resolvePinnedSlots(this);
        for (int i = 0; i < 9; i++) {
            if (slotTiles[i] != null) {
                slotTiles[i].setAppEntry(slots[i]);
            }
        }
    }

    private void refreshDrawerFilter() {
        String q = (drawerSearch != null && drawerSearch.getText() != null)
                ? drawerSearch.getText().toString().trim().toLowerCase(Locale.getDefault()) : "";
        Set<String> hidden = LauncherConfig.getHiddenPackages(this);
        List<AppRepo.AppEntry> all = AppRepo.getAll();
        filteredApps.clear();
        for (int i = 0; i < all.size(); i++) {
            AppRepo.AppEntry e = all.get(i);
            if (!showHiddenInDrawer && hidden.contains(e.pkg)) continue;
            if (q.isEmpty() || e.label.toLowerCase(Locale.getDefault()).contains(q)
                    || e.pkg.toLowerCase(Locale.US).contains(q)) {
                filteredApps.add(e);
            }
        }
        if (drawerTitle != null) {
            drawerTitle.setText("USPF·KATALOG (" + filteredApps.size() + ")");
        }
        if (drawerAdapter != null) drawerAdapter.notifyDataSetChanged();
    }

    private void openDrawer() {
        drawerOpen = true;
        drawerSearch.setText("");
        refreshDrawerFilter();
        homeContainer.setVisibility(View.GONE);
        drawerContainer.setVisibility(View.VISIBLE);
        drawerList.requestFocus();
    }

    private void closeDrawer() {
        drawerOpen = false;
        drawerContainer.setVisibility(View.GONE);
        homeContainer.setVisibility(View.VISIBLE);
        if (slotTiles[4] != null) slotTiles[4].requestFocus();
    }

    private void launchSlot(int slotIdx) {
        if (slotIdx < 0 || slotIdx >= 9 || slotTiles[slotIdx] == null) return;
        hapticTick();
        AppRepo.AppEntry e = slotTiles[slotIdx].getAppEntry();
        if (e != null) {
            AppRepo.launch(this, e);
        } else {
            showAssignSlotDialog(slotIdx);
        }
    }

    private void showAssignSlotDialog(final int slotIdx) {
        final List<AppRepo.AppEntry> all = AppRepo.getAll();
        if (all.isEmpty()) return;
        String[] names = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            names[i] = all.get(i).label;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Skrót klawisza [" + (slotIdx + 1) + "]")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LauncherConfig.setSlotPackage(HomeActivity.this, slotIdx, all.get(which).pkg);
                        refreshPinnedSlots();
                        Toast.makeText(HomeActivity.this,
                                "[" + (slotIdx + 1) + "] → " + all.get(which).label, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void showAppActionsDialog(final AppRepo.AppEntry e) {
        final Set<String> hidden = LauncherConfig.getHiddenPackages(this);
        final boolean isHidden = hidden.contains(e.pkg);
        String[] opts = new String[]{
                "Przypisz do klawisza [1–9]",
                isHidden ? "Odkryj w katalogu" : "Ukryj w katalogu",
                "Informacje o aplikacji (System)"
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(e.label)
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            pickSlotNumberForApp(e);
                        } else if (which == 1) {
                            LauncherConfig.toggleHiddenPackage(HomeActivity.this, e.pkg);
                            refreshDrawerFilter();
                        } else if (which == 2) {
                            try {
                                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                                i.setData(Uri.parse("package:" + e.pkg));
                                startActivity(i);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                })
                .show();
    }

    private void pickSlotNumberForApp(final AppRepo.AppEntry e) {
        String[] slotLabels = new String[9];
        for (int i = 0; i < 9; i++) {
            AppRepo.AppEntry cur = slotTiles[i] != null ? slotTiles[i].getAppEntry() : null;
            slotLabels[i] = "[" + (i + 1) + "] " + (cur != null ? cur.label : "(pusty)");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Przypisz „" + e.label + "” do:")
                .setItems(slotLabels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LauncherConfig.setSlotPackage(HomeActivity.this, which, e.pkg);
                        refreshPinnedSlots();
                        Toast.makeText(HomeActivity.this,
                                "[" + (which + 1) + "] → " + e.label, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showSettingsDialog() {
        String curPal = LauncherConfig.PALETTE_NAMES[LauncherConfig.getPaletteIndex(this)];
        boolean scan = LauncherConfig.isScanlinesEnabled(this);
        boolean mono = LauncherConfig.isMonoIconsEnabled(this);
        String[] items = new String[]{
                "Paleta CRT: " + curPal,
                "Linie CRT (Scanlines): " + (scan ? "WŁ" : "WYŁ"),
                "Ikony: " + (mono ? "FOSFOR (Monochrom)" : "ORYGINALNE (Kolor)"),
                "Ukryte aplikacje: " + (showHiddenInDrawer ? "WIDOCZNE" : "UKRYTE"),
                "Zmień domyślny Launcher (Android)",
                "Ustawienia telefonu"
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("USPF-97 · USTAWIENIA")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showPalettePicker();
                        } else if (which == 1) {
                            LauncherConfig.setScanlinesEnabled(HomeActivity.this, !scan);
                            applyThemeColors();
                        } else if (which == 2) {
                            LauncherConfig.setMonoIconsEnabled(HomeActivity.this, !mono);
                            applyThemeColors();
                        } else if (which == 3) {
                            showHiddenInDrawer = !showHiddenInDrawer;
                            refreshDrawerFilter();
                            Toast.makeText(HomeActivity.this,
                                    showHiddenInDrawer ? "Ukryte aplikacje widoczne" : "Ukryte aplikacje schowane",
                                    Toast.LENGTH_SHORT).show();
                        } else if (which == 4) {
                            try {
                                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                            } catch (Exception e) {
                                startActivity(new Intent(Settings.ACTION_SETTINGS));
                            }
                        } else if (which == 5) {
                            startActivity(new Intent(Settings.ACTION_SETTINGS));
                        }
                    }
                })
                .setNegativeButton("Zamknij", null)
                .show();
    }

    private void showPalettePicker() {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Wybierz fosfor CRT")
                .setItems(LauncherConfig.PALETTE_NAMES, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LauncherConfig.setPaletteIndex(HomeActivity.this, which);
                        applyThemeColors();
                    }
                })
                .show();
    }

    private void initTorchCamera() {
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lens = cc.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash) && lens != null && lens == CameraCharacteristics.LENS_FACING_BACK) {
                    torchCameraId = id;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void toggleTorch() {
        hapticTick();
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (cm != null && torchCameraId != null) {
                torchOn = !torchOn;
                cm.setTorchMode(torchCameraId, torchOn);
                if (hudBanner != null) hudBanner.setTorchOn(torchOn);
                updateBottomBarLabels();
                applyThemeColors();
            }
        } catch (Exception e) {
            torchOn = false;
            Toast.makeText(this, "Brak dostępu do latarki", Toast.LENGTH_SHORT).show();
        }
    }

    private void cycleRingerMode() {
        hapticTick();
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            int cur = am.getRingerMode();
            int next;
            if (cur == AudioManager.RINGER_MODE_NORMAL) next = AudioManager.RINGER_MODE_VIBRATE;
            else if (cur == AudioManager.RINGER_MODE_VIBRATE) next = AudioManager.RINGER_MODE_SILENT;
            else next = AudioManager.RINGER_MODE_NORMAL;
            am.setRingerMode(next);
            if (hudBanner != null) hudBanner.refreshTelemetry(false);
            updateBottomBarLabels();
        } catch (Exception e) {
            Toast.makeText(this, "Zmień profil w Ustawieniach (DND)", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateBottomBarLabels() {
        if (btnTorch != null) {
            btnTorch.setText(torchOn ? "[*] WŁ" : "[*] LAT");
        }
        if (btnRinger != null) {
            String tag = "[#] DŹW";
            try {
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    int rm = am.getRingerMode();
                    if (rm == AudioManager.RINGER_MODE_VIBRATE) tag = "[#] WIB";
                    else if (rm == AudioManager.RINGER_MODE_SILENT) tag = "[#] CICH";
                }
            } catch (Exception ignored) {
            }
            btnRinger.setText(tag);
        }
    }

    private void hapticTick() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(18, 90));
            }
        } catch (Exception ignored) {
        }
    }

    // --- PHYSICAL FLIP-PHONE KEYPAD & D-PAD HANDLER ---
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (drawerOpen) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                closeDrawer();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        // Physical keypad 1..9 instant speed-dial launch!
        if (keyCode >= KeyEvent.KEYCODE_1 && keyCode <= KeyEvent.KEYCODE_9) {
            launchSlot(keyCode - KeyEvent.KEYCODE_1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_0) {
            hapticTick();
            openDrawer();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            toggleTorch();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_POUND) {
            cycleRingerMode();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            hapticTick();
            showSettingsDialog();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CALL) {
            launchSlot(0); // Dialer
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true; // Never exit home screen on Back
        }
        return super.onKeyDown(keyCode, event);
    }

    private class DrawerAdapter extends BaseAdapter {
        @Override public int getCount() { return filteredApps.size(); }
        @Override public Object getItem(int position) { return filteredApps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            ImageView iv;
            TextView tv;
            if (convertView == null) {
                row = new LinearLayout(HomeActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(7), dp(10), dp(7));

                iv = new ImageView(HomeActivity.this);
                iv.setId(1001);
                row.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));

                tv = new TextView(HomeActivity.this);
                tv.setId(1002);
                tv.setTypeface(LauncherConfig.getPixelFont(HomeActivity.this), Typeface.BOLD);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tLp.leftMargin = dp(10);
                row.addView(tv, tLp);
            } else {
                row = (LinearLayout) convertView;
                iv = row.findViewById(1001);
                tv = row.findViewById(1002);
            }

            LauncherConfig.Palette pal = LauncherConfig.getPalette(HomeActivity.this);
            AppRepo.AppEntry e = filteredApps.get(position);
            row.setBackgroundColor((position & 1) == 0 ? pal.bg : pal.panelBg);
            Bitmap bmp = AppRepo.getDisplayIcon(HomeActivity.this, e);
            if (bmp != null) iv.setImageBitmap(bmp);
            else iv.setImageDrawable(null);

            tv.setText(e.label.toUpperCase(Locale.getDefault()));
            tv.setTextColor(pal.primary);
            return row;
        }
    }
}
