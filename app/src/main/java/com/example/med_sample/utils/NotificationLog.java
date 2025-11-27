package com.example.med_sample.utils;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class NotificationLog {
    private static final String PREFS_NAME = "notification_log_prefs";
    private static final String KEY_LOG = "notification_log";

    public static void logNotification(Context context, String title, String text, long timestamp) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String logJson = prefs.getString(KEY_LOG, "[]");
        try {
            JSONArray logArray = new JSONArray(logJson);
            JSONObject entry = new JSONObject();
            entry.put("title", title);
            entry.put("text", text);
            entry.put("timestamp", timestamp);
            logArray.put(entry);
            prefs.edit().putString(KEY_LOG, logArray.toString()).apply();
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    public static List<NotificationEntry> getNotifications(Context context) {
        List<NotificationEntry> list = new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String logJson = prefs.getString(KEY_LOG, "[]");
        try {
            JSONArray logArray = new JSONArray(logJson);
            for (int i = 0; i < logArray.length(); i++) {
                JSONObject entry = logArray.getJSONObject(i);
                String title = entry.optString("title");
                String text = entry.optString("text");
                long timestamp = entry.optLong("timestamp");
                list.add(new NotificationEntry(title, text, timestamp));
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }        return list;
    }

    public static void clearAllNotifications(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_LOG, "[]").apply();
    }

    public static class NotificationEntry {
        public final String title;
        public final String text;
        public final long timestamp;
        public NotificationEntry(String title, String text, long timestamp) {
            this.title = title;
            this.text = text;
            this.timestamp = timestamp;
        }
    }
}