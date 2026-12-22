package io.github.virendrahprajapati.bentoforyou;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Standalone Bento Picks module-card add-on for CleanYourTV / Bento-For-You.
 * Fetches live OTT picks from JustWatch GraphQL, lets the user Like/Pass/Watch,
 * and integrates via the DOCK_CARD contract without touching launcher/.
 */
public final class BentoAddonActivity extends Activity {
    private static final String ENDPOINT = "https://apis.justwatch.com/graphql";
    private static final String PREFS = "bento_addon_taste";
    private static final String KEY_LIKED = "liked";
    private static final String KEY_SEEN = "seen";

    private static final class Pick {
        final String id, title, meta, overview, provider, pkg, deep, web;

        Pick(String id, String title, String meta, String overview, String provider, String pkg, String deep, String web) {
            this.id = id;
            this.title = title;
            this.meta = meta;
            this.overview = overview;
            this.provider = provider;
            this.pkg = pkg;
            this.deep = deep;
            this.web = web;
        }
    }

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Pick> picks = new ArrayList<>();
    private int index = 0;

    private TextView providerView, titleView, metaView, overviewView, statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bento_addon);
        providerView = findViewById(R.id.addonProvider);
        titleView = findViewById(R.id.addonTitle);
        metaView = findViewById(R.id.addonMeta);
        overviewView = findViewById(R.id.addonOverview);
        statusView = findViewById(R.id.addonStatus);

        Button pass = findViewById(R.id.btnAddonPass);
        Button watch = findViewById(R.id.btnAddonWatch);
        Button like = findViewById(R.id.btnAddonLike);

        pass.setOnClickListener(v -> advance(false));
        like.setOnClickListener(v -> advance(true));
        watch.setOnClickListener(v -> openCurrent());
        watch.requestFocus();

        loadPicks();
    }

    private void loadPicks() {
        titleView.setText(R.string.loading);
        pool.execute(() -> {
            List<Pick> loaded = fetchPicks();
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                picks.clear();
                picks.addAll(loaded);
                index = 0;
                showCurrent();
            });
        });
    }

    private void advance(boolean liked) {
        if (!picks.isEmpty() && index < picks.size()) {
            Pick cur = picks.get(index);
            SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
            Set<String> seen = new HashSet<>(p.getStringSet(KEY_SEEN, new HashSet<>()));
            seen.add(cur.id);
            SharedPreferences.Editor ed = p.edit().putStringSet(KEY_SEEN, seen);
            if (liked) {
                Set<String> likes = new HashSet<>(p.getStringSet(KEY_LIKED, new HashSet<>()));
                likes.add(cur.id);
                ed.putStringSet(KEY_LIKED, likes);
            }
            ed.apply();
            index++;
        }
        if (index >= picks.size()) loadPicks();
        else showCurrent();
    }

    private void showCurrent() {
        if (picks.isEmpty()) {
            providerView.setText("");
            titleView.setText(R.string.offline);
            metaView.setText("");
            overviewView.setText("");
            return;
        }
        Pick p = picks.get(index);
        providerView.setText(p.provider);
        titleView.setText(p.title);
        metaView.setText(p.meta);
        overviewView.setText(p.overview);
        statusView.setText("Pick " + (index + 1) + " of " + picks.size());
    }

    private void openCurrent() {
        if (picks.isEmpty() || index >= picks.size()) return;
        Pick p = picks.get(index);
        if (!p.deep.isEmpty()) {
            try {
                Intent i = Intent.parseUri(p.deep, Intent.URI_INTENT_SCHEME);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!p.pkg.isEmpty()) i.setPackage(p.pkg);
                if (i.resolveActivity(getPackageManager()) != null) {
                    startActivity(i);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        if (!p.web.isEmpty()) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(p.web));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (ActivityNotFoundException ignored) {
            }
        }
        Toast.makeText(this, p.provider + " not installed", Toast.LENGTH_SHORT).show();
    }

    private List<Pick> fetchPicks() {
        List<Pick> out = new ArrayList<>();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        Set<String> seen = prefs.getStringSet(KEY_SEEN, new HashSet<>());
        String q = "{ popularTitles(country: IN, first: 30, filter: { packages: [\"nfx\",\"prv\",\"jhs\",\"snl\",\"zee\"] }) {"
                + " edges { node { id content(country: IN, language: \"en\") {"
                + " title originalReleaseYear shortDescription scoring { imdbScore } }"
                + " offers(country: IN, platform: ANDROID_TV) {"
                + " standardWebURL deeplinkURL(platform: ANDROID_TV) package { shortName clearName } } } } } }";
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            String body = new JSONObject().put("query", q).toString();
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return out;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            JSONObject data = new JSONObject(sb.toString()).optJSONObject("data");
            JSONObject pop = data != null ? data.optJSONObject("popularTitles") : null;
            JSONArray edges = pop != null ? pop.optJSONArray("edges") : null;
            if (edges == null) return out;
            for (int i = 0; i < edges.length(); i++) {
                JSONObject node = edges.optJSONObject(i) != null ? edges.optJSONObject(i).optJSONObject("node") : null;
                if (node == null) continue;
                String id = node.optString("id", "");
                if (id.isEmpty() || seen.contains(id)) continue;
                JSONObject c = node.optJSONObject("content");
                JSONArray offers = node.optJSONArray("offers");
                if (c == null || offers == null || offers.length() == 0) continue;
                String title = c.optString("title", "").trim();
                if (title.isEmpty()) continue;
                int yr = c.optInt("originalReleaseYear", 0);
                double score = c.optJSONObject("scoring") != null ? c.optJSONObject("scoring").optDouble("imdbScore", 0.0) : 0.0;
                String meta = (yr > 0 ? yr + " · " : "") + (score > 0 ? "★ " + score + " IMDb" : "OTT Pick");
                JSONObject o = offers.optJSONObject(0);
                String deep = o != null ? o.optString("deeplinkURL", "") : "";
                String web = o != null ? o.optString("standardWebURL", "") : "";
                JSONObject pkg = o != null ? o.optJSONObject("package") : null;
                String prov = pkg != null ? pkg.optString("clearName", "OTT") : "OTT";
                String sn = pkg != null ? pkg.optString("shortName", "") : "";
                out.add(new Pick(id, title, meta, c.optString("shortDescription", ""), prov, mapPkg(sn), deep, web));
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return out;
    }

    private static String mapPkg(String sn) {
        switch (sn) {
            case "nfx": return "com.netflix.ninja";
            case "prv": return "com.amazon.amazonvideo.livingroom";
            case "jhs": return "in.startv.hotstar";
            case "snl": return "com.sonyliv";
            case "zee": return "com.graymatrix.did";
            default: return "";
        }
    }
}
