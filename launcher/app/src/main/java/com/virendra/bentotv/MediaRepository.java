package com.virendra.bentotv;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Zero-API-key live catalog client backed by JustWatch India's public GraphQL endpoint.
 * Strictly keeps Hindi, Gujarati, and Hindi-dubbed titles across Netflix, Prime Video,
 * JioHotstar, SonyLIV, and ZEE5 (excluding pure English titles).
 */
public final class MediaRepository {
    private static final String ENDPOINT = "https://apis.justwatch.com/graphql";
    private static final String IMAGE_HOST = "https://images.justwatch.com";
    private static final String PACKAGES_IN_JSON = "[\"nfx\",\"prv\",\"jhs\",\"snl\",\"zee\"]";
    private static final String PACKAGES_GLOBAL_JSON = "[\"nfx\",\"prv\",\"dnp\",\"hbm\",\"itu\"]";
    private static volatile String configuredCountry = "IN";
    private static volatile Set<String> configuredLanguages = new HashSet<>(java.util.Arrays.asList("hi", "gu"));
    private static volatile boolean filterLanguages = true;

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static Handler main;

    private static void postMain(Runnable r) {
        if (main == null) main = new Handler(Looper.getMainLooper());
        main.post(r);
    }

    public static final class ForYouData {
        public final List<MediaItem> topPicks;
        public final List<MediaItem> trendingRow;
        public final String secondRowTitle;
        public final List<MediaItem> secondRow;
        public final String thirdRowTitle;
        public final List<MediaItem> thirdRow;
        public final String fourthRowTitle;
        public final List<MediaItem> fourthRow;
        public final List<MediaItem> watchedRow;

        public ForYouData(List<MediaItem> topPicks, List<MediaItem> trendingRow,
                          String secondRowTitle, List<MediaItem> secondRow,
                          String thirdRowTitle, List<MediaItem> thirdRow,
                          String fourthRowTitle, List<MediaItem> fourthRow,
                          List<MediaItem> watchedRow) {
            this.topPicks = topPicks;
            this.trendingRow = trendingRow;
            this.secondRowTitle = secondRowTitle;
            this.secondRow = secondRow;
            this.thirdRowTitle = thirdRowTitle;
            this.thirdRow = thirdRow;
            this.fourthRowTitle = fourthRowTitle;
            this.fourthRow = fourthRow;
            this.watchedRow = watchedRow;
        }
    }

    public interface Callback<T> {
        void onResult(T data);
    }

    private static volatile List<MediaItem> cachedPopular;
    private static volatile List<MediaItem> cachedTrending;
    private static volatile String cachedTrendingDate = "";
    private static volatile String cachedTrendingKey = "";

    private MediaRepository() {}

    /** Configures region ("IN", "US", …) and comma-separated audio languages ("hi,gu", or "all"). */
    public static void configure(String country, String languagesCsv) {
        String c = country == null ? "IN" : country.trim().toUpperCase(Locale.US);
        if (!c.matches("[A-Z]{2}")) c = "IN";
        configuredCountry = c;
        String langs = languagesCsv == null ? "" : languagesCsv.trim().toLowerCase(Locale.US);
        if (langs.isEmpty() || "all".equals(langs) || "*".equals(langs)) {
            filterLanguages = false;
            configuredLanguages = Collections.emptySet();
        } else {
            Set<String> set = new HashSet<>();
            for (String part : langs.split(",")) {
                String p = part.trim();
                if (!p.isEmpty()) set.add(p);
            }
            filterLanguages = !set.isEmpty();
            configuredLanguages = set;
        }
    }

    private static String packagesJson() {
        return "IN".equals(configuredCountry) ? PACKAGES_IN_JSON : PACKAGES_GLOBAL_JSON;
    }

