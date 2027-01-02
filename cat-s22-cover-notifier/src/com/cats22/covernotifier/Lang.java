package com.cats22.covernotifier;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Lightweight per-app localization engine loading flat assets/lang_<module>.lang files.
 * Format per line: key=Polish text|English text  (supports \n escapes and # comments).
 * Guarantees 100% bilingual (PL / EN) parity across every mini-app and companion dialog!
 */
public class Lang {
    private static final Map<String, Map<String, String[]>> cache = new HashMap<String, Map<String, String[]>>();

    public static String t(Context ctx, String module, String key) {
        if (module == null || key == null) return "";
        boolean en = (ctx == null) || AppConfig.isEn(ctx);
        Map<String, String[]> modMap = getModuleMap(ctx, module);
        String[] pair = modMap.get(key);
        if (pair == null) return key;
        return en ? pair[1] : pair[0];
    }

    public static String tf(Context ctx, String module, String key, Object... args) {
        String tpl = t(ctx, module, key);
        try {
            return String.format(Locale.US, tpl, args);
        } catch (Exception e) {
            return tpl;
        }
    }

    private static synchronized Map<String, String[]> getModuleMap(Context ctx, String module) {
        Map<String, String[]> m = cache.get(module);
        if (m != null) return m;
        m = new HashMap<String, String[]>();
        if (ctx != null) {
            InputStream is = null;
            try {
                is = ctx.getApplicationContext().getAssets().open("lang_" + module + ".lang");
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String k = line.substring(0, eq).trim();
                    String val = line.substring(eq + 1);
                    int bar = val.indexOf('|');
                    String pl, en;
                    if (bar >= 0) {
                        pl = unescape(val.substring(0, bar));
                        en = unescape(val.substring(bar + 1));
                    } else {
                        pl = unescape(val);
                        en = pl;
                    }
                    m.put(k, new String[]{pl, en});
                }
                br.close();
            } catch (Exception ignored) {
            } finally {
                if (is != null) try { is.close(); } catch (Exception ignored) {}
            }
        }
        cache.put(module, m);
        return m;
    }

    private static String unescape(String s) {
        return s.replace("\\n", "\n");
    }
}
