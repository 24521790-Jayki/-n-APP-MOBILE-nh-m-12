package com.example.group12.ui.reader;

import android.content.Context;
import android.util.Log;
import android.util.LruCache;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.util.AppExecutors;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared Memory + Disk JSON cache for parsed BookContent so BookLoadingActivity can prepare
 * book content beforehand and ReaderActivity can open instantaneously without waiting again.
 */
public final class ReaderContentCache {

    private static final String TAG = "ReaderContentCache";
    public static final int CACHE_VERSION = 10;
    private static final Gson GSON = new Gson();
    private static volatile ReaderContentCache INSTANCE;

    private final File cacheDir;
    private final LruCache<Integer, BookContent> memoryCache = new LruCache<>(4);
    private final ExecutorService diskWriteExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "reader-cache-writer");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.setDaemon(true);
        return t;
    });
    private final Object diskIoLock = new Object();

    public static ReaderContentCache getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (ReaderContentCache.class) {
                if (INSTANCE == null) {
                    INSTANCE = new ReaderContentCache(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    private ReaderContentCache(Context appContext) {
        this.cacheDir = new File(appContext.getCacheDir(), "book_content_cache");
        if (!cacheDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();
        }
        AppExecutors.getInstance().io().execute(this::cleanupOldCacheVersions);
    }

    private void cleanupOldCacheVersions() {
        try {
            File[] files = cacheDir.listFiles();
            if (files != null) {
                String suffix = "_v" + CACHE_VERSION + ".json";
                for (File f : files) {
                    if (f.isFile() && !f.getName().endsWith(suffix)) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public BookContent getFromMemory(int bookId) {
        synchronized (memoryCache) {
            return memoryCache.get(bookId);
        }
    }

    public void putInMemory(int bookId, BookContent content) {
        if (content == null) return;
        synchronized (memoryCache) {
            memoryCache.put(bookId, content);
        }
    }

    public boolean hasDiskCache(int bookId) {
        File cacheFile = getCacheFile(bookId);
        return cacheFile.exists() && cacheFile.length() > 0;
    }

    public BookContent getFromDisk(int bookId) {
        File cacheFile = getCacheFile(bookId);
        if (!cacheFile.exists() || cacheFile.length() == 0) return null;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(cacheFile), StandardCharsets.UTF_8), 32768)) {
            BookContent cached = GSON.fromJson(reader, BookContent.class);
            if (cached != null
                    && cached.getChapters() != null
                    && !cached.getChapters().isEmpty()
                    && !hasEmptyApiStubChapters(cached)) {
                putInMemory(bookId, cached);
                return cached;
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to load disk cache for book " + bookId + ": " + e.getMessage());
        }
        return null;
    }

    public void saveToDiskAsync(int bookId, BookContent content) {
        if (content == null || hasEmptyApiStubChapters(content)) return;
        putInMemory(bookId, content);
        if (hasDiskCache(bookId)) return;
        diskWriteExecutor.execute(() -> {
            if (!hasDiskCache(bookId)) {
                saveToDiskSync(bookId, content);
            }
        });
    }

    public void saveToDiskSync(int bookId, BookContent content) {
        if (content == null || hasEmptyApiStubChapters(content)) return;
        putInMemory(bookId, content);
        synchronized (diskIoLock) {
            File tmpFile = null;
            try {
                if (!cacheDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheDir.mkdirs();
                }
                File cacheFile = getCacheFile(bookId);
                tmpFile = new File(cacheDir, ".tmp_" + cacheFile.getName());
                try (BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(new FileOutputStream(tmpFile), StandardCharsets.UTF_8), 32768)) {
                    GSON.toJson(content, writer);
                }
                if (cacheFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheFile.delete();
                }
                if (!tmpFile.renameTo(cacheFile)) {
                    Log.w(TAG, "Failed to rename cache temp file for book " + bookId);
                    //noinspection ResultOfMethodCallIgnored
                    tmpFile.delete();
                }
            } catch (IOException e) {
                if (tmpFile != null && tmpFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpFile.delete();
                }
                Log.w(TAG, "Failed to cache BookContent: " + e.getMessage());
            }
        }
    }

    public void invalidate(int bookId) {
        synchronized (memoryCache) {
            memoryCache.remove(bookId);
        }
        synchronized (diskIoLock) {
            try {
                File cacheFile = getCacheFile(bookId);
                if (cacheFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheFile.delete();
                }
            } catch (Exception ignored) {
            }
        }
    }

    public static boolean hasEmptyApiStubChapters(BookContent content) {
        if (content == null || content.getChapters() == null) return true;
        for (Chapter ch : content.getChapters()) {
            if (ch == null || ch.getParagraphs() == null || ch.getParagraphs().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private File getCacheFile(int bookId) {
        return new File(cacheDir, "book_" + bookId + "_v" + CACHE_VERSION + ".json");
    }
}