    /** Fetches personalized For You carousels ranked by TasteStore, daily Today's Trending, and Watched row. */
    public static void fetchForYou(TasteStore taste, Callback<ForYouData> cb) {
        POOL.execute(() -> {
            List<String> topGenres = taste.topGenreCodes(2);
            List<MediaItem> popular = fetchPopularBatch("", 60, null);
            if (!popular.isEmpty()) cachedPopular = popular;
            else if (cachedPopular != null) popular = cachedPopular;

            List<MediaItem> unwatchedPopular = taste.filterOutWatched(popular);
            List<MediaItem> ranked = taste.rankByTaste(unwatchedPopular);
            List<MediaItem> topPicks = slice(ranked, 0, 12);

            List<MediaItem> trendingAll = fetchTodayTrending();
            List<MediaItem> trending = slice(taste.filterOutWatched(trendingAll), 0, 12);

            String g1 = topGenres.isEmpty() ? "crm" : topGenres.get(0);
            String g1Name = taste.genreDisplayName(g1);
            List<MediaItem> genreRow = taste.filterOutWatched(fetchPopularBatch("", 40, Collections.singletonList(g1)));
            if (genreRow.isEmpty()) {
                genreRow = filterByGenre(unwatchedPopular, g1);
            }
            if (genreRow.size() < 4) genreRow = slice(ranked, Math.min(4, ranked.size()), 12);

            String g2Title;
            List<MediaItem> thirdRow;
            if (topGenres.size() >= 2) {
                String g2 = topGenres.get(1);
                g2Title = "Because you like " + taste.genreDisplayName(g2);
                thirdRow = taste.filterOutWatched(fetchPopularBatch("", 36, Collections.singletonList(g2)));
                if (thirdRow.isEmpty()) thirdRow = filterByGenre(unwatchedPopular, g2);
            } else {
                g2Title = "Popular Hindi & Dubbed";
                thirdRow = slice(unwatchedPopular, Math.min(6, unwatchedPopular.size()), 12);
            }

            List<MediaItem> worldTop = slice(taste.filterOutWatched(fetchWorldTopRatedMovies(24)), 0, 18);
            List<MediaItem> watched = taste.getWatchedItems();

            ForYouData result = new ForYouData(
                    topPicks,
                    trending,
                    "Because you like " + g1Name,
                    slice(genreRow, 0, 10),
                    g2Title,
                    slice(thirdRow, 0, 10),
                    "World's Top Rated Movies (IMDb)",
                    worldTop,
                    watched
            );
            postMain(() -> cb.onResult(result));
        });
    }

    /** Daily-refreshed live JustWatch TRENDING list (updates automatically each calendar day). */
    private static List<MediaItem> fetchTodayTrending() {
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
        String key = configuredCountry + ":" + configuredLanguages;
        if (today.equals(cachedTrendingDate) && key.equals(cachedTrendingKey)
                && cachedTrending != null && !cachedTrending.isEmpty()) {
            return cachedTrending;
        }
        List<MediaItem> fresh = fetchPopularPage("", 60, null, "TRENDING").items;
        if (!fresh.isEmpty()) {
            cachedTrending = fresh;
            cachedTrendingDate = today;
            cachedTrendingKey = key;
            return fresh;
        }
        return cachedTrending != null ? cachedTrending : Collections.emptyList();
    }

    /** Quickly loads preview posters for the Bento Home screen (4 For you + 3 Swipe previews). */
    public static void fetchHomePreviews(TasteStore taste, Callback<List<MediaItem>> cb) {
        POOL.execute(() -> {
            List<MediaItem> pool = fetchPopularBatch("", 40, null);
            if (!pool.isEmpty()) cachedPopular = pool;
            else if (cachedPopular != null) pool = cachedPopular;
            List<MediaItem> ranked = taste.rankByTaste(taste.filterOutWatched(pool));
            List<MediaItem> out = slice(ranked, 0, 10);
            postMain(() -> cb.onResult(out));
        });
    }

