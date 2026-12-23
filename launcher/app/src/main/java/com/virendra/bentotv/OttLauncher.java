package com.virendra.bentotv;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

/** Opens a recommended movie/show directly inside its Android TV OTT app using JustWatch deep links. */
public final class OttLauncher {
    private OttLauncher() {}

    public static void open(Context ctx, MediaItem item) {
        if (item == null) return;
        // 1. Best path: real Android TV intent:// deep link from JustWatch (opens exact movie/show).
        if (item.deeplinkUrl != null && !item.deeplinkUrl.isEmpty()) {
            try {
                Intent deep = Intent.parseUri(item.deeplinkUrl, Intent.URI_INTENT_SCHEME);
                deep.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!item.providerPkg.isEmpty()) deep.setPackage(item.providerPkg);
                if (deep.resolveActivity(ctx.getPackageManager()) != null) {
                    ctx.startActivity(deep);
                    if (!item.providerPkg.isEmpty()) LastOpened.record(ctx, item.providerPkg);
                    return;
                }
                // Try without explicit package in case provider alias differs on device.
                deep.setPackage(null);
                if (deep.resolveActivity(ctx.getPackageManager()) != null) {
                    ctx.startActivity(deep);
                    if (!item.providerPkg.isEmpty()) LastOpened.record(ctx, item.providerPkg);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        // 2. Fallback: open the standard HTTPS watch URL targeted at the OTT app package.
        if (item.webUrl != null && !item.webUrl.isEmpty()) {
            try {
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(item.webUrl));
                view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!item.providerPkg.isEmpty()) view.setPackage(item.providerPkg);
                if (view.resolveActivity(ctx.getPackageManager()) != null) {
                    ctx.startActivity(view);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        // 3. Fallback: launch the installed OTT app directly.
        if (!item.providerPkg.isEmpty()) {
            PackageManager pm = ctx.getPackageManager();
            Intent launch = pm.getLeanbackLaunchIntentForPackage(item.providerPkg);
            if (launch == null) launch = pm.getLaunchIntentForPackage(item.providerPkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    ctx.startActivity(launch);
                    return;
                } catch (ActivityNotFoundException ignored) {
                }
            }
        }
        Toast.makeText(ctx, item.providerName.isEmpty()
                ? "Install the streaming app to watch " + item.title
                : item.providerName + " app is not installed on this TV", Toast.LENGTH_SHORT).show();
    }
}
