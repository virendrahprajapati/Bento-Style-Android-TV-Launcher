package com.gathin.tvhome;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.widget.Toast;

/**
 * Triggers Android TV's Voice Assistant / Gemini ("AI Talk") across any Android TV or Google TV build.
 */
final class AiTalkLauncher {
    private static final String[] ASSISTANT_PACKAGES = {
            "com.google.android.katniss",
            "com.google.android.googlequicksearchbox"
    };

    private AiTalkLauncher() {}

    static boolean isAvailable(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        for (Intent candidate : assistantIntents(ctx, pm)) {
            if (candidate != null && candidate.resolveActivity(pm) != null) return true;
        }
        return false;
    }

    static void open(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        for (Intent candidate : assistantIntents(ctx, pm)) {
            if (candidate == null || candidate.resolveActivity(pm) == null) continue;
            candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                ctx.startActivity(candidate);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
            }
        }
        Toast.makeText(ctx, R.string.ai_talk_unavailable, Toast.LENGTH_SHORT).show();
    }

    private static Intent[] assistantIntents(Context ctx, PackageManager pm) {
        Intent assist = new Intent(Intent.ACTION_ASSIST);
        Intent handsFree = new Intent("android.speech.action.VOICE_SEARCH_HANDS_FREE");
        Intent voiceCmd = new Intent(Intent.ACTION_VOICE_COMMAND);
        Intent[] out = new Intent[3 + ASSISTANT_PACKAGES.length];
        out[0] = assist;
        out[1] = handsFree;
        out[2] = voiceCmd;
        for (int i = 0; i < ASSISTANT_PACKAGES.length; i++) {
            Intent launch = pm.getLeanbackLaunchIntentForPackage(ASSISTANT_PACKAGES[i]);
            if (launch == null) launch = pm.getLaunchIntentForPackage(ASSISTANT_PACKAGES[i]);
            out[3 + i] = launch;
        }
        return out;
    }
}
