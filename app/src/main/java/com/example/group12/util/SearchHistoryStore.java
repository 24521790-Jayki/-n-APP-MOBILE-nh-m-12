package com.example.group12.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.group12.api.SessionManager;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SearchHistoryStore {

    private static final String PREF_NAME = "search_history_prefs";
    private static final String KEY_PREFIX = "history_";
    public static final int MAX_HISTORY_ITEMS = 10;

    private static final Gson GSON = new Gson();
    private static final Type LIST_TYPE = new TypeToken<List<String>>() {}.getType();

    private SearchHistoryStore() {}

    public static List<String> getHistory(Context context) {
        if (context == null) return new ArrayList<>();
        String raw = prefs(context).getString(buildKey(context), "");
        return deserialize(raw);
    }

    public static void addQuery(Context context, String query) {
        if (context == null) return;
        String clean = normalizeQuery(query);
        if (clean.isEmpty()) return;
        List<String> updated = mergeQuery(getHistory(context), clean, MAX_HISTORY_ITEMS);
        prefs(context).edit().putString(buildKey(context), serialize(updated)).apply();
    }

    public static void removeQuery(Context context, String query) {
        if (context == null || query == null) return;
        String target = normalizeQuery(query);
        if (target.isEmpty()) return;
        List<String> current = getHistory(context);
        List<String> updated = new ArrayList<>(current.size());
        for (String item : current) {
            if (!item.equalsIgnoreCase(target)) {
                updated.add(item);
            }
        }
        prefs(context).edit().putString(buildKey(context), serialize(updated)).apply();
    }

    public static void clearHistory(Context context) {
        if (context == null) return;
        prefs(context).edit().remove(buildKey(context)).apply();
    }

    public static List<String> mergeQuery(List<String> existing, String newQuery, int maxItems) {
        List<String> result = new ArrayList<>();
        String clean = normalizeQuery(newQuery);
        if (!clean.isEmpty() && maxItems > 0) {
            result.add(clean);
        }
        if (existing != null && maxItems > 0) {
            String cleanLower = clean.toLowerCase(Locale.ROOT);
            for (String item : existing) {
                if (result.size() >= maxItems) break;
                String trimmed = normalizeQuery(item);
                if (trimmed.isEmpty()) continue;
                if (!clean.isEmpty() && trimmed.toLowerCase(Locale.ROOT).equals(cleanLower)) {
                    continue;
                }
                boolean duplicate = false;
                for (String already : result) {
                    if (already.equalsIgnoreCase(trimmed)) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    public static String serialize(List<String> items) {
        List<String> sanitized = new ArrayList<>();
        if (items != null) {
            for (String item : items) {
                String clean = normalizeQuery(item);
                if (!clean.isEmpty()) {
                    sanitized.add(clean);
                }
            }
        }
        return GSON.toJson(sanitized);
    }

    public static List<String> deserialize(String raw) {
        List<String> items = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return items;
        }
        try {
            List<String> parsed = GSON.fromJson(raw, LIST_TYPE);
            if (parsed != null) {
                for (String item : parsed) {
                    String clean = normalizeQuery(item);
                    if (!clean.isEmpty()) {
                        items.add(clean);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    private static String normalizeQuery(String query) {
        if (query == null) return "";
        return query.trim().replaceAll("\\s+", " ");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    private static String buildKey(Context context) {
        int userId = new SessionManager(context.getApplicationContext()).getUserId();
        return KEY_PREFIX + (userId > 0 ? userId : "guest");
    }
}
