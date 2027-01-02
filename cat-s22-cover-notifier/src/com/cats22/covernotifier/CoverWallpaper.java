package com.cats22.covernotifier;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Movie;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight custom Cover Wallpaper engine supporting:
 * - Static images (JPG, PNG, WebP)
 * - Animated GIFs (via android.graphics.Movie -> pre-rendered compact frames)
 * - Short video clips (MP4 / WebM via MediaMetadataRetriever -> up to 24 crisp 160x160 frames)
 * - Playback modes: Normal LOOP (0..N-1..0) and smooth PING-PONG (0..N-1..0 reversed!)
 * - 1-click Reset back to default theme background!
 *
 * Pre-rendering up to 24 square frames at 160x160 keeps RAM < 1.5 MB, uses zero background
 * MediaPlayer/codec battery, and allows true reverse Ping-Pong playback on Android 8-17!
 */
public class CoverWallpaper {
    private static final String DIR_NAME = "cover_wallpaper";
    private static final String META_FILE = "meta.txt";
    private static final int TARGET_SIZE = 144;
    private static final int MAX_FRAMES = 36;
    private static final long MAX_VIDEO_MS = 4500L;

    public static class FrameBlend {
        public final Bitmap curr;
        public final Bitmap next;
        public final float frac; // 0..1 crossfade blend into next
        public FrameBlend(Bitmap c, Bitmap n, float f) { this.curr = c; this.next = n; this.frac = f; }
    }

    private static volatile boolean loaded = false;
    private static volatile Bitmap[] frames = null;
    private static volatile int frameDelayMs = 110;
    private static volatile String sourceKind = "";

    public interface ImportCallback {
        void onDone(boolean ok, String summary);
    }

    public static synchronized boolean hasWallpaper(Context ctx) {
        ensureLoaded(ctx);
        return frames != null && frames.length > 0;
    }

    public static synchronized boolean isAnimated(Context ctx) {
        ensureLoaded(ctx);
        return frames != null && frames.length > 1;
    }

    public static synchronized int getFrameDelayMs(Context ctx) {
        ensureLoaded(ctx);
        int fps = AppConfig.getWallpaperFps(ctx);
        return Math.max(40, Math.round(1000f / Math.max(2, fps)));
    }

    /** Refresh interval for the animation loop (higher rate when Smooth Crossfade is enabled). */
    public static synchronized int getTickIntervalMs(Context ctx) {
        int delay = getFrameDelayMs(ctx);
        if (AppConfig.isWallpaperSmooth(ctx) && isAnimated(ctx)) {
            return Math.min(delay, 38); // ~26 FPS smooth crossfade interpolation
        }
        return delay;
    }

    public static synchronized int getFrameCount(Context ctx) {
        ensureLoaded(ctx);
        return frames != null ? frames.length : 0;
    }

    public static synchronized FrameBlend getCurrentFrameBlend(Context ctx) {
        ensureLoaded(ctx);
        if (frames == null || frames.length == 0) return null;
        if (frames.length == 1) return new FrameBlend(frames[0], null, 0f);

        int n = frames.length;
        float delay = (float) getFrameDelayMs(ctx);
        double posF = SystemClock.uptimeMillis() / (double) delay;
        long tick = (long) Math.floor(posF);
        float frac = (float) (posF - tick);

        int idxCurr, idxNext;
        if (AppConfig.isWallpaperPingPong(ctx) && n >= 2) {
            int cycle = (n - 1) * 2;
            int p0 = (int) (tick % cycle);
            int p1 = (p0 + 1) % cycle;
            idxCurr = (p0 < n) ? p0 : (cycle - p0);
            idxNext = (p1 < n) ? p1 : (cycle - p1);
        } else {
            idxCurr = (int) (tick % n);
            idxNext = (idxCurr + 1) % n;
        }
        idxCurr = Math.max(0, Math.min(n - 1, idxCurr));
        idxNext = Math.max(0, Math.min(n - 1, idxNext));
        return new FrameBlend(frames[idxCurr], frames[idxNext], AppConfig.isWallpaperSmooth(ctx) ? frac : 0f);
    }

    public static synchronized Bitmap getCurrentFrame(Context ctx) {
        FrameBlend fb = getCurrentFrameBlend(ctx);
        return fb != null ? fb.curr : null;
    }

    public static synchronized void clear(Context ctx) {
        if (frames != null) {
            for (Bitmap b : frames) {
                if (b != null && !b.isRecycled()) b.recycle();
            }
        }
        frames = null;
        loaded = true;
        frameDelayMs = 110;
        sourceKind = "";
        if (ctx != null) {
            deleteDir(new File(ctx.getApplicationContext().getFilesDir(), DIR_NAME));
        }
    }

