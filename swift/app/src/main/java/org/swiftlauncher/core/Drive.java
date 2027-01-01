package org.swiftlauncher.core;

public final class Drive {
    private Drive() {}

    public static int speed(float metersPerSecond, long ageMs, boolean miles) {
        if (!Float.isFinite(metersPerSecond) || metersPerSecond < 0 || ageMs < 0 || ageMs >= 5000)
            return -1;
        return Math.round(metersPerSecond * (miles ? 2.2369363f : 3.6f));
    }

    public static boolean refresh(long elapsed, boolean failed) {
        return elapsed >= (failed ? 60_000 : 900_000);
    }

    public static int volume(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }
}
