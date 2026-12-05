package com.example.group12.util;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/**
 * Theo doi danh sach BookID do nguoi dung hien tai da tai len server qua UploadBookActivity.
 */
public final class UploadedBooksTracker {

    private static final String PREF_NAME = "uploaded_books_tracker";

    private UploadedBooksTracker() {
    }

    private static String keyForUser(int userId) {
        return "uploaded_ids_user_" + userId;
    }

    public static Set<Integer> getUploadedBookIds(Context context, int userId) {
        Set<Integer> ids = new HashSet<>();
        if (context == null) {
            return ids;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> raw = prefs.getStringSet(keyForUser(userId), null);
        if (raw == null) {
            return ids;
        }
        for (String s : raw) {
            try {
                int id = Integer.parseInt(s);
                if (id > 0) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    public static void markBookUploaded(Context context, int userId, int bookId) {
        if (context == null || bookId <= 0) {
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> next = new HashSet<>();
        Set<String> current = prefs.getStringSet(keyForUser(userId), null);
        if (current != null) {
            next.addAll(current);
        }
        next.add(String.valueOf(bookId));
        prefs.edit().putStringSet(keyForUser(userId), next).apply();
    }

    public static void unmarkBookUploaded(Context context, int userId, int bookId) {
        if (context == null || bookId <= 0) {
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> current = prefs.getStringSet(keyForUser(userId), null);
        if (current == null || current.isEmpty()) {
            return;
        }
        Set<String> next = new HashSet<>(current);
        if (next.remove(String.valueOf(bookId))) {
            prefs.edit().putStringSet(keyForUser(userId), next).apply();
        }
    }
}
