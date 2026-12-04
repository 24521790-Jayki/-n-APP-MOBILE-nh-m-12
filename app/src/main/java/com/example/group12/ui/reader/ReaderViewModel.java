package com.example.group12.ui.reader;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.model.BookContent;
import com.example.group12.repository.BookRepository;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// ViewModel cung cap du lieu cho ReaderActivity
// Quan ly BookContent (Single Source of Truth) va ReadingProgress
public class ReaderViewModel extends AndroidViewModel {

    private final BookRepository repository;
    private final ExecutorService executor;
    private final ExecutorService ioExecutor;

    private final MutableLiveData<BookContent> bookContentLive = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    // Cache BookContent: Memory + Disk (JSON)
    private final Map<Integer, BookContent> memoryCache = new HashMap<>();
    private final File cacheDir;
    // Tang version nay khi thay doi cach parse -> tu dong bo cache cu (v8: recursive DOM & quote-safe paragraph normalization)
    private static final int CACHE_VERSION = 8;

    public ReaderViewModel(@NonNull Application application) {
        super(application);
        repository = BookRepository.getInstance(application);
        executor = com.example.group12.util.AppExecutors.getInstance().cpu();
        ioExecutor = com.example.group12.util.AppExecutors.getInstance().io();
        cacheDir = new File(application.getCacheDir(), "book_content_cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();

        // Xoa cac file cache phien ban cu de dam bao dinh dang moi duoc cap nhat ngay
        ioExecutor.execute(() -> {
            try {
                File[] files = cacheDir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile() && !f.getName().endsWith("_v" + CACHE_VERSION + ".json")) {
                            f.delete();
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        });
    }

    // Lay BookContent LiveData
    public LiveData<BookContent> getBookContentLive() {
        return bookContentLive;
    }

    // Lay trang thai loading
    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    // Lay thong bao loi
    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    // Lay tien do doc LiveData
    public LiveData<ReadingProgress> getProgressLive(int bookId) {
        return repository.getProgressLive(bookId);
    }

    // Tai BookContent: uu tien Memory Cache -> Disk Cache -> Local EPUB -> Error "Chua tai"
    public void loadBookContent(int bookId) {
        errorMessage.postValue(null);
        isLoading.setValue(true);

        // 1. Check Memory Cache
        if (memoryCache.containsKey(bookId)) {
            bookContentLive.postValue(memoryCache.get(bookId));
            isLoading.postValue(false);
            return;
        }

        // 2. Check Disk Cache (BookContent JSON)
        ioExecutor.execute(() -> {
            File cacheFile = new File(cacheDir, "book_" + bookId + "_v" + CACHE_VERSION + ".json");
            if (cacheFile.exists()) {
                try {
                    String json = new String(Files.readAllBytes(cacheFile.toPath()), StandardCharsets.UTF_8);
                    Type type = new TypeToken<BookContent>() {}.getType();
                    BookContent content = new Gson().fromJson(json, type);
                    if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                        memoryCache.put(bookId, content);
                        bookContentLive.postValue(content);
                        isLoading.postValue(false);
                        return;
                    }
                } catch (Exception e) {
                    Log.w("ReaderViewModel", "Failed to load BookContent from disk cache: " + e.getMessage());
                }
            }

            // 3. Check Local EPUB
            if (repository.isEpubDownloaded(bookId)) {
                parseAndPostContent(bookId);
            } else {
                // Chua co EPUB -> Hien thi "Chua tai xuong" thay vi auto-download
                isLoading.postValue(false);
                errorMessage.postValue("Sách chưa được tải xuống. Vui lòng bấm nút Tải xuống.");
            }
        });
    }

    // Luu BookContent vao Disk Cache (JSON)
    private void cacheBookContentToDisk(int bookId, BookContent content) {
        ioExecutor.execute(() -> {
            try {
                File cacheFile = new File(cacheDir, "book_" + bookId + "_v" + CACHE_VERSION + ".json");
                String json = new Gson().toJson(content);
                Files.write(cacheFile.toPath(), json.getBytes(StandardCharsets.UTF_8));
                memoryCache.put(bookId, content);
            } catch (IOException e) {
                Log.w("ReaderViewModel", "Failed to cache BookContent: " + e.getMessage());
            }
        });
    }

    // Tai hoac download va parse epub (uu tien cache: Memory -> Disk JSON -> Local EPUB -> Download)
    public void loadOrDownloadBook(int bookId) {
        loadOrDownloadBook(bookId, null);
    }

    public void loadOrDownloadBook(int bookId, String remoteEpubPath) {
        errorMessage.postValue(null);
        isLoading.setValue(true);

        // 1. Check Memory Cache
        if (memoryCache.containsKey(bookId)) {
            bookContentLive.postValue(memoryCache.get(bookId));
            isLoading.postValue(false);
            return;
        }

        ioExecutor.execute(() -> {
            // 2. Check Disk Cache (BookContent JSON) -> khong can tai/parse lai
            File cacheFile = new File(cacheDir, "book_" + bookId + "_v" + CACHE_VERSION + ".json");
            if (cacheFile.exists()) {
                try {
                    String json = new String(Files.readAllBytes(cacheFile.toPath()), StandardCharsets.UTF_8);
                    Type type = new TypeToken<BookContent>() {}.getType();
                    BookContent cached = new Gson().fromJson(json, type);
                    if (cached != null && cached.getChapters() != null && !cached.getChapters().isEmpty()
                            && !hasEmptyApiStubChapters(cached)) {
                        memoryCache.put(bookId, cached);
                        bookContentLive.postValue(cached);
                        isLoading.postValue(false);
                        return;
                    }
                } catch (Exception e) {
                    Log.w("ReaderViewModel", "Failed to load disk cache: " + e.getMessage());
                }
            }

            // 3. Local EPUB da tai san
            if (repository.isEpubDownloaded(bookId)) {
                parseAndPostContent(bookId);
            } else {
                // 4. Chua co -> tai EPUB ve (sau do se cache JSON + luu file local)
                repository.downloadEpub(bookId, remoteEpubPath, new BookRepository.DownloadCallback() {
                    @Override
                    public void onSuccess(File file) {
                        parseAndPostContent(bookId);
                        saveEpubToLocal(bookId, file);
                    }

                    @Override
                    public void onError(String message) {
                        errorMessage.postValue(message);
                        isLoading.postValue(false);
                    }
                });
            }
        });
    }

    private boolean hasEmptyApiStubChapters(BookContent content) {
        if (content == null || content.getChapters() == null) return true;
        for (com.example.group12.model.Chapter ch : content.getChapters()) {
            if (ch == null || ch.getParagraphs() == null || ch.getParagraphs().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // Luu BookContent vao cache (Memory + Disk JSON chi khi day du tat ca chuong)
    public void cacheBookContent(int bookId, BookContent content) {
        if (content == null) return;
        memoryCache.put(bookId, content);
        if (!hasEmptyApiStubChapters(content)) {
            cacheBookContentToDisk(bookId, content);
        }
    }

    // Download EPUB khi user bam nut "Tai xuong"
    public void downloadBook(int bookId) {
        errorMessage.postValue(null);
        isLoading.setValue(true);
        repository.downloadEpub(bookId, new BookRepository.DownloadCallback() {
            @Override
            public void onSuccess(File file) {
                parseAndPostContent(bookId);
                saveEpubToLocal(bookId, file);
            }

            @Override
            public void onError(String message) {
                errorMessage.postValue(message);
                isLoading.postValue(false);
            }
        });
    }

    // Luu file EPUB vao bo nho cuc bo (background thread)
    private void saveEpubToLocal(int bookId, File downloadedFile) {
        ioExecutor.execute(() -> {
            try {
                File localFile = repository.getEpubFile(bookId);
                if (!localFile.exists() || localFile.length() != downloadedFile.length()) {
                    java.nio.file.Files.copy(
                            downloadedFile.toPath(),
                            localFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING
                    );
                }
            } catch (Exception e) {
                Log.w("ReaderViewModel", "Failed to save EPUB locally: " + e.getMessage());
            }
        });
    }

    // Parse epub file va post ket qua
    private void parseAndPostContent(int bookId) {
        try {
            BookContent content = repository.parseEpub(bookId);
            if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                // Cache to memory & disk
                memoryCache.put(bookId, content);
                cacheBookContentToDisk(bookId, content);
                bookContentLive.postValue(content);
            } else {
                errorMessage.postValue("Khong the phan tich noi dung file epub");
            }
        } catch (Exception e) {
            errorMessage.postValue("Loi phan tich file: " + e.getMessage());
        } finally {
            isLoading.postValue(false);
        }
    }

    // Luu tien do doc
    // Luu phien doc (thoi gian mo app) vao Room de thong ke Streak
    public void saveReadingSession(int bookId, int chapters, int paras, long durationMs) {
        repository.saveReadingSession(bookId, chapters, paras, durationMs);
    }

    public void saveProgress(int bookId, int chapterIdx, int paraIdx,
                             int sentIdx, float ttsSpeed) {
        float savedPitch = com.example.group12.util.TtsEngineHelper.getSavedPitch(getApplication());
        saveProgress(bookId, chapterIdx, paraIdx, sentIdx, ttsSpeed, savedPitch);
    }

    public void saveProgress(int bookId, int chapterIdx, int paraIdx,
                             int sentIdx, float ttsSpeed, float ttsPitch) {
        ReadingProgress progress = new ReadingProgress();
        progress.setBookId(bookId);
        progress.setChapterIndex(chapterIdx);
        progress.setParagraphIndex(paraIdx);
        progress.setSentenceIndex(sentIdx);
        progress.setTtsSpeed(ttsSpeed);
        progress.setTtsPitch(ttsPitch);
        repository.saveProgress(progress);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        // Shared AppExecutors pools stay alive across screens; do not shut them down here.
    }
}
