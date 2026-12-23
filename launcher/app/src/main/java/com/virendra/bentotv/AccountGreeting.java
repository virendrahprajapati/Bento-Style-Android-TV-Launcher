package com.virendra.bentotv;

import android.Manifest;
import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import java.util.Locale;

/**
 * Resolves the greeting name from explicit config first, then a visible logged-in account
 * or an account chosen in Launcher settings, returning "" when none is available.
 */
final class AccountGreeting {
    static final String KEY_ACCOUNT_NAME = "greeting_account_name";

    private AccountGreeting() {}

    static String resolve(Context ctx, String configuredName) {
        if (configuredName != null && !configuredName.trim().isEmpty()) {
            return configuredName.trim();
        }
        String visible = fromVisibleAccounts(ctx);
        if (!visible.isEmpty()) return visible;

        SharedPreferences prefs = ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_ACCOUNT_NAME, "");
        return formatAccountName(saved);
    }

    static void savePickedAccount(Context ctx, String accountName) {
        SharedPreferences.Editor ed = ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).edit();
        if (accountName == null || accountName.trim().isEmpty()) ed.remove(KEY_ACCOUNT_NAME);
        else ed.putString(KEY_ACCOUNT_NAME, accountName.trim());
        ed.apply();
    }

    private static String fromVisibleAccounts(Context ctx) {
        if (ctx.checkSelfPermission(Manifest.permission.GET_ACCOUNTS) != PackageManager.PERMISSION_GRANTED) {
            return "";
        }
        try {
            AccountManager am = AccountManager.get(ctx);
            if (am == null) return "";
            String picked = firstNameFromAccounts(am.getAccountsByType("com.google"));
            if (!picked.isEmpty()) return picked;
            return firstNameFromAccounts(am.getAccounts());
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String firstNameFromAccounts(Account[] accounts) {
        if (accounts == null) return "";
        for (Account a : accounts) {
            if (a == null) continue;
            String formatted = formatAccountName(a.name);
            if (!formatted.isEmpty()) return formatted;
        }
        return "";
    }

    /** Extracts a friendly first name from an account name or email without exposing the full address. */
    static String formatAccountName(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        int at = s.indexOf('@');
        if (at > 0) s = s.substring(0, at);
        String[] parts = s.split("[._\\-\\s]+");
        for (String p : parts) {
            String lettersOnly = p.replaceAll("[^\\p{L}]", "");
            if (lettersOnly.length() >= 2) {
                return lettersOnly.substring(0, 1).toUpperCase(Locale.getDefault())
                        + lettersOnly.substring(1).toLowerCase(Locale.getDefault());
            }
        }
        return s.length() <= 24 ? s : s.substring(0, 24);
    }
}
