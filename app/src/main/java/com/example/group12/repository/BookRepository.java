package com.example.group12.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;

import com.example.group12.api.ApiService;
import com.example.group12.api.SessionManager;
import com.example.group12.api.ReadingHistoryRequest;
import com.example.group12.model.Chapter;
import com.example.group12.model.ReadingHistory;
import com.example.group12.model.ReadingHistoryResponse;

import androidx.lifecycle.LiveData;

import com.example.group12.R;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.BookDao;
import com.example.group12.db.dao.ReadingProgressDao;
import com.example.group12.db.dao.ReadingSessionDao;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.model.BookContent;
import com.example.group12.parser.EpubContentParser;
import com.example.group12.parser.EpubMetadata;
import com.example.group12.ui.reader.ReaderContentCache;
import com.example.group12.util.BookCoverHelper;
import com.example.group12.util.LanguageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;

// Repository trung gian giua UI va du lieu (Room + Retrofit + File)
// Cung cap cac phuong thuc doc/ghi tien do, tai va parse epub
public class BookRepository {

    private static final String TAG = "BookRepository";
    private static volatile BookRepository INSTANCE;

    private final ReadingProgressDao progressDao;
    private final ReadingSessionDao sessionDao;
    private final BookDao bookDao;
    private final Context context;
    private final ExecutorService executor;
    private final ExecutorService prewarmExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "epub-prewarm");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.setDaemon(true);
        return t;
    });
    private final ExecutorService historySyncExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "reading-history-sync");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.setDaemon(true);
        return t;
    });
    private final BooksApi booksApi;
    private final LocalBookStorageManager localBookStorageManager;
    private final Map<Integer, List<DownloadCallback>> inFlightDownloads = new HashMap<>();
    private final ConcurrentHashMap<Integer, Object> bookParseLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Object> bookProgressLocks = new ConcurrentHashMap<>();
    private final Map<Integer, PendingHistorySync> pendingHistorySyncs = new HashMap<>();
    private final Set<Integer> scheduledHistorySyncBooks = new HashSet<>();
    private final ConcurrentHashMap<String, Integer> historyIdCache = new ConcurrentHashMap<>();

    private static final class PendingHistorySync {
        final ReadingProgress progress;
        final int userId;
        final String token;

        PendingHistorySync(ReadingProgress progress, int userId, String token) {
            this.progress = progress;
            this.userId = userId;
            this.token = token;
        }
    }

    public interface DownloadCallback {
        void onSuccess(File file);
        void onError(String message);
    }

    public interface ImportCallback {
        void onResult(LocalBookStorageManager.ImportResult result);
    }

    public static BookRepository getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (BookRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new BookRepository(context);
                }
            }
        }
        return INSTANCE;
    }

    public BookRepository(Context context) {
        this.context = context.getApplicationContext();
        ApiClient.init(this.context);
        AppDatabase db = AppDatabase.getInstance(this.context);
        this.progressDao = db.readingProgressDao();
        this.sessionDao = db.readingSessionDao();
        this.bookDao = db.bookDao();
        this.executor = com.example.group12.util.AppExecutors.getInstance().io();
        this.booksApi = ApiClient.getClient().create(BooksApi.class);
        this.localBookStorageManager = new LocalBookStorageManager(this.context);
    }

    // === Tien do doc ===

    public LiveData<ReadingProgress> getProgressLive(int bookId) {
        return progressDao.getProgressLive(bookId);
    }


    private Object getBookProgressLock(int bookId) {
        return bookProgressLocks.computeIfAbsent(bookId, id -> new Object());
    }

    private static ReadingProgress copyProgress(ReadingProgress src) {
        ReadingProgress copy = new ReadingProgress();
        copy.setBookId(src.getBookId());
        copy.setChapterIndex(src.getChapterIndex());
        copy.setParagraphIndex(src.getParagraphIndex());
        copy.setSentenceIndex(src.getSentenceIndex());
        copy.setTtsSpeed(src.getTtsSpeed());
        copy.setTtsPitch(src.getTtsPitch());
        copy.setScrollOffset(src.getScrollOffset());
        copy.setUpdatedAt(src.getUpdatedAt());
        return copy;
    }

    public void saveProgress(ReadingProgress progress) {
        if (progress == null) {
            return;
        }
        progress.setUpdatedAt(System.currentTimeMillis());
        final ReadingProgress snapshot = copyProgress(progress);

        SessionManager sessionManager = new SessionManager(context);
        final int userId = sessionManager.getUserId();
        final String token = sessionManager.getToken();

        executor.execute(() -> {
            synchronized (getBookProgressLock(snapshot.getBookId())) {
                progressDao.upsert(snapshot);
            }
        });

        enqueueHistorySync(snapshot, userId, token);
    }

    private void enqueueHistorySync(ReadingProgress progress, int userId, String token) {
        int bookId = progress.getBookId();
        if (bookId <= 0 || userId <= 0 || token == null || token.trim().isEmpty()) {
            return;
        }
        boolean shouldSchedule = false;
        synchronized (pendingHistorySyncs) {
            pendingHistorySyncs.put(bookId, new PendingHistorySync(progress, userId, token));
            if (scheduledHistorySyncBooks.add(bookId)) {
                shouldSchedule = true;
            }
        }
        if (shouldSchedule) {
            historySyncExecutor.execute(() -> drainHistorySync(bookId));
        }
    }

    private void drainHistorySync(int bookId) {
        while (true) {
            PendingHistorySync next;
            synchronized (pendingHistorySyncs) {
                next = pendingHistorySyncs.remove(bookId);
                if (next == null) {
                    scheduledHistorySyncBooks.remove(bookId);
                    return;
                }
            }
            syncProgressToServer(next.progress, next.userId, next.token);
        }
    }

    private ReadingHistoryRequest buildReadingHistoryRequest(ReadingProgress progress) {
        if (progress == null) {
            return null;
        }
        int bookId = progress.getBookId();
        ReaderContentCache cache = ReaderContentCache.getInstance(context);
        BookContent content = cache.getFromMemory(bookId);
        if (content == null || ReaderContentCache.hasEmptyApiStubChapters(content)) {
            content = cache.getFromDisk(bookId);
        }
        return calculateReadingHistoryRequest(
                bookId,
                progress.getChapterIndex(),
                progress.getParagraphIndex(),
                content
        );
    }

    public static ReadingHistoryRequest calculateReadingHistoryRequest(
            int bookId,
            int chapterIndex,
            int paragraphIndex,
            BookContent content
    ) {
        if (bookId <= 0
                || content == null
                || content.getChapters() == null
                || content.getChapters().isEmpty()
                || ReaderContentCache.hasEmptyApiStubChapters(content)) {
            return null;
        }

        List<Chapter> chapters = content.getChapters();
        if (chapterIndex < 0 || chapterIndex >= chapters.size()) {
            return null;
        }

        long totalParagraphs = 0;
        long currentPosition = 0;

        for (int i = 0; i < chapters.size(); i++) {
            Chapter chapter = chapters.get(i);
            int paragraphCount = (chapter != null && chapter.getParagraphs() != null)
                    ? chapter.getParagraphs().size()
                    : 0;
            totalParagraphs += paragraphCount;

            if (i < chapterIndex) {
                currentPosition += paragraphCount;
            } else if (i == chapterIndex && paragraphCount > 0) {
                currentPosition += Math.max(0, Math.min(paragraphIndex, paragraphCount - 1));
            }
        }

        if (totalParagraphs <= 0) {
            return null;
        }

        double progressPercent = currentPosition * 100.0 / totalParagraphs;
        progressPercent = Math.max(0.0, Math.min(100.0, progressPercent));
        progressPercent = Math.round(progressPercent * 100.0) / 100.0;

        return new ReadingHistoryRequest(bookId, currentPosition, progressPercent);
    }

    private void syncProgressToServer(
            ReadingProgress progress,
            int userId,
            String token
    ) {
        if (progress == null || progress.getBookId() <= 0) {
            return;
        }

        try {
            SessionManager sessionManager = new SessionManager(context);

            if (userId <= 0 || token == null || token.trim().isEmpty()) {
                return;
            }

            if (sessionManager.getUserId() != userId
                    || !Objects.equals(token, sessionManager.getToken())) {
                return;
            }

            String authorization = "Bearer " + token.trim();
            ReadingHistoryRequest request = buildReadingHistoryRequest(progress);
            if (request == null) {
                Log.w(TAG, "Khong du du lieu de tinh tien do doc");
                return;
            }

            ApiService apiService = ApiClient.getApiService();
            int bookId = progress.getBookId();
            String cacheKey = userId + ":" + bookId;
            Integer cachedHistoryId = historyIdCache.get(cacheKey);
            Response<Void> response = null;

            if (cachedHistoryId != null && cachedHistoryId > 0) {
                response = apiService.updateReadingHistory(
                        authorization,
                        cachedHistoryId,
                        request
                ).execute();

                if (response.code() == 404) {
                    // Ban ghi tren server khong con ton tai -> xoa cache va lookup lai
                    historyIdCache.remove(cacheKey, cachedHistoryId);
                    response = null;
                }
            }

            if (response == null) {
                Response<ReadingHistoryResponse> historyResponse =
                        apiService.getReadingHistory(authorization).execute();

                if (!historyResponse.isSuccessful()
                        || historyResponse.body() == null
                        || !historyResponse.body().isSuccess()
                        || historyResponse.body().getData() == null) {
                    Log.w(TAG, "Loi lay lich su doc: HTTP " + historyResponse.code());
                    return;
                }

                int historyId = -1;
                for (ReadingHistory history : historyResponse.body().getData()) {
                    if (history.getBookID() == bookId && history.getUserID() == userId) {
                        historyId = history.getHistoryID();
                        break;
                    }
                }

                if (historyId > 0) {
                    historyIdCache.put(cacheKey, historyId);
                    response = apiService.updateReadingHistory(
                            authorization,
                            historyId,
                            request
                    ).execute();
                } else {
                    response = apiService.createReadingHistory(
                            authorization,
                            request
                    ).execute();
                }
            }

            if (response.isSuccessful()) {
                Log.d(TAG,
                        "READING_HISTORY_SYNC_SUCCESS"
                                + " BookID=" + bookId
                                + " HTTP=" + response.code());
            } else {
                Log.w(TAG,
                        "READING_HISTORY_SYNC_FAILED"
                                + " BookID=" + bookId
                                + " HTTP=" + response.code()
                                + " Error=" + readErrorBodyString(response.errorBody()));
            }
        } catch (Exception e) {
            Log.e(TAG, "READING_HISTORY_SYNC_ERROR", e);
        }
    }


    // === Reading Session & Stats ===

    public void saveReadingSession(int bookId, int chaptersRead, int paragraphsRead, long durationMs) {
        if (bookId == 0 || durationMs < 30_000L) {
            return;
        }
        executor.execute(() -> {
            ReadingSession session = new ReadingSession();
            session.setBookId(bookId);
            session.setChapterCount(chaptersRead);
            session.setParagraphCount(paragraphsRead);
            session.setDurationMs(durationMs);

            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            session.setDate(cal.getTimeInMillis());

            sessionDao.insert(session);
        });
    }

    public LiveData<Long> getTodayReadingTimeLive() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return sessionDao.getTotalDurationByDateLive(cal.getTimeInMillis());
    }

    public LiveData<List<com.example.group12.db.entity.ReadingTimePerDay>> getAllReadingTimePerDayLive() {
        return sessionDao.getAllReadingTimePerDayLive();
    }

    // === Local Import & Metadata ===

    public void importLocalEpub(Uri uri, ImportCallback callback) {
        executor.execute(() -> {
            LocalBookStorageManager.ImportResult result = localBookStorageManager.importEpubFromUri(uri);
            onLocalBookImported(result);
            if (callback != null) {
                callback.onResult(result);
            }
        });
    }

    public void importLocalEpubFile(File sourceFile, String originalFilename, ImportCallback callback) {
        executor.execute(() -> {
            LocalBookStorageManager.ImportResult result =
                    localBookStorageManager.importEpubFromFile(sourceFile, originalFilename);
            onLocalBookImported(result);
            if (callback != null) {
                callback.onResult(result);
            }
        });
    }

    private void onLocalBookImported(LocalBookStorageManager.ImportResult result) {
        if (result == null || !result.success || result.bookEntity == null) {
            return;
        }
        int bookId = result.bookEntity.getBookId();
        if (!result.isDuplicate || getCachedMetadata(bookId) == null) {
            if (result.extractedMetadata != null) {
                cacheMetadata(bookId, result.extractedMetadata);
            } else {
                persistMetadata(
                        bookId,
                        result.bookEntity.getTitle() != null ? result.bookEntity.getTitle() : "",
                        result.bookEntity.getAuthor() != null ? result.bookEntity.getAuthor() : "",
                        result.bookEntity.getCategoryName() != null ? result.bookEntity.getCategoryName() : "",
                        result.bookEntity.getCoverImagePath() != null ? result.bookEntity.getCoverImagePath() : "",
                        result.bookEntity.getDescription() != null ? result.bookEntity.getDescription() : ""
                );
            }
        }
        prewarmBookContentAsync(bookId);
    }

    public void saveLastReadTime(int bookId) {
        executor.execute(() -> {
            BookEntity book = bookDao.getBookSync(bookId);
            if (book != null) {
                book.setLastUpdated(System.currentTimeMillis());
                bookDao.updateBook(book);
            }
        });
    }

    // === Quan ly va download file epub ===

    public boolean isEpubDownloaded(int bookId) {
        File file = getEpubFile(bookId);
        return file != null && file.exists() && isValidZipEpubFile(file);
    }

    public File getEpubFile(int bookId) {
        // 1. Kiem tra xem BookEntity cuc bo co duong dan file that tren may khong
        try {
            BookEntity entity = bookDao.getBookSync(bookId);
            if (entity != null && entity.getEpubStoragePath() != null) {
                String path = entity.getEpubStoragePath().trim();
                if (!path.startsWith("http://") && !path.startsWith("https://")) {
                    File pathFile = new File(path);
                    if (pathFile.exists() && pathFile.length() > 0) {
                        return pathFile;
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // 2. Kiem tra thu muc luu sach cuc bo (files/books/<id>/source.epub)
        File localDirFile = new File(context.getFilesDir(), "books/" + bookId + "/source.epub");
        if (localDirFile.exists() && localDirFile.length() > 0) {
            return localDirFile;
        }

        // 3. Kiem tra thu muc epubs tai tu server (files/epubs/book_<id>.epub)
        File dir = new File(context.getFilesDir(), "epubs");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "book_" + bookId + ".epub");
    }

    public void downloadEpub(int bookId, DownloadCallback callback) {
        downloadEpub(bookId, null, callback);
    }

    public void downloadEpub(int bookId, String remoteEpubPath, DownloadCallback callback) {
        downloadEpub(bookId, remoteEpubPath, null, callback);
    }

    public void downloadEpub(int bookId, String remoteEpubPath, Long remoteEpubSizeBytes, DownloadCallback callback) {
        if (bookId <= 0) {
            if (callback != null) {
                Context loc = LanguageManager.getLocalizedContext(this.context);
                callback.onError(loc.getString(R.string.repo_book_invalid_id, bookId));
            }
            return;
        }

        synchronized (inFlightDownloads) {
            List<DownloadCallback> waiters = inFlightDownloads.get(bookId);
            if (waiters != null) {
                if (callback != null) {
                    waiters.add(callback);
                }
                return;
            }
            List<DownloadCallback> newWaiters = new ArrayList<>();
            if (callback != null) {
                newWaiters.add(callback);
            }
            inFlightDownloads.put(bookId, newWaiters);
        }

        executor.execute(() -> {
            Context loc = LanguageManager.getLocalizedContext(this.context);
            File resultFile = null;
            String errorMsg = null;

            try {
                syncServerBookFingerprint(bookId, remoteEpubPath, remoteEpubSizeBytes);

                // Neu file da ton tai hop le trong luc cho thi dung ngay
                if (isEpubDownloaded(bookId)) {
                    ensureMetadataExtractedFromEpub(bookId);
                    resultFile = getEpubFile(bookId);
                } else {
                    // 1. Neu co URL HTTP/HTTPS truc tiep trong EpubStoragePath thi uu tien thu tai truc tiep
                    String resolvedPath = remoteEpubPath;
                    if (resolvedPath == null || resolvedPath.trim().isEmpty()) {
                        try {
                            BookEntity entity = bookDao.getBookSync(bookId);
                            if (entity != null) {
                                resolvedPath = entity.getEpubStoragePath();
                            }
                        } catch (Exception ignored) {
                        }
                    }

                    if (resolvedPath != null) {
                        String trimmed = resolvedPath.trim();
                        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                            File directFile = tryDownloadDirectUrl(bookId, trimmed);
                            if (directFile != null) {
                                markBookDownloaded(bookId);
                                saveServerEpubFingerprint(bookId, remoteEpubPath, remoteEpubSizeBytes);
                                ensureMetadataExtractedFromEpub(bookId);
                                resultFile = directFile;
                            }
                        }
                    }

                    if (resultFile == null) {
                        // 2. Thu endpoint download EPUB cua API server: GET books/{id}/download
                        Call<ResponseBody> call = booksApi.downloadEpubFile(bookId);
                        Response<ResponseBody> response = call.execute();

                        if (response.isSuccessful() && response.body() != null) {
                            try (ResponseBody body = response.body()) {
                                okhttp3.MediaType contentType = body.contentType();
                                if (contentType != null && isNonEpubTextContentType(contentType.toString())) {
                                    errorMsg = loc.getString(R.string.repo_book_non_epub, contentType.toString());
                                } else {
                                    try (InputStream is = body.byteStream()) {
                                        File savedFile = saveEpubFromStream(bookId, is);
                                        markBookDownloaded(bookId);
                                        saveServerEpubFingerprint(bookId, remoteEpubPath, remoteEpubSizeBytes);
                                        ensureMetadataExtractedFromEpub(bookId);
                                        resultFile = savedFile;
                                    }
                                }
                            }
                        } else {
                            String errorText = readErrorBodyString(response.errorBody());
                            String parsedMsg = extractServerErrorMessage(response.code(), errorText);
                            errorMsg = loc.getString(R.string.repo_book_server_err, parsedMsg);
                        }
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Loi khi download file epub: " + e.getMessage(), e);
                errorMsg = loc.getString(R.string.repo_book_conn_err, e.getMessage());
            }

            List<DownloadCallback> callbacks;
            synchronized (inFlightDownloads) {
                callbacks = inFlightDownloads.remove(bookId);
            }
            if (callbacks != null) {
                for (DownloadCallback cb : callbacks) {
                    if (resultFile != null) {
                        cb.onSuccess(resultFile);
                    } else {
                        cb.onError(errorMsg != null ? errorMsg : loc.getString(R.string.repo_book_download_err));
                    }
                }
            }
        });
    }

    private File tryDownloadDirectUrl(int bookId, String url) {
        okhttp3.Request request = new okhttp3.Request.Builder().url(url).get().build();
        try (okhttp3.Response res = ApiClient.getOkHttpClient().newCall(request).execute()) {
            if (!res.isSuccessful() || res.body() == null) {
                return null;
            }
            okhttp3.MediaType contentType = res.body().contentType();
            if (contentType != null && isNonEpubTextContentType(contentType.toString())) {
                return null;
            }
            try (InputStream is = res.body().byteStream()) {
                return saveEpubFromStream(bookId, is);
            }
        } catch (Exception e) {
            Log.w(TAG, "Direct EPUB download fallback skipped for " + url + ": " + e.getMessage());
            return null;
        }
    }

    private void markBookDownloaded(int bookId) {
        context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("epub_downloaded_" + bookId, true).apply();
    }

    public File saveEpubFromStream(int bookId, InputStream inputStream) throws IOException {
        File epubFile = getEpubFile(bookId);
        File parentDir = epubFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parentDir.mkdirs();
        }
        File tempFile = File.createTempFile("epub_" + bookId + "_", ".tmp", parentDir);

        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            byte[] buffer = new byte[65536];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                fos.write(buffer, 0, bytesRead);
            }
            fos.flush();
        } finally {
            try {
                inputStream.close();
            } catch (IOException ignored) {
            }
        }

        if (!isValidZipEpubFile(tempFile)) {
            tempFile.delete();
            Context loc = LanguageManager.getLocalizedContext(this.context);
            throw new IOException(loc.getString(R.string.repo_book_invalid_zip));
        }

        if (epubFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            epubFile.delete();
        }
        if (!tempFile.renameTo(epubFile)) {
            java.nio.file.Files.copy(
                    tempFile.toPath(),
                    epubFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
            );
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
        }
        if (bookId > 0) {
            deleteRecursively(getAssetsDirForBook(bookId, epubFile));
            ReaderContentCache.getInstance(context).invalidate(bookId);
            context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE).edit()
                    .remove("epub_meta_ver_" + bookId)
                    .remove("epub_cover_" + bookId)
                    .apply();
        }
        return epubFile;
    }

    public static boolean isValidZipEpubFile(File file) {
        if (file == null || !file.exists() || file.length() < 4) {
            return false;
        }
        byte[] header = new byte[4];
        try (java.io.FileInputStream fis = new java.io.FileInputStream(file)) {
            int read = fis.read(header);
            return isZipHeader(header, read);
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean isZipHeader(byte[] bytes, int len) {
        return bytes != null && len >= 4 && bytes[0] == 0x50 && bytes[1] == 0x4B;
    }

    public static boolean isNonEpubTextContentType(String contentType) {
        if (contentType == null) return false;
        String lower = contentType.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("text/html")
                || lower.contains("application/json")
                || lower.contains("text/plain");
    }

    public static String extractServerErrorMessage(int httpCode, String rawBody) {
        String base = "HTTP " + httpCode;
        if (rawBody == null || rawBody.trim().isEmpty()) {
            return base;
        }
        String trimmed = rawBody.trim();
        try {
            org.json.JSONObject obj = new org.json.JSONObject(trimmed);
            String msg = obj.optString("message", "").trim();
            if (!msg.isEmpty()) {
                return base + ": " + msg;
            }
        } catch (Exception ignored) {
        }
        if (trimmed.length() > 160) {
            trimmed = trimmed.substring(0, 160) + "...";
        }
        return base + ": " + trimmed;
    }

    private static String readErrorBodyString(ResponseBody errorBody) {
        if (errorBody == null) return "";
        try (ResponseBody body = errorBody) {
            return body.string();
        } catch (Exception e) {
            return "";
        }
    }

    private File getAssetsDirForBook(int bookId, File epubFile) {
        File localBookDir = new File(context.getFilesDir(), "books/" + bookId);
        if (epubFile != null && epubFile.getParentFile() != null && epubFile.getParentFile().equals(localBookDir)) {
            return new File(localBookDir, "assets");
        }
        return new File(context.getCacheDir(), "epub_assets/book_" + Math.abs(bookId));
    }

    public String getCachedCoverPath(int bookId) {
        if (bookId == 0) return null;
        String cached = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE)
                .getString("epub_cover_" + bookId, null);
        if (cached != null && !cached.trim().isEmpty()) {
            File f = new File(cached);
            if (f.exists() && f.length() > 0) {
                return cached;
            }
        }
        try {
            BookEntity entity = bookDao.getBookSync(bookId);
            if (entity != null && entity.getCoverImagePath() != null) {
                String path = entity.getCoverImagePath().trim();
                if (!path.isEmpty()) {
                    if (path.startsWith("http://") || path.startsWith("https://")) {
                        return path;
                    }
                    File f = new File(path);
                    if (f.exists() && f.length() > 0) {
                        return path;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static final int META_CACHE_VERSION = 4;

    public static class CachedEpubMetadata {
        public final String title;
        public final String author;
        public final List<String> genres;
        public final String joinedGenres;
        public final String coverPath;
        public final String description;

        public CachedEpubMetadata(String title, String author, List<String> genres, String coverPath, String description) {
            this.title = title != null ? title.trim() : "";
            this.author = author != null ? author.trim() : "";
            this.genres = genres != null ? new ArrayList<>(genres) : new ArrayList<>();
            this.joinedGenres = this.genres.isEmpty() ? "" : String.join(", ", this.genres);
            this.coverPath = coverPath != null ? coverPath.trim() : "";
            this.description = description != null ? description.trim() : "";
        }
    }

    public CachedEpubMetadata getCachedMetadata(int bookId) {
        if (bookId == 0) return null;
        SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
        if (prefs.getInt("epub_meta_ver_" + bookId, 0) < META_CACHE_VERSION) {
            return null;
        }
        String title = prefs.getString("epub_title_" + bookId, "");
        String author = prefs.getString("epub_author_" + bookId, "");
        String genresRaw = prefs.getString("epub_genres_" + bookId, "");
        String cover = getCachedCoverPath(bookId);
        String description = prefs.getString("epub_desc_" + bookId, "");
        List<String> genres = EpubContentParser.parseGenreTokens(genresRaw);
        return new CachedEpubMetadata(title, author, genres, cover, description);
    }

    public void cacheMetadata(int bookId, EpubMetadata meta) {
        if (bookId == 0 || meta == null) return;
        String usableTitle = EpubContentParser.isUsableTitle(meta.getTitle()) ? meta.getTitle().trim() : "";
        String usableAuthor = EpubContentParser.isUsableAuthor(meta.getAuthor()) ? meta.getAuthor().trim() : "";
        String joinedGenres = meta.getJoinedSubjects();
        String coverPath = meta.getCoverPath() != null ? meta.getCoverPath().trim() : "";
        String usableDesc = EpubContentParser.isUsableDescription(meta.getDescription()) ? meta.getDescription().trim() : "";
        persistMetadata(bookId, usableTitle, usableAuthor, joinedGenres, coverPath, usableDesc);
    }

    public void cacheMetadataFromContent(int bookId, BookContent content) {
        if (bookId == 0 || content == null) return;
        String usableTitle = EpubContentParser.isUsableTitle(content.getTitle()) ? content.getTitle().trim() : "";
        String usableAuthor = EpubContentParser.isUsableAuthor(content.getAuthor()) ? content.getAuthor().trim() : "";
        String joinedGenres = content.getJoinedGenres();
        String coverPath = content.getCoverImagePath() != null ? content.getCoverImagePath().trim() : "";
        String usableDesc = EpubContentParser.isUsableDescription(content.getDescription()) ? content.getDescription().trim() : "";
        persistMetadata(bookId, usableTitle, usableAuthor, joinedGenres, coverPath, usableDesc);
    }

    private void persistMetadata(
            int bookId,
            String usableTitle,
            String usableAuthor,
            String joinedGenres,
            String coverPath,
            String usableDescription
    ) {
        SharedPreferences.Editor editor = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE).edit();
        editor.putInt("epub_meta_ver_" + bookId, META_CACHE_VERSION);
        editor.putString("epub_title_" + bookId, usableTitle);
        editor.putString("epub_author_" + bookId, usableAuthor);
        editor.putString("epub_genres_" + bookId, joinedGenres != null ? joinedGenres : "");
        editor.putString("epub_desc_" + bookId, usableDescription != null ? usableDescription : "");
        if (coverPath != null && !coverPath.isEmpty()) {
            editor.putString("epub_cover_" + bookId, coverPath);
        } else {
            editor.remove("epub_cover_" + bookId);
        }
        editor.apply();

        try {
            BookEntity entity = bookDao.getBookSync(bookId);
            if (entity != null) {
                boolean changed = false;
                if (!usableTitle.isEmpty() && !usableTitle.equals(entity.getTitle())) {
                    entity.setTitle(usableTitle);
                    changed = true;
                }
                if (!usableAuthor.isEmpty() && !usableAuthor.equals(entity.getAuthor())) {
                    entity.setAuthor(usableAuthor);
                    changed = true;
                }
                if (joinedGenres != null && !joinedGenres.isEmpty() && !joinedGenres.equals(entity.getCategoryName())) {
                    entity.setCategoryName(joinedGenres);
                    changed = true;
                }
                if (usableDescription != null && !usableDescription.isEmpty()
                        && !usableDescription.equals(entity.getDescription())) {
                    entity.setDescription(usableDescription);
                    changed = true;
                }
                if (coverPath != null && !coverPath.isEmpty()) {
                    String currentEntityCover = entity.getCoverImagePath() != null ? entity.getCoverImagePath().trim() : "";
                    boolean currentIsHttp = currentEntityCover.startsWith("http://") || currentEntityCover.startsWith("https://");
                    boolean currentMissing = currentEntityCover.isEmpty()
                            || (!currentIsHttp && !new File(currentEntityCover).exists());
                    if (currentMissing || (!currentIsHttp && !coverPath.equals(currentEntityCover))) {
                        entity.setCoverImagePath(coverPath);
                        changed = true;
                    }
                }
                if (changed) {
                    bookDao.updateBook(entity);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public CachedEpubMetadata ensureMetadataExtractedFromEpub(int bookId) {
        if (bookId == 0) return null;
        CachedEpubMetadata cached = getCachedMetadata(bookId);
        if (cached != null) {
            if (cached.coverPath.isEmpty() && isEpubDownloaded(bookId)) {
                File epubFile = getEpubFile(bookId);
                File assetsDir = getAssetsDirForBook(bookId, epubFile);
                EpubMetadata meta = EpubContentParser.extractMetadataOnly(epubFile, assetsDir);
                if (meta != null) {
                    cacheMetadata(bookId, meta);
                    return getCachedMetadata(bookId);
                }
            }
            return cached;
        }
        if (!isEpubDownloaded(bookId)) {
            return null;
        }
        File epubFile = getEpubFile(bookId);
        File assetsDir = getAssetsDirForBook(bookId, epubFile);
        EpubMetadata meta = EpubContentParser.extractMetadataOnly(epubFile, assetsDir);
        if (meta != null) {
            cacheMetadata(bookId, meta);
            return getCachedMetadata(bookId);
        }
        return null;
    }

    public String ensureCoverExtractedFromEpub(int bookId) {
        CachedEpubMetadata meta = ensureMetadataExtractedFromEpub(bookId);
        if (meta != null && !meta.coverPath.isEmpty()) {
            return meta.coverPath;
        }
        return getCachedCoverPath(bookId);
    }

    public static boolean areMetadataTextsRoughlyRelated(String first, String second) {
        if (first == null || second == null) return false;
        String n1 = normalizeForComparison(first);
        String n2 = normalizeForComparison(second);
        if (n1.isEmpty() || n2.isEmpty()) return false;
        if (n1.equals(n2) || n1.contains(n2) || n2.contains(n1)) {
            return true;
        }
        String[] tokens1 = n1.split("\\s+");
        String[] tokens2 = n2.split("\\s+");
        java.util.Set<String> set2 = new java.util.HashSet<>();
        for (String t : tokens2) {
            if (t.length() >= 2) set2.add(t);
        }
        int total1 = 0;
        int matched = 0;
        for (String t : tokens1) {
            if (t.length() < 2) continue;
            total1++;
            if (set2.contains(t)) {
                matched++;
            }
        }
        if (total1 == 0 || set2.isEmpty()) return false;
        int denom = Math.min(total1, set2.size());
        return matched * 2 >= denom;
    }

    private static String normalizeForComparison(String raw) {
        if (raw == null) return "";
        String decomposed = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFD);
        String noMarks = decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return noMarks.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{Nd}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static String buildServerEpubFingerprint(String remoteEpubPath, Long remoteEpubSizeBytes) {
        String normPath = remoteEpubPath != null ? remoteEpubPath.trim() : "";
        String sizePart = (remoteEpubSizeBytes != null && remoteEpubSizeBytes > 0L)
                ? String.valueOf(remoteEpubSizeBytes)
                : "";
        if (normPath.isEmpty() && sizePart.isEmpty()) {
            return "";
        }
        return normPath + "|" + sizePart;
    }

    public static boolean isServerEpubCacheStale(
            long localFileSizeBytes,
            boolean localFileExists,
            String storedFingerprint,
            String remoteEpubPath,
            Long remoteEpubSizeBytes
    ) {
        if (localFileExists && remoteEpubSizeBytes != null && remoteEpubSizeBytes > 0L
                && localFileSizeBytes != remoteEpubSizeBytes) {
            return true;
        }
        if (storedFingerprint == null || storedFingerprint.trim().isEmpty()) {
            return false;
        }
        String stored = storedFingerprint.trim();
        String current = buildServerEpubFingerprint(remoteEpubPath, remoteEpubSizeBytes);
        if (current.isEmpty()) {
            return false;
        }
        int storedSep = stored.lastIndexOf('|');
        String storedPath = storedSep >= 0 ? stored.substring(0, storedSep) : stored;
        String storedSize = storedSep >= 0 ? stored.substring(storedSep + 1) : "";

        String normRemotePath = remoteEpubPath != null ? remoteEpubPath.trim() : "";
        String remoteSizeStr = (remoteEpubSizeBytes != null && remoteEpubSizeBytes > 0L)
                ? String.valueOf(remoteEpubSizeBytes)
                : "";

        if (!storedPath.isEmpty() && !normRemotePath.isEmpty() && !storedPath.equals(normRemotePath)) {
            return true;
        }
        return !storedSize.isEmpty() && !remoteSizeStr.isEmpty() && !storedSize.equals(remoteSizeStr);
    }

    public boolean syncServerBookFingerprint(Book book) {
        if (book == null || book.getBookID() <= 0) return false;
        return syncServerBookFingerprint(book.getBookID(), book.getEpubStoragePath(), book.getEpubSizeBytes());
    }

    public boolean syncServerBookFingerprint(int bookId, String remoteEpubPath, Long remoteEpubSizeBytes) {
        if (bookId <= 0) return false;
        try {
            BookEntity entity = bookDao.getBookSync(bookId);
            if (entity != null && entity.isLocal()) {
                return false;
            }
        } catch (Exception ignored) {
        }

        File epubFile = getEpubFile(bookId);
        boolean localExists = epubFile != null && epubFile.exists();
        long localSize = localExists ? epubFile.length() : 0L;
        SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
        String storedFp = prefs.getString("epub_fp_" + bookId, "");

        if (isServerEpubCacheStale(localSize, localExists, storedFp, remoteEpubPath, remoteEpubSizeBytes)) {
            Log.i(TAG, "Invalidating stale EPUB cache for book " + bookId
                    + " (localSize=" + localSize + ", serverSize=" + remoteEpubSizeBytes + ")");
            deleteEpub(bookId);
            return true;
        }

        if (localExists && isValidZipEpubFile(epubFile)) {
            saveServerEpubFingerprint(bookId, remoteEpubPath, remoteEpubSizeBytes);
        }
        return false;
    }

    private void saveServerEpubFingerprint(int bookId, String remoteEpubPath, Long remoteEpubSizeBytes) {
        if (bookId <= 0) return;
        String fp = buildServerEpubFingerprint(remoteEpubPath, remoteEpubSizeBytes);
        if (fp.isEmpty()) return;
        SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
        String existing = prefs.getString("epub_fp_" + bookId, "");
        if (!fp.equals(existing)) {
            prefs.edit().putString("epub_fp_" + bookId, fp).apply();
        }
    }

    public boolean enrichBookFromEpubCache(Book book) {
        if (book == null || book.getBookID() == 0) return false;
        boolean invalidated = syncServerBookFingerprint(book);
        boolean clearedStaleCover = false;
        if (invalidated && book.getCoverImagePath() != null) {
            String cp = book.getCoverImagePath().trim();
            if (!cp.startsWith("http://") && !cp.startsWith("https://")) {
                book.setCoverImagePath(null);
                clearedStaleCover = true;
            }
        }
        CachedEpubMetadata meta = ensureMetadataExtractedFromEpub(book.getBookID());
        if (meta == null) return clearedStaleCover;

        boolean changed = clearedStaleCover;
        String originalTitle = book.getTitle();
        String originalAuthor = book.getAuthor();
        boolean hasUsableEpubTitle = EpubContentParser.isUsableTitle(meta.title);
        boolean titleMismatch = hasUsableEpubTitle
                && EpubContentParser.isUsableTitle(originalTitle)
                && !areMetadataTextsRoughlyRelated(originalTitle, meta.title);
        boolean authorMismatch = !hasUsableEpubTitle
                && EpubContentParser.isUsableAuthor(meta.author)
                && EpubContentParser.isUsableAuthor(originalAuthor)
                && !areMetadataTextsRoughlyRelated(originalAuthor, meta.author);
        boolean metadataMismatch = titleMismatch || authorMismatch;

        if (hasUsableEpubTitle && !meta.title.equals(originalTitle)) {
            book.setTitle(meta.title);
            changed = true;
        }
        if (EpubContentParser.isUsableAuthor(meta.author) && !meta.author.equals(originalAuthor)) {
            book.setAuthor(meta.author);
            changed = true;
        }
        if (!meta.joinedGenres.isEmpty()) {
            if (book.getServerCategoryName() == null && book.getCategoryName() != null) {
                book.setServerCategoryName(book.getCategoryName());
            }
            if (!meta.joinedGenres.equals(book.getCategoryName())) {
                book.setCategoryName(meta.joinedGenres);
                changed = true;
            }
        }
        if (book.getServerDescription() == null && book.getDescription() != null) {
            book.setServerDescription(book.getDescription());
        }
        if (EpubContentParser.isUsableDescription(meta.description)) {
            if (!meta.description.equals(book.getDescription())) {
                book.setDescription(meta.description);
                changed = true;
            }
            book.setEpubMetadataMismatch(false);
        } else if (metadataMismatch) {
            book.setEpubMetadataMismatch(true);
            if (book.getDescription() != null && !book.getDescription().isEmpty()) {
                book.setDescription("");
                changed = true;
            }
        }
        if (!meta.coverPath.isEmpty() && BookCoverHelper.resolveGlideModel(book.getCoverImagePath()) == null) {
            book.setCoverImagePath(meta.coverPath);
            changed = true;
        }
        return changed;
    }

    public List<String> getAllDiscoveredGenres() {
        Map<String, String> uniqueGenres = new LinkedHashMap<>();

        try {
            List<BookEntity> entities = bookDao.getAllBooksSync();
            if (entities != null) {
                for (BookEntity entity : entities) {
                    if (entity.getBookId() != 0 && isEpubDownloaded(entity.getBookId())) {
                        CachedEpubMetadata meta = ensureMetadataExtractedFromEpub(entity.getBookId());
                        if (meta != null) {
                            for (String g : meta.genres) {
                                uniqueGenres.putIfAbsent(g.toLowerCase(Locale.ROOT), g);
                            }
                        }
                    }
                    for (String g : EpubContentParser.parseGenreTokens(entity.getCategoryName())) {
                        uniqueGenres.putIfAbsent(g.toLowerCase(Locale.ROOT), g);
                    }
                }
            }
        } catch (Exception ignored) {
        }

        File epubDir = new File(context.getFilesDir(), "epubs");
        File[] epubFiles = epubDir.exists() ? epubDir.listFiles() : null;
        if (epubFiles != null) {
            for (File f : epubFiles) {
                String name = f.getName();
                if (!name.startsWith("book_") || !name.endsWith(".epub")) continue;
                try {
                    int id = Integer.parseInt(name.substring(5, name.length() - 5));
                    if (f.isFile() && isValidZipEpubFile(f)) {
                        CachedEpubMetadata meta = ensureMetadataExtractedFromEpub(id);
                        if (meta != null) {
                            for (String g : meta.genres) {
                                uniqueGenres.putIfAbsent(g.toLowerCase(Locale.ROOT), g);
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }

        File booksDir = new File(context.getFilesDir(), "books");
        File[] bookDirs = booksDir.exists() ? booksDir.listFiles() : null;
        if (bookDirs != null) {
            for (File dir : bookDirs) {
                if (!dir.isDirectory()) continue;
                try {
                    int id = Integer.parseInt(dir.getName());
                    File source = new File(dir, "source.epub");
                    if (source.exists() && isValidZipEpubFile(source)) {
                        CachedEpubMetadata meta = ensureMetadataExtractedFromEpub(id);
                        if (meta != null) {
                            for (String g : meta.genres) {
                                uniqueGenres.putIfAbsent(g.toLowerCase(Locale.ROOT), g);
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }

        List<String> sorted = new ArrayList<>(uniqueGenres.values());
        sorted.sort(String.CASE_INSENSITIVE_ORDER);
        return sorted;
    }

    private Object getBookParseLock(int bookId) {
        return bookParseLocks.computeIfAbsent(bookId, id -> new Object());
    }

    public void prewarmBookContentAsync(int bookId) {
        if (bookId == 0) return;
        prewarmExecutor.execute(() -> {
            try {
                ReaderContentCache cache = ReaderContentCache.getInstance(context);
                if (cache.getFromMemory(bookId) != null || cache.hasDiskCache(bookId)) {
                    return;
                }
                BookContent parsedForDisk = null;
                synchronized (getBookParseLock(bookId)) {
                    if (cache.getFromMemory(bookId) != null || cache.hasDiskCache(bookId)) {
                        return;
                    }
                    BookContent content = parseEpubInternal(bookId);
                    if (content != null && !ReaderContentCache.hasEmptyApiStubChapters(content)) {
                        cache.putInMemory(bookId, content);
                        parsedForDisk = content;
                    }
                }
                if (parsedForDisk != null) {
                    cache.saveToDiskSync(bookId, parsedForDisk);
                }
            } catch (Exception e) {
                Log.w(TAG, "Background prewarm failed for book " + bookId + ": " + e.getMessage());
            }
        });
    }

    public BookContent parseEpub(int bookId) {
        ReaderContentCache cache = ReaderContentCache.getInstance(context);
        BookContent memCached = cache.getFromMemory(bookId);
        if (memCached != null && !ReaderContentCache.hasEmptyApiStubChapters(memCached)) {
            return memCached;
        }
        synchronized (getBookParseLock(bookId)) {
            memCached = cache.getFromMemory(bookId);
            if (memCached != null && !ReaderContentCache.hasEmptyApiStubChapters(memCached)) {
                return memCached;
            }
            BookContent diskCached = cache.getFromDisk(bookId);
            if (diskCached != null) {
                return diskCached;
            }
            BookContent content = parseEpubInternal(bookId);
            if (content != null && !ReaderContentCache.hasEmptyApiStubChapters(content)) {
                cache.putInMemory(bookId, content);
            }
            return content;
        }
    }

    private BookContent parseEpubInternal(int bookId) {
        File epubFile = getEpubFile(bookId);
        if (!epubFile.exists()) {
            return null;
        }
        File assetsDir = getAssetsDirForBook(bookId, epubFile);
        BookContent content = EpubContentParser.parse(epubFile, bookId, assetsDir);
        if (content != null) {
            cacheMetadataFromContent(bookId, content);
        }
        return content;
    }

    public void deleteEpub(int bookId) {
        File file = getEpubFile(bookId);
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
        File assetsDir = getAssetsDirForBook(bookId, file);
        if (bookId > 0) {
            deleteRecursively(assetsDir);
        }
        ReaderContentCache.getInstance(context).invalidate(bookId);
        context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE).edit()
                .remove("epub_downloaded_" + bookId)
                .remove("epub_meta_ver_" + bookId)
                .remove("epub_title_" + bookId)
                .remove("epub_author_" + bookId)
                .remove("epub_genres_" + bookId)
                .remove("epub_desc_" + bookId)
                .remove("epub_cover_" + bookId)
                .remove("epub_fp_" + bookId)
                .apply();
        try {
            BookEntity entity = bookDao.getBookSync(bookId);
            if (entity != null && !entity.isLocal() && entity.getCoverImagePath() != null) {
                String path = entity.getCoverImagePath().trim();
                if (!path.startsWith("http://") && !path.startsWith("https://")) {
                    entity.setCoverImagePath(null);
                    bookDao.updateBook(entity);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void deleteRecursively(File target) {
        if (target == null || !target.exists()) return;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        target.delete();
    }
}
