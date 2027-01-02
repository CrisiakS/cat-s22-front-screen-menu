package com.cats22.covernotifier;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.os.Bundle;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * Full-screen Escape '97 CRT Offline Map Explorer for the Cat S22 Flip main screen!
 * - Touch-drag OR physical D-Pad pan across ALL downloaded .c22map regions.
 * - Zoom from 45m (house/footpath detail) up to 3.5km (whole city/region overview).
 * - One-tap "◆ CEL TU" locks the red Cover GPS target + computes offline A* route!
 * - One-tap "↓ POBIERZ TU" downloads an additional offline .c22map tile around the panned spot!
 */
public class CoverMapBrowserActivity extends Activity {
    private static final float[] RADII_M = {45f, 95f, 200f, 450f, 900f, 1800f, 3500f};

    private double camLat = 51.3512;
    private double camLon = 19.6263;
    private double userLat = Double.NaN;
    private double userLon = Double.NaN;
    private int zoomIdx = 2; // 200m
    private String centerStreet = "";
    private boolean busyDl = false;

    private MapCanvasView mapView;
    private TextView infoBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CoverGpsEngine.loadSettings(this);
        OfflineVectorMap.ensureLoadedAsync(this, new Runnable() {
            @Override
            public void run() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (mapView != null) {
                            updateCenterInfo();
                            mapView.invalidate();
                        }
                    }
                });
            }
        });

        Location best = CoverGpsEngine.getBestLastKnownLocation(this);
        if (best != null) {
            userLat = best.getLatitude();
            userLon = best.getLongitude();
            camLat = userLat;
            camLon = userLon;
        } else if (CoverGpsEngine.hasFix) {
            userLat = CoverGpsEngine.lat;
            userLon = CoverGpsEngine.lon;
            camLat = userLat;
            camLon = userLon;
        } else {
            List<OfflineVectorMap.MapRegion> regs = OfflineVectorMap.getUserRegions(this);
            if (!regs.isEmpty()) {
                camLat = regs.get(0).centerLat();
                camLon = regs.get(0).centerLon();
            } else {
                camLat = 40.7145;
                camLon = -74.0065;
            }
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000603);

        mapView = new MapCanvasView(this);
        root.addView(mapView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Top HUD info strip
        infoBar = new TextView(this);
        infoBar.setBackgroundColor(0xDD000A05);
        infoBar.setTextColor(0xFF33FF66);
        infoBar.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        infoBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        infoBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        root.addView(infoBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Right floating zoom buttons (+ / -)
        LinearLayout zoomCol = new LinearLayout(this);
        zoomCol.setOrientation(LinearLayout.VERTICAL);
        zoomCol.setPadding(0, 0, dp(6), 0);
        Button zIn = makeMiniBtn("+", 0xDD082614, 0xFF33FF66);
        zIn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stepZoom(-1); }
        });
        Button zOut = makeMiniBtn("−", 0xDD082614, 0xFF33FF66);
        zOut.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stepZoom(1); }
        });
        LinearLayout.LayoutParams zLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        zLp.bottomMargin = dp(6);
        zoomCol.addView(zIn, zLp);
        zoomCol.addView(zOut, new LinearLayout.LayoutParams(dp(38), dp(38)));
        FrameLayout.LayoutParams zColLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        root.addView(zoomCol, zColLp);

        // Bottom tactical action bar
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setBackgroundColor(0xE6000A05);
        bottom.setPadding(dp(4), dp(5), dp(4), dp(5));

        Button targetBtn = makeMiniBtn(Lang.t(this, "gps", "browser_btn_target"), 0xFF3A0C0E, 0xFFFF8888);
        targetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String lbl = !centerStreet.isEmpty() ? centerStreet : Lang.t(CoverMapBrowserActivity.this, "gps", "browser_target_default");
                CoverGpsEngine.setWaypoint(CoverMapBrowserActivity.this, camLat, camLon, lbl);
                RetroSound.hapticMenu(CoverMapBrowserActivity.this);
                Toast.makeText(CoverMapBrowserActivity.this, Lang.tf(CoverMapBrowserActivity.this, "gps", "browser_target_set", lbl), Toast.LENGTH_SHORT).show();
                mapView.invalidate();
            }
        });

        Button meBtn = makeMiniBtn(Lang.t(this, "gps", "browser_btn_me"), 0xFF0A2414, 0xFF8CFFAA);
        meBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Double.isNaN(userLat)) {
                    camLat = userLat;
                    camLon = userLon;
                    updateCenterInfo();
                    mapView.invalidate();
                }
            }
        });

        Button dlHereBtn = makeMiniBtn(Lang.t(this, "gps", "browser_btn_dl"), 0xFF0B2230, 0xFF7DD3FC);
        dlHereBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (busyDl) return;
                busyDl = true;
                String name = Lang.tf(CoverMapBrowserActivity.this, "gps", "browser_sector", camLat);
                infoBar.setText(Lang.t(CoverMapBrowserActivity.this, "gps", "browser_dl_6km"));
                OfflineMapDownloader.downloadAroundPoint(CoverMapBrowserActivity.this, name, camLat, camLon, 6.0,
                        new OfflineMapDownloader.Callback() {
                            @Override
                            public void onProgress(final String msg) {
                                runOnUiThread(new Runnable() {
                                    @Override public void run() { infoBar.setText(msg); }
                                });
                            }
                            @Override
                            public void onFinished(final boolean ok, final String msg) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        busyDl = false;
                                        Toast.makeText(CoverMapBrowserActivity.this, msg, Toast.LENGTH_LONG).show();
                                        updateCenterInfo();
                                        mapView.invalidate();
                                    }
                                });
                            }
                        });
            }
        });

        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        bLp.leftMargin = dp(2);
        bLp.rightMargin = dp(2);
        bottom.addView(targetBtn, bLp);
        bottom.addView(meBtn, new LinearLayout.LayoutParams(dp(52), dp(36)));
        bottom.addView(dlHereBtn, bLp);

        root.addView(bottom, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        setContentView(root);
        updateCenterInfo();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        double panM = RADII_M[zoomIdx] * 0.35;
        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(camLat)));
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            camLat += panM / 111320.0;
            updateCenterInfo(); mapView.invalidate(); return true;
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            camLat -= panM / 111320.0;
            updateCenterInfo(); mapView.invalidate(); return true;
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            camLon -= panM / (111320.0 * cosLat);
            updateCenterInfo(); mapView.invalidate(); return true;
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            camLon += panM / (111320.0 * cosLat);
            updateCenterInfo(); mapView.invalidate(); return true;
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            stepZoom(-1); return true;
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            stepZoom(1); return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void stepZoom(int delta) {
        zoomIdx = Math.max(0, Math.min(RADII_M.length - 1, zoomIdx + delta));
        updateCenterInfo();
        mapView.invalidate();
    }

    private void updateCenterInfo() {
        if (busyDl || infoBar == null) return;
        OfflineVectorMap.MapRegion reg = OfflineVectorMap.findRegionFor(this, camLat, camLon);
        centerStreet = (reg != null) ? OfflineVectorMap.findNearestStreet(reg, camLat, camLon, 90.0) : "";
        String rLabel = RADII_M[zoomIdx] >= 1000f
                ? String.format(Locale.US, "%.1fkm", RADII_M[zoomIdx] / 1000f)
                : Math.round(RADII_M[zoomIdx]) + "m";
        String dist = "";
        if (!Double.isNaN(userLat)) {
            float[] res = new float[1];
            Location.distanceBetween(userLat, userLon, camLat, camLon, res);
            dist = " · " + CoverGpsEngine.formatDistance(res[0]);
        }
        String place = !centerStreet.isEmpty() ? centerStreet : (reg != null ? reg.name : Lang.t(this, "gps", "browser_off_map"));
        infoBar.setText("N↑ " + rLabel + dist + "  |  " + place);
    }

    private class MapCanvasView extends View {
        private final Paint fillP = new Paint();
        private final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint txtP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private float lastTx, lastTy;
        private boolean isDragging = false;
        private long lastDragDrawMs = 0L;

        MapCanvasView(Context ctx) {
            super(ctx);
            lineP.setStyle(Paint.Style.STROKE);
            lineP.setStrokeCap(Paint.Cap.ROUND);
            lineP.setStrokeJoin(Paint.Join.ROUND);
            try {
                txtP.setTypeface(Typeface.createFromAsset(ctx.getAssets(), "fonts/pixel.ttf"));
            } catch (Exception e) {
                txtP.setTypeface(Typeface.MONOSPACE);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getAction();
            if (act == MotionEvent.ACTION_DOWN) {
                lastTx = e.getX();
                lastTy = e.getY();
                isDragging = true;
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dx = e.getX() - lastTx;
                float dy = e.getY() - lastTy;
                lastTx = e.getX();
                lastTy = e.getY();
                float minDim = Math.max(1f, Math.min(getWidth(), getHeight()));
                double mPerPx = (RADII_M[zoomIdx] * 2.0) / minDim;
                double cosLat = Math.max(0.15, Math.cos(Math.toRadians(camLat)));
                camLon -= (dx * mPerPx) / (111320.0 * cosLat);
                camLat += (dy * mPerPx) / 111320.0;
                long now = android.os.SystemClock.uptimeMillis();
                if (now - lastDragDrawMs >= 33L) {
                    lastDragDrawMs = now;
                    invalidate();
                }
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                isDragging = false;
                updateCenterInfo();
                invalidate();
                return true;
            }
            return super.onTouchEvent(e);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            fillP.setColor(0xFF000603);
            c.drawRect(0, 0, w, h, fillP);

            // Render onto crisp Escape '97 scaled coordinate space so all regions & buildings appear razor-sharp!
            float minDim = Math.min(w, h);
            float scale = minDim / 128f;
            float ox = (w - minDim) * 0.5f;
            float oy = (h - minDim) * 0.5f;

            c.save();
            c.translate(ox, oy);
            c.scale(scale, scale);

            // Subtle CRT grid
            fillP.setColor(0xFF082413);
            for (int g = -64; g <= 192; g += 24) {
                c.drawRect(g, -64, g + 0.8f, 192, fillP);
                c.drawRect(-64, g, 192, g + 0.8f, fillP);
            }

            // Render up to 2 overlapping downloaded regions with fastPan LOD during active finger drag!
            List<OfflineVectorMap.MapRegion> userRegs = OfflineVectorMap.getUserRegions(getContext());
            int drewCount = 0;
            for (int i = 0; i < userRegs.size() && drewCount < 2; i++) {
                OfflineVectorMap.MapRegion r = userRegs.get(i);
                if (r.contains(camLat, camLon)) {
                    OfflineVectorMap.renderWireframe(c, r, camLat, camLon, RADII_M[zoomIdx], fillP, lineP, txtP, isDragging);
                    drewCount++;
                }
            }
            if (drewCount == 0) {
                OfflineVectorMap.MapRegion demo = OfflineVectorMap.getDemoRegion(getContext());
                if (demo != null && demo.contains(camLat, camLon)) {
                    OfflineVectorMap.renderWireframe(c, demo, camLat, camLon, RADII_M[zoomIdx], fillP, lineP, txtP, isDragging);
                }
            }

            double cosCam = Math.max(0.15, Math.cos(Math.toRadians(camLat)));
            float pxPerM = 64f / Math.max(20f, RADII_M[zoomIdx]);
            int camLaE6 = (int) Math.round(camLat * 1_000_000.0);
            int camLoE6 = (int) Math.round(camLon * 1_000_000.0);
            float sx = (float) (0.111320 * cosCam * pxPerM);
            float sy = (float) (-0.111320 * pxPerM);

            // Active A* walking route if set
            if (CoverGpsEngine.hasWaypoint && CoverGpsEngine.activeRoute != null && CoverGpsEngine.activeRoute.latE6.length >= 2) {
                OfflineRouter.RouteResult rt = CoverGpsEngine.activeRoute;
                lineP.setColor(0xFFFF3B30);
                lineP.setStrokeWidth(1.8f);
                float rx0 = 64f + (rt.lonE6[0] - camLoE6) * sx;
                float ry0 = 64f + (rt.latE6[0] - camLaE6) * sy;
                for (int i = 1; i < rt.latE6.length; i++) {
                    float rx1 = 64f + (rt.lonE6[i] - camLoE6) * sx;
                    float ry1 = 64f + (rt.latE6[i] - camLaE6) * sy;
                    c.drawLine(rx0, ry0, rx1, ry1, lineP);
                    rx0 = rx1; ry0 = ry1;
                }
            }

            // Target diamond
            if (CoverGpsEngine.hasWaypoint) {
                float tx = 64f + (float) ((CoverGpsEngine.wpLon - camLon) * 111320.0 * cosCam * pxPerM);
                float ty = 64f + (float) (-(CoverGpsEngine.wpLat - camLat) * 111320.0 * pxPerM);
                lineP.setColor(0xFFFF2A2A); lineP.setStrokeWidth(1.6f);
                c.drawLine(tx, ty - 4.5f, tx + 4.5f, ty, lineP);
                c.drawLine(tx + 4.5f, ty, tx, ty + 4.5f, lineP);
                c.drawLine(tx, ty + 4.5f, tx - 4.5f, ty, lineP);
                c.drawLine(tx - 4.5f, ty, tx, ty - 4.5f, lineP);
            }

            // User's live position marker
            if (!Double.isNaN(userLat)) {
                float ux = 64f + (float) ((userLon - camLon) * 111320.0 * cosCam * pxPerM);
                float uy = 64f + (float) (-(userLat - camLat) * 111320.0 * pxPerM);
                fillP.setColor(0xFF33FF66);
                c.drawCircle(ux, uy, 3.0f, fillP);
                lineP.setColor(0xFFFFFFFF); lineP.setStrokeWidth(1f);
                c.drawCircle(ux, uy, 4.5f, lineP);
            }

            // Center crosshair reticle
            lineP.setColor(0xCCFF2A2A); lineP.setStrokeWidth(0.9f);
            c.drawLine(56, 64, 72, 64, lineP);
            c.drawLine(64, 56, 64, 72, lineP);
            c.drawCircle(64, 64, 5.5f, lineP);

            c.restore();
        }
    }

    private Button makeMiniBtn(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(fg);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        b.setAllCaps(false);
        b.setPadding(dp(4), 0, dp(4), 0);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(4));
        gd.setStroke(dp(1), 0xFF1F6638);
        b.setBackground(gd);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
