package com.cats22.ny97launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.text.TextPaint;
import android.view.View;

import java.util.Locale;

/**
 * Single tactical USPF-97 CRT tile in the 3x3 Home Speed-Dial Grid (mapped to physical keys 1..9).
 */
public class CrtSlotTileView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Rect dstRect = new Rect();

    private final int slotNumber; // 1..9
    private AppRepo.AppEntry entry;
    private boolean focusedTile = false;

    public CrtSlotTileView(Context ctx, int slotNumber) {
        super(ctx);
        this.slotNumber = slotNumber;
        setFocusable(true);
        setClickable(true);
        setLongClickable(true);
        strokeP.setStyle(Paint.Style.STROKE);
        tp.setTypeface(LauncherConfig.getPixelFont(ctx));
    }

    public int getSlotNumber() {
        return slotNumber;
    }

    public void setAppEntry(AppRepo.AppEntry e) {
        this.entry = e;
        invalidate();
    }

    public AppRepo.AppEntry getAppEntry() {
        return entry;
    }

    public void setFocusedTile(boolean f) {
        if (this.focusedTile != f) {
            this.focusedTile = f;
            invalidate();
        }
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        focusedTile = gainFocus;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        LauncherConfig.Palette pal = LauncherConfig.getPalette(getContext());
        boolean hi = focusedTile || isPressed();

        // Tile background
        p.setColor(hi ? pal.focusBg : pal.panelBg);
        c.drawRect(0, 0, w, h, p);

        // Outer tactical wireframe border
        strokeP.setColor(hi ? pal.bright : pal.dim);
        strokeP.setStrokeWidth(hi ? 2.0f * d : 1.0f * d);
        float pad = strokeP.getStrokeWidth() * 0.5f;
        c.drawRect(pad, pad, w - pad, h - pad, strokeP);

        // Corner brackets for focused tile (authentic Escape '97 target lock!)
        if (hi) {
            float br = 7f * d;
            strokeP.setColor(pal.primary);
            strokeP.setStrokeWidth(2.2f * d);
            c.drawLine(0, 0, br, 0, strokeP);
            c.drawLine(0, 0, 0, br, strokeP);
            c.drawLine(w - br, 0, w, 0, strokeP);
            c.drawLine(w, 0, w, br, strokeP);
            c.drawLine(0, h, br, h, strokeP);
            c.drawLine(0, h - br, 0, h, strokeP);
            c.drawLine(w - br, h, w, h, strokeP);
            c.drawLine(w, h - br, w, h, strokeP);
        }

        // Physical keypad number badge [1]..[9] in top-left
        tp.setFakeBoldText(true);
        tp.setTextAlign(Paint.Align.LEFT);
        tp.setTextSize(10.5f * d);
        tp.setColor(hi ? pal.accent : pal.primary);
        c.drawText("[" + slotNumber + "]", 4.5f * d, 13f * d, tp);

        // Icon centered
        Bitmap ico = (entry != null) ? AppRepo.getDisplayIcon(getContext(), entry) : null;
        int icoSize = Math.min(Math.round(34f * d), Math.min(w - Math.round(16f * d), h - Math.round(32f * d)));
        if (ico != null && icoSize > 12) {
            int cx = w / 2;
            int cy = Math.round(h * 0.44f);
            dstRect.set(cx - icoSize / 2, cy - icoSize / 2, cx + icoSize / 2, cy + icoSize / 2);
            c.drawBitmap(ico, null, dstRect, bmpP);
        } else if (entry == null) {
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(16f * d);
            tp.setColor(pal.dim);
            c.drawText("+", w * 0.5f, h * 0.50f, tp);
        }

        // App label at bottom
        String lbl = (entry != null && entry.label != null) ? entry.label.toUpperCase(Locale.getDefault()) : "PRZYPISZ";
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(10.2f * d);
        tp.setColor(hi ? pal.bright : (entry != null ? pal.primary : pal.dim));
        String clipped = clipText(lbl, tp, w - 8f * d);
        c.drawText(clipped, w * 0.5f, h - 6.5f * d, tp);

        // Subtle scanlines
        if (LauncherConfig.isScanlinesEnabled(getContext())) {
            p.setColor(0x1C000000);
            int step = Math.max(2, Math.round(2.5f * d));
            for (int y = 0; y < h; y += step) {
                c.drawRect(0, y, w, y + 1, p);
            }
        }
    }

    private static String clipText(String s, TextPaint tp, float maxW) {
        if (s == null) return "";
        if (tp.measureText(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && tp.measureText(t + "…") > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "…";
    }
}
