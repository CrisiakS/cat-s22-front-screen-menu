package com.cats22.covernotifier;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight, zero-API-key Weather engine powered by Open-Meteo.
 * - Tiny ~900-byte JSON fetch, 45-minute cache, zero background polling!
 * - Uses cached Fused/GPS coordinates (zero GPS wake) or user-selected city.
 * - Persists last forecast in SharedPreferences for 100% offline reading in the field.
 */
public class CoverWeather {
    public static final int ICON_SUN = 0;
    public static final int ICON_PARTLY = 1;
    public static final int ICON_CLOUD = 2;
    public static final int ICON_FOG = 3;
    public static final int ICON_RAIN = 4;
    public static final int ICON_SNOW = 5;
    public static final int ICON_STORM = 6;
    public static final int ICON_NIGHT = 7;

    public static volatile boolean hasData = false;
    public static volatile boolean fetching = false;
    public static volatile int tempC = 0;
    public static volatile int feelsLikeC = 0;
    public static volatile int windKmh = 0;
    public static volatile int rainProbPct = 0;
    public static volatile int wmoCode = 0;
    public static volatile boolean isDay = true;
    public static volatile String conditionLabel = "BRAK DANYCH";
    public static volatile String locationName = "AUTO";
    public static volatile String updatedHHmm = "--:--";
    public static volatile long lastFetchMs = 0L;
    public static volatile String lastError = "";

    // 3-day compact forecast (index 0 = today/tomorrow, 1, 2)
    public static final String[] dayLabels = new String[]{"DZIŚ", "JUTRO", "+2 DNI"};
    public static final int[] dayMinC = new int[]{0, 0, 0};
    public static final int[] dayMaxC = new int[]{0, 0, 0};
    public static final int[] dayWmo = new int[]{0, 0, 0};
    public static final int[] dayRainPct = new int[]{0, 0, 0};

    public static volatile int weatherPage = 0; // 0 = Current CRT Meteo, 1 = 3-Day Forecast

    private static final String PREFS = "cover_weather_prefs";
    private static final long CACHE_TTL_MS = 45L * 60L * 1000L; // 45 min battery-friendly TTL

    public interface Callback {
        void onUpdated(boolean ok);
    }

    public static void loadCached(Context ctx) {
        if (ctx == null) return;
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        hasData = p.getBoolean("has_data", false);
        tempC = p.getInt("temp", 0);
        feelsLikeC = p.getInt("feels", 0);
        windKmh = p.getInt("wind", 0);
        rainProbPct = p.getInt("rain", 0);
        wmoCode = p.getInt("wmo", 0);
        isDay = p.getBoolean("is_day", true);
        conditionLabel = p.getString("cond", wmoToPolish(wmoCode));
        locationName = p.getString("loc_name", "AUTO");
        updatedHHmm = p.getString("upd", "--:--");
        lastFetchMs = p.getLong("ts", 0L);
        for (int i = 0; i < 3; i++) {
            dayLabels[i] = p.getString("dl_" + i, i == 0 ? "DZIŚ" : (i == 1 ? "JUTRO" : "+2 DNI"));
            dayMinC[i] = p.getInt("dmin_" + i, 0);
            dayMaxC[i] = p.getInt("dmax_" + i, 0);
            dayWmo[i] = p.getInt("dwmo_" + i, 0);
            dayRainPct[i] = p.getInt("drain_" + i, 0);
        }
    }

    public static void setCustomCity(Context ctx, String name, double lat, double lon) {
        if (ctx == null) return;
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean("custom_loc", true)
                .putString("custom_name", name.trim().toUpperCase(Locale.getDefault()))
                .putString("custom_lat", Double.toString(lat))
                .putString("custom_lon", Double.toString(lon))
                .apply();
        locationName = name.trim().toUpperCase(Locale.getDefault());
    }

    public static void useAutoLocation(Context ctx) {
        if (ctx == null) return;
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean("custom_loc", false).apply();
        locationName = "AUTO";
    }

    public static boolean isUsingCustomCity(Context ctx) {
        if (ctx == null) return false;
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean("custom_loc", false);
    }

