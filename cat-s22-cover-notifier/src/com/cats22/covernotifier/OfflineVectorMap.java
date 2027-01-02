package com.cats22.covernotifier;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Environment;
import android.os.SystemClock;
import android.text.TextPaint;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * High-speed, lock-free offline vector map engine (.c22map v1/v2 binary format).
 * - Lock-free volatile snapshot swap (background reload NEVER blocks the UI thread!)
 * - Batched Canvas.drawLines() (zero DashPathEffect Skia software stalls!)
 * - Strict LOD filtering + 28ms per-frame time guard -> zero ANR even with multi-MB regions!
 */
public class OfflineVectorMap {
    public static final int TYPE_FOOTPATH = 0;
    public static final int TYPE_RESIDENTIAL = 1;
    public static final int TYPE_SECONDARY = 2;
    public static final int TYPE_PRIMARY = 3;
    public static final int TYPE_WATER = 4;
    public static final int TYPE_RAIL = 5;
    public static final int TYPE_BUILDING = 6;
    public static final int TYPE_PARK = 7;
    public static final int TYPE_WATER_POLY = 8;

    public static class MapRegion {
        public String name;
        public String filePath;
        public long fileSizeBytes;
        public boolean isDemoAsset;
        public int minLatE6, maxLatE6, minLonE6, maxLonE6;
        public String[] names;
        public int wayCount;
        public byte[] wayType;
        public short[] wayNameId;
        public short[] wayRefId;
        public int[] wMinLat, wMaxLat, wMinLon, wMaxLon;
        public int[] wOffset;
        public short[] wLen;
        public int[] ptsLat;
        public int[] ptsLon;

        public boolean contains(double lat, double lon) {
            int la = (int) Math.round(lat * 1_000_000.0);
            int lo = (int) Math.round(lon * 1_000_000.0);
            int pad = 10000; // ~1km margin
            return la >= (minLatE6 - pad) && la <= (maxLatE6 + pad)
                    && lo >= (minLonE6 - pad) && lo <= (maxLonE6 + pad);
        }

        public boolean intersects(int vMinLat, int vMaxLat, int vMinLon, int vMaxLon) {
            return maxLatE6 >= vMinLat && minLatE6 <= vMaxLat
                    && maxLonE6 >= vMinLon && minLonE6 <= vMaxLon;
        }

        public double centerLat() {
            return (minLatE6 + maxLatE6) / 2_000_000.0;
        }

        public double centerLon() {
            return (minLonE6 + maxLonE6) / 2_000_000.0;
        }
    }

    // Lock-free immutable snapshots: UI thread reads immediately with ZERO lock contention!
    private static volatile List<MapRegion> loadedRegions = Collections.emptyList();
    private static volatile MapRegion demoManhattan = null;
    private static volatile boolean initialized = false;
    private static volatile boolean loading = false;
    private static volatile long lastDirSignature = -1L;

    // Reusable UI-thread drawing scratchpads (zero per-frame GC allocations!)
    private static final Path polyPath = new Path();
    private static final int BATCH_FLOATS = 4096; // 1024 line segments per GPU drawLines batch
    private static final float[] lineBatch = new float[BATCH_FLOATS];
    private static final float[] lblX = new float[5];
    private static final float[] lblY = new float[5];
    private static final int[] lblKey = new int[5];