    /** Fetches a fresh batch of un-swiped Hindi/Gujarati/Hindi-dubbed titles for SwipeActivity. */
    public static void fetchSwipeDeck(TasteStore taste, int count, Callback<List<MediaItem>> cb) {
        POOL.execute(() -> {
            List<MediaItem> fresh = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            String cursor = taste.getSwipeCursor();
            String lastCursor = cursor;
            boolean hasNext = true;

            for (int attempt = 0; attempt < 4 && fresh.size() < count && hasNext; attempt++) {
                PageResult page = fetchPopularPage(lastCursor, 50, null);
                if (page.items.isEmpty()) break;
                hasNext = page.hasNext;
                lastCursor = page.endCursor;
                for (MediaItem item : page.items) {
                    if (seen.contains(item.id) || taste.hasSwiped(item.id) || taste.isWatched(item.id)) continue;
                    seen.add(item.id);
                    fresh.add(item);
                    if (fresh.size() >= count) break;
                }
            }
            if (!hasNext || fresh.isEmpty()) {
                // Reached end of catalog — cycle back from start so Swipe never dries up.
                lastCursor = "";
                if (fresh.isEmpty()) {
                    taste.resetSwipedHistory();
                    PageResult resetPage = fetchPopularPage("", 50, null);
                    for (MediaItem item : resetPage.items) {
                        fresh.add(item);
                        if (fresh.size() >= count) break;
                    }
                    lastCursor = resetPage.endCursor;
                }
            }
            taste.setSwipeCursor(lastCursor);
            Collections.shuffle(fresh);
            postMain(() -> cb.onResult(fresh));
        });
    }

    private static final class PageResult {
        final List<MediaItem> items;
        final String endCursor;
        final boolean hasNext;

        PageResult(List<MediaItem> items, String endCursor, boolean hasNext) {
            this.items = items;
            this.endCursor = endCursor;
            this.hasNext = hasNext;
        }
    }

    private static List<MediaItem> fetchPopularBatch(String cursor, int first, List<String> genres) {
        return fetchPopularPage(cursor, first, genres).items;
    }

    private static PageResult fetchPopularPage(String cursor, int first, List<String> genres) {
        return fetchPopularPage(cursor, first, genres, null);
    }

    private static PageResult fetchPopularPage(String cursor, int first, List<String> genres, String sortBy) {
        StringBuilder filter = new StringBuilder();
        filter.append("packages: ").append(packagesJson());
        if (genres != null && !genres.isEmpty()) {
            filter.append(", genres: [");
            for (int i = 0; i < genres.size(); i++) {
                if (i > 0) filter.append(',');
                filter.append('"').append(genres.get(i)).append('"');
            }
            filter.append(']');
        }
        String afterArg = (cursor != null && !cursor.isEmpty()) ? ", after: \"" + cursor + "\"" : "";
        String sortArg = (sortBy != null && !sortBy.isEmpty()) ? ", sortBy: " + sortBy : "";
        String countryCode = configuredCountry;
        String query = "{ popularTitles(country: " + countryCode + ", first: " + first + afterArg + sortArg
                + ", filter: { " + filter + " }) {"
                + " pageInfo { endCursor hasNextPage }"
                + " edges { node { id objectType"
                + " content(country: " + countryCode + ", language: \"en\") {"
                + " title originalReleaseYear shortDescription posterUrl productionCountries"
                + " genres { shortName translation(language: \"en\") }"
                + " scoring { imdbScore } }"
                + " offers(country: " + countryCode + ", platform: ANDROID_TV) {"
                + " monetizationType audioLanguages standardWebURL deeplinkURL(platform: ANDROID_TV)"
                + " package { shortName clearName } } } } } }";

        String json = postGraphQl(query);
        if (json == null || json.isEmpty()) {
            return new PageResult(Collections.emptyList(), "", false);
        }
        return parsePopularPage(json);
    }