    /** Refreshes weather if stale (> 45 min) or forced. Never wakes GPS hardware! */
    public static void refreshIfNeeded(final Context ctx, final boolean force, final Callback cb) {
        if (ctx == null) return;
        loadCached(ctx);
        long now = System.currentTimeMillis();
        if (!force && hasData && (now - lastFetchMs) < CACHE_TTL_MS) {
            if (cb != null) cb.onUpdated(true);
            return;
        }
        if (fetching) return;
        fetching = true;
        lastError = "";

        final Context appCtx = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    SharedPreferences p = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                    double lat = Double.NaN, lon = Double.NaN;
                    String label = Lang.t(appCtx, "weather", "loc_local");

                    if (p.getBoolean("custom_loc", false)) {
                        lat = Double.parseDouble(p.getString("custom_lat", "52.2297"));
                        lon = Double.parseDouble(p.getString("custom_lon", "21.0122"));
                        label = p.getString("custom_name", Lang.t(appCtx, "weather", "loc_city"));
                    } else {
                        // Zero-battery: read best cached Fused/GPS/Network fix, or fallback to user's offline map center!
                        Location cached = CoverGpsEngine.getBestLastKnownLocation(appCtx);
                        if (cached != null) {
                            lat = cached.getLatitude();
                            lon = cached.getLongitude();
                            label = Lang.t(appCtx, "weather", "loc_gps_net");
                        } else if (CoverGpsEngine.hasFix) {
                            lat = CoverGpsEngine.lat;
                            lon = CoverGpsEngine.lon;
                            label = "GPS";
                        } else {
                            java.util.List<OfflineVectorMap.MapRegion> regs = OfflineVectorMap.getUserRegions(appCtx);
                            if (!regs.isEmpty()) {
                                lat = regs.get(0).centerLat();
                                lon = regs.get(0).centerLon();
                                label = regs.get(0).name;
                            }
                        }
                    }

                    if (Double.isNaN(lat) || Double.isNaN(lon)) {
                        lastError = Lang.t(appCtx, "weather", "err_no_loc");
                        return;
                    }

                    String urlStr = String.format(Locale.US,
                            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                    + "&current=temperature_2m,apparent_temperature,is_day,weather_code,wind_speed_10m"
                                    + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                                    + "&timezone=auto&forecast_days=3",
                            lat, lon);

                    String body = httpGet(urlStr, 12000);
                    JSONObject root = new JSONObject(body);
                    JSONObject cur = root.getJSONObject("current");

                    tempC = (int) Math.round(cur.getDouble("temperature_2m"));
                    feelsLikeC = (int) Math.round(cur.optDouble("apparent_temperature", tempC));
                    windKmh = (int) Math.round(cur.optDouble("wind_speed_10m", 0.0));
                    wmoCode = cur.optInt("weather_code", 0);
                    isDay = cur.optInt("is_day", 1) == 1;
                    conditionLabel = wmoToPolish(wmoCode);
                    locationName = label;

                    JSONObject daily = root.optJSONObject("daily");
                    if (daily != null) {
                        JSONArray dates = daily.optJSONArray("time");
                        JSONArray maxs = daily.optJSONArray("temperature_2m_max");
                        JSONArray mins = daily.optJSONArray("temperature_2m_min");
                        JSONArray wmos = daily.optJSONArray("weather_code");
                        JSONArray probs = daily.optJSONArray("precipitation_probability_max");
                        for (int i = 0; i < 3; i++) {
                            if (maxs != null && i < maxs.length()) dayMaxC[i] = (int) Math.round(maxs.getDouble(i));
                            if (mins != null && i < mins.length()) dayMinC[i] = (int) Math.round(mins.getDouble(i));
                            if (wmos != null && i < wmos.length()) dayWmo[i] = wmos.getInt(i);
                            if (probs != null && i < probs.length() && !probs.isNull(i)) dayRainPct[i] = probs.getInt(i);
                            else dayRainPct[i] = 0;
                            if (i == 0) dayLabels[i] = "DZIŚ";
                            else if (i == 1) dayLabels[i] = "JUTRO";
                            else if (dates != null && i < dates.length()) {
                                String d = dates.getString(i); // yyyy-MM-dd -> dd.MM
                                dayLabels[i] = d.length() >= 10 ? (d.substring(8, 10) + "." + d.substring(5, 7)) : "+2 DNI";
                            }
                        }
                        rainProbPct = dayRainPct[0];
                    }

                    lastFetchMs = System.currentTimeMillis();
                    updatedHHmm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(lastFetchMs));
                    hasData = true;
                    saveCache(appCtx);
                    ok = true;
                } catch (Exception e) {
                    lastError = Lang.t(appCtx, "weather", "err_offline");
                } finally {
                    fetching = false;
                    if (cb != null) cb.onUpdated(ok);
                }
            }
        }).start();
    }

    private static void saveCache(Context ctx) {
        SharedPreferences.Editor ed = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putBoolean("has_data", true)
                .putInt("temp", tempC)
                .putInt("feels", feelsLikeC)
                .putInt("wind", windKmh)
                .putInt("rain", rainProbPct)
                .putInt("wmo", wmoCode)
                .putBoolean("is_day", isDay)
                .putString("cond", conditionLabel)
                .putString("loc_name", locationName)
                .putString("upd", updatedHHmm)
                .putLong("ts", lastFetchMs);
        for (int i = 0; i < 3; i++) {
            ed.putString("dl_" + i, dayLabels[i]);
            ed.putInt("dmin_" + i, dayMinC[i]);
            ed.putInt("dmax_" + i, dayMaxC[i]);
            ed.putInt("dwmo_" + i, dayWmo[i]);
            ed.putInt("drain_" + i, dayRainPct[i]);
        }
        ed.apply();
    }

    public static int getIconType(int wmo, boolean day) {
        if (wmo == 0) return day ? ICON_SUN : ICON_NIGHT;
        if (wmo == 1 || wmo == 2) return ICON_PARTLY;
        if (wmo == 3) return ICON_CLOUD;
        if (wmo == 45 || wmo == 48) return ICON_FOG;
        if ((wmo >= 51 && wmo <= 67) || (wmo >= 80 && wmo <= 82)) return ICON_RAIN;
        if ((wmo >= 71 && wmo <= 77) || wmo == 85 || wmo == 86) return ICON_SNOW;
        if (wmo >= 95) return ICON_STORM;
        return ICON_CLOUD;
    }

    public static int getCurrentIconType() {
        return getIconType(wmoCode, isDay);
    }

    public static String getConditionLabel(Context ctx) {
        if (!hasData) return AppConfig.tr(ctx, "BRAK DANYCH", "NO DATA");
        return AppConfig.isEn(ctx) ? wmoToEnglish(wmoCode) : wmoToPolish(wmoCode);
    }

    public static String getDayLabel(Context ctx, int i) {
        if (i < 0 || i >= 3) return "";
        if (!AppConfig.isEn(ctx)) return dayLabels[i];
        if (i == 0) return "TODAY";
        if (i == 1) return "TOMORROW";
        return "+2 DAYS";
    }

    public static String wmoToEnglish(int wmo) {
        if (wmo == 0) return "CLEAR SKY";
        if (wmo == 1) return "MOSTLY CLEAR";
        if (wmo == 2) return "PARTLY CLOUDY";
        if (wmo == 3) return "OVERCAST";
        if (wmo == 45 || wmo == 48) return "FOG";
        if (wmo >= 51 && wmo <= 57) return "DRIZZLE";
        if (wmo >= 61 && wmo <= 65) return "RAIN";
        if (wmo == 66 || wmo == 67) return "FREEZING RAIN";
        if (wmo >= 71 && wmo <= 77) return "SNOW";
        if (wmo >= 80 && wmo <= 82) return "SHOWERS";
        if (wmo == 85 || wmo == 86) return "SNOWSTORM";
        if (wmo >= 95) return "STORM";
        return "VARIABLE";
    }

    public static String wmoToPolish(int wmo) {
        if (wmo == 0) return "BEZCHMURNIE";
        if (wmo == 1) return "POGODNIE";
        if (wmo == 2) return "CZĘŚĆ. CHMUR";
        if (wmo == 3) return "POCHMURNO";
        if (wmo == 45 || wmo == 48) return "MGŁA";
        if (wmo >= 51 && wmo <= 57) return "MŻAWKA";
        if (wmo >= 61 && wmo <= 65) return "DESZCZ";
        if (wmo == 66 || wmo == 67) return "MARZN. DESZCZ";
        if (wmo >= 71 && wmo <= 77) return "ŚNIEG";
        if (wmo >= 80 && wmo <= 82) return "PRZELOTNY";
        if (wmo == 85 || wmo == 86) return "ŚNIEŻYCA";
        if (wmo >= 95) return "BURZA";
        return "ZMIENNIE";
    }

    private static String httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "CatS22CoverMeteo/2.12");
        try {
            InputStream is = conn.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"), 4096);
            StringBuilder sb = new StringBuilder(2048);
            char[] buf = new char[2048];
            int n;
            while ((n = br.read(buf)) >= 0) sb.append(buf, 0, n);
            br.close();
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }
}
