package com.virendra.bentotv;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Triggers Android TV voice listening ("AI Talk") and displays results cleanly ON TOP of the launcher.
 * Uses Katniss's exported VoiceInputActivity (RECOGNIZE_SPEECH) for voice input, then either
 * executes TV commands directly or fetches a concise live answer (DuckDuckGo / Wikipedia, zero API key)
 * shown inside the top-of-screen AiTalkDialog.
 */
final class AiTalkLauncher {
    static final int REQUEST_CODE = 1042;
    private static final ComponentName KATNISS_VOICE_INPUT = new ComponentName(
            "com.google.android.katniss",
            "com.google.android.apps.tvsearch.voice.voiceinput.VoiceInputActivity"
    );
    private static final String[] ASSISTANT_PACKAGES = {
            "com.google.android.katniss",
            "com.google.android.googlequicksearchbox"
    };
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static Handler main;

    interface AnswerCallback {
        void onAnswer(String text);
    }

    private AiTalkLauncher() {}

    static boolean isAvailable(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        for (Intent candidate : voiceIntents(ctx, pm)) {
            if (candidate != null && candidate.resolveActivity(pm) != null) return true;
        }
        return false;
    }

    static boolean open(Activity activity) {
        // 1. Official Android public API: requests the active VoiceInteractionService (Google TV Gemini / Assistant)
        //    through system_server directly, avoiding third-party rejection on SearchActivityTrampoline.
        try {
            if (activity.showAssist(null)) {
                return true;
            }
        } catch (Exception ignored) {
        }
        // 2. Fallback: Katniss exported VoiceInputActivity (RECOGNIZE_SPEECH) -> returns text to AiTalkDialog.
        PackageManager pm = activity.getPackageManager();
        for (Intent candidate : voiceIntents(activity, pm)) {
            if (candidate == null || candidate.resolveActivity(pm) == null) continue;
            try {
                if (RecognizerIntent.ACTION_RECOGNIZE_SPEECH.equals(candidate.getAction())) {
                    activity.startActivityForResult(candidate, REQUEST_CODE);
                } else {
                    candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    activity.startActivity(candidate);
                }
                return false;
            } catch (ActivityNotFoundException | SecurityException ignored) {
            }
        }
        Toast.makeText(activity, R.string.ai_talk_unavailable, Toast.LENGTH_SHORT).show();
        return false;
    }

    /** Returns the recognized query text, or null if empty. */
    static String extractQuery(Intent data) {
        if (data == null) return null;
        List<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (results == null || results.isEmpty()) return null;
        String q = results.get(0).trim();
        return q.isEmpty() ? null : q;
    }

    /** Attempts to run a direct TV command; returns a short confirmation message or null if it's a general question. */
    static String tryRunCommand(Activity activity, String query, AppAdapter adapter,
                                Runnable boostAction, Runnable inputsAction) {
        String lower = query.toLowerCase(Locale.ROOT);
        if (lower.contains("boost") || lower.contains("clean ram") || lower.contains("free ram")
                || lower.contains("optimize") || lower.contains("clear memory")) {
            if (boostAction != null) boostAction.run();
            return "Cleaning TV RAM now.";
        }
        if (lower.equals("for you") || lower.contains("recommend") || lower.equals("movies")) {
            activity.startActivity(new Intent(activity, ForYouActivity.class));
            return "Opening For You recommendations.";
        }
        if (lower.equals("swipe") || lower.equals("discover")) {
            activity.startActivity(new Intent(activity, SwipeActivity.class));
            return "Opening Discover swipe deck.";
        }
        if (lower.contains("input") || lower.contains("hdmi")) {
            if (inputsAction != null) inputsAction.run();
            return "Opening Inputs menu.";
        }
        if (lower.contains("wi-fi") || lower.contains("wifi") || lower.contains("network")) {
            if (tryStart(activity, SystemSettings.intent(activity, android.provider.Settings.ACTION_WIFI_SETTINGS))) {
                return "Opening Wi-Fi settings.";
            }
        }
        if (lower.equals("settings") || lower.equals("open settings") || lower.equals("tv settings")) {
            if (tryStart(activity, SystemSettings.intent(activity, android.provider.Settings.ACTION_SETTINGS))) {
                return "Opening TV settings.";
            }
        }

        // "open <app>" / "launch <app>" / "start <app>"
        String appTarget = lower;
        boolean explicitLaunch = false;
        for (String prefix : new String[]{"open ", "launch ", "start "}) {
            if (appTarget.startsWith(prefix)) {
                appTarget = appTarget.substring(prefix.length()).trim();
                explicitLaunch = true;
                break;
            }
        }
        if (adapter != null && !appTarget.isEmpty() && (explicitLaunch || appTarget.split(" ").length <= 2)) {
            for (int i = 0; i < adapter.appCount(); i++) {
                String label = adapter.labelAt(i);
                if (label == null) continue;
                String ll = label.toLowerCase(Locale.ROOT);
                if (ll.equals(appTarget) || (explicitLaunch && (ll.contains(appTarget) || appTarget.contains(ll)))) {
                    adapter.launchAt(i);
                    return "Opening " + label + ".";
                }
            }
        }
        return null;
    }

