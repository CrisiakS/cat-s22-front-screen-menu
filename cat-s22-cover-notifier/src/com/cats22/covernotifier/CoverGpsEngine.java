package com.cats22.covernotifier;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.List;
import java.util.Locale;

/**
 * High-accuracy fused GNSS + Cellular/Wi-Fi location engine with:
 * - 100% offline A* walking route calculation along real streets & footpaths
 * - Optional gentle Snap-to-Road (map matching within 24m)
 * - Unlimited panning 3-button Radar Crosshair (X -> Y) to target anywhere on the offline map!
 * - Zero background battery drain outside MODE_GPS.
 */
public class CoverGpsEngine {
    public static final int PAGE_MAP_NORTH = 0;
    public static final int PAGE_TELEMETRY = 1;
    public static final int PAGE_PICK_X = 2;       // Panning browse/crosshair: East-West
    public static final int PAGE_PICK_Y = 3;       // Panning browse/crosshair: North-South
    public static final int PAGE_PICK_CONFIRM = 4; // Inspect panned spot: ● Set Target, + Keep Browsing, - Back to Me
    public static final int PAGE_OFFLINE = 5;      // Offline maps: Vol+ download area, Vol- browse
    public static final int PAGE_BROWSE = 6;       // Free map browsing: Vol± pan/zoom, ● cycles X -> Y -> ZOOM -> exit

    public static final float[] ZOOM_RADII_M = new float[]{45f, 95f, 200f, 450f, 1000f, 2200f, 5000f};

    // Free browse state
    public static volatile int browseAxis = 0; // 0 = X, 1 = Y, 2 = ZOOM

    // Cover-side "download my area" state
    public static volatile boolean downloadBusy = false;
    public static volatile String downloadMsg = "";
    public static volatile long downloadMsgAt = 0L;

    // Live walking breadcrumb trail (up to 400 accurate points, >= 4.5m spacing)
    public static final int MAX_TRAIL_PTS = 400;
    public static final int[] trailLatE6 = new int[MAX_TRAIL_PTS];
    public static final int[] trailLonE6 = new int[MAX_TRAIL_PTS];
    public static volatile int trailCount = 0;
    private static double lastTrailLat = Double.NaN;
    private static double lastTrailLon = Double.NaN;

    public static volatile boolean active = false;
    public static volatile boolean hasFix = false;
    public static volatile boolean waitingFreshFix = false;
    private static volatile long gpsStartedElapsedMs = 0L;
    public static volatile boolean isGpsLocked = false;
    public static volatile String fixSource = "GPS";
    public static volatile double rawLat = 40.7128;
    public static volatile double rawLon = -74.0060;
    public static volatile double lat = 40.7128; // Displayed lat (snapped to road if snapToRoadEnabled)
    public static volatile double lon = -74.0060;
    public static volatile boolean snapToRoadEnabled = true;
    public static volatile boolean isCurrentlySnapped = false;
    public static volatile float accuracyM = 9999f;
    public static volatile float speedKmh = 0f;
    public static volatile double altitudeM = 0.0;
    public static volatile float headingDeg = 0f;
    public static volatile int satsUsed = 0;
    public static volatile int satsVisible = 0;
    public static volatile String nearestStreet = "";
    public static volatile String activeRegionName = "MANHATTAN '97";
    public static volatile boolean usingDemoMap = true;
    public static volatile String statusMsg = "GPS...";

    public static volatile int zoomIndex = 1; // 95m default walking scale
    public static volatile int viewPage = PAGE_MAP_NORTH;

    // Unlimited panning 3-button Radar Crosshair state
    public static volatile double pickCamLat = 40.7128;
    public static volatile double pickCamLon = -74.0060;
    public static volatile int pickX = 64;
    public static volatile int pickY = 64;
    public static volatile String pickStreetName = "";

