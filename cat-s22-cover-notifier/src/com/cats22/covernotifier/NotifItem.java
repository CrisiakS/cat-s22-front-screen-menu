package com.cats22.covernotifier;

import android.graphics.Bitmap;

public class NotifItem {
    public final String key;
    public final String pkg;
    public final String appName;
    public final int color;
    public final String sender;
    public final String message;
    public final long postTime;
    public final Bitmap icon;

    public NotifItem(String key, String pkg, String appName, int color, String sender, String message, long postTime, Bitmap icon) {
        this.key = key;
        this.pkg = pkg;
        this.appName = appName;
        this.color = color;
        this.sender = sender;
        this.message = message;
        this.postTime = postTime;
        this.icon = icon;
    }
}
