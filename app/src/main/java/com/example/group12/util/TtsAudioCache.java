package com.example.group12.util;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TtsAudioCache {
    private static final String TAG = "TtsAudioCache";
    private static final long MAX_CACHE_SIZE = 500 * 1024 * 1024; // 500MB
    private static final long MAX_FILE_AGE = 30 * 24 * 60 * 60 * 1000L; // 30 days

    private final File cacheDir;
    private final Map<String, File> memoryIndex = new HashMap<>();
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private static volatile TtsAudioCache INSTANCE;

    public static TtsAudioCache getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (TtsAudioCache.class) {
                if (INSTANCE == null) {
                    INSTANCE = new TtsAudioCache(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    private TtsAudioCache(Context context) {
        cacheDir = new File(context.getCacheDir(), "tts_audio_cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        buildMemoryIndex();
    }

    // Build memory index from disk
    private void buildMemoryIndex() {
        ioExecutor.execute(() -> {
            File[] files = cacheDir.listFiles();
            if (files != null) {
                for (File file : files) {
                    String key = file.getName().replace(".mp3", "");
                    memoryIndex.put(key, file);
                }
            }
        });
    }

    // Key format: bookId_chapterIdx_paraIdx_sentIdx_voiceHash
    private String generateKey(int bookId, int chapterIdx, int paraIdx, int sentIdx, String voiceId) {
        int voiceHash = voiceId != null ? voiceId.hashCode() : 0;
        return String.format(Locale.US, "%d_%d_%d_%d_%d", bookId, chapterIdx, paraIdx, sentIdx, voiceHash);
    }

    // Get cached audio file (return null if not cached)
    public File getAudioFile(int bookId, int chapterIdx, int paraIdx, int sentIdx, String voiceId) {
        String key = generateKey(bookId, chapterIdx, paraIdx, sentIdx, voiceId);

        // Check memory index first
        File cached = memoryIndex.get(key);
        if (cached != null && cached.exists()) {
            return cached;
        }

        // Check disk
        ioExecutor.execute(() -> {
            File file = new File(cacheDir, key + ".mp3");
            if (file.exists()) {
                memoryIndex.put(key, file);
            }
        });
        return memoryIndex.get(key);
    }

    // Save generated audio to cache
    public void putAudioFile(int bookId, int chapterIdx, int paraIdx, int sentIdx, String voiceId, File audioFile) {
        String key = generateKey(bookId, chapterIdx, paraIdx, sentIdx, voiceId);
        File destFile = new File(cacheDir, key + ".mp3");

        ioExecutor.execute(() -> {
            try {
                Files.copy(audioFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                memoryIndex.put(key, destFile);
                cleanupOldCache();
            } catch (IOException e) {
                Log.w(TAG, "Failed to cache audio: " + e.getMessage());
            }
        });
    }

    // Cleanup old/large cache
    private void cleanupOldCache() {
        long totalSize = 0;
        File[] files = cacheDir.listFiles();
        if (files == null) return;

        // Sort by last modified (oldest first)
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));

        for (File file : files) {
            totalSize += file.length();
            if (totalSize > MAX_CACHE_SIZE || 
                (System.currentTimeMillis() - file.lastModified()) > MAX_FILE_AGE) {
                file.delete();
                totalSize -= file.length();
            } else {
                break;
            }
        }
    }

    public void clearCache() {
        File[] files = cacheDir.listFiles();
        if (files != null) {
            for (File file : files) file.delete();
        }
        memoryIndex.clear();
    }
}