    static PageResult parsePopularPage(String rawJson) {
        try {
            JSONObject root = new JSONObject(rawJson);
            JSONObject data = root.optJSONObject("data");
            if (data == null) return new PageResult(Collections.emptyList(), "", false);
            JSONObject popular = data.optJSONObject("popularTitles");
            if (popular == null) return new PageResult(Collections.emptyList(), "", false);
            JSONObject pageInfo = popular.optJSONObject("pageInfo");
            String endCursor = pageInfo != null ? pageInfo.optString("endCursor", "") : "";
            boolean hasNext = pageInfo != null && pageInfo.optBoolean("hasNextPage", false);

            JSONArray edges = popular.optJSONArray("edges");
            if (edges == null) return new PageResult(Collections.emptyList(), endCursor, hasNext);

            Map<String, MediaItem> dedup = new LinkedHashMap<>();
            for (int i = 0; i < edges.length(); i++) {
                JSONObject edge = edges.optJSONObject(i);
                JSONObject node = edge != null ? edge.optJSONObject("node") : null;
                if (node == null) continue;
                MediaItem item = parseNode(node);
                if (item != null && !dedup.containsKey(item.id)) {
                    dedup.put(item.id, item);
                }
            }
            return new PageResult(new ArrayList<>(dedup.values()), endCursor, hasNext);
        } catch (Exception ignored) {
            return new PageResult(Collections.emptyList(), "", false);
        }
    }

    /** Fetches top-rated world movies sorted strictly high-to-low by IMDb score (min 50,000 votes). */
    private static List<MediaItem> fetchWorldTopRatedMovies(int maxCount) {
        List<ScoredItem> collected = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String cursor = "";
        boolean hasNext = true;

        for (int page = 0; page < 3 && collected.size() < maxCount && hasNext; page++) {
            String afterArg = cursor.isEmpty() ? "" : ", after: \"" + cursor + "\"";
            String countryCode = configuredCountry;
            String query = "{ popularTitles(country: " + countryCode + ", first: 60" + afterArg
                    + ", sortBy: IMDB_SCORE, filter: { packages: " + packagesJson()
                    + ", objectTypes: [MOVIE] }) {"
                    + " pageInfo { endCursor hasNextPage }"
                    + " edges { node { id objectType"
                    + " content(country: " + countryCode + ", language: \"en\") {"
                    + " title originalReleaseYear shortDescription posterUrl productionCountries"
                    + " genres { shortName translation(language: \"en\") }"
                    + " scoring { imdbScore imdbVotes } }"
                    + " offers(country: " + countryCode + ", platform: ANDROID_TV) {"
                    + " monetizationType audioLanguages standardWebURL deeplinkURL(platform: ANDROID_TV)"
                    + " package { shortName clearName } } } } } }";
            String json = postGraphQl(query);
            if (json == null || json.isEmpty()) break;
            try {
                JSONObject popular = new JSONObject(json).optJSONObject("data");
                if (popular != null) popular = popular.optJSONObject("popularTitles");
                if (popular == null) break;
                JSONObject pi = popular.optJSONObject("pageInfo");
                cursor = pi != null ? pi.optString("endCursor", "") : "";
                hasNext = pi != null && pi.optBoolean("hasNextPage", false);
                JSONArray edges = popular.optJSONArray("edges");
                if (edges == null) break;
                for (int i = 0; i < edges.length(); i++) {
                    JSONObject edge = edges.optJSONObject(i);
                    JSONObject node = edge != null ? edge.optJSONObject("node") : null;
                    if (node == null) continue;
                    JSONObject content = node.optJSONObject("content");
                    JSONObject scoring = content != null ? content.optJSONObject("scoring") : null;
                    int votes = scoring != null ? scoring.optInt("imdbVotes", 0) : 0;
                    double score = scoring != null ? scoring.optDouble("imdbScore", 0.0) : 0.0;
                    if (score <= 0.0 || votes < 50000) continue;
                    MediaItem item = parseNode(node, false); // World catalog: include all languages
                    if (item != null && seen.add(item.id)) {
                        collected.add(new ScoredItem(item, votes));
                    }
                }
            } catch (Exception ignored) {
                break;
            }
        }
        collected.sort((a, b) -> {
            int cmp = Double.compare(b.item.imdbScore, a.item.imdbScore);
            return cmp != 0 ? cmp : Integer.compare(b.votes, a.votes);
        });
        List<MediaItem> out = new ArrayList<>();
        for (int i = 0; i < Math.min(maxCount, collected.size()); i++) {
            out.add(collected.get(i).item);
        }
        return out;
    }

