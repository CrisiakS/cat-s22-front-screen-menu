package com.cats22.procam;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Display;
import android.view.TextureView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Optional live mirror preview on the 128x128 outer cover screen while Cat ProCam is open —
 * lets the person you're photographing (or you doing an open-lid rear 5MP selfie!) see the framing!
 */
public class CoverMirrorPresentation extends Presentation {
    private final TextureView textureView;

    public CoverMirrorPresentation(Context outerContext, Display display) {
        super(outerContext, display);
        this.textureView = new TextureView(getContext());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(getContext());
        root.setBackgroundColor(Color.BLACK);
        FrameLayout.LayoutParams full = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        root.addView(textureView, full);
        setContentView(root, full);
    }

    public TextureView getTextureView() {
        return textureView;
    }
}
