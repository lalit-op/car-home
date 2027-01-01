package org.swiftlauncher.core;

import android.content.Context;
import android.location.*;
import android.os.*;

public final class Gps implements LocationListener {
    public interface Listener {
        void onSpeed(int speed, boolean miles, String status);
        void onFix(double latitude, double longitude);
    }

    private final LocationManager manager;
    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean started, miles;
    private final Runnable timeout = () -> unavailable("Waiting for GPS");

    public Gps(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        manager = context.getSystemService(LocationManager.class);
    }

    public void start(boolean miles) {
        stop();
        this.miles = miles;
        if (!Access.precise(context)) {
            unavailable("Precise location required");
            return;
        }
        try {
            if (manager == null || manager.getProvider(LocationManager.GPS_PROVIDER) == null) {
                unavailable("GPS unavailable");
                return;
            }
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this,
                    Looper.getMainLooper());
            started = true;
            unavailable(manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    ? "Waiting for GPS" : "GPS disabled");
        } catch (SecurityException | IllegalArgumentException e) {
            stop();
            unavailable("GPS unavailable");
        }
    }

    public void stop() {
        handler.removeCallbacks(timeout);
        if (started) {
            started = false;
            try { manager.removeUpdates(this); } catch (SecurityException ignored) {}
        }
    }

    private void unavailable(String status) {
        handler.removeCallbacks(timeout);
        listener.onSpeed(-1, miles, status);
    }

    @Override public void onLocationChanged(Location fix) {
        if (!started) return;
        long age = SystemClock.elapsedRealtime() - fix.getElapsedRealtimeNanos() / 1_000_000;
        if (age < 0 || age >= 5000) return;
        listener.onFix(fix.getLatitude(), fix.getLongitude());
        int speed = Drive.speed(fix.hasSpeed() && fix.hasAccuracy() && fix.getAccuracy() <= 50
                && (!fix.hasSpeedAccuracy() || fix.getSpeedAccuracyMetersPerSecond() <= 3) ? fix.getSpeed() : -1, age, miles);
        handler.removeCallbacks(timeout);
        listener.onSpeed(speed, miles, speed < 0 ? "Speed unavailable" : "");
        handler.postDelayed(timeout, 5000 - age);
    }

    @Override public void onProviderDisabled(String provider) {
        if (started) unavailable("GPS disabled");
    }
    @Override public void onProviderEnabled(String provider) {
        if (started) unavailable("Waiting for GPS");
    }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
}
