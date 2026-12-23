package com.virendra.bentotv;

import android.app.ActivityManager;
import android.app.Dialog;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Real Recent Apps Switcher triggered on Long-Press Back button.
 * Reads actual recently-used apps via UsageStatsManager (when granted) merged with
 * LastOpened timestamps from this launcher, checks live running processes, and
 * reports real measured MB freed on Close All Apps. Zero hardcoded app names or fake stats.
 */
public class RecentAppsDialog extends Dialog {

    private static final long WEEK_MS = 7L * 24L * 60L * 60L * 1000L;

    private static final class RecentEntry {
        final String pkg;
        final long lastUsedMs;
        final boolean running;

        RecentEntry(String pkg, long lastUsedMs, boolean running) {
            this.pkg = pkg;
            this.lastUsedMs = lastUsedMs;
            this.running = running;
        }
    }

    private final List<RecentEntry> recentEntries = new ArrayList<>();
    private LinearLayout cardsRow;
    private TextView statsHeader;
    private TextView btnCloseAll;
    private long openedAtMs;
    private boolean sawBackRelease;

    public RecentAppsDialog(@NonNull Context context) {
        super(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        openedAtMs = SystemClock.elapsedRealtime();
        sawBackRelease = false;
        setCancelable(false);

        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0xF50A101C));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.88f;
            w.setAttributes(lp);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        populateRealRecents();
        setContentView(buildLayout());
    }

    private void populateRealRecents() {
        recentEntries.clear();
        Context ctx = getContext();
        String selfPkg = ctx.getPackageName();
        PackageManager pm = ctx.getPackageManager();

        // 1. Collect launchable TV/phone apps so we only show real openable apps.
        Set<String> launchable = new HashSet<>();
        Intent tvIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(tvIntent, 0)) {
            if (ri.activityInfo != null) launchable.add(ri.activityInfo.packageName);
        }
        Intent stdIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(stdIntent, 0)) {
            if (ri.activityInfo != null) launchable.add(ri.activityInfo.packageName);
        }
        launchable.remove(selfPkg);
        launchable.remove("com.google.android.apps.tv.launcherx");
        launchable.remove("com.google.android.tvlauncher");

        // 2. Check live running processes (real OS signal, though Android restricts other apps on newer APIs).
        Set<String> runningPkgs = new HashSet<>();
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
            if (procs != null) {
                for (ActivityManager.RunningAppProcessInfo proc : procs) {
                    if (proc.pkgList == null) continue;
                    Collections.addAll(runningPkgs, proc.pkgList);
                }
            }
        }

        // 3. Collect real last-used timestamps from UsageStatsManager (system-wide, if granted).
        // Use a wide upper bound because some TVs boot with a future RTC before NTP syncs, which stamps
        // the active UsageStats bucket in the future and makes endTime=now miss real entries.
        Map<String, Long> lastUsed = new HashMap<>();
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm != null) {
            long now = System.currentTimeMillis();
            long queryEnd = now + (10L * 365L * 24L * 60L * 60L * 1000L);
            long minValid = now - (365L * 24L * 60L * 60L * 1000L);
            long maxValid = now + (5L * 60L * 1000L);

            List<UsageStats> daily = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, 0L, queryEnd);
            if (daily != null) {
                for (UsageStats s : daily) {
                    if (s == null) continue;
                    recordLastUsed(lastUsed, launchable, s.getPackageName(), s.getLastTimeUsed(), minValid, maxValid);
                }
            }

            List<UsageStats> yearly = usm.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, 0L, queryEnd);
            if (yearly != null) {
                for (UsageStats s : yearly) {
                    if (s == null) continue;
                    recordLastUsed(lastUsed, launchable, s.getPackageName(), s.getLastTimeUsed(), minValid, maxValid);
                }
            }

            UsageEvents events = usm.queryEvents(Math.max(0L, now - WEEK_MS), queryEnd);
            if (events != null) {
                UsageEvents.Event ev = new UsageEvents.Event();
                while (events.hasNextEvent()) {
                    events.getNextEvent(ev);
                    if (ev.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                        recordLastUsed(lastUsed, launchable, ev.getPackageName(), ev.getTimeStamp(), minValid, maxValid);
                    }
                }
            }
        }

        // 4. Merge timestamps tracked by this launcher (works even without GET_USAGE_STATS).
        for (String pkg : launchable) {
            long localTs = LastOpened.get(ctx, pkg);
            if (localTs > 0) {
                recordLastUsed(lastUsed, launchable, pkg, localTs, 0L, Long.MAX_VALUE);
            }
        }

        // 5. Build entries: only apps opened since the last clear, or reported live as running.
        long clearedAtMs = LastOpened.getRecentsClearedAt(ctx);
        List<RecentEntry> found = new ArrayList<>();
        Set<String> added = new HashSet<>();
        for (Map.Entry<String, Long> e : lastUsed.entrySet()) {
            String pkg = e.getKey();
            long ts = e.getValue() != null ? e.getValue() : 0L;
            boolean isRunning = runningPkgs.contains(pkg);
            if (!isRunning && ts <= clearedAtMs) continue;
            found.add(new RecentEntry(pkg, ts, isRunning));
            added.add(pkg);
        }
        for (String pkg : runningPkgs) {
            if (!launchable.contains(pkg) || added.contains(pkg)) continue;
            found.add(new RecentEntry(pkg, 0L, true));
            added.add(pkg);
        }
        found.sort((a, b) -> {
            if (a.running != b.running) return a.running ? -1 : 1;
            return Long.compare(b.lastUsedMs, a.lastUsedMs);
        });

        for (int i = 0; i < Math.min(12, found.size()); i++) {
            recentEntries.add(found.get(i));
        }
    }

    private static void recordLastUsed(Map<String, Long> map, Set<String> launchable,
                                       String pkg, long ts, long minValid, long maxValid) {
        if (pkg == null || ts <= 0 || ts < minValid || ts > maxValid || !launchable.contains(pkg)) return;
        Long prev = map.get(pkg);
        if (prev == null || ts > prev) map.put(pkg, ts);
    }

    private String readLiveRamLabel() {
        ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            if (mi.totalMem > 0) {
                long availMb = mi.availMem / (1024 * 1024);
                double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
                return String.format(Locale.US, "⚡ Free RAM: %d MB / %.1f GB", availMb, totalGb);
            }
        }
        return "⚡ Recent Apps";
    }

    private View buildLayout() {
        Context ctx = getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setBackgroundResource(R.drawable.bento_backdrop);
        root.setPadding(Math.round(56 * density), Math.round(42 * density), Math.round(56 * density), Math.round(42 * density));

        LinearLayout topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(ctx);
        title.setText("Recent Applications");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBar.addView(title);

        statsHeader = new TextView(ctx);
        statsHeader.setText(readLiveRamLabel());
        statsHeader.setTextColor(0xFF4DD0E1);
        statsHeader.setTextSize(14);
        statsHeader.setPadding(0, 0, Math.round(24 * density), 0);
        topBar.addView(statsHeader);

        btnCloseAll = new TextView(ctx);
        btnCloseAll.setText("✕ Close Background Apps");
        btnCloseAll.setTextColor(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[0]},
                new int[]{0xFF101820, Color.WHITE}));
        btnCloseAll.setTextSize(14);
        btnCloseAll.setBackgroundResource(R.drawable.bento_mini_pill_bg);
        btnCloseAll.setPadding(Math.round(22 * density), Math.round(10 * density), Math.round(22 * density), Math.round(10 * density));
        btnCloseAll.setFocusable(true);
        btnCloseAll.setClickable(true);
        btnCloseAll.setOnClickListener(v -> closeAllApps());
        topBar.addView(btnCloseAll);

        root.addView(topBar);

        TextView hint = new TextView(ctx);
        hint.setText("Press OK to open app · Press Back to dismiss");
        hint.setTextColor(0xB3FFFFFF);
        hint.setTextSize(13);
        hint.setPadding(0, Math.round(8 * density), 0, Math.round(32 * density));
        root.addView(hint);

        HorizontalScrollView scroll = new HorizontalScrollView(ctx);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipToPadding(false);
        scroll.setClipChildren(false);
        scroll.setPadding(Math.round(8 * density), Math.round(16 * density), Math.round(8 * density), Math.round(16 * density));

        cardsRow = new LinearLayout(ctx);
        cardsRow.setOrientation(LinearLayout.HORIZONTAL);
        cardsRow.setGravity(Gravity.CENTER_VERTICAL);
        cardsRow.setClipChildren(false);

        PackageManager pm = ctx.getPackageManager();
        if (recentEntries.isEmpty()) {
            LinearLayout empty = new LinearLayout(ctx);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setBackgroundResource(R.drawable.bento_card_bg);
            int padH = Math.round(48 * density);
            int padV = Math.round(36 * density);
            empty.setPadding(padH, padV, padH, padV);

            TextView emptyTitle = new TextView(ctx);
            emptyTitle.setText("No active recent apps");
            emptyTitle.setTextColor(Color.WHITE);
            emptyTitle.setTextSize(18);
            emptyTitle.setGravity(Gravity.CENTER);
            empty.addView(emptyTitle);

            TextView emptySub = new TextView(ctx);
            emptySub.setText("Open any app and it will appear here until cleared");
            emptySub.setTextColor(0xB3FFFFFF);
            emptySub.setTextSize(13);
            emptySub.setGravity(Gravity.CENTER);
            emptySub.setPadding(0, Math.round(8 * density), 0, 0);
            empty.addView(emptySub);

            cardsRow.addView(empty);
            btnCloseAll.setText("✓ All Clear");
            btnCloseAll.setEnabled(false);
            btnCloseAll.setAlpha(0.65f);
            btnCloseAll.setFocusable(false);
            hint.setText("Press Back to dismiss");
        } else {
            for (RecentEntry entry : recentEntries) {
                cardsRow.addView(createAppCard(ctx, pm, entry, density));
            }
        }

        scroll.addView(cardsRow);
        root.addView(scroll);

        if (!recentEntries.isEmpty()) {
            btnCloseAll.post(btnCloseAll::requestFocus);
        }
        return root;
    }

    private View createAppCard(Context ctx, PackageManager pm, RecentEntry entry, float density) {
        String pkg = entry.pkg;
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackgroundResource(R.drawable.bento_card_bg);
        int pad = Math.round(20 * density);
        card.setPadding(pad, pad, pad, pad);
        int w = Math.round(200 * density);
        int h = Math.round(190 * density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(0, 0, Math.round(18 * density), 0);
        card.setLayoutParams(lp);
        card.setFocusable(true);
        card.setClickable(true);

        ImageView icon = new ImageView(ctx);
        int iconSize = Math.round(76 * density);
        icon.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try {
            Drawable d = pm.getApplicationIcon(pkg);
            icon.setImageDrawable(d);
        } catch (Exception ignored) {
        }
        card.addView(icon);

        TextView label = new TextView(ctx);
        try {
            CharSequence appLabel = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            label.setText(appLabel);
        } catch (Exception e) {
            label.setText(pkg);
        }
        label.setTextColor(Color.WHITE);
        label.setTextSize(15);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, Math.round(14 * density), 0, 0);
        card.addView(label);

        TextView state = new TextView(ctx);
        if (entry.running) {
            state.setText("Running");
            state.setTextColor(0xFF69F0AE);
        } else if (entry.lastUsedMs > 0) {
            state.setText(LastOpened.describe(ctx, entry.lastUsedMs));
            state.setTextColor(0xCC80D8FF);
        } else {
            state.setText("Installed");
            state.setTextColor(0x88FFFFFF);
        }
        state.setTextSize(11);
        state.setSingleLine(true);
        state.setGravity(Gravity.CENTER);
        state.setPadding(0, Math.round(4 * density), 0, 0);
        card.addView(state);

        card.setOnClickListener(v -> {
            Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (launch == null) launch = pm.getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(launch);
                LastOpened.record(ctx, pkg);
                dismiss();
            }
        });

        card.setOnFocusChangeListener((v, hasFocus) -> v.animate()
                .scaleX(hasFocus ? 1.07f : 1.0f)
                .scaleY(hasFocus ? 1.07f : 1.0f)
                .setDuration(150)
                .start());

        return card;
    }

    private void closeAllApps() {
        Context ctx = getContext();
        String selfPkg = ctx.getPackageName();
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        PackageManager pm = ctx.getPackageManager();
        long memBefore = 0;
        int checked = 0;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();

        if (am != null) {
            am.getMemoryInfo(mi);
            memBefore = mi.availMem;
            Set<String> targets = new HashSet<>();
            for (RecentEntry e : recentEntries) targets.add(e.pkg);
            for (ApplicationInfo app : pm.getInstalledApplications(0)) {
                if (app.packageName == null) continue;
                boolean isThirdParty = (app.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
                if (isThirdParty) targets.add(app.packageName);
            }
            targets.remove(selfPkg);
            targets.remove("android");
            targets.remove("com.android.systemui");
            for (String pkg : targets) {
                try {
                    am.killBackgroundProcesses(pkg);
                    checked++;
                } catch (Exception ignored) {
                }
            }
        }
        // Remember when the user cleared Recents so historical entries stay hidden until opened again.
        LastOpened.markRecentsCleared(ctx);

        final long beforeBytes = memBefore;
        final int checkedCount = checked;
        btnCloseAll.setEnabled(false);
        btnCloseAll.setText("Cleaning...");

        if (cardsRow != null) {
            for (int i = 0; i < cardsRow.getChildCount(); i++) {
                View child = cardsRow.getChildAt(i);
                child.animate()
                        .translationY(-400f)
                        .alpha(0f)
                        .setDuration(300 + (i * 35L))
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }
        }

        // killBackgroundProcesses is asynchronous; wait briefly for AMS to reap cached processes before measuring.
        View anchor = cardsRow != null ? cardsRow : btnCloseAll;
        anchor.postDelayed(() -> {
            if (!isShowing()) return;
            long afterBytes = beforeBytes;
            if (am != null) {
                ActivityManager.MemoryInfo afterInfo = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(afterInfo);
                afterBytes = afterInfo.availMem;
            }
            long freedMb = Math.max(0, (afterBytes - beforeBytes) / (1024 * 1024));
            long availMb = afterBytes / (1024 * 1024);

            if (freedMb > 0) {
                statsHeader.setText(String.format(Locale.US, "⚡ Freed %d MB (%d MB free)", freedMb, availMb));
                btnCloseAll.setText("✓ Freed " + freedMb + " MB");
                Toast.makeText(ctx, "Freed " + freedMb + " MB (" + checkedCount + " apps checked)", Toast.LENGTH_SHORT).show();
            } else {
                statsHeader.setText(String.format(Locale.US, "⚡ Nothing cached (%d MB free)", availMb));
                btnCloseAll.setText("✓ Done (" + checkedCount + " checked)");
                Toast.makeText(ctx, "No cached background RAM to free (" + availMb + " MB free)", Toast.LENGTH_SHORT).show();
            }
            statsHeader.setTextColor(0xFF69F0AE);
            anchor.postDelayed(this::dismiss, 950);
        }, 450);
    }

    @Override
    public boolean dispatchKeyEvent(@NonNull KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK || event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
            long ageMs = SystemClock.elapsedRealtime() - openedAtMs;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() > 0 || ageMs < 400) {
                    return true;
                }
                dismiss();
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                if (!sawBackRelease) {
                    sawBackRelease = true;
                    return true;
                }
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (SystemClock.elapsedRealtime() - openedAtMs < 400) return;
        dismiss();
    }

    @Override
    public boolean onKeyDown(int keyCode, @NonNull KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
