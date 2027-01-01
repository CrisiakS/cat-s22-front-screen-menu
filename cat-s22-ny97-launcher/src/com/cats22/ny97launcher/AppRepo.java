package com.cats22.ny97launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lightweight installed-app repository with CRT phosphor monochrome icon rendering.
 */
public class AppRepo {
    public static class AppEntry {
        public String label;
        public String pkg;
        public String activity;
        public Bitmap origIcon;
        public Bitmap monoIcon;
        public int monoPaletteIdx = -1;
    }

    private static volatile List<AppEntry> cachedApps = new ArrayList<AppEntry>();
    private static volatile Map<String, AppEntry> byPkg = new HashMap<String, AppEntry>();

    public static List<AppEntry> getAll() {
        return cachedApps;
    }

    public static AppEntry findByPackage(String pkg) {
        if (pkg == null) return null;
        return byPkg.get(pkg);
    }

    /** Loads all launchable apps (call on background thread). */
    public static List<AppEntry> reloadSync(Context ctx) {
        PackageManager pm = ctx.getApplicationContext().getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(main, 0);

        String myPkg = ctx.getPackageName();
        ArrayList<AppEntry> out = new ArrayList<AppEntry>();
        HashMap<String, AppEntry> map = new HashMap<String, AppEntry>();
        int iconPx = Math.max(48, Math.round(38f * ctx.getResources().getDisplayMetrics().density));

        for (int i = 0; i < list.size(); i++) {
            ResolveInfo ri = list.get(i);
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (myPkg.equals(pkg)) continue; // Don't list launcher inside itself

            AppEntry e = new AppEntry();
            CharSequence cs = ri.loadLabel(pm);
            e.label = (cs != null && cs.length() > 0) ? cs.toString().trim() : pkg;
            e.pkg = pkg;
            e.activity = ri.activityInfo.name;
            try {
                Drawable d = ri.loadIcon(pm);
                e.origIcon = drawableToBitmap(d, iconPx);
            } catch (Exception ignored) {
            }
            out.add(e);
            if (!map.containsKey(pkg)) map.put(pkg, e);
        }

        final Collator coll = Collator.getInstance(new Locale("pl", "PL"));
        coll.setStrength(Collator.PRIMARY);
        Collections.sort(out, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return coll.compare(a.label, b.label);
            }
        });

        cachedApps = out;
        byPkg = map;
        return out;
    }

    /** Returns either the CRT phosphor monochrome icon or original icon based on user preference. */
    public static Bitmap getDisplayIcon(Context ctx, AppEntry e) {
        if (e == null || e.origIcon == null) return null;
        if (!LauncherConfig.isMonoIconsEnabled(ctx)) return e.origIcon;
        int palIdx = LauncherConfig.getPaletteIndex(ctx);
        if (e.monoIcon != null && e.monoPaletteIdx == palIdx) return e.monoIcon;
        e.monoIcon = toPhosphorBitmap(e.origIcon, LauncherConfig.getPalette(ctx));
        e.monoPaletteIdx = palIdx;
        return e.monoIcon;
    }

    /** Resolves the 9 pinned speed-dial apps [0..8] for physical keys 1..9. */
    public static AppEntry[] resolvePinnedSlots(Context ctx) {
        AppEntry[] slots = new AppEntry[9];
        for (int i = 0; i < 9; i++) {
            String savedPkg = LauncherConfig.getSlotPackage(ctx, i);
            AppEntry e = findByPackage(savedPkg);
            if (e == null) {
                String[] cands = LauncherConfig.DEFAULT_SLOT_CANDIDATES[i];
                for (int c = 0; c < cands.length; c++) {
                    e = findByPackage(cands[c]);
                    if (e != null) break;
                }
            }
            slots[i] = e;
        }
        return slots;
    }

    public static boolean launch(Context ctx, AppEntry e) {
        if (ctx == null || e == null) return false;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setComponent(new ComponentName(e.pkg, e.activity));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ctx.startActivity(i);
            return true;
        } catch (Exception ex) {
            try {
                Intent fb = ctx.getPackageManager().getLaunchIntentForPackage(e.pkg);
                if (fb != null) {
                    fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(fb);
                    return true;
                }
            } catch (Exception ignored) {
            }
            return false;
        }
    }

    private static Bitmap drawableToBitmap(Drawable d, int size) {
        if (d == null) return null;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, size, size);
        d.draw(c);
        return bmp;
    }

    private static Bitmap toPhosphorBitmap(Bitmap src, LauncherConfig.Palette pal) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // Map RGB luminance into crisp glowing CRT phosphor tint!
        float[] mat = new float[]{
                0.30f * pal.rMul, 0.59f * pal.rMul, 0.11f * pal.rMul, 0f, 18f * pal.rMul,
                0.30f * pal.gMul, 0.59f * pal.gMul, 0.11f * pal.gMul, 0f, 18f * pal.gMul,
                0.30f * pal.bMul, 0.59f * pal.bMul, 0.11f * pal.bMul, 0f, 18f * pal.bMul,
                0f, 0f, 0f, 1f, 0f
        };
        p.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(mat)));
        c.drawBitmap(src, 0f, 0f, p);
        return out;
    }
}
