package com.example.group12.util;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

/**
 * Pure-JVM helpers for validating EPUB files and admin upload state
 * before calling the backend /books and /books/{id}/epub endpoints.
 */
public final class EpubUploadValidator {

    /**
     * Matches backend/nginx body size ceiling (900 KiB).
     */
    public static final long MAX_EPUB_SIZE_BYTES = 900L * 1024L;
    private static final Gson GSON = new Gson();

    private EpubUploadValidator() {
    }

    public static boolean isAdminRole(String role) {
        return role != null && "admin".equalsIgnoreCase(role.trim());
    }

    public static boolean isValidEpubFilename(String filename) {
        if (filename == null) {
            return false;
        }
        String trimmed = filename.trim();
        return trimmed.length() > 5 && trimmed.toLowerCase(Locale.ROOT).endsWith(".epub");
    }

    public static boolean isValidEpubSize(long sizeBytes) {
        return sizeBytes > 0L && sizeBytes <= MAX_EPUB_SIZE_BYTES;
    }

    public static boolean isZipMagicHeader(byte[] header, int len) {
        return header != null
                && len >= 4
                && header[0] == 0x50
                && header[1] == 0x4B;
    }

    public static String stripEpubExtension(String filename) {
        if (filename == null) {
            return "";
        }
        String trimmed = filename.trim();
        int dot = trimmed.lastIndexOf('.');
        return dot > 0 ? trimmed.substring(0, dot).trim() : trimmed;
    }

    public static String sanitizeFilename(String filename) {
        if (filename == null || filename.trim().isEmpty()) {
            return "book.epub";
        }
        String clean = filename.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (clean.toLowerCase(Locale.ROOT).endsWith(".epub")) {
            clean = clean.substring(0, clean.length() - 5) + ".epub";
        } else {
            clean = clean + ".epub";
        }
        return clean;
    }

    public static String formatSizeKb(long bytes) {
        if (bytes <= 0L) {
            return "0 KB";
        }
        long kb = Math.max(1L, Math.round(bytes / 1024.0));
        return kb + " KB";
    }

    public static String extractServerErrorMessage(String rawBody) {
        if (rawBody == null || rawBody.trim().isEmpty()) {
            return null;
        }
        try {
            JsonObject obj = GSON.fromJson(rawBody.trim(), JsonObject.class);
            if (obj != null && obj.has("message")) {
                JsonElement msgEl = obj.get("message");
                if (msgEl != null && !msgEl.isJsonNull() && msgEl.isJsonPrimitive()) {
                    String msg = msgEl.getAsString().trim();
                    if (!msg.isEmpty()) {
                        return msg;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
