package com.example.group12.ui.reader;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.group12.R;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.model.BookContent;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.LanguageManager;

import java.io.File;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;

// ViewModel cung cap du lieu cho ReaderActivity
// Quan ly BookContent (Single Source of Truth) va ReadingProgress
public class ReaderViewModel extends AndroidViewModel {

    private final BookRepository repository;
    private final ReaderContentCache contentCache;
    private final ExecutorService ioExecutor;

    private final MutableLiveData<BookContent> bookContentLive = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    public ReaderViewModel(@NonNull Application application) {
        super(application);
        repository = BookRepository.getInstance(application);
        contentCache = ReaderContentCache.getInstance(application);
        ioExecutor = com.example.group12.util.AppExecutors.getInstance().io();
    }

    public LiveData<BookContent> getBookContentLive() {
        return bookContentLive;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<ReadingProgress> getProgressLive(int bookId) {
        return repository.getProgressLive(bookId);
    }

    // Tai BookContent: uu tien Memory Cache -> Disk Cache -> Local EPUB -> Error "Chua tai"
    public void loadBookContent(int bookId) {
        errorMessage.postValue(null);

        BookContent memCached = contentCache.getFromMemory(bookId);
        if (memCached != null && memCached.getChapters() != null && !memCached.getChapters().isEmpty()) {
            bookContentLive.setValue(memCached);
            isLoading.setValue(false);
            return;
        }

        isLoading.setValue(true);

        ioExecutor.execute(() -> {
            BookContent diskCached = contentCache.getFromDisk(bookId);
            if (diskCached != null) {
                bookContentLive.postValue(diskCached);
                isLoading.postValue(false);
                return;
            }

            if (repository.isEpubDownloaded(bookId)) {
                parseAndPostContent(bookId);
            } else {
                isLoading.postValue(false);
                errorMessage.postValue(LanguageManager.getLocalizedContext(getApplication())
                        .getString(R.string.reader_err_not_downloaded));
            }
        });
    }

    // Tai hoac download va parse epub (uu tien cache: Memory -> Disk JSON -> Local EPUB -> Download)
    public void loadOrDownloadBook(int bookId) {
        loadOrDownloadBook(bookId, null);
    }

    public void loadOrDownloadBook(int bookId, String remoteEpubPath) {
        errorMessage.postValue(null);

        BookContent memCached = contentCache.getFromMemory(bookId);
        if (memCached != null && memCached.getChapters() != null && !memCached.getChapters().isEmpty()) {
            bookContentLive.setValue(memCached);
            isLoading.setValue(false);
            return;
        }

        isLoading.setValue(true);

        ioExecutor.execute(() -> {
            BookContent diskCached = contentCache.getFromDisk(bookId);
            if (diskCached != null) {
                bookContentLive.postValue(diskCached);
                isLoading.postValue(false);
                return;
            }

            if (repository.isEpubDownloaded(bookId)) {
                parseAndPostContent(bookId);
            } else {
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

    public void cacheBookContent(int bookId, BookContent content) {
        if (content == null) return;
        contentCache.putInMemory(bookId, content);
        if (!ReaderContentCache.hasEmptyApiStubChapters(content)) {
            contentCache.saveToDiskAsync(bookId, content);
        }
    }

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

    private void parseAndPostContent(int bookId) {
        try {
            BookContent content = repository.parseEpub(bookId);
            if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                contentCache.saveToDiskAsync(bookId, content);
                bookContentLive.postValue(content);
            } else {
                errorMessage.postValue(LanguageManager.getLocalizedContext(getApplication())
                        .getString(R.string.reader_err_parse_failed));
            }
        } catch (Exception e) {
            errorMessage.postValue(LanguageManager.getLocalizedContext(getApplication())
                    .getString(R.string.reader_err_parse_exception, String.valueOf(e.getMessage())));
        } finally {
            isLoading.postValue(false);
        }
    }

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
    }
}
