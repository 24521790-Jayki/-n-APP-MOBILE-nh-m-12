package com.example.group12.ui.reader;

import android.content.Context;
import android.util.Log;
import android.util.LruCache;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.util.AppExecutors;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Shared Memory + Disk JSON cache for parsed BookContent so BookLoadingActivity can prepare
 * book content beforehand and ReaderActivity can open instantaneously without waiting again.
 */
public final class ReaderContentCache {

    private static final String TAG = "ReaderContentCache";
    public static final int CACHE_VERSION = 9;
    private static volatile ReaderContentCache INSTANCE;

    private final File cacheDir;
    private final LruCache<Integer, BookContent> memoryCache = new LruCache<>(4);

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

    public BookContent getFromDisk(int bookId) {
        File cacheFile = getCacheFile(bookId);
        if (!cacheFile.exists()) return null;
        try {
            String json = new String(Files.readAllBytes(cacheFile.toPath()), StandardCharsets.UTF_8);
            Type type = new TypeToken<BookContent>() {}.getType();
            BookContent cached = new Gson().fromJson(json, type);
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
        AppExecutors.getInstance().io().execute(() -> saveToDiskSync(bookId, content));
    }

    public void saveToDiskSync(int bookId, BookContent content) {
        if (content == null || hasEmptyApiStubChapters(content)) return;
        putInMemory(bookId, content);
        try {
            if (!cacheDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                cacheDir.mkdirs();
            }
            File cacheFile = getCacheFile(bookId);
            String json = new Gson().toJson(content);
            Files.write(cacheFile.toPath(), json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "Failed to cache BookContent: " + e.getMessage());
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
