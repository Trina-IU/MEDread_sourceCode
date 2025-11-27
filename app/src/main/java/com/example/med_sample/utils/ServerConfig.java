package com.example.med_sample.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

/**
 * * Manages the base server URL persisted in SharedPreferences.
 * * Provides validated getters and setters with a sane default.
 */
public final class ServerConfig {
    private static final String PREFS_NAME = "server_prefs";
    private static final String KEY_BASE_URL = "base_url";

    // Default fallback URL when none is set by the admin
    private static final String DEFAULT_BASE_URL = "https://unprosaic-autarkically-madisyn.ngrok-free.dev";

    private ServerConfig() {}

    public static void saveBaseUrl(Context context, String baseUrl) {
        if (context == null) return;
        String sanitized = sanitizeBaseUrl(baseUrl);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_BASE_URL, sanitized).apply();
    }

    public static String getBaseUrl(Context context) {
        if (context == null) return DEFAULT_BASE_URL;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String stored = prefs.getString(KEY_BASE_URL, null);
        if (TextUtils.isEmpty(stored)) {
            return DEFAULT_BASE_URL;
        }
        return sanitizeBaseUrl(stored);
    }

    public static void clearBaseUrl(Context context) {
        if (context == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_BASE_URL).apply();
    }

    // * Ensures the URL has a scheme and no trailing slash
    private static String sanitizeBaseUrl(String baseUrl) {
        if (TextUtils.isEmpty(baseUrl)) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = baseUrl.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            // Default to http for local development servers
            trimmed = "http://" + trimmed;
        }
        // Validate URI structure
        try {
            Uri uri = Uri.parse(trimmed);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return DEFAULT_BASE_URL;
            }
        } catch (Exception ignored) {
            return DEFAULT_BASE_URL;
        }
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}