    private static synchronized void ensureLoaded(Context ctx) {
        if (loaded || ctx == null) return;
        loaded = true;
        File dir = new File(ctx.getApplicationContext().getFilesDir(), DIR_NAME);
        File meta = new File(dir, META_FILE);
        if (!meta.exists()) return;
        try {
            int count = 0;
            int delay = 110;
            String kind = "";
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(meta), "UTF-8"));
            try {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("count=")) count = Integer.parseInt(line.substring(6).trim());
                    else if (line.startsWith("delay=")) delay = Integer.parseInt(line.substring(6).trim());
                    else if (line.startsWith("kind=")) kind = line.substring(5).trim();
                }
            } finally {
                br.close();
            }
            if (count <= 0) return;
            List<Bitmap> list = new ArrayList<Bitmap>(count);
            for (int i = 0; i < count; i++) {
                File f = new File(dir, "f_" + i + ".jpg");
                if (!f.exists()) break;
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (b != null) list.add(b);
            }
            if (!list.isEmpty()) {
                frames = list.toArray(new Bitmap[0]);
                frameDelayMs = Math.max(60, Math.min(500, delay));
                sourceKind = kind;
            }
        } catch (Throwable t) {
            CoverLogger.logError("WALLPAPER", "Failed loading cached wallpaper", t);
        }
    }

    /** Imports an image (JPG/PNG/WebP), animated GIF, or video (MP4/WebM) on a background thread. */
    public static void importFromUriAsync(final Context ctx, final Uri uri, final ImportCallback cb) {
        if (ctx == null || uri == null) {
            if (cb != null) cb.onDone(false, "Invalid file");
            return;
        }
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ContentResolver cr = app.getContentResolver();
                    String mime = cr.getType(uri);
                    String lowerMime = mime != null ? mime.toLowerCase(java.util.Locale.US) : "";
                    String lowerUri = uri.toString().toLowerCase(java.util.Locale.US);

                    boolean isVideo = lowerMime.startsWith("video/")
                            || lowerUri.endsWith(".mp4") || lowerUri.endsWith(".webm")
                            || lowerUri.endsWith(".mkv") || lowerUri.endsWith(".mov");
                    boolean isGif = lowerMime.contains("gif") || lowerUri.endsWith(".gif");

                    List<Bitmap> outFrames = new ArrayList<Bitmap>();
                    int delayMs = 110;
                    String kind = "IMAGE";

                    if (isVideo) {
                        kind = "VIDEO";
                        delayMs = extractVideoFrames(app, uri, outFrames);
                    } else if (isGif) {
                        kind = "GIF";
                        delayMs = extractGifFrames(app, uri, outFrames);
                    } else {
                        // Try static image first; if it happens to be an animated GIF without .gif extension, check header!
                        byte[] bytes = readAllBytes(cr, uri, 8 * 1024 * 1024);
                        if (bytes != null && bytes.length >= 6
                                && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') {
                            kind = "GIF";
                            delayMs = extractGifFromBytes(bytes, outFrames);
                        } else if (bytes != null && bytes.length > 0) {
                            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                            if (bmp != null) {
                                outFrames.add(centerCropSquare(bmp, TARGET_SIZE));
                                if (bmp != outFrames.get(0)) bmp.recycle();
                            }
                        }
                    }

                    if (outFrames.isEmpty()) {
                        if (cb != null) cb.onDone(false, Lang.t(app, "main", "wp_err_decode"));
                        return;
                    }

                    // Persist frames to internal storage
                    File dir = new File(app.getFilesDir(), DIR_NAME);
                    deleteDir(dir);
                    dir.mkdirs();

                    for (int i = 0; i < outFrames.size(); i++) {
                        File f = new File(dir, "f_" + i + ".jpg");
                        FileOutputStream fos = new FileOutputStream(f);
                        try {
                            outFrames.get(i).compress(Bitmap.CompressFormat.JPEG, 88, fos);
                        } finally {
                            fos.close();
                        }
                    }
                    File meta = new File(dir, META_FILE);
                    FileOutputStream mf = new FileOutputStream(meta);
                    try {
                        String txt = "count=" + outFrames.size() + "\ndelay=" + delayMs + "\nkind=" + kind + "\n";
                        mf.write(txt.getBytes("UTF-8"));
                    } finally {
                        mf.close();
                    }

                    // Swap into RAM cache atomically
                    synchronized (CoverWallpaper.class) {
                        if (frames != null) {
                            for (Bitmap old : frames) {
                                if (old != null && !old.isRecycled()) old.recycle();
                            }
                        }
                        frames = outFrames.toArray(new Bitmap[0]);
                        frameDelayMs = delayMs;
                        sourceKind = kind;
                        loaded = true;
                    }

                    String summary = (outFrames.size() > 1)
                            ? Lang.tf(app, "main", "wp_saved_anim", kind, outFrames.size())
                            : Lang.t(app, "main", "wp_saved_static");
                    CoverLogger.log("WALLPAPER", "Imported " + kind + " (" + outFrames.size() + " frames, delay=" + delayMs + "ms)");
                    if (cb != null) cb.onDone(true, summary);
                } catch (Throwable t) {
                    CoverLogger.logError("WALLPAPER", "Import failed", t);
                    if (cb != null) cb.onDone(false, Lang.t(app, "main", "wp_err_decode"));
                }
            }
        }).start();
    }

    @SuppressWarnings("deprecation")
    private static int extractGifFrames(Context app, Uri uri, List<Bitmap> out) throws Exception {
        byte[] bytes = readAllBytes(app.getContentResolver(), uri, 10 * 1024 * 1024);
        if (bytes == null || bytes.length == 0) return 110;
        return extractGifFromBytes(bytes, out);
    }

    @SuppressWarnings("deprecation")
    private static int extractGifFromBytes(byte[] bytes, List<Bitmap> out) {
        Movie movie = Movie.decodeByteArray(bytes, 0, bytes.length);
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) {
            Bitmap fb = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (fb != null) {
                out.add(centerCropSquare(fb, TARGET_SIZE));
                if (fb != out.get(0)) fb.recycle();
            }
            return 110;
        }
        int dur = movie.duration();
        if (dur <= 0) {
            // Single-frame GIF
            Bitmap raw = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(raw);
            c.drawColor(Color.BLACK);
            movie.setTime(0);
            movie.draw(c, 0, 0);
            out.add(centerCropSquare(raw, TARGET_SIZE));
            raw.recycle();
            return 110;
        }
        int sampleCount = Math.max(4, Math.min(MAX_FRAMES, Math.round(dur / 90f)));
        int delay = Math.max(70, Math.min(250, dur / sampleCount));
        Bitmap raw = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(raw);
        for (int i = 0; i < sampleCount; i++) {
            int tMs = (int) ((i * (long) dur) / sampleCount);
            c.drawColor(Color.BLACK);
            movie.setTime(tMs);
            movie.draw(c, 0, 0);
            out.add(centerCropSquare(raw, TARGET_SIZE));
        }
        raw.recycle();
        return delay;
    }

    private static int extractVideoFrames(Context app, Uri uri, List<Bitmap> out) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(app, uri);
            String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long totalMs = 2000L;
            if (durStr != null) {
                try { totalMs = Long.parseLong(durStr); } catch (Exception ignored) {}
            }
            long clipMs = Math.max(300L, Math.min(MAX_VIDEO_MS, totalMs));
            int count = Math.max(6, Math.min(MAX_FRAMES, (int) (clipMs / 120L)));
            int delay = (int) Math.max(80L, Math.min(220L, clipMs / count));

            for (int i = 0; i < count; i++) {
                long timeUs = ((i * clipMs) / count) * 1000L;
                Bitmap frame = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame == null) {
                    frame = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST);
                }
                if (frame != null) {
                    out.add(centerCropSquare(frame, TARGET_SIZE));
                    frame.recycle();
                }
            }
            return delay;
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
    }

    /** Scales while preserving full original aspect ratio so the user can pan/resize W/H/X/Y freely! */
    private static Bitmap centerCropSquare(Bitmap src, int target) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        int maxSide = Math.max(w, h);
        if (maxSide <= target) {
            return src.copy(Bitmap.Config.ARGB_8888, false);
        }
        float s = (float) target / (float) maxSide;
        int nw = Math.max(1, Math.round(w * s));
        int nh = Math.max(1, Math.round(h * s));
        return Bitmap.createScaledBitmap(src, nw, nh, true);
    }

    private static byte[] readAllBytes(ContentResolver cr, Uri uri, int maxBytes) throws Exception {
        InputStream in = cr.openInputStream(uri);
        if (in == null) return null;
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            int total = 0;
            while ((r = in.read(buf)) > 0) {
                total += r;
                if (total > maxBytes) break;
                bos.write(buf, 0, r);
            }
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) deleteDir(k);
            }
        }
        f.delete();
    }
}
