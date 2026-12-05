package com.example.group12.util;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Kiểm tra tính hợp lệ của tệp âm thanh trước khi nhập vào Thư viện Sách nói.
 */
public final class AudioImportValidator {

    public static final long MIN_AUDIOBOOK_DURATION_MS = 5L * 60_000L;

    public static final String[] PICKER_MIME_TYPES = {
            "audio/*",
            "application/ogg",
            "audio/mpeg",
            "audio/mp4",
            "audio/x-m4a",
            "audio/aac",
            "audio/wav",
            "audio/flac"
    };

    private static final Set<String> SUPPORTED_EXTENSIONS = new HashSet<>(Arrays.asList(
            "mp3", "m4a", "m4b", "aac", "ogg", "opus", "wav", "flac", "3gp", "amr", "wma"
    ));

    private AudioImportValidator() {
    }

    public static boolean isSupportedAudioCandidate(String mimeType, String filename) {
        String normalizedMime = mimeType != null ? mimeType.trim().toLowerCase(Locale.ROOT) : "";
        boolean mimeSupported = normalizedMime.startsWith("audio/")
                || "application/ogg".equals(normalizedMime);

        String ext = extractExtension(filename);
        boolean extSupported = SUPPORTED_EXTENSIONS.contains(ext);

        if (!normalizedMime.isEmpty() && !"application/octet-stream".equals(normalizedMime)) {
            return mimeSupported || extSupported;
        }
        return extSupported;
    }

    public static boolean isValidAudioMetadata(String hasAudioFlag, long durationMs) {
        if (durationMs <= 0L) {
            return false;
        }
        return hasAudioFlag == null || !"no".equalsIgnoreCase(hasAudioFlag.trim());
    }

    public static boolean isShortAudioTrack(long durationMs) {
        return durationMs > 0L && durationMs < MIN_AUDIOBOOK_DURATION_MS;
    }

    public static String extractExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        if (dot >= 0 && dot < filename.length() - 1) {
            return filename.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
        }
        return "";
    }

    public static String stripExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    public static String formatShortTime(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs);
        }
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }
}
