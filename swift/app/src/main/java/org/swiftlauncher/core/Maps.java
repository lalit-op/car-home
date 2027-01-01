package org.swiftlauncher.core;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.Settings;

public final class Maps {
    private static final String PACKAGE = "com.google.android.apps.maps";
    public enum Mode { WINDOW, ADJACENT, EXTERNAL }
    private final Activity host;

    public Maps(Activity host) { this.host = host; }

    public boolean installed() {
        return host.getPackageManager().getLaunchIntentForPackage(PACKAGE) != null;
    }

    public boolean advertised() {
        return host.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT);
    }

    public boolean enabled() {
        try {
            return Settings.Global.getInt(host.getContentResolver(),
                    "enable_freeform_support", 0) == 1;
        } catch (SecurityException denied) { return false; }
    }

    public String diagnostics() {
        return "Google Maps installed: " + installed() + "\nFreeform feature: " + advertised()
                + "\nFreeform setting: " + enabled() + "\nCurrently multi-window: " + host.isInMultiWindowMode()
                + "\nAndroid may ignore bounds or reuse a fullscreen task. Close Maps in Recents before testing."
                + "\nOptional ADB setup while parked (record original values first):\n"
                + "adb shell settings put global enable_freeform_support 1\n"
                + "adb shell settings put global force_resizable_activities 1\nadb reboot";
    }

    /** Success means Android accepted the intent. Task geometry is owned by the OS. */
    public boolean launch(Mode mode, Rect bounds, String destination) {
        Intent intent = destination.isEmpty()
                ? host.getPackageManager().getLaunchIntentForPackage(PACKAGE)
                : new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q="
                        + Uri.encode(destination) + "&mode=d")).setPackage(PACKAGE);
        if (intent == null) return false;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ActivityOptions options = ActivityOptions.makeBasic();
        if (mode == Mode.WINDOW) {
            if ((!advertised() && !enabled()) || bounds == null || bounds.isEmpty()) return false;
            options.setLaunchBounds(bounds);
        } else if (mode == Mode.ADJACENT) {
            if (!host.isInMultiWindowMode()) return false;
            intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        }
        try {
            host.startActivity(intent, options.toBundle());
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException e) {
            return false;
        }
    }
}
