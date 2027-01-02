package com.cats22.covernotifier;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * On-demand offline OSM vector map downloader (zero API key!).
 * Compiles streets, footpaths, rivers, railways, road ref badges AND building footprints
 * directly into a compact .c22map v2 binary file for 100% offline cover-screen GPS!
 */
public class OfflineMapDownloader {
    public interface Callback {
        void onProgress(String msg);
        void onFinished(boolean ok, String msg);
    }

    public interface TargetCallback {
        void onResult(boolean ok, double lat, double lon, String msg);
    }

    public static void geocodeTarget(final Context ctx, final String query, final TargetCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String urlStr = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q="
                            + URLEncoder.encode(query.trim(), "UTF-8");
                    String jsonStr = httpGet(urlStr, 15000);
                    JSONArray arr = new JSONArray(jsonStr);
                    if (arr.length() == 0) {
                        cb.onResult(false, 0, 0, Lang.tf(ctx, "gps", "dl_not_found", query));
                        return;
                    }
                    JSONObject first = arr.getJSONObject(0);
                    cb.onResult(true, Double.parseDouble(first.getString("lat")),
                            Double.parseDouble(first.getString("lon")), "OK");
                } catch (Exception e) {
                    cb.onResult(false, 0, 0, Lang.tf(ctx, "gps", "dl_search_err", String.valueOf(e.getMessage())));
                }
            }
        }).start();
    }

    public static void geocodeTarget(final String query, final TargetCallback cb) {
        geocodeTarget(null, query, cb);
    }

    private static final String[] OVERPASS_MIRRORS = new String[]{
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://lz4.overpass-api.de/api/interpreter"
    };

    public static void downloadByCityName(final Context ctx, final String query, final double radiusKm, final Callback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    cb.onProgress(Lang.tf(ctx, "gps", "dl_searching", query));
                    String urlStr = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q="
                            + URLEncoder.encode(query.trim(), "UTF-8");
                    String jsonStr = httpGet(urlStr, 15000);
                    JSONArray arr = new JSONArray(jsonStr);
                    if (arr.length() == 0) {
                        cb.onFinished(false, Lang.tf(ctx, "gps", "dl_city_not_found", query));
                        return;
                    }
                    JSONObject first = arr.getJSONObject(0);
                    double lat = Double.parseDouble(first.getString("lat"));
                    double lon = Double.parseDouble(first.getString("lon"));
                    String label = query.trim().toUpperCase(Locale.getDefault());
                    if (label.length() > 18) label = label.substring(0, 18);
                    downloadAroundInternal(ctx, label, lat, lon, radiusKm, cb);
                } catch (Exception e) {
                    cb.onFinished(false, Lang.tf(ctx, "gps", "dl_search_err", String.valueOf(e.getMessage())));
                }
            }
        }).start();
    }

    public static void downloadAroundPoint(final Context ctx, final String label,
                                           final double lat, final double lon, final double radiusKm,
                                           final Callback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                downloadAroundInternal(ctx, label, lat, lon, radiusKm, cb);
            }
        }).start();
    }

    private static void downloadAroundInternal(Context ctx, String label, double lat, double lon,
                                               double radiusKm, Callback cb) {
        try {
            double cosLat = Math.max(0.2, Math.cos(Math.toRadians(lat)));
            double dLat = radiusKm / 111.32;
            double dLon = radiusKm / (111.32 * cosLat);
            double s = lat - dLat, n = lat + dLat;
            double w = lon - dLon, e = lon + dLon;

            // Multi-sector 2x2 download for huge regions (> 13 km radius -> up to 44x44 km!) so Overpass never times out!
            boolean multiSector = radiusKm > 13.0;
            String hw = multiSector
                    ? "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|pedestrian|track|path|cycleway"
                    : "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|pedestrian|footway|path|steps|cycleway|track|bridleway";

            double bRad = Math.min(radiusKm, 3.5);
            double bdLat = bRad / 111.32;
            double bdLon = bRad / (111.32 * cosLat);
            String bBbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f",
                    lat - bdLat, lon - bdLon, lat + bdLat, lon + bdLon);

            List<JSONArray> fetchedBatches = new ArrayList<JSONArray>();
            if (multiSector) {
                double midLat = lat, midLon = lon;
                double[][] quads = {
                        {s, w, midLat, midLon},
                        {s, midLon, midLat, e},
                        {midLat, w, n, midLon},
                        {midLat, midLon, n, e}
                };
                for (int qIdx = 0; qIdx < 4; qIdx++) {
                    String qb = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f",
                            quads[qIdx][0], quads[qIdx][1], quads[qIdx][2], quads[qIdx][3]);
                    String extraBldg = (qIdx == 0) ? ("way[building](" + bBbox + ");") : "";
                    String qStr = "[out:json][timeout:50];("
                            + "way[highway~\"" + hw + "\"](" + qb + ");"
                            + "way[waterway](" + qb + ");"
                            + "way[natural~\"coastline|water|wood|wetland\"](" + qb + ");"
                            + "way[leisure~\"park|garden|nature_reserve\"](" + qb + ");"
                            + "way[landuse~\"forest|meadow|recreation_ground\"](" + qb + ");"
                            + "way[railway~\"rail|tram\"](" + qb + ");"
                            + extraBldg
                            + ");out geom;";
                    cb.onProgress(Lang.tf(ctx, "gps", "dl_sector", qIdx + 1));
                    String resp = fetchOverpassWithFallback(qStr);
                    if (resp != null && resp.contains("\"elements\"")) {
                        fetchedBatches.add(new JSONObject(resp).getJSONArray("elements"));
                    }
                }
                if (fetchedBatches.isEmpty()) {
                    cb.onFinished(false, Lang.t(ctx, "gps", "dl_busy"));
                    return;
                }
            } else {
                String bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", s, w, n, e);
                String overpassQuery = "[out:json][timeout:55];("
                        + "way[highway~\"" + hw + "\"](" + bbox + ");"
                        + "way[waterway](" + bbox + ");"
                        + "way[natural~\"coastline|water|wood|wetland\"](" + bbox + ");"
                        + "way[leisure~\"park|garden|nature_reserve|playground\"](" + bbox + ");"
                        + "way[landuse~\"forest|grass|meadow|recreation_ground|cemetery\"](" + bbox + ");"
                        + "way[railway~\"rail|tram\"](" + bbox + ");"
                        + "way[building](" + bBbox + ");"
                        + ");out geom;";
                cb.onProgress(Lang.t(ctx, "gps", "dl_downloading_osm"));
                String resp = fetchOverpassWithFallback(overpassQuery);
                if (resp == null || !resp.contains("\"elements\"")) {
                    cb.onFinished(false, Lang.t(ctx, "gps", "dl_timeout"));
                    return;
                }
                fetchedBatches.add(new JSONObject(resp).getJSONArray("elements"));
            }

            cb.onProgress(Lang.t(ctx, "gps", "dl_compiling"));
            Map<String, Integer> nameMap = new HashMap<String, Integer>();
            List<String> nameList = new ArrayList<String>();
            List<CompiledWay> ways = new ArrayList<CompiledWay>(4096);
            java.util.HashSet<Long> seenWayIds = new java.util.HashSet<Long>(8192);

            int minLat = Integer.MAX_VALUE, maxLat = Integer.MIN_VALUE;
            int minLon = Integer.MAX_VALUE, maxLon = Integer.MIN_VALUE;
            int bldgCount = 0;

            for (int bIdx = 0; bIdx < fetchedBatches.size(); bIdx++) {
                JSONArray elems = fetchedBatches.get(bIdx);
                for (int i = 0; i < elems.length(); i++) {
                    JSONObject el = elems.getJSONObject(i);
                    if (!"way".equals(el.optString("type"))) continue;
                    long osmId = el.optLong("id", -1L);
                    if (osmId > 0L && !seenWayIds.add(osmId)) continue;
                    JSONArray geom = el.optJSONArray("geometry");
                    if (geom == null || geom.length() < 2) continue;

                    JSONObject tags = el.optJSONObject("tags");
                    int type = OfflineVectorMap.TYPE_RESIDENTIAL;
                    short nameId = -1;
                    short refId = -1;

                    if (tags != null) {
                        if (tags.has("building")) {
                            if (bldgCount >= 14000) continue;
                            type = OfflineVectorMap.TYPE_BUILDING;
                        } else {
                            String hwTag = tags.optString("highway", "");
                            String natTag = tags.optString("natural", "");
                            String watTag = tags.optString("waterway", "");
                            String railTag = tags.optString("railway", "");
                            boolean isGreen = tags.has("leisure") || tags.has("landuse")
                                    || "wood".equals(natTag) || "wetland".equals(natTag);

                            if ("water".equals(natTag)) {
                                type = OfflineVectorMap.TYPE_WATER_POLY;
                            } else if ("coastline".equals(natTag) || !watTag.isEmpty()) {
                                type = OfflineVectorMap.TYPE_WATER;
                            } else if (isGreen && hwTag.isEmpty()) {
                                type = OfflineVectorMap.TYPE_PARK;
                            } else if (!railTag.isEmpty()) {
                                type = OfflineVectorMap.TYPE_RAIL;
                            } else if (hwTag.equals("motorway") || hwTag.equals("trunk") || hwTag.equals("primary")) {
                                type = OfflineVectorMap.TYPE_PRIMARY;
                            } else if (hwTag.equals("secondary") || hwTag.equals("tertiary")) {
                                type = OfflineVectorMap.TYPE_SECONDARY;
                            } else if (hwTag.equals("footway") || hwTag.equals("path") || hwTag.equals("steps")
                                    || hwTag.equals("cycleway") || hwTag.equals("pedestrian")
                                    || hwTag.equals("track") || hwTag.equals("bridleway")) {
                                type = OfflineVectorMap.TYPE_FOOTPATH;
                            }

                            String nm = tags.optString("name", "").trim();
                            if (!nm.isEmpty()) nameId = internName(nm, nameMap, nameList);
                            String rf = tags.optString("ref", "").trim();
                            if (!rf.isEmpty()) {
                                int semi = rf.indexOf(';');
                                if (semi > 0) rf = rf.substring(0, semi).trim();
                                if (rf.length() > 8) rf = rf.substring(0, 8);
                                if (!rf.isEmpty()) refId = internName(rf, nameMap, nameList);
                            }
                        }
                    }

                    int cnt = geom.length();
                    int step = 1;
                    if (type == OfflineVectorMap.TYPE_BUILDING) {
                        if (cnt > 24) step = (int) Math.ceil(cnt / 18.0);
                    } else if (type == OfflineVectorMap.TYPE_PARK || type == OfflineVectorMap.TYPE_WATER_POLY) {
                        if (cnt > 48) step = (int) Math.ceil(cnt / 36.0);
                    } else {
                        step = cnt > 80 ? 2 : 1;
                    }

                    int maxPts = (cnt / step) + 2;
                    int[] lats = new int[maxPts];
                    int[] lons = new int[maxPts];
                    int pCnt = 0;
                    int wMinLa = Integer.MAX_VALUE, wMaxLa = Integer.MIN_VALUE;
                    int wMinLo = Integer.MAX_VALUE, wMaxLo = Integer.MIN_VALUE;

                    for (int j = 0; j < cnt; j += step) {
                        JSONObject g = geom.getJSONObject(j);
                        int la = (int) Math.round(g.getDouble("lat") * 1_000_000.0);
                        int lo = (int) Math.round(g.getDouble("lon") * 1_000_000.0);
                        lats[pCnt] = la; lons[pCnt] = lo; pCnt++;
                        if (la < wMinLa) wMinLa = la; if (la > wMaxLa) wMaxLa = la;
                        if (lo < wMinLo) wMinLo = lo; if (lo > wMaxLo) wMaxLo = lo;
                    }
                    if (((cnt - 1) % step) != 0) {
                        JSONObject g = geom.getJSONObject(cnt - 1);
                        int la = (int) Math.round(g.getDouble("lat") * 1_000_000.0);
                        int lo = (int) Math.round(g.getDouble("lon") * 1_000_000.0);
                        lats[pCnt] = la; lons[pCnt] = lo; pCnt++;
                        if (la < wMinLa) wMinLa = la; if (la > wMaxLa) wMaxLa = la;
                        if (lo < wMinLo) wMinLo = lo; if (lo > wMaxLo) wMaxLo = lo;
                    }
                    if (pCnt < 2) continue;
                    if (type == OfflineVectorMap.TYPE_BUILDING) {
                        if ((wMaxLa - wMinLa) < 40 && (wMaxLo - wMinLo) < 55) continue;
                        bldgCount++;
                    }
                    if (wMinLa < minLat) minLat = wMinLa; if (wMaxLa > maxLat) maxLat = wMaxLa;
                    if (wMinLo < minLon) minLon = wMinLo; if (wMaxLo > maxLon) maxLon = wMaxLo;

                    CompiledWay cw = new CompiledWay();
                    cw.type = (byte) type; cw.nameId = nameId; cw.refId = refId;
                    cw.minLa = wMinLa; cw.maxLa = wMaxLa; cw.minLo = wMinLo; cw.maxLo = wMaxLo;
                    cw.lats = lats; cw.lons = lons; cw.len = pCnt;
                    ways.add(cw);
                }
            }

            if (ways.isEmpty()) {
                cb.onFinished(false, Lang.t(ctx, "gps", "dl_no_roads"));
                return;
            }

            String safeFile = label.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
            if (safeFile.isEmpty()) safeFile = "mapa";
            File outFile = new File(OfflineVectorMap.getMapsDir(ctx), safeFile + ".c22map");
            File tmpFile = new File(OfflineVectorMap.getMapsDir(ctx), safeFile + ".c22map.part");
            DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmpFile), 16384));
            try {
                dos.writeByte('C'); dos.writeByte('2'); dos.writeByte('2'); dos.writeByte('M');
                dos.writeInt(2); // v2: road refId + buildings
                dos.writeUTF(label);
                dos.writeInt(minLat); dos.writeInt(maxLat);
                dos.writeInt(minLon); dos.writeInt(maxLon);
                dos.writeInt(nameList.size());
                for (int i = 0; i < nameList.size(); i++) {
                    dos.writeUTF(nameList.get(i));
                }
                dos.writeInt(ways.size());
                for (int i = 0; i < ways.size(); i++) {
                    CompiledWay cw = ways.get(i);
                    dos.writeByte(cw.type);
                    dos.writeShort(cw.nameId);
                    dos.writeShort(cw.refId);
                    dos.writeInt(cw.minLa); dos.writeInt(cw.maxLa);
                    dos.writeInt(cw.minLo); dos.writeInt(cw.maxLo);
                    dos.writeShort(cw.len);
                    for (int j = 0; j < cw.len; j++) {
                        dos.writeInt(cw.lats[j]);
                        dos.writeInt(cw.lons[j]);
                    }
                }
            } finally {
                dos.close();
            }
            // Atomic swap so the map engine never reads a half-written file
            if (outFile.exists()) outFile.delete();
            if (!tmpFile.renameTo(outFile)) {
                cb.onFinished(false, Lang.t(ctx, "gps", "dl_rename_err"));
                return;
            }

            OfflineVectorMap.reload(ctx);
            long kb = Math.max(1, outFile.length() / 1024L);
            cb.onFinished(true, Lang.tf(ctx, "gps", "dl_saved", label, ways.size(), bldgCount, kb));
        } catch (Exception e) {
            cb.onFinished(false, Lang.tf(ctx, "gps", "dl_save_err", String.valueOf(e.getMessage())));
        }
    }

    private static String fetchOverpassWithFallback(String query) {
        for (int m = 0; m < OVERPASS_MIRRORS.length; m++) {
            try {
                String resp = httpPost(OVERPASS_MIRRORS[m], "data=" + URLEncoder.encode(query, "UTF-8"), 60000);
                if (resp != null && resp.contains("\"elements\"")) return resp;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static short internName(String s, Map<String, Integer> map, List<String> list) {
        Integer existing = map.get(s);
        if (existing != null) return existing.shortValue();
        if (list.size() >= 32000) return (short) -1;
        int id = list.size();
        map.put(s, id);
        list.add(s);
        return (short) id;
    }

    private static class CompiledWay {
        byte type;
        short nameId;
        short refId;
        int minLa, maxLa, minLo, maxLo;
        int[] lats, lons;
        int len;
    }

    private static String httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "CatS22CoverGPS/2.5 (offline-map-client)");
        try {
            return readAll(conn.getInputStream());
        } finally {
            conn.disconnect();
        }
    }

    private static String httpPost(String urlStr, String body, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "CatS22CoverGPS/2.5 (offline-map-client)");
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        try {
            byte[] data = body.getBytes("UTF-8");
            OutputStream os = conn.getOutputStream();
            os.write(data);
            os.flush();
            os.close();
            return readAll(conn.getInputStream());
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"), 16384);
        StringBuilder sb = new StringBuilder(65536);
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) >= 0) sb.append(buf, 0, n);
        br.close();
        return sb.toString();
    }

    /**
     * Opt-in background map refresh: does NOTHING unless AppConfig.isAutoUpdateMaps(ctx) is checked!
     * If enabled, refreshes user .c22map regions older than 30 days.
     */
    public static void maybeAutoRefreshStaleMaps(final Context ctx) {
        if (ctx == null || !AppConfig.isAutoUpdateMaps(ctx)) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    long maxAgeMs = 30L * 24L * 3600L * 1000L;
                    long now = System.currentTimeMillis();
                    List<OfflineVectorMap.MapRegion> regs = OfflineVectorMap.getUserRegions(ctx);
                    for (OfflineVectorMap.MapRegion r : regs) {
                        if (r.isDemoAsset || r.filePath == null) continue;
                        File f = new File(r.filePath);
                        if (f.exists() && (now - f.lastModified()) > maxAgeMs) {
                            double spanKm = Math.max(3.5, Math.min(14.0,
                                    ((r.maxLatE6 - r.minLatE6) / 1_000_000.0) * 111.32 * 0.5));
                            CoverLogger.log("MAP", "Auto-updating stale map (>30d): " + r.name);
                            downloadAroundInternal(ctx, r.name, r.centerLat(), r.centerLon(), spanKm, new Callback() {
                                @Override public void onProgress(String msg) {}
                                @Override public void onFinished(boolean ok, String msg) {
                                    CoverLogger.log("MAP", "Auto-update finished (" + ok + "): " + msg);
                                }
                            });
                            break; // max 1 stale region per launch to save battery/data
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }).start();
    }
}
