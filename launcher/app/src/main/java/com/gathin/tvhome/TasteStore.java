package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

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
