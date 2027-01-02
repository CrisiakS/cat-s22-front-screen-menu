package com.cats22.covernotifier;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.view.Display;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Unified cover-screen window host supporting BOTH:
 * 1. Android 12-17 (API 31+) Direct WindowContext(TYPE_APPLICATION_OVERLAY=2038) + WindowManager.addView()
 *    -> Avoids Android 14+'s IllegalArgumentException ("Window type mismatch: 2037 vs 2038") caused by
 *       android.app.Presentation internally forcing TYPE_PRESENTATION (2037)!
 * 2. Android 8-11 (API 26-30, e.g. stock Cat S22 Flip) CoverNotifPresentation
 */
public interface CoverWindowHost {
    boolean isShowing();
    void dismiss();
    void setKeepAwake(boolean awake);
    void setCameraPreviewVisible(boolean visible);
    TextureView getCameraPreview();
    CoverNotifView getNotifView();

    /** Direct TYPE_APPLICATION_OVERLAY (2038) WindowManager host bound to an external Display via WindowContext. */
    class DirectOverlayHost implements CoverWindowHost {
        private final WindowManager wm;
        private final FrameLayout root;
        private final TextureView cameraPreview;
        private final CoverNotifView notifView;
        private final WindowManager.LayoutParams lp;
        private boolean showing = false;

        public DirectOverlayHost(Context appCtx, Display cover) throws Exception {
            Context dispCtx = appCtx.createDisplayContext(cover);
            Context winCtx = createOverlayWindowContext(appCtx, dispCtx, cover);
            this.wm = (WindowManager) winCtx.getSystemService(Context.WINDOW_SERVICE);
            if (this.wm == null) throw new IllegalStateException("WindowManager unavailable on display #" + cover.getDisplayId());

            this.root = new FrameLayout(winCtx);
            this.root.setBackgroundColor(Color.BLACK);

            this.cameraPreview = new TextureView(winCtx);
            this.cameraPreview.setVisibility(View.GONE);
            this.notifView = new CoverNotifView(winCtx);
            this.notifView.setBackgroundColor(Color.TRANSPARENT);

            FrameLayout.LayoutParams fullLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            );
            this.root.addView(this.cameraPreview, fullLp);
            this.root.addView(this.notifView, fullLp);

            this.lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE
            );
            this.wm.addView(this.root, this.lp);
            this.showing = true;
        }

        private static Context createOverlayWindowContext(Context appCtx, Context dispCtx, Display cover) {
            // Android 12+ (API 31+): prefer Context.createWindowContext(Display, TYPE_APPLICATION_OVERLAY, null)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    java.lang.reflect.Method m = Context.class.getMethod(
                            "createWindowContext", Display.class, int.class, android.os.Bundle.class);
                    Object ctx = m.invoke(appCtx, cover, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
                    if (ctx instanceof Context) return (Context) ctx;
                } catch (Throwable ignored) {
                }
            }
            // Fallback (API 30+): dispCtx.createWindowContext(TYPE_APPLICATION_OVERLAY, null)
            try {
                return dispCtx.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
            } catch (Throwable ignored) {
            }
            return dispCtx;
        }

        @Override
        public boolean isShowing() {
            return showing;
        }

        @Override
        public void dismiss() {
            if (showing) {
                showing = false;
                try { wm.removeViewImmediate(root); } catch (Exception ignored) {
                    try { wm.removeView(root); } catch (Exception ignored2) {}
                }
            }
        }

        @Override
        public void setKeepAwake(boolean awake) {
            if (!showing) return;
            if (awake) {
                lp.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            } else {
                lp.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            }
            try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
        }

        @Override
        public void setCameraPreviewVisible(boolean visible) {
            cameraPreview.setVisibility(visible ? View.VISIBLE : View.GONE);
        }

        @Override
        public TextureView getCameraPreview() {
            return cameraPreview;
        }

        @Override
        public CoverNotifView getNotifView() {
            return notifView;
        }
    }
}