    /** Fetches a concise live answer (zero API key) for display right on top of Home. */
    static void fetchAnswer(String query, AnswerCallback cb) {
        POOL.execute(() -> {
            String answer = fetchDuckDuckGo(query);
            if (answer == null || answer.isEmpty()) answer = fetchWikipedia(query);
            if (answer == null || answer.isEmpty()) {
                answer = "Couldn't find a quick summary. Tap \"Search YouTube\" to watch results on TV.";
            }
            final String out = answer;
            if (main == null) main = new Handler(Looper.getMainLooper());
            main.post(() -> cb.onAnswer(out));
        });
    }

    static void searchYouTube(Context ctx, String query) {
        if (query == null || query.isEmpty()) return;
        Intent yt = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query)));
        yt.setPackage("com.google.android.youtube.tv");
        yt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (tryStart(ctx, yt)) return;
        Intent web = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)));
        web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        tryStart(ctx, web);
    }

    private static String fetchDuckDuckGo(String query) {
        try {
            String enc = URLEncoder.encode(query, "UTF-8");
            String body = httpGet("https://api.duckduckgo.com/?q=" + enc + "&format=json&no_html=1&skip_disambig=1");
            if (body == null) return null;
            JSONObject obj = new JSONObject(body);
            String abs = obj.optString("AbstractText", "").trim();
            if (!abs.isEmpty()) return abs;
            String ans = obj.optString("Answer", "").trim();
            if (!ans.isEmpty()) return ans;
            String def = obj.optString("Definition", "").trim();
            if (!def.isEmpty()) return def;
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String fetchWikipedia(String query) {
        try {
            String cleaned = query.toLowerCase(Locale.ROOT)
                    .replaceFirst("^(who is|what is|where is|tell me about|explain|define)\\s+", "")
                    .trim();
            if (cleaned.isEmpty()) cleaned = query;
            String slug = URLEncoder.encode(cleaned.replace(' ', '_'), "UTF-8");
            String body = httpGet("https://en.wikipedia.org/api/rest_v1/page/summary/" + slug);
            if (body == null) return null;
            JSONObject obj = new JSONObject(body);
            String extract = obj.optString("extract", "").trim();
            return extract.isEmpty() ? null : extract;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", "TvHomeLauncher/1.0");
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

    private static boolean tryStart(Context ctx, Intent intent) {
        if (intent == null) return false;
        try {
            ctx.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private static Intent[] voiceIntents(Context ctx, PackageManager pm) {
        String prompt = ctx.getString(R.string.ai_talk_sub);
        Intent katnissVoice = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        katnissVoice.setComponent(KATNISS_VOICE_INPUT);
        katnissVoice.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        katnissVoice.putExtra(RecognizerIntent.EXTRA_PROMPT, prompt);

        Intent genericVoice = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        genericVoice.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        genericVoice.putExtra(RecognizerIntent.EXTRA_PROMPT, prompt);

        Intent assist = new Intent(Intent.ACTION_ASSIST);
        Intent handsFree = new Intent("android.speech.action.VOICE_SEARCH_HANDS_FREE");
        Intent voiceCmd = new Intent(Intent.ACTION_VOICE_COMMAND);

        Intent[] out = new Intent[5 + ASSISTANT_PACKAGES.length];
        out[0] = katnissVoice;
        out[1] = genericVoice;
        out[2] = assist;
        out[3] = handsFree;
        out[4] = voiceCmd;
        for (int i = 0; i < ASSISTANT_PACKAGES.length; i++) {
            Intent launch = pm.getLeanbackLaunchIntentForPackage(ASSISTANT_PACKAGES[i]);
            if (launch == null) launch = pm.getLaunchIntentForPackage(ASSISTANT_PACKAGES[i]);
            out[5 + i] = launch;
        }
        return out;
    }
}
