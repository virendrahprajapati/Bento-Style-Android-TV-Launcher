package com.virendra.bentotv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Local preference profile built from Swipe ratings: stores liked/passed/swiped title IDs,
 * genre affinity scores, and pagination cursor so For You improves and Swipe always serves fresh titles.
 */
public final class TasteStore {
    private static final String PREFS = "taste_prefs";
    private static final String KEY_LIKED = "liked_ids";
    private static final String KEY_PASSED = "passed_ids";
    private static final String KEY_SWIPED = "swiped_ids";
    private static final String KEY_GENRES = "genre_scores";
    private static final String KEY_GENRE_NAMES = "genre_names";
    private static final String KEY_CURSOR = "swipe_cursor";
    private static final String KEY_WATCHED_IDS = "watched_ids";
    private static final String KEY_WATCHED_ITEMS = "watched_items_json";
    private static final int MAX_WATCHED_SAVED = 50;

    private final SharedPreferences prefs;

    public TasteStore(Context ctx) {
        this.prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    TasteStore(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public void recordLike(MediaItem item) {
        if (item == null || item.id.isEmpty()) return;
        addToSet(KEY_LIKED, item.id);
        addToSet(KEY_SWIPED, item.id);
        adjustGenres(item, +3);
    }

    public void recordPass(MediaItem item) {
        if (item == null || item.id.isEmpty()) return;
        addToSet(KEY_PASSED, item.id);
        addToSet(KEY_SWIPED, item.id);
        adjustGenres(item, -1);
    }

    public boolean hasSwiped(String id) {
        if (id == null || id.isEmpty()) return false;
        Set<String> set = prefs.getStringSet(KEY_SWIPED, null);
        return set != null && set.contains(id);
    }

    public boolean isLiked(String id) {
        if (id == null || id.isEmpty()) return false;
        Set<String> set = prefs.getStringSet(KEY_LIKED, null);
        return set != null && set.contains(id);
    }

    public int swipedCount() {
        Set<String> set = prefs.getStringSet(KEY_SWIPED, null);
        return set == null ? 0 : set.size();
    }

    public String getSwipeCursor() {
        return prefs.getString(KEY_CURSOR, "");
    }

    public void setSwipeCursor(String cursor) {
        prefs.edit().putString(KEY_CURSOR, cursor == null ? "" : cursor).apply();
    }

    public void resetSwipedHistory() {
        prefs.edit().remove(KEY_SWIPED).remove(KEY_CURSOR).apply();
    }

    public boolean isWatched(String id) {
        if (id == null || id.isEmpty()) return false;
        Set<String> set = prefs.getStringSet(KEY_WATCHED_IDS, null);
        return set != null && set.contains(id);
    }

    /** Marks a movie/show as watched (newest first), keeping its metadata so the Watched row persists offline. */
    public void markWatched(MediaItem item) {
        if (item == null || item.id.isEmpty()) return;
        addToSet(KEY_WATCHED_IDS, item.id);
        List<MediaItem> current = getWatchedItems();
        List<MediaItem> updated = new ArrayList<>();
        updated.add(item);
        for (MediaItem existing : current) {
            if (existing.id.equals(item.id)) continue;
            updated.add(existing);
            if (updated.size() >= MAX_WATCHED_SAVED) break;
        }
        saveWatchedItems(updated);
    }

    /** Removes a movie/show from the Watched row so it can appear in recommendations again. */
    public void unmarkWatched(String id) {
        if (id == null || id.isEmpty()) return;
        Set<String> prev = prefs.getStringSet(KEY_WATCHED_IDS, null);
        if (prev != null && prev.contains(id)) {
            Set<String> next = new HashSet<>(prev);
            next.remove(id);
            prefs.edit().putStringSet(KEY_WATCHED_IDS, next).apply();
        }
        List<MediaItem> current = getWatchedItems();
        List<MediaItem> updated = new ArrayList<>();
        for (MediaItem existing : current) {
            if (!existing.id.equals(id)) updated.add(existing);
        }
        saveWatchedItems(updated);
    }

    /** Returns watched movies/shows, most recently marked first. */
    public List<MediaItem> getWatchedItems() {
        List<MediaItem> out = new ArrayList<>();
        String raw = prefs.getString(KEY_WATCHED_ITEMS, "");
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                List<String> genres = new ArrayList<>();
                JSONArray gArr = o.optJSONArray("genres");
                if (gArr != null) {
                    for (int g = 0; g < gArr.length(); g++) {
                        String code = gArr.optString(g, "");
                        if (!code.isEmpty()) genres.add(code);
                    }
                }
                out.add(new MediaItem(
                        o.optString("id", ""),
                        o.optString("type", "MOVIE"),
                        o.optString("title", ""),
                        o.optInt("year", 0),
                        o.optString("overview", ""),
                        o.optDouble("imdb", 0.0),
                        genres,
                        o.optString("primaryGenre", ""),
                        o.optString("poster", ""),
                        o.optString("posterLarge", ""),
                        o.optString("providerShort", ""),
                        o.optString("providerName", ""),
                        o.optString("providerPkg", ""),
                        o.optInt("providerColor", 0xFF333344),
                        o.optString("deeplink", ""),
                        o.optString("webUrl", "")
                ));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Filters watched IDs out of any recommendation list while preserving order. */
    public List<MediaItem> filterOutWatched(List<MediaItem> items) {
        if (items == null || items.isEmpty()) return Collections.emptyList();
        Set<String> watched = prefs.getStringSet(KEY_WATCHED_IDS, null);
        if (watched == null || watched.isEmpty()) return new ArrayList<>(items);
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem item : items) {
            if (item != null && !watched.contains(item.id)) out.add(item);
        }
        return out;
    }

    private void saveWatchedItems(List<MediaItem> items) {
        try {
            JSONArray arr = new JSONArray();
            for (MediaItem item : items) {
                JSONObject o = new JSONObject();
                o.put("id", item.id);
                o.put("type", item.objectType);
                o.put("title", item.title);
                o.put("year", item.year);
                o.put("overview", item.overview);
                o.put("imdb", item.imdbScore);
                JSONArray gArr = new JSONArray();
                for (String code : item.genreCodes) gArr.put(code);
                o.put("genres", gArr);
                o.put("primaryGenre", item.primaryGenre);
                o.put("poster", item.posterUrl);
                o.put("posterLarge", item.posterLargeUrl);
                o.put("providerShort", item.providerShort);
                o.put("providerName", item.providerName);
                o.put("providerPkg", item.providerPkg);
                o.put("providerColor", item.providerColor);
                o.put("deeplink", item.deeplinkUrl != null ? item.deeplinkUrl : "");
                o.put("webUrl", item.webUrl != null ? item.webUrl : "");
                arr.put(o);
            }
            prefs.edit().putString(KEY_WATCHED_ITEMS, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** Returns liked genre shortNames ordered by highest affinity score first. */
    public List<String> topGenreCodes(int limit) {
        Map<String, Integer> scores = readScoreMap();
        List<Map.Entry<String, Integer>> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> e : scores.entrySet()) {
            if (e.getValue() > 0) entries.add(e);
        }
        Collections.sort(entries, (a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, entries.size()); i++) {
            out.add(entries.get(i).getKey());
        }
        return out;
    }

    public String genreDisplayName(String code) {
        if (code == null || code.isEmpty()) return "Crime";
        Map<String, String> names = readStringMap(KEY_GENRE_NAMES);
        String n = names.get(code);
        if (n != null && !n.isEmpty()) return n;
        return fallbackGenreName(code);
    }

    static String fallbackGenreName(String code) {
        if (code == null) return "Popular";
        switch (code) {
            case "act": return "Action";
            case "ani": return "Animation";
            case "cmy": return "Comedy";
            case "crm": return "Crime";
            case "doc": return "Documentary";
            case "drm": return "Drama";
            case "fnt": return "Fantasy";
            case "hst": return "History";
            case "hrr": return "Horror";
            case "fml": return "Family";
            case "msc": return "Music";
            case "trl": return "Thriller";
            case "rma": return "Romance";
            case "scf": return "Sci-Fi";
            case "spt": return "Sport";
            case "war": return "War";
            case "rly": return "Reality";
            default: return code.toUpperCase(java.util.Locale.US);
        }
    }

    /** Scores an item higher if its genres match the user's liked preferences. */
    public int affinityScore(MediaItem item) {
        Map<String, Integer> scores = readScoreMap();
        int total = 0;
        for (String code : item.genreCodes) {
            Integer s = scores.get(code);
            if (s != null) total += s;
        }
        if (isLiked(item.id)) total += 2;
        return total;
    }

    /** Ranks a list in-place by taste affinity while keeping popular order as tie-breaker. */
    public List<MediaItem> rankByTaste(List<MediaItem> items) {
        List<MediaItem> copy = new ArrayList<>(items);
        Map<String, Integer> scores = readScoreMap();
        if (scores.isEmpty()) return copy;
        copy.sort(Comparator.comparingInt((MediaItem it) -> {
            int s = 0;
            for (String g : it.genreCodes) {
                Integer val = scores.get(g);
                if (val != null) s += val;
            }
            return -s;
        }));
        return copy;
    }

    private void adjustGenres(MediaItem item, int delta) {
        Map<String, Integer> scores = readScoreMap();
        Map<String, String> names = readStringMap(KEY_GENRE_NAMES);
        for (int i = 0; i < item.genreCodes.size(); i++) {
            String code = item.genreCodes.get(i);
            if (code == null || code.isEmpty()) continue;
            int weight = i == 0 ? delta : (delta > 0 ? Math.max(1, delta - 1) : delta);
            int cur = scores.containsKey(code) ? scores.get(code) : 0;
            scores.put(code, Math.max(-10, Math.min(50, cur + weight)));
            if (i == 0 && !item.primaryGenre.isEmpty()) names.put(code, item.primaryGenre);
        }
        writeScoreMap(scores);
        writeStringMap(KEY_GENRE_NAMES, names);
    }

    private void addToSet(String key, String value) {
        Set<String> prev = prefs.getStringSet(key, null);
        Set<String> next = prev == null ? new HashSet<>() : new HashSet<>(prev);
        next.add(value);
        prefs.edit().putStringSet(key, next).apply();
    }

    private Map<String, Integer> readScoreMap() {
        Map<String, Integer> map = new HashMap<>();
        String raw = prefs.getString(KEY_GENRES, "");
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split(",")) {
            int idx = pair.indexOf(':');
            if (idx <= 0) continue;
            try {
                map.put(pair.substring(0, idx), Integer.parseInt(pair.substring(idx + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }

    private void writeScoreMap(Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        prefs.edit().putString(KEY_GENRES, sb.toString()).apply();
    }

    private Map<String, String> readStringMap(String key) {
        Map<String, String> map = new HashMap<>();
        String raw = prefs.getString(key, "");
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split(";")) {
            int idx = pair.indexOf('=');
            if (idx <= 0) continue;
            map.put(pair.substring(0, idx), pair.substring(idx + 1));
        }
        return map;
    }

    private void writeStringMap(String key, Map<String, String> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        prefs.edit().putString(key, sb.toString()).apply();
    }
}