    private static final class ScoredItem {
        final MediaItem item;
        final int votes;

        ScoredItem(MediaItem item, int votes) {
            this.item = item;
            this.votes = votes;
        }
    }

    /** Exposed for unit tests. Returns null for pure English titles when requireIndianOrDubbed is true. */
    static MediaItem parseNode(JSONObject node) {
        return parseNode(node, true);
    }

    static MediaItem parseNode(JSONObject node, boolean requireIndianOrDubbed) {
        String id = node.optString("id", "");
        String type = node.optString("objectType", "MOVIE");
        JSONObject content = node.optJSONObject("content");
        if (id.isEmpty() || content == null) return null;

        String title = content.optString("title", "").trim();
        String posterRaw = content.optString("posterUrl", "");
        if (title.isEmpty() || posterRaw.isEmpty()) return null;

        // Language check: keep configured audio languages (default Hindi/Gujarati) OR local country productions.
        boolean isCountryProd = containsString(content.optJSONArray("productionCountries"), configuredCountry);
        boolean hasPreferredAudio = !filterLanguages;

        JSONArray offers = node.optJSONArray("offers");
        String bestShort = "";
        String bestName = "";
        String bestDeep = "";
        String bestWeb = "";
        int bestPriority = 99;

        if (offers != null) {
            for (int i = 0; i < offers.length(); i++) {
                JSONObject o = offers.optJSONObject(i);
                if (o == null) continue;
                JSONArray audio = o.optJSONArray("audioLanguages");
                if (filterLanguages && audio != null) {
                    for (String lang : configuredLanguages) {
                        if (containsString(audio, lang)) {
                            hasPreferredAudio = true;
                            break;
                        }
                    }
                }
                JSONObject pkg = o.optJSONObject("package");
                if (pkg == null) continue;
                String sn = pkg.optString("shortName", "");
                int prio = providerPriority(sn);
                if (prio == 99) continue;
                String deep = o.isNull("deeplinkURL") ? "" : o.optString("deeplinkURL", "");
                String web = o.isNull("standardWebURL") ? "" : o.optString("standardWebURL", "");
                // Prefer offer with real Android TV deep link or higher provider priority.
                boolean better = bestShort.isEmpty()
                        || (!deep.isEmpty() && bestDeep.isEmpty())
                        || (prio < bestPriority && (deep.isEmpty() == bestDeep.isEmpty()));
                if (better) {
                    bestShort = sn;
                    bestName = providerLabel(sn, pkg.optString("clearName", sn));
                    bestDeep = deep;
                    bestWeb = web;
                    bestPriority = prio;
                }
            }
        }

        // Strict requirement for Hindi/Gujarati/Dubbed rows; relaxed only for World Top Rated Movies row.
        if (requireIndianOrDubbed && filterLanguages && !hasPreferredAudio && !isCountryProd) return null;
        if (bestShort.isEmpty()) return null;

        int year = content.optInt("originalReleaseYear", 0);
        String overview = content.optString("shortDescription", "").trim();
        JSONObject scoring = content.optJSONObject("scoring");
        double imdb = scoring != null ? scoring.optDouble("imdbScore", 0.0) : 0.0;

        List<String> genreCodes = new ArrayList<>();
        String primaryGenre = "";
        JSONArray genres = content.optJSONArray("genres");
        if (genres != null) {
            for (int i = 0; i < genres.length(); i++) {
                JSONObject g = genres.optJSONObject(i);
                if (g == null) continue;
                String code = g.optString("shortName", "");
                if (!code.isEmpty()) genreCodes.add(code);
                if (primaryGenre.isEmpty()) {
                    primaryGenre = g.optString("translation", "");
                }
            }
        }

        String pSmall = IMAGE_HOST + posterRaw.replace("{profile}", "s332").replace("{format}", "jpg");
        String pLarge = IMAGE_HOST + posterRaw.replace("{profile}", "s592").replace("{format}", "jpg");

        return new MediaItem(
                id, type, title, year, overview, imdb, genreCodes, primaryGenre,
                pSmall, pLarge, bestShort, bestName,
                providerPackage(bestShort), providerColor(bestShort),
                bestDeep, bestWeb
        );
    }