    // Persistent Target Beacon + 100% Offline A* Walking Route
    public static volatile boolean hasWaypoint = false;
    public static volatile double wpLat = 0.0;
    public static volatile double wpLon = 0.0;
    public static volatile String wpLabel = "CEL";
    public static volatile OfflineRouter.RouteResult activeRoute = null;
    public static volatile boolean routeComputing = false;

    private static final String PREFS = "cover_gps_prefs";
    private static LocationManager locMgr = null;
    private static Context appCtxRef = null;
    private static long lastAccurateFixElapsedMs = 0L;
    private static long lastStreetLookupMs = 0L;
    private static long lastRouteCalcMs = 0L;
    private static double lastRouteStartLat = Double.NaN;
    private static double lastRouteStartLon = Double.NaN;
    private static double prevCourseLat = Double.NaN;
    private static double prevCourseLon = Double.NaN;
    private static boolean gnssRegistered = false;

    private static final LocationListener locListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location loc) {
            if (loc == null) return;
            processFix(loc, false);
        }

        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
    };

    private static final GnssStatus.Callback gnssCallback = new GnssStatus.Callback() {
        @Override
        public void onSatelliteStatusChanged(GnssStatus status) {
            if (status == null) return;
            int total = status.getSatelliteCount();
            int used = 0;
            for (int i = 0; i < total; i++) {
                if (status.usedInFix(i)) used++;
            }
            satsVisible = total;
            satsUsed = used;
        }
    };

    public static Location getBestLastKnownLocation(Context ctx) {
        LocationManager lm = (LocationManager) ctx.getApplicationContext().getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        String[] providers = new String[]{"fused", LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.NETWORK_PROVIDER};
        Location best = null;
        double bestScore = Double.MAX_VALUE;
        long nowMs = System.currentTimeMillis();
        for (String prov : providers) {
            try {
                Location l = lm.getLastKnownLocation(prov);
                if (l == null) continue;
                long ageSec = Math.max(0L, (nowMs - l.getTime()) / 1000L);
                if (ageSec > 7200L) continue;
                float acc = l.hasAccuracy() ? l.getAccuracy() : 200f;
                double score = acc + ageSec * 0.5;
                if (score < bestScore) {
                    bestScore = score;
                    best = l;
                }
            } catch (Exception ignored) {
            }
        }
        return best;
    }

    public static void loadSettings(Context ctx) {
        if (ctx == null) return;
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        snapToRoadEnabled = p.getBoolean("snap_road", true);
        hasWaypoint = p.getBoolean("has_wp", false);
        wpLabel = p.getString("wp_lbl", Lang.t(ctx, "gps", "target_default"));
        try {
            wpLat = Double.parseDouble(p.getString("wp_lat", "0"));
            wpLon = Double.parseDouble(p.getString("wp_lon", "0"));
        } catch (Exception ignored) {
            hasWaypoint = false;
        }
    }

    public static void setSnapToRoad(Context ctx, boolean enabled) {
        snapToRoadEnabled = enabled;
        if (ctx != null) {
            ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean("snap_road", enabled).apply();
            applyRoadSnap(ctx);
        }
    }

    public static synchronized void start(Context ctx) {
        appCtxRef = ctx.getApplicationContext();
        loadSettings(appCtxRef);
        OfflineVectorMap.ensureLoaded(appCtxRef);

        if (active) return;
        active = true;
        isGpsLocked = false;
        waitingFreshFix = true;
        gpsStartedElapsedMs = SystemClock.elapsedRealtime();
        statusMsg = Lang.t(appCtxRef, "gps", "searching_gps");
        fixSource = Lang.t(appCtxRef, "gps", "searching");

        try {
            Intent svc = new Intent(appCtxRef, CoverCameraService.class);
            svc.setAction(CoverCameraService.ACTION_GPS);
            appCtxRef.startForegroundService(svc);
        } catch (Exception ignored) {
        }

        locMgr = (LocationManager) appCtxRef.getSystemService(Context.LOCATION_SERVICE);
        if (locMgr == null) {
            statusMsg = Lang.t(appCtxRef, "gps", "no_gps_module");
            return;
        }

        try {
            Location bestLast = getBestLastKnownLocation(appCtxRef);
            if (bestLast != null) {
                processFix(bestLast, true);
            } else {
                OfflineVectorMap.MapRegion custom = getFirstUserRegion(appCtxRef);
                if (custom != null) {
                    rawLat = lat = custom.centerLat();
                    rawLon = lon = custom.centerLon();
                    activeRegionName = custom.name;
                    usingDemoMap = false;
                } else {
                    rawLat = lat = 40.7145;
                    rawLon = lon = -74.0065;
                    activeRegionName = "MANHATTAN '97";
                    usingDemoMap = true;
                }
                hasFix = false;
                accuracyM = 9999f;
            }

            if (hasWaypoint) {
                recomputeRouteAsync(appCtxRef, true);
            }

            List<String> allProvs = locMgr.getAllProviders();
            if (allProvs != null) {
                if (allProvs.contains(LocationManager.GPS_PROVIDER) && locMgr.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locMgr.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener, Looper.getMainLooper());
                    requestOneShotApi30(LocationManager.GPS_PROVIDER);
                }
                if (allProvs.contains("fused")) {
                    try {
                        locMgr.requestLocationUpdates("fused", 1500L, 0f, locListener, Looper.getMainLooper());
                        requestOneShotApi30("fused");
                    } catch (Throwable ignored) {}
                }
                if (allProvs.contains(LocationManager.NETWORK_PROVIDER) && locMgr.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    locMgr.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 0f, locListener, Looper.getMainLooper());
                    requestOneShotApi30(LocationManager.NETWORK_PROVIDER);
                }
                if (allProvs.contains(LocationManager.PASSIVE_PROVIDER)) {
                    try {
                        locMgr.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 1500L, 0f, locListener, Looper.getMainLooper());
                    } catch (Throwable ignored) {}
                }
            }
            try {
                locMgr.registerGnssStatusCallback(gnssCallback, new Handler(Looper.getMainLooper()));
                gnssRegistered = true;
            } catch (Exception ignored) {
            }
        } catch (SecurityException se) {
            statusMsg = Lang.t(appCtxRef, "gps", "no_gps_perm");
        } catch (Throwable e) {
            statusMsg = Lang.t(appCtxRef, "gps", "gps_err");
        }
    }

    /** API 30+ one-shot fresh fix trigger (safely skipped on Android 8-10 flips to avoid NoSuchMethodError). */
    private static void requestOneShotApi30(String provider) {
        if (android.os.Build.VERSION.SDK_INT < 30 || locMgr == null || appCtxRef == null) return;
        try {
            locMgr.getCurrentLocation(provider, null, appCtxRef.getMainExecutor(), new java.util.function.Consumer<Location>() {
                @Override public void accept(Location l) {
                    if (active && l != null) processFix(l, false);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void stop(Context ctx) {
        if (!active) return;
        active = false;
        waitingFreshFix = false;
        if (locMgr != null) {
            try { locMgr.removeUpdates(locListener); } catch (Exception ignored) {}
            if (gnssRegistered) {
                try { locMgr.unregisterGnssStatusCallback(gnssCallback); } catch (Exception ignored) {}
                gnssRegistered = false;
            }
        }
        try {
            Context c = (ctx != null) ? ctx.getApplicationContext() : appCtxRef;
            if (c != null && !CoverCameraController.isOpen && !CoverModules.recording) {
                c.stopService(new Intent(c, CoverCameraService.class));
            }
        } catch (Exception ignored) {
        }
    }

    private static void processFix(Location loc, boolean isCachedSeed) {
        long now = SystemClock.elapsedRealtime();
        String prov = loc.getProvider() != null ? loc.getProvider() : "";
        boolean fromGps = LocationManager.GPS_PROVIDER.equals(prov);
        boolean fromFused = "fused".equals(prov);
        boolean fromNet = LocationManager.NETWORK_PROVIDER.equals(prov);

        float acc = loc.hasAccuracy() ? Math.max(2f, loc.getAccuracy()) : (fromGps ? 25f : 400f);
        long ageAccurateSec = (lastAccurateFixElapsedMs > 0L) ? Math.max(0L, (now - lastAccurateFixElapsedMs) / 1000L) : 9999L;
        float currentEffectiveAcc = hasFix ? (accuracyM + ageAccurateSec * 1.2f) : 9999f;

        if (hasFix && !isCachedSeed) {
            if (fromNet && acc > 150f && accuracyM < acc * 0.8f) return;
            if (acc > Math.max(90f, currentEffectiveAcc * 2.2f) && ageAccurateSec < 120L) return;
        }

        double newLat = loc.getLatitude();
        double newLon = loc.getLongitude();

        if (!hasFix || isCachedSeed || acc < currentEffectiveAcc * 0.65f) {
            rawLat = newLat;
            rawLon = newLon;
            accuracyM = acc;
        } else {
            double wNew = 1.0 / (acc * acc);
            double wCur = 1.0 / (currentEffectiveAcc * currentEffectiveAcc);
            double alpha = wNew / (wNew + wCur);
            float spd = loc.hasSpeed() ? loc.getSpeed() : 0f;
            if (acc <= 30f && spd > 0.8f) alpha = Math.max(alpha, 0.72);
            else if (acc <= 45f) alpha = Math.max(alpha, 0.45);
            else alpha = Math.min(alpha, 0.25);

            rawLat = rawLat + alpha * (newLat - rawLat);
            rawLon = rawLon + alpha * (newLon - rawLon);
            accuracyM = (float) (accuracyM * (1.0 - alpha) + acc * alpha);
        }

        hasFix = true;
        if (acc <= 65f) lastAccurateFixElapsedMs = now;
        // Clear the "Acquiring GPS..." banner the exact moment a REAL fresh fix arrives (never on old cached seed!)
        if (!isCachedSeed) {
            waitingFreshFix = false;
        }
        if (fromGps || (fromFused && acc <= 45f)) isGpsLocked = true;

        if (fromGps) fixSource = "GPS";
        else if (fromFused) fixSource = "FUS";
        else fixSource = "CEL";

        if (loc.hasAltitude() && (fromGps || fromFused || altitudeM == 0.0)) {
            altitudeM = loc.getAltitude();
        }
        if (loc.hasSpeed() && (fromGps || fromFused)) {
            float spdMs = loc.getSpeed();
            speedKmh = (spdMs < 0.35f) ? 0f : (spdMs * 3.6f);
        }

        // Apply optional gentle Snap-to-Road
        applyRoadSnap(appCtxRef);

        if (acc <= 50f) {
            if (loc.hasBearing() && loc.hasSpeed() && loc.getSpeed() >= 0.65f) {
                headingDeg = smoothAngle(headingDeg, loc.getBearing(), 0.45f);
            } else if (!Double.isNaN(prevCourseLat)) {
                float[] res = new float[2];
                Location.distanceBetween(prevCourseLat, prevCourseLon, lat, lon, res);
                if (res[0] >= 3.5f) {
                    float b = (res[1] + 360f) % 360f;
                    headingDeg = smoothAngle(headingDeg, b, 0.4f);
                    prevCourseLat = lat;
                    prevCourseLon = lon;
                }
            } else {
                prevCourseLat = lat;
                prevCourseLon = lon;
            }
        }

        statusMsg = String.format(Locale.US, "%s ±%.0fm", fixSource, accuracyM);

        if (!isCachedSeed && acc <= 30f && (fromGps || fromFused)) {
            boolean addPt = false;
            if (Double.isNaN(lastTrailLat)) {
                addPt = true;
            } else {
                float[] td = new float[1];
                Location.distanceBetween(lastTrailLat, lastTrailLon, lat, lon, td);
                if (td[0] >= 4.5f) addPt = true;
            }
            if (addPt) {
                lastTrailLat = lat;
                lastTrailLon = lon;
                int laE6 = (int) Math.round(lat * 1_000_000.0);
                int loE6 = (int) Math.round(lon * 1_000_000.0);
                if (trailCount < MAX_TRAIL_PTS) {
                    trailLatE6[trailCount] = laE6;
                    trailLonE6[trailCount] = loE6;
                    trailCount++;
                } else {
                    System.arraycopy(trailLatE6, 1, trailLatE6, 0, MAX_TRAIL_PTS - 1);
                    System.arraycopy(trailLonE6, 1, trailLonE6, 0, MAX_TRAIL_PTS - 1);
                    trailLatE6[MAX_TRAIL_PTS - 1] = laE6;
                    trailLonE6[MAX_TRAIL_PTS - 1] = loE6;
                }
            }
        }

        if (appCtxRef != null) {
            updateMapMatch(appCtxRef, isCachedSeed);
            if (hasWaypoint) {
                recomputeRouteAsync(appCtxRef, false);
            }
        }
    }

    private static void applyRoadSnap(Context ctx) {
        if (!snapToRoadEnabled || ctx == null) {
            lat = rawLat;
            lon = rawLon;
            isCurrentlySnapped = false;
            return;
        }
        OfflineVectorMap.MapRegion reg = OfflineVectorMap.findRegionFor(ctx, rawLat, rawLon);
        if (reg == null) {
            lat = rawLat;
            lon = rawLon;
            isCurrentlySnapped = false;
            return;
        }
        // Gentle corridor snap: pull smoothly onto road/footpath within 24m (keeps raw GPS in open fields/parks!)
        OfflineRouter.SnapResult sr = OfflineRouter.snapToRoad(reg, rawLat, rawLon, 24.0);
        if (sr.snapped) {
            // Smooth 80% pull to road when close, softening near edge of corridor so no jarring jump
            double pull = sr.distMeters <= 14.0 ? 0.88 : (0.88 * (1.0 - (sr.distMeters - 14.0) / 14.0));
            pull = Math.max(0.25, Math.min(0.92, pull));
            lat = rawLat + pull * (sr.lat - rawLat);
            lon = rawLon + pull * (sr.lon - rawLon);
            isCurrentlySnapped = true;
        } else {
            lat = rawLat;
            lon = rawLon;
            isCurrentlySnapped = false;
        }
    }

    public static void recomputeRouteAsync(final Context ctx, final boolean force) {
        if (!hasWaypoint || ctx == null || routeComputing) return;
        long now = SystemClock.elapsedRealtime();
        if (!force && activeRoute != null) {
            if ((now - lastRouteCalcMs) < 5000L) return;
            if (!Double.isNaN(lastRouteStartLat)) {
                float[] moved = new float[1];
                Location.distanceBetween(lastRouteStartLat, lastRouteStartLon, lat, lon, moved);
                if (moved[0] < 18f) return;
            }
        }
        final OfflineVectorMap.MapRegion reg = getActiveRegion(ctx);
        final double sLat = lat, sLon = lon;
        final double eLat = wpLat, eLon = wpLon;
        routeComputing = true;
        lastRouteCalcMs = now;
        lastRouteStartLat = sLat;
        lastRouteStartLon = sLon;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // 1. Try real OpenStreetMap OSRM Foot Router first (exact pedestrian streets/sidewalks!)
                    OfflineRouter.RouteResult res = OfflineRouter.fetchOsrmFootRoute(sLat, sLon, eLat, eLon);
                    // 2. Seamless 100% offline A* fallback when without internet!
                    if (res == null && reg != null) {
                        res = OfflineRouter.computeWalkingRoute(reg, sLat, sLon, eLat, eLon);
                    }
                    activeRoute = res;
                } catch (Exception ignored) {
                } finally {
                    routeComputing = false;
                }
            }
        }).start();
    }

    private static void updateMapMatch(Context ctx, boolean forceStreet) {
        OfflineVectorMap.MapRegion reg = OfflineVectorMap.findRegionFor(ctx, lat, lon);
        if (reg != null) {
            activeRegionName = reg.name;
            usingDemoMap = reg.isDemoAsset;
            long now = SystemClock.elapsedRealtime();
            if (forceStreet || (now - lastStreetLookupMs) > 2200L) {
                lastStreetLookupMs = now;
                nearestStreet = OfflineVectorMap.findNearestStreet(reg, lat, lon, 75.0);
            }
        } else {
            activeRegionName = Lang.t(ctx, "gps", "no_map");
            usingDemoMap = false;
            nearestStreet = "";
        }
    }

    private static OfflineVectorMap.MapRegion getFirstUserRegion(Context ctx) {
        List<OfflineVectorMap.MapRegion> list = OfflineVectorMap.getUserRegions(ctx);
        return list.isEmpty() ? null : list.get(0);
    }

    public static OfflineVectorMap.MapRegion getActiveRegion(Context ctx) {
        OfflineVectorMap.MapRegion reg = OfflineVectorMap.findRegionFor(ctx, lat, lon);
        if (reg != null) {
            activeRegionName = reg.name;
            usingDemoMap = reg.isDemoAsset;
            return reg;
        }
        if (!hasFix) {
            OfflineVectorMap.MapRegion demo = OfflineVectorMap.getDemoRegion(ctx);
            if (demo != null) {
                activeRegionName = demo.name;
                usingDemoMap = true;
                return demo;
            }
        }
        return null;
    }

    public static void zoomStep(int delta) {
        zoomIndex = Math.max(0, Math.min(ZOOM_RADII_M.length - 1, zoomIndex + delta));
    }

    public static float getZoomRadiusM() {
        return ZOOM_RADII_M[Math.max(0, Math.min(ZOOM_RADII_M.length - 1, zoomIndex))];
    }

    public static String getZoomLabel() {
        float r = getZoomRadiusM();
        if (r >= 1000f) return String.format(Locale.US, "%.1fkm", r / 1000f);
        return Math.round(r) + "m";
    }

    public static void nextPage() {
        if (viewPage == PAGE_MAP_NORTH) viewPage = PAGE_TELEMETRY;
        else if (viewPage == PAGE_TELEMETRY) viewPage = PAGE_OFFLINE;
        else viewPage = PAGE_MAP_NORTH;
    }

    // --- FREE MAP BROWSING (3 buttons) ---
    public static void beginBrowse() {
        pickCamLat = lat;
        pickCamLon = lon;
        browseAxis = 0;
        viewPage = PAGE_BROWSE;
    }

    /** Vol+ (delta<0) = East / North / zoom in; Vol- = West / South / zoom out. Pans ~40% of the screen per click. */
    public static void stepBrowse(int delta) {
        if (browseAxis == 2) {
            zoomStep(delta); // Vol+ (-1) -> smaller radius = zoom in
            return;
        }
        double stepM = getZoomRadiusM() * 0.8;
        if (browseAxis == 0) {
            double cosLat = Math.max(0.15, Math.cos(Math.toRadians(pickCamLat)));
            pickCamLon += (-delta) * stepM / (111320.0 * cosLat);
        } else {
            pickCamLat += (-delta) * stepM / 111320.0;
        }
    }

    /** ● cycles X -> Y -> ZOOM -> back to live map. */
    public static void browseNextAxis() {
        if (browseAxis >= 2) {
            viewPage = PAGE_MAP_NORTH;
            browseAxis = 0;
        } else {
            browseAxis++;
        }
    }

    /** Downloads a detailed ~5 km walking map around the current position directly from the cover screen. */
    public static void downloadAroundMe(final Context ctx) {
        if (downloadBusy || ctx == null) return;
        if (!hasFix) {
            downloadMsg = AppConfig.tr(ctx, "CZEKAM NA GPS...", "WAITING FOR GPS...");
            downloadMsgAt = System.currentTimeMillis();
            return;
        }
        downloadBusy = true;
        downloadMsg = AppConfig.tr(ctx, "ŁĄCZĘ Z OSM...", "CONNECTING OSM...");
        downloadMsgAt = System.currentTimeMillis();
        String label = String.format(Locale.US, "OKOLICA %.2f %.2f", lat, lon);
        OfflineMapDownloader.downloadAroundPoint(ctx.getApplicationContext(), label, lat, lon, 5.0,
                new OfflineMapDownloader.Callback() {
                    @Override public void onProgress(String msg) {
                        downloadMsg = msg;
                        downloadMsgAt = System.currentTimeMillis();
                    }
                    @Override public void onFinished(boolean ok, String msg) {
                        downloadBusy = false;
                        downloadMsg = ok ? AppConfig.tr(ctx, "MAPA POBRANA ✓", "MAP SAVED ✓")
                                : (AppConfig.tr(ctx, "BŁĄD: ", "ERR: ") + msg);
                        downloadMsgAt = System.currentTimeMillis();
                    }
                });
    }

    // --- UNLIMITED PANNING 3-BUTTON RADAR X -> Y TARGET PICKER ---
    public static void beginRadarTargetPick(Context ctx) {
        pickCamLat = lat;
        pickCamLon = lon;
        pickX = 64;
        pickY = 64;
        viewPage = PAGE_PICK_X;
        updatePickStreet(ctx);
    }

    public static void stepRadarPick(Context ctx, int delta) {
        float radiusM = getZoomRadiusM();
        double metersPerPx = radiusM / 64.0;
        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(pickCamLat)));
        int cursorStep = 10;
        int panPx = 18; // Smoothly scroll map beyond edges so you can pick targets kilometers away!

        if (viewPage == PAGE_PICK_X) {
            // Vol+ (delta < 0) moves East (+), Vol- (delta > 0) moves West (-)
            int nextX = pickX - delta * cursorStep;
            if (nextX > 98) {
                pickX = 98;
                pickCamLon += (panPx * metersPerPx) / (111320.0 * cosLat);
            } else if (nextX < 30) {
                pickX = 30;
                pickCamLon -= (panPx * metersPerPx) / (111320.0 * cosLat);
            } else {
                pickX = nextX;
            }
        } else if (viewPage == PAGE_PICK_Y) {
            // Vol+ (delta < 0) moves North (up, -Y), Vol- (delta > 0) moves South (down, +Y)
            int nextY = pickY + delta * cursorStep;
            if (nextY < 32) {
                pickY = 32;
                pickCamLat += (panPx * metersPerPx) / 111320.0;
            } else if (nextY > 96) {
                pickY = 96;
                pickCamLat -= (panPx * metersPerPx) / 111320.0;
            } else {
                pickY = nextY;
            }
        }
        updatePickStreet(ctx);
    }

    public static double getPickTargetLat() {
        double metersPerPx = getZoomRadiusM() / 64.0;
        return pickCamLat + ((64.0 - pickY) * metersPerPx) / 111320.0;
    }

    public static double getPickTargetLon() {
        double metersPerPx = getZoomRadiusM() / 64.0;
        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(pickCamLat)));
        return pickCamLon + ((pickX - 64.0) * metersPerPx) / (111320.0 * cosLat);
    }

    private static void updatePickStreet(Context ctx) {
        if (ctx == null) return;
        double tLa = getPickTargetLat(), tLo = getPickTargetLon();
        OfflineVectorMap.MapRegion reg = OfflineVectorMap.findRegionFor(ctx, tLa, tLo);
        pickStreetName = (reg != null) ? OfflineVectorMap.findNearestStreet(reg, tLa, tLo, 80.0) : "";
    }

    public static void confirmRadarPickStep(Context ctx) {
        if (viewPage == PAGE_PICK_X) {
            viewPage = PAGE_PICK_Y;
            updatePickStreet(ctx);
        } else if (viewPage == PAGE_PICK_Y) {
            // Pause at panned location so user can either keep browsing, return without target, or lock target!
            viewPage = PAGE_PICK_CONFIRM;
            updatePickStreet(ctx);
        } else if (viewPage == PAGE_PICK_CONFIRM) {
            setWaypoint(ctx, getPickTargetLat(), getPickTargetLon(),
                    !pickStreetName.isEmpty() ? pickStreetName : "CEL MAPA");
            viewPage = PAGE_MAP_NORTH;
        }
    }

    public static void continueBrowsingFromCurrentSpot(Context ctx) {
        // Re-center camera on current crosshair so further panning feels seamless!
        pickCamLat = getPickTargetLat();
        pickCamLon = getPickTargetLon();
        pickX = 64;
        pickY = 64;
        viewPage = PAGE_PICK_X;
        updatePickStreet(ctx);
    }

    public static void cancelBrowseBackToMe() {
        viewPage = PAGE_MAP_NORTH;
    }

    public static void setWaypoint(Context ctx, double targetLat, double targetLon, String label) {
        wpLat = targetLat;
        wpLon = targetLon;
        wpLabel = (label != null && !label.trim().isEmpty()) ? label.trim().toUpperCase(Locale.getDefault()) : "CEL";
        hasWaypoint = true;
        activeRoute = null;
        saveWaypoint(ctx);
        recomputeRouteAsync(ctx, true);
    }

    public static void dropWaypointHere(Context ctx) {
        setWaypoint(ctx, lat, lon, "START");
    }

    public static void clearWaypoint(Context ctx) {
        hasWaypoint = false;
        activeRoute = null;
        trailCount = 0;
        lastTrailLat = Double.NaN;
        lastTrailLon = Double.NaN;
        saveWaypoint(ctx);
    }

    public static float getWaypointDistanceM() {
        if (!hasWaypoint) return -1f;
        OfflineRouter.RouteResult r = activeRoute;
        if (r != null && r.routed && r.totalMeters > 1f) {
            return r.totalMeters;
        }
        float[] res = new float[1];
        Location.distanceBetween(lat, lon, wpLat, wpLon, res);
        return res[0];
    }

    public static float getWaypointBearingDeg() {
        if (!hasWaypoint) return 0f;
        float[] res = new float[2];
        Location.distanceBetween(lat, lon, wpLat, wpLon, res);
        return (res[1] + 360f) % 360f;
    }

    public static String formatDistance(float meters) {
        if (meters < 0f) return "--";
        if (meters >= 1000f) return String.format(Locale.US, "%.2fkm", meters / 1000f);
        return Math.round(meters) + "m";
    }

    public static String compassCardinal(float deg) {
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int idx = Math.round((((deg % 360f) + 360f) % 360f) / 45f) % 8;
        return dirs[idx];
    }

    private static float smoothAngle(float cur, float target, float alpha) {
        float diff = ((target - cur + 540f) % 360f) - 180f;
        return (cur + diff * alpha + 360f) % 360f;
    }

    private static void saveWaypoint(Context ctx) {
        if (ctx == null) return;
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean("has_wp", hasWaypoint)
                .putString("wp_lat", Double.toString(wpLat))
                .putString("wp_lon", Double.toString(wpLon))
                .putString("wp_lbl", wpLabel)
                .apply();
    }
}
