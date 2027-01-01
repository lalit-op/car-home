package org.swiftlauncher.core;

import android.content.Context;
import android.content.SharedPreferences;

public final class Preferences {
    private final SharedPreferences prefs;

    public Preferences(Context context) {
        prefs = context.getSharedPreferences("swift", Context.MODE_PRIVATE);
    }

    public enum Option { WEATHER, NIGHT, SMOOTH }

    public boolean get(Option option) {
        return prefs.getBoolean(option.name(), option != Option.WEATHER);
    }

    public void set(Option option, boolean enabled) {
        prefs.edit().putBoolean(option.name(), enabled).apply();
    }

    public enum Key { HOME, CAR, LOCATION, ACCENT, VIDEOS, MUSIC, RADIO, BLUETOOTH, AUTO }

    public String get(Key key) { return prefs.getString(key.name(), ""); }

    public void set(Key key, String value) {
        prefs.edit().putString(key.name(), value.trim()).apply();
    }

    public boolean favorite(String component) { return prefs.getBoolean("fav:" + component, false); }

    public void toggle(String component) {
        prefs.edit().putBoolean("fav:" + component, !favorite(component)).apply();
    }

    public void reset() { prefs.edit().clear().apply(); }
}
