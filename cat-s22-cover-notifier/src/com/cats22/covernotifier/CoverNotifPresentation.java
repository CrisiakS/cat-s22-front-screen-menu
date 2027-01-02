package com.cats22.covernotifier;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Display;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

public class CoverNotifPresentation extends Presentation implements CoverWindowHost {
    private final TextureView cameraPreview;
    private final CoverNotifView notifView;
    private final boolean useOverlayType;

    public CoverNotifPresentation(Context outerContext, Display display) {
        this(outerContext, display, true);
    }

    public CoverNotifPresentation(Context outerContext, Display display, boolean useOverlayType) {
        super(outerContext, display);
        this.useOverlayType = useOverlayType;
        this.cameraPreview = new TextureView(getContext());
        this.cameraPreview.setVisibility(View.GONE);
        this.notifView = new CoverNotifView(getContext());
        this.notifView.setBackgroundColor(Color.TRANSPARENT);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        if (w != null) {
            if (useOverlayType) {
                w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            }
            w.addFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            );
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            w.setAttributes(lp);
        }

        FrameLayout root = new FrameLayout(getContext());
        root.setBackgroundColor(Color.BLACK);

        FrameLayout.LayoutParams targetLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(cameraPreview, targetLp);
        root.addView(notifView, targetLp);
        setContentView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
    }

    public void setKeepAwake(boolean awake) {
        Window w = getWindow();
        if (w == null) return;
        if (awake) {
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    public void setCameraPreviewVisible(boolean visible) {
        cameraPreview.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public TextureView getCameraPreview() {
        return cameraPreview;
    }

    public CoverNotifView getNotifView() {
        return notifView;
    }
}
