package com.virendra.bentotv;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches and caches live weather from Open-Meteo using configured coordinates, device location,
 * or lightweight IP geolocation so any TV gets real local weather with zero hardcoded cities.
 */
final class WeatherService {
    static final class Snapshot {
        final String temp;
        final String condition;
        final String city;

        Snapshot(String temp, String condition, String city) {
            this.temp = temp;
            this.condition = condition;
            this.city = city;
        }
    }

    interface Callback {
        void onWeather(Snapshot snapshot);
    }

    private static final String PREFS = "bento_weather";
    private static final String KEY_TEMP = "temp";
    private static final String KEY_COND = "cond";
    private static final String KEY_CITY = "city";
    private static final String KEY_TS = "ts";
    private static final long TTL_MS = 30 * 60_000L;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static Handler main;

    private static void postMain(Runnable r) {
        if (main == null) main = new Handler(Looper.getMainLooper());
        main.post(r);
    }

    private WeatherService() {}

    static Snapshot cached(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String temp = p.getString(KEY_TEMP, "");
        String cond = p.getString(KEY_COND, "");
        String city = p.getString(KEY_CITY, "");
        if (temp.isEmpty() && cond.isEmpty()) return null;
        return new Snapshot(temp, cond, city);
    }

    static void refreshIfNeeded(Context ctx, String configLat, String configLon, String configCity, Callback cb) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long age = System.currentTimeMillis() - p.getLong(KEY_TS, 0L);
        Snapshot existing = cached(ctx);
        if (existing != null && age >= 0 && age < TTL_MS) {
            if (configCity == null || configCity.isEmpty() || configCity.equals(existing.city)) {
                return;
            }
        }
        Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            Snapshot fresh = fetch(app, configLat, configLon, configCity);
            if (fresh == null) return;
            p.edit()
                    .putString(KEY_TEMP, fresh.temp)
                    .putString(KEY_COND, fresh.condition)
                    .putString(KEY_CITY, fresh.city)
                    .putLong(KEY_TS, System.currentTimeMillis())
                    .apply();
            postMain(() -> cb.onWeather(fresh));
        });
    }

    private static Snapshot fetch(Context ctx, String configLat, String configLon, String configCity) {
        double lat = Double.NaN;
        double lon = Double.NaN;
        String city = configCity != null ? configCity.trim() : "";

        try {
            if (configLat != null && !configLat.trim().isEmpty() && configLon != null && !configLon.trim().isEmpty()) {
                lat = Double.parseDouble(configLat.trim());
                lon = Double.parseDouble(configLon.trim());
            }
        } catch (NumberFormatException ignored) {
        }

        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            double[] loc = deviceLocation(ctx);
            if (loc != null) {
                lat = loc[0];
                lon = loc[1];
                if (city.isEmpty()) city = reverseCity(ctx, lat, lon);
            }
        }

        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            String ipJson = httpGet("https://get.geojs.io/v1/ip/geo.json");
            if (ipJson != null) {
                try {
                    JSONObject o = new JSONObject(ipJson);
                    lat = Double.parseDouble(o.optString("latitude", "NaN"));
                    lon = Double.parseDouble(o.optString("longitude", "NaN"));
                    if (city.isEmpty()) city = o.optString("city", "").trim();
                } catch (Exception ignored) {
                }
            }
        }

        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        if (city.isEmpty()) city = "Local";

        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current_weather=true",
                lat, lon);
        String body = httpGet(url);
        if (body == null) return null;
        try {
            JSONObject root = new JSONObject(body);
            JSONObject cur = root.optJSONObject("current_weather");
            if (cur == null) return null;
            int tempC = (int) Math.round(cur.optDouble("temperature", 0.0));
            int code = cur.optInt("weathercode", -1);
            return new Snapshot(tempC + "°", wmoCondition(code), city);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static double[] deviceLocation(Context ctx) {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            Location best = null;
            for (String provider : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            return best != null ? new double[]{best.getLatitude(), best.getLongitude()} : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static String reverseCity(Context ctx, double lat, double lon) {
        try {
            if (!Geocoder.isPresent()) return "";
            List<Address> list = new Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1);
            if (list == null || list.isEmpty()) return "";
            Address a = list.get(0);
            if (a.getLocality() != null && !a.getLocality().trim().isEmpty()) return a.getLocality().trim();
            if (a.getAdminArea() != null) return a.getAdminArea().trim();
        } catch (Exception ignored) {
        }
        return "";
    }

    static String wmoCondition(int code) {
        if (code == 0) return "Clear";
        if (code == 1 || code == 2) return "Partly Cloudy";
        if (code == 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return "Rain";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "Snow";
        if (code >= 95) return "Storm";
        return "Weather";
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(4500);
            conn.setRequestProperty("User-Agent", "BentoForYou/1.0");
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
