package com.cats22.procam;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public class ViewfinderOverlayView extends View {
    private boolean showGrid = true;
    private float focusX = -1f, focusY = -1f;
    private long focusShownMs = 0L;
    private boolean shutterFlash = false;

    private final Paint gridPaint = new Paint();
    private final Paint focusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flashPaint = new Paint();

    public ViewfinderOverlayView(Context context) {
        super(context);
        gridPaint.setColor(0x44FFFFFF);
        gridPaint.setStrokeWidth(1f);

        focusPaint.setStyle(Paint.Style.STROKE);
        focusPaint.setColor(0xFFFFCD11);
        focusPaint.setStrokeWidth(2.5f);

        flashPaint.setColor(0xCCFFFFFF);
    }

    public void toggleGrid() {
        showGrid = !showGrid;
        invalidate();
    }

    public boolean isGridOn() {
        return showGrid;
    }

    public void showFocusAt(float x, float y) {
        focusX = x;
        focusY = y;
        focusShownMs = System.currentTimeMillis();
        invalidate();
        postDelayed(new Runnable() {
            @Override
            public void run() {
                if (System.currentTimeMillis() - focusShownMs >= 1100L) {
                    focusX = -1f;
                    invalidate();
                }
            }
        }, 1150L);
    }

    public void triggerShutterBlink() {
        shutterFlash = true;
        invalidate();
        postDelayed(new Runnable() {
            @Override
            public void run() {
                shutterFlash = false;
                invalidate();
            }
        }, 85L);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (showGrid) {
            float x1 = w / 3f, x2 = 2f * w / 3f;
            float y1 = h / 3f, y2 = 2f * h / 3f;
            canvas.drawLine(x1, 0, x1, h, gridPaint);
            canvas.drawLine(x2, 0, x2, h, gridPaint);
            canvas.drawLine(0, y1, w, y1, gridPaint);
            canvas.drawLine(0, y2, w, y2, gridPaint);
        }

        if (focusX >= 0f && focusY >= 0f) {
            float r = 28f * getResources().getDisplayMetrics().density;
            canvas.drawRect(focusX - r, focusY - r, focusX + r, focusY + r, focusPaint);
            canvas.drawLine(focusX - r, focusY, focusX - r + 8f, focusY, focusPaint);
            canvas.drawLine(focusX + r - 8f, focusY, focusX + r, focusY, focusPaint);
            canvas.drawLine(focusX, focusY - r, focusX, focusY - r + 8f, focusPaint);
            canvas.drawLine(focusX, focusY + r - 8f, focusX, focusY + r, focusPaint);
        }

        if (shutterFlash) {
            canvas.drawRect(0, 0, w, h, flashPaint);
        }
    }
}