    private static boolean containsString(JSONArray arr, String target) {
        if (arr == null) return false;
        for (int i = 0; i < arr.length(); i++) {
            if (target.equalsIgnoreCase(arr.optString(i, ""))) return true;
        }
        return false;
    }

    static int providerPriority(String shortName) {
        if (shortName == null) return 99;
        switch (shortName) {
            case "nfx": return 1;
            case "prv": return 2;
            case "jhs": return 3;
            case "snl": return 4;
            case "zee": return 5;
            case "dnp": return 6;
            case "hbm": return 7;
            case "itu": return 8;
            default: return 99;
        }
    }

    static String providerLabel(String shortName, String fallback) {
        if (shortName == null) return fallback.toUpperCase(Locale.US);
        switch (shortName) {
            case "nfx": return "NETFLIX";
            case "prv": return "PRIME VIDEO";
            case "jhs": return "JIOHOTSTAR";
            case "snl": return "SONYLIV";
            case "zee": return "ZEE5";
            case "dnp": return "DISNEY+";
            case "hbm": return "MAX";
            case "itu": return "APPLE TV";
            default: return fallback.toUpperCase(Locale.US);
        }
    }

    static String providerPackage(String shortName) {
        if (shortName == null) return "";
        switch (shortName) {
            case "nfx": return "com.netflix.ninja";
            case "prv": return "com.amazon.amazonvideo.livingroom";
            case "jhs": return "in.startv.hotstar";
            case "snl": return "com.sonyliv";
            case "zee": return "com.graymatrix.did";
            case "dnp": return "com.disney.disneyplus";
            case "hbm": return "com.wbd.stream";
            case "itu": return "com.apple.atve.androidtv.appletv";
            default: return "";
        }
    }

    static int providerColor(String shortName) {
        if (shortName == null) return 0xFF455A64;
        switch (shortName) {
            case "nfx": return 0xFFE50914;
            case "prv": return 0xFF00A8E1;
            case "jhs": return 0xFF1A56DB;
            case "snl": return 0xFF2E7D32;
            case "zee": return 0xFF9C27B0;
            case "dnp": return 0xFF113CCF;
            case "hbm": return 0xFF002BE7;
            case "itu": return 0xFF1D1D1F;
            default: return 0xFF455A64;
        }
    }

    private static List<MediaItem> filterByGenre(List<MediaItem> items, String code) {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem it : items) {
            if (it.genreCodes.contains(code)) out.add(it);
        }
        return out;
    }

    private static List<MediaItem> slice(List<MediaItem> items, int start, int max) {
        if (items == null || items.isEmpty() || start >= items.size()) return Collections.emptyList();
        return new ArrayList<>(items.subList(start, Math.min(items.size(), start + max)));
    }

    private static String postGraphQl(String query) {
        HttpURLConnection conn = null;
        try {
            String payload = new JSONObject().put("query", query).toString();
            conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            byte[] body = payload.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }
            if (conn.getResponseCode() != 200) return null;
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