    public static File getMapsDir(Context ctx) {
        File dir = ctx.getApplicationContext().getExternalFilesDir("maps");
        if (dir == null) dir = new File(ctx.getApplicationContext().getFilesDir(), "maps");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static long computeDirSignature(Context ctx) {
        long sig = 17L;
        File appDir = getMapsDir(ctx);
        if (appDir != null && appDir.exists()) {
            File[] files = appDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".c22map")) {
                        sig = sig * 31L + f.getName().hashCode() + f.length() + f.lastModified();
                    }
                }
            }
        }
        return sig;
    }

    /** Background-safe reload (ONLY does disk I/O off the UI thread, then swaps volatile snapshot atomically!). */
    public static void reload(Context ctx) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext();
        loading = true;
        try {
            ArrayList<MapRegion> fresh = new ArrayList<MapRegion>();
            scanDirectory(getMapsDir(app), fresh);
            try {
                File extDocs = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "CoverMaps");
                if (extDocs.exists() && extDocs.isDirectory()) {
                    scanDirectory(extDocs, fresh);
                }
            } catch (Exception ignored) {
            }
            if (demoManhattan == null) {
                demoManhattan = loadAssetMap(app, "maps/manhattan97.c22map");
            }
            loadedRegions = Collections.unmodifiableList(fresh);
            lastDirSignature = computeDirSignature(app);
            OfflineRouter.invalidateCache();
            initialized = true;
        } finally {
            loading = false;
        }
    }

    /** Non-blocking async load/refresh for UI thread callers (NEVER freezes MainActivity or Cover!). */
    public static void ensureLoadedAsync(final Context ctx, final Runnable onDone) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext();
        long sig = computeDirSignature(app);
        if (initialized && sig == lastDirSignature) {
            if (onDone != null) onDone.run();
            return;
        }
        if (loading) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                reload(app);
                if (onDone != null) onDone.run();
            }
        }).start();
    }

    /** Legacy helper kept non-blocking for UI safety. */
    public static void ensureLoaded(Context ctx) {
        if (!initialized && !loading) {
            ensureLoadedAsync(ctx, null);
        }
    }

    public static List<MapRegion> getUserRegions(Context ctx) {
        if (!initialized) ensureLoadedAsync(ctx, null);
        return loadedRegions;
    }

    public static MapRegion getDemoRegion(Context ctx) {
        if (!initialized) ensureLoadedAsync(ctx, null);
        return demoManhattan;
    }

    public static MapRegion findRegionFor(Context ctx, double lat, double lon) {
        if (!initialized) ensureLoadedAsync(ctx, null);
        List<MapRegion> regs = loadedRegions;
        MapRegion best = null;
        double bestDensity = -1;
        for (int i = 0; i < regs.size(); i++) {
            MapRegion r = regs.get(i);
            if (r.contains(lat, lon)) {
                double d = density(r);
                if (d > bestDensity) { bestDensity = d; best = r; }
            }
        }
        if (best != null) return best;
        MapRegion demo = demoManhattan;
        if (demo != null && demo.contains(lat, lon)) return demo;
        return null;
    }

    /** Ways per square degree — higher = more detailed map (footpaths, buildings). */
    public static double density(MapRegion r) {
        double area = Math.max(1.0, (double) (r.maxLatE6 - r.minLatE6) * (double) (r.maxLonE6 - r.minLonE6));
        return r.wayCount / area;
    }

    /** All maps visible in the viewport, ordered sparse -> detailed (detailed drawn last / on top). */
    public static List<MapRegion> getRegionsForView(Context ctx, double lat, double lon, float radiusM) {
        if (!initialized) ensureLoadedAsync(ctx, null);
        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(lat)));
        int dLa = (int) Math.ceil(radiusM * 1.2 / 111320.0 * 1_000_000.0);
        int dLo = (int) Math.ceil(radiusM * 1.2 / (111320.0 * cosLat) * 1_000_000.0);
        int cLa = (int) Math.round(lat * 1_000_000.0), cLo = (int) Math.round(lon * 1_000_000.0);
        ArrayList<MapRegion> out = new ArrayList<MapRegion>();
        List<MapRegion> regs = loadedRegions;
        for (int i = 0; i < regs.size(); i++) {
            MapRegion r = regs.get(i);
            if (r.intersects(cLa - dLa, cLa + dLa, cLo - dLo, cLo + dLo)) out.add(r);
        }
        if (out.isEmpty()) {
            MapRegion demo = demoManhattan;
            if (demo != null && demo.intersects(cLa - dLa, cLa + dLa, cLo - dLo, cLo + dLo)) out.add(demo);
        }
        Collections.sort(out, new java.util.Comparator<MapRegion>() {
            @Override public int compare(MapRegion a, MapRegion b) {
                return Double.compare(density(a), density(b));
            }
        });
        return out;
    }

    public static boolean isLoading() {
        return loading || !initialized;
    }

    private static void scanDirectory(File dir, List<MapRegion> out) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(".c22map") && f.length() > 32) {
                try {
                    MapRegion r = loadFromStream(new FileInputStream(f), f.getAbsolutePath(), f.length(), false);
                    if (r != null) out.add(r);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static MapRegion loadAssetMap(Context ctx, String assetPath) {
        try {
            AssetManager am = ctx.getApplicationContext().getAssets();
            InputStream is = am.open(assetPath);
            return loadFromStream(is, null, 0L, true);
        } catch (Exception e) {
            return null;
        }
    }

    private static MapRegion loadFromStream(InputStream raw, String path, long sizeBytes, boolean isDemo) throws Exception {
        DataInputStream dis = new DataInputStream(new BufferedInputStream(raw, 32768));
        try {
            byte[] magic = new byte[4];
            dis.readFully(magic);
            if (magic[0] != 'C' || magic[1] != '2' || magic[2] != '2' || magic[3] != 'M') return null;
            int ver = dis.readInt();
            if (ver != 1 && ver != 2) return null;

            MapRegion r = new MapRegion();
            r.filePath = path;
            r.fileSizeBytes = sizeBytes;
            r.isDemoAsset = isDemo;
            r.name = dis.readUTF();
            r.minLatE6 = dis.readInt();
            r.maxLatE6 = dis.readInt();
            r.minLonE6 = dis.readInt();
            r.maxLonE6 = dis.readInt();

            int nameCount = dis.readInt();
            r.names = new String[Math.max(0, nameCount)];
            for (int i = 0; i < nameCount; i++) r.names[i] = dis.readUTF();

            int wayCount = dis.readInt();
            r.wayCount = wayCount;
            r.wayType = new byte[wayCount];
            r.wayNameId = new short[wayCount];
            r.wayRefId = new short[wayCount];
            r.wMinLat = new int[wayCount];
            r.wMaxLat = new int[wayCount];
            r.wMinLon = new int[wayCount];
            r.wMaxLon = new int[wayCount];
            r.wOffset = new int[wayCount];
            r.wLen = new short[wayCount];

            int cap = Math.max(4096, wayCount * 6);
            int[] pLat = new int[cap];
            int[] pLon = new int[cap];
            int pCount = 0;

            for (int i = 0; i < wayCount; i++) {
                r.wayType[i] = dis.readByte();
                r.wayNameId[i] = dis.readShort();
                r.wayRefId[i] = (ver >= 2) ? dis.readShort() : (short) -1;
                r.wMinLat[i] = dis.readInt();
                r.wMaxLat[i] = dis.readInt();
                r.wMinLon[i] = dis.readInt();
                r.wMaxLon[i] = dis.readInt();
                int np = dis.readShort() & 0xFFFF;
                r.wOffset[i] = pCount;
                r.wLen[i] = (short) np;

                if (pCount + np > cap) {
                    int newCap = Math.max(cap * 2, pCount + np + 8192);
                    int[] nLat = new int[newCap];
                    int[] nLon = new int[newCap];
                    System.arraycopy(pLat, 0, nLat, 0, pCount);
                    System.arraycopy(pLon, 0, nLon, 0, pCount);
                    pLat = nLat;
                    pLon = nLon;
                    cap = newCap;
                }
                for (int j = 0; j < np; j++) {
                    pLat[pCount] = dis.readInt();
                    pLon[pCount] = dis.readInt();
                    pCount++;
                }
            }
            r.ptsLat = pLat;
            r.ptsLon = pLon;
            return r;
        } finally {
            try { dis.close(); } catch (Exception ignored) {}
        }
    }

    public static String findNearestStreet(MapRegion r, double lat, double lon, double maxMeters) {
        if (r == null || r.wayCount == 0) return "";
        int latE6 = (int) Math.round(lat * 1_000_000.0);
        int lonE6 = (int) Math.round(lon * 1_000_000.0);
        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(lat)));
        int dLatPad = (int) Math.ceil((maxMeters / 111320.0) * 1_000_000.0);
        int dLonPad = (int) Math.ceil((maxMeters / (111320.0 * cosLat)) * 1_000_000.0);

        double bestDistSq = maxMeters * maxMeters;
        int bestNameId = -1;

        for (int i = 0; i < r.wayCount; i++) {
            if (r.wayType[i] == TYPE_BUILDING) continue;
            short nid = r.wayNameId[i];
            if (nid < 0 || nid >= r.names.length) continue;
            if (latE6 < r.wMinLat[i] - dLatPad || latE6 > r.wMaxLat[i] + dLatPad) continue;
            if (lonE6 < r.wMinLon[i] - dLonPad || lonE6 > r.wMaxLon[i] + dLonPad) continue;

            int off = r.wOffset[i];
            int len = r.wLen[i] & 0xFFFF;
            for (int j = 0; j < len - 1; j++) {
                double x1 = (r.ptsLon[off + j] - lonE6) * 0.111320 * cosLat;
                double y1 = (r.ptsLat[off + j] - latE6) * 0.111320;
                double x2 = (r.ptsLon[off + j + 1] - lonE6) * 0.111320 * cosLat;
                double y2 = (r.ptsLat[off + j + 1] - latE6) * 0.111320;
                double dSq = pointToSegDistSq(x1, y1, x2, y2);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    bestNameId = nid;
                }
            }
        }
        return bestNameId >= 0 ? r.names[bestNameId] : "";
    }

    private static double pointToSegDistSq(double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lenSq = dx * dx + dy * dy;
        if (lenSq < 1e-6) return x1 * x1 + y1 * y1;
        double t = -(x1 * dx + y1 * dy) / lenSq;
        if (t < 0.0) t = 0.0;
        else if (t > 1.0) t = 1.0;
        double px = x1 + t * dx;
        double py = y1 + t * dy;
        return px * px + py * py;
    }

    public static void renderWireframe(Canvas c, MapRegion r, double centerLat, double centerLon,
                                       float halfRadiusMeters, Paint fillP, Paint lineP, TextPaint labelP) {
        renderWireframe(c, r, centerLat, centerLon, halfRadiusMeters, fillP, lineP, labelP, false);
    }

    /**
     * Ultra-fast batched wireframe renderer with strict LOD & 28ms frame time guard.
     * fastPan=true skips building/park fills & text labels during active finger drag for 30fps smoothness!
     */
    public static void renderWireframe(Canvas c, MapRegion r, double centerLat, double centerLon,
                                       float halfRadiusMeters, Paint fillP, Paint lineP, TextPaint labelP,
                                       boolean fastPan) {
        if (r == null || r.wayCount == 0) return;

        final long startMs = SystemClock.uptimeMillis();
        final long BG_BUDGET_MS = fastPan ? 6L : 12L;

        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(centerLat)));
        float pxPerMeter = 64f / Math.max(20f, halfRadiusMeters);
        double cullMeters = halfRadiusMeters * 1.15;
        int cLatE6 = (int) Math.round(centerLat * 1_000_000.0);
        int cLonE6 = (int) Math.round(centerLon * 1_000_000.0);
        int dLatE6 = (int) Math.ceil((cullMeters / 111320.0) * 1_000_000.0);
        int dLonE6 = (int) Math.ceil((cullMeters / (111320.0 * cosLat)) * 1_000_000.0);
        int vMinLat = cLatE6 - dLatE6, vMaxLat = cLatE6 + dLatE6;
        int vMinLon = cLonE6 - dLonE6, vMaxLon = cLonE6 + dLonE6;

        if (!r.intersects(vMinLat, vMaxLat, vMinLon, vMaxLon)) return;

        float scaleX = (float) (0.111320 * cosLat * pxPerMeter);
        float scaleY = (float) (-0.111320 * pxPerMeter);
        // Minimum bounding box size in E6 microdegrees to avoid wasting GPU on sub-2px specks!
        int minPolyE6 = (int) Math.max(40, (3.2f / Math.max(0.01f, pxPerMeter)) * 9.0f);

        lineP.setPathEffect(null);

        // 1. Parks & Water Polygons (strict 12ms background budget so roads NEVER get starved!)
        if (!fastPan && halfRadiusMeters <= 1600f) {
            int polyDrawn = 0;
            for (int passBg = 0; passBg < 2 && polyDrawn < 120; passBg++) {
                int wantType = (passBg == 0) ? TYPE_PARK : TYPE_WATER_POLY;
                fillP.setColor(passBg == 0 ? 0xFF03180C : 0xFF042224);
                lineP.setColor(passBg == 0 ? 0xFF0A3E20 : 0xFF128A7A);
                lineP.setStrokeWidth(0.75f);
                for (int i = 0; i < r.wayCount && polyDrawn < 120; i++) {
                    if (r.wayType[i] != wantType) continue;
                    if (r.wMaxLat[i] < vMinLat || r.wMinLat[i] > vMaxLat
                            || r.wMaxLon[i] < vMinLon || r.wMinLon[i] > vMaxLon) continue;
                    if ((r.wMaxLat[i] - r.wMinLat[i]) < minPolyE6 && (r.wMaxLon[i] - r.wMinLon[i]) < minPolyE6) continue;
                    int off = r.wOffset[i];
                    int len = r.wLen[i] & 0xFFFF;
                    if (len < 3) continue;
                    polyPath.rewind();
                    polyPath.moveTo(64f + (r.ptsLon[off] - cLonE6) * scaleX,
                            64f + (r.ptsLat[off] - cLatE6) * scaleY);
                    for (int j = 1; j < len; j++) {
                        polyPath.lineTo(64f + (r.ptsLon[off + j] - cLonE6) * scaleX,
                                64f + (r.ptsLat[off + j] - cLatE6) * scaleY);
                    }
                    polyPath.close();
                    c.drawPath(polyPath, fillP);
                    c.drawPath(polyPath, lineP);
                    polyDrawn++;
                    if ((polyDrawn & 15) == 0 && (SystemClock.uptimeMillis() - startMs) > BG_BUDGET_MS) break;
                }
            }
        }

        // 2. Clean Dark Architectural Building Blocks (solid subtle fill, no noisy bright outlines competing with roads!)
        if (!fastPan && halfRadiusMeters <= 240f && (SystemClock.uptimeMillis() - startMs) < BG_BUDGET_MS) {
            fillP.setColor(0xFF072212);
            lineP.setColor(0xFF0B361C);
            lineP.setStrokeWidth(0.45f);
            int bDrawn = 0;
            for (int i = 0; i < r.wayCount && bDrawn < 200; i++) {
                if (r.wayType[i] != TYPE_BUILDING) continue;
                if (r.wMaxLat[i] < vMinLat || r.wMinLat[i] > vMaxLat
                        || r.wMaxLon[i] < vMinLon || r.wMinLon[i] > vMaxLon) continue;
                if ((r.wMaxLat[i] - r.wMinLat[i]) < minPolyE6 && (r.wMaxLon[i] - r.wMinLon[i]) < minPolyE6) continue;
                int off = r.wOffset[i];
                int len = r.wLen[i] & 0xFFFF;
                if (len < 3) continue;
                polyPath.rewind();
                polyPath.moveTo(64f + (r.ptsLon[off] - cLonE6) * scaleX,
                        64f + (r.ptsLat[off] - cLatE6) * scaleY);
                for (int j = 1; j < len; j++) {
                    polyPath.lineTo(64f + (r.ptsLon[off + j] - cLonE6) * scaleX,
                            64f + (r.ptsLat[off + j] - cLatE6) * scaleY);
                }
                polyPath.close();
                c.drawPath(polyPath, fillP);
                c.drawPath(polyPath, lineP);
                bDrawn++;
                if ((bDrawn & 15) == 0 && (SystemClock.uptimeMillis() - startMs) > BG_BUDGET_MS) break;
            }
        }

        // 3. ALWAYS Draw ALL Road Tiers (never skipped by building budget!) with clear contrast hierarchy:
        boolean showFootpaths = halfRadiusMeters <= 600f;
        boolean showResidential = halfRadiusMeters <= 1200f;

        drawTypeBatched(c, r, TYPE_WATER, vMinLat, vMaxLat, vMinLon, vMaxLon, cLatE6, cLonE6, scaleX, scaleY,
                0xFF14A38C, 1.5f, 800, lineP);
        if (showFootpaths) {
            // Crisp teal-mint walking paths & footpaths (distinct from car streets!)
            drawTypeBatched(c, r, TYPE_FOOTPATH, vMinLat, vMaxLat, vMinLon, vMaxLon, cLatE6, cLonE6, scaleX, scaleY,
                    halfRadiusMeters <= 250f ? 0xFF1EC48A : 0xFF158A62,
                    halfRadiusMeters <= 250f ? 1.0f : 0.75f,
                    fastPan ? 600 : 1400, lineP);
        }
        if (showResidential) {
            // Bright phosphor green residential streets
            drawTypeBatched(c, r, TYPE_RESIDENTIAL, vMinLat, vMaxLat, vMinLon, vMaxLon, cLatE6, cLonE6, scaleX, scaleY,
                    0xFF2EE866, 1.55f, fastPan ? 800 : 1800, lineP);
        }
        // Bold secondary & primary arterial roads
        drawTypeBatched(c, r, TYPE_SECONDARY, vMinLat, vMaxLat, vMinLon, vMaxLon, cLatE6, cLonE6, scaleX, scaleY,
                0xFF6BFF96, 2.1f, 1400, lineP);
        drawTypeBatched(c, r, TYPE_PRIMARY, vMinLat, vMaxLat, vMinLon, vMaxLon, cLatE6, cLonE6, scaleX, scaleY,
                0xFFC8FFD8, 2.65f, 1200, lineP);

        // 4. Crisp Road Badges & Mini Street Labels (skip during active finger drag)
        if (fastPan) return;

        int placed = 0;
        final int MAX_LABELS = 4;
        labelP.setTextSize(7f);
        labelP.setFakeBoldText(true);
        labelP.setTextAlign(Paint.Align.CENTER);

        for (int tier = 0; tier < 2 && placed < MAX_LABELS; tier++) {
            if (tier == 1 && halfRadiusMeters > 220f) break;
            for (int i = 0; i < r.wayCount && placed < MAX_LABELS; i++) {
                int t = r.wayType[i];
                if (tier == 0) {
                    if (t != TYPE_PRIMARY && t != TYPE_SECONDARY) continue;
                } else {
                    if (t != TYPE_RESIDENTIAL) continue;
                }
                if (r.wMaxLat[i] < vMinLat || r.wMinLat[i] > vMaxLat
                        || r.wMaxLon[i] < vMinLon || r.wMinLon[i] > vMaxLon) continue;

                short rid = r.wayRefId[i];
                short nid = r.wayNameId[i];
                boolean isRef = (rid >= 0 && rid < r.names.length);
                int key = isRef ? (rid + 100000) : nid;
                if (key < 0) continue;

                boolean dup = false;
                for (int k = 0; k < placed; k++) {
                    if (lblKey[k] == key) { dup = true; break; }
                }
                if (dup) continue;

                int off = r.wOffset[i];
                int len = r.wLen[i] & 0xFFFF;
                int midIdx = off + (len / 2);
                float sx = 64f + (r.ptsLon[midIdx] - cLonE6) * scaleX;
                float sy = 64f + (r.ptsLat[midIdx] - cLatE6) * scaleY;

                if (sx < 18f || sx > 110f || sy < 23f || sy > 105f) continue;
                if (sx > 92f && sy < 44f) continue;
                if (Math.abs(sx - 64f) < 16f && Math.abs(sy - 64f) < 14f) continue;

                boolean clash = false;
                for (int k = 0; k < placed; k++) {
                    if (Math.abs(sx - lblX[k]) < 34f && Math.abs(sy - lblY[k]) < 14f) {
                        clash = true;
                        break;
                    }
                }
                if (clash) continue;

                String txt = isRef ? r.names[rid] : shortenRoadLabel(r.names[nid]);
                if (txt.isEmpty()) continue;

                float tw = labelP.measureText(txt);
                float halfW = tw * 0.5f + 2.5f;
                if (sx - halfW < 2f) sx = halfW + 2f;
                if (sx + halfW > 126f) sx = 126f - halfW;

                fillP.setColor(isRef ? 0xE6062410 : 0xCC000C05);
                c.drawRect(sx - halfW, sy - 5.5f, sx + halfW, sy + 3.5f, fillP);
                lineP.setColor(isRef ? 0xFF33FF66 : 0xFF146B30);
                lineP.setStrokeWidth(0.8f);
                c.drawRect(sx - halfW, sy - 5.5f, sx + halfW, sy + 3.5f, lineP);

                labelP.setColor(isRef ? 0xFFC8FFD8 : 0xFF55FF88);
                c.drawText(txt, sx, sy + 1.5f, labelP);

                lblX[placed] = sx;
                lblY[placed] = sy;
                lblKey[placed] = key;
                placed++;
            }
        }
    }

    /** Batches line segments into float[] and issues single GPU Canvas.drawLines() calls! */
    private static void drawTypeBatched(Canvas c, MapRegion r, int wantType,
                                        int vMinLat, int vMaxLat, int vMinLon, int vMaxLon,
                                        int cLatE6, int cLonE6, float scaleX, float scaleY,
                                        int color, float strokeW, int maxSegs, Paint lineP) {
        lineP.setColor(color);
        lineP.setStrokeWidth(strokeW);
        int bIdx = 0;
        int segsDrawn = 0;

        for (int i = 0; i < r.wayCount && segsDrawn < maxSegs; i++) {
            if (r.wayType[i] != wantType) continue;
            if (r.wMaxLat[i] < vMinLat || r.wMinLat[i] > vMaxLat
                    || r.wMaxLon[i] < vMinLon || r.wMinLon[i] > vMaxLon) continue;

            int off = r.wOffset[i];
            int len = r.wLen[i] & 0xFFFF;
            float px0 = 64f + (r.ptsLon[off] - cLonE6) * scaleX;
            float py0 = 64f + (r.ptsLat[off] - cLatE6) * scaleY;

            for (int j = 1; j < len && segsDrawn < maxSegs; j++) {
                float px1 = 64f + (r.ptsLon[off + j] - cLonE6) * scaleX;
                float py1 = 64f + (r.ptsLat[off + j] - cLatE6) * scaleY;

                // Skip completely off-screen segments so long roads never waste maxSegs budget!
                if ((px0 < -12f && px1 < -12f) || (px0 > 140f && px1 > 140f)
                        || (py0 < -12f && py1 < -12f) || (py0 > 140f && py1 > 140f)) {
                    px0 = px1;
                    py0 = py1;
                    continue;
                }
                // Skip sub-pixel noise segments when zoomed out
                if (j < len - 1 && Math.abs(px1 - px0) < 1.1f && Math.abs(py1 - py0) < 1.1f) {
                    continue;
                }
                if (bIdx + 4 > BATCH_FLOATS) {
                    c.drawLines(lineBatch, 0, bIdx, lineP);
                    bIdx = 0;
                }
                lineBatch[bIdx++] = px0;
                lineBatch[bIdx++] = py0;
                lineBatch[bIdx++] = px1;
                lineBatch[bIdx++] = py1;
                segsDrawn++;
                px0 = px1;
                py0 = py1;
            }
        }
        if (bIdx > 0) {
            c.drawLines(lineBatch, 0, bIdx, lineP);
        }
    }

    private static String shortenRoadLabel(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        String low = s.toLowerCase(Locale.getDefault());
        if (low.startsWith("ulica ")) s = s.substring(6).trim();
        else if (low.startsWith("ul. ")) s = s.substring(4).trim();
        else if (low.startsWith("aleja ")) s = "AL." + s.substring(6).trim();
        else if (low.startsWith("al. ")) s = "AL." + s.substring(4).trim();
        else if (low.startsWith("plac ")) s = "PL." + s.substring(5).trim();
        else if (low.startsWith("osiedle ")) s = "OS." + s.substring(8).trim();
        s = s.toUpperCase(Locale.getDefault());
        if (s.length() > 8) s = s.substring(0, 7) + ".";
        return s;
    }
}
