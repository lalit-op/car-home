package org.swiftlauncher.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.net.*;
import java.util.Locale;
import java.util.concurrent.*;
import org.json.*;

public final class Weather {
    public interface Listener { void update(Report report, boolean cached); }

    public static final class Report {
        public final String location;
        public final long time;
        public final double celsius;
        public final int code, aqi;

        Report(JSONObject data) throws JSONException {
            location = data.getString("location");
            time = data.getLong("time");
            JSONObject current = data.getJSONObject("current");
            celsius = current.getDouble("temperature_2m");
            code = current.getInt("weather_code");
            aqi = data.optInt("aqi", -1);
        }

        public String category() {
            if (aqi < 0) return "Unavailable";
            if (aqi <= 50) return "Good";
            if (aqi <= 100) return "Moderate";
            if (aqi <= 150) return "Unhealthy for sensitive groups";
            if (aqi <= 200) return "Unhealthy";
            return aqi <= 300 ? "Very unhealthy" : "Hazardous";
        }

        public String condition() {
            if (code == 0) return "☀ Clear";
            if (code <= 3) return "☁ Cloudy";
            if (code <= 48) return "≋ Fog";
            if (code <= 57) return "☂ Drizzle";
            if (code <= 67 || (code >= 80 && code <= 82)) return "☂ Rain";
            return code <= 86 ? "❄ Snow" : "⚡ Thunderstorm";
        }
    }

    private final SharedPreferences cache;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Listener listener;
    private String place;
    private boolean active, busy, failed, automatic;
    private long attempted;
    private int generation;
    private final Runnable refresh = () -> fetch(place);

    public Weather(Context context, Listener listener) {
        cache = context.getSharedPreferences("conditions", Context.MODE_PRIVATE);
        this.listener = listener;
    }

    public void start(String fixed) {
        stop();
        active = true;
        place = fixed;
        automatic = fixed.isEmpty();
        Report old = read();
        if (old != null && (fixed.isEmpty() || old.location.equals(fixed))) listener.update(old, true);
        if (!fixed.isEmpty()) fetch(fixed);
    }

    public void fix(double lat, double lon) {
        if (!active || !automatic) return;
        boolean initial = place.isEmpty();
        place = String.format(Locale.US, "%.2f,%.2f", lat, lon);
        if (initial) fetch(place);
    }

    public static boolean valid(String value) {
        String[] parts = value.split(",", -1);
        try {
            return parts.length == 2 && Math.abs(Double.parseDouble(parts[0])) <= 90
                    && Math.abs(Double.parseDouble(parts[1])) <= 180;
        } catch (NumberFormatException e) { return false; }
    }

    private Report read() {
        try { return new Report(new JSONObject(cache.getString("report", "{}"))); }
        catch (JSONException e) { return null; }
    }

    private void fetch(String location) {
        if (!active || busy || !valid(location)) return;
        Report old = read();
        long now = System.currentTimeMillis();
        if (old != null && old.location.equals(location) && old.time > attempted) {
            attempted = old.time;
            failed = old.aqi < 0;
        }
        long age = now - attempted;
        if (age >= 0 && !Drive.refresh(age, failed)) {
            main.postDelayed(refresh, (failed ? 60000 : 900000) - age);
            return;
        }
        busy = true;
        attempted = now;
        int token = generation;
        executor.execute(() -> {
            JSONObject data = download(location);
            main.post(() -> {
                if (generation != token) return;
                busy = false;
                if (data != null) cache.edit().putString("report", data.toString()).apply();
                Report result = read();
                failed = data == null || result == null || result.aqi < 0;
                listener.update(result != null && location.equals(result.location) ? result : null, data == null);
                main.postDelayed(refresh, failed ? 60000 : 900000);
            });
        });
    }

    static JSONObject download(String location) {
        String[] pair = location.split(",");
        String query = "?latitude=" + Double.parseDouble(pair[0]) + "&longitude=" + Double.parseDouble(pair[1]);
        try {
            JSONObject data = new JSONObject().put("time", System.currentTimeMillis()).put("location", location)
                    .put("current", get("https://api.open-meteo.com/v1/forecast" + query
                            + "&current=temperature_2m,weather_code"));
            new Report(data);
            try {
                data.put("aqi", get("https://air-quality-api.open-meteo.com/v1/air-quality"
                        + query + "&current=us_aqi").getInt("us_aqi"));
            } catch (IOException | JSONException unavailable) { /* Temperature still usable. */ }
            return data;
        } catch (IOException | JSONException unavailable) { return null; }
    }

    private static JSONObject get(String url) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        connection.setInstanceFollowRedirects(false);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            return new JSONObject(body.toString()).getJSONObject("current");
        } finally { connection.disconnect(); }
    }

    public void stop() {
        generation++;
        active = busy = false;
        attempted = 0;
        main.removeCallbacks(refresh);
    }

    public void clear() { stop(); cache.edit().clear().apply(); }
    public void close() { stop(); executor.shutdownNow(); }
}
