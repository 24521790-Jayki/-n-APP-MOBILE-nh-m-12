package com.example.group12.repository;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.lifecycle.LiveData;

import com.example.group12.api.ApiClient;
import com.example.group12.api.BooksApi;
import com.example.group12.api.ProgressResponse;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.BookDao;
import com.example.group12.db.dao.ReadingProgressDao;
import com.example.group12.db.dao.ReadingSessionDao;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.model.BookContent;
import com.example.group12.parser.EpubContentParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Calendar;
import java.util.List;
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
    private final BooksApi booksApi;
    private final LocalBookStorageManager localBookStorageManager;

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

    public void saveProgress(ReadingProgress progress) {
        progress.setUpdatedAt(System.currentTimeMillis());
        executor.execute(() -> {
            progressDao.upsert(progress);
            syncProgressToServer(progress);
        });
    }

    private void syncProgressToServer(ReadingProgress progress) {
        if (progress == null || progress.getBookId() <= 0) {
            return;
        }
        try {
            Call<ProgressResponse> call = booksApi.updateReadingProgress(progress.getBookId(), progress);
            Response<ProgressResponse> response = call.execute();
            if (response.isSuccessful()) {
                Log.d(TAG, "Da dong bo tien do doc len server thanh cong cho book: " + progress.getBookId());
            } else {
                Log.w(TAG, "Khong the dong bo tien do doc len server, status: " + response.code());
            }
        } catch (Exception e) {
            Log.e(TAG, "Loi khi ket noi dong bo tien do doc: " + e.getMessage());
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

    public LiveData<List<ReadingSession>> getSessionsInRangeLive(long startDate, long endDate) {
        return sessionDao.getSessionsInRangeLive(startDate, endDate);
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
            if (callback != null) {
                callback.onResult(result);
            }
        });
    }

    public void importLocalEpubFile(File sourceFile, String originalFilename, ImportCallback callback) {
        executor.execute(() -> {
            LocalBookStorageManager.ImportResult result =
                    localBookStorageManager.importEpubFromFile(sourceFile, originalFilename);
            if (callback != null) {
                callback.onResult(result);
            }
        });
    }

    public void saveBookMetadata(BookEntity book) {
        executor.execute(() -> {
            bookDao.updateBook(book);
        });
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
        executor.execute(() -> {
            if (bookId <= 0) {
                if (callback != null) {
                    callback.onError("Ma sach khong hop le de tai tu server (" + bookId + ")");
                }
                return;
            }

            try {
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
                            if (callback != null) callback.onSuccess(directFile);
                            return;
                        }
                    }
                }

                // 2. Thu endpoint download EPUB cua API server: GET books/{id}/download
                Call<ResponseBody> call = booksApi.downloadEpubFile(bookId);
                Response<ResponseBody> response = call.execute();

                if (response.isSuccessful() && response.body() != null) {
                    okhttp3.MediaType contentType = response.body().contentType();
                    if (contentType != null && isNonEpubTextContentType(contentType.toString())) {
                        if (callback != null) {
                            callback.onError("Server tra ve dinh dang khong phai EPUB (" + contentType + ")");
                        }
                        return;
                    }
                    try (InputStream is = response.body().byteStream()) {
                        File savedFile = saveEpubFromStream(bookId, is);
                        markBookDownloaded(bookId);
                        if (callback != null) callback.onSuccess(savedFile);
                    }
                } else {
                    String errorText = readErrorBodyString(response.errorBody());
                    String parsedMsg = extractServerErrorMessage(response.code(), errorText);
                    if (callback != null) {
                        callback.onError("Khong the tai file EPUB tu server (" + parsedMsg + ")");
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Loi khi download file epub: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError("Loi ket noi tai file epub: " + e.getMessage());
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
        File tempFile = new File(epubFile.getParentFile(), epubFile.getName() + ".tmp");

        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            byte[] buffer = new byte[8192];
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
            throw new IOException("Du lieu tai ve khong phai file EPUB hop le");
        }

        if (epubFile.exists()) {
            epubFile.delete();
        }
        if (!tempFile.renameTo(epubFile)) {
            java.nio.file.Files.copy(
                    tempFile.toPath(),
                    epubFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
            );
            tempFile.delete();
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
        try {
            return errorBody.string();
        } catch (Exception e) {
            return "";
        }
    }

    public BookContent parseEpub(int bookId) {
        File epubFile = getEpubFile(bookId);
        if (!epubFile.exists()) {
            return null;
        }
        File assetsDir;
        File localBookDir = new File(context.getFilesDir(), "books/" + bookId);
        if (epubFile.getParentFile() != null && epubFile.getParentFile().equals(localBookDir)) {
            assetsDir = new File(localBookDir, "assets");
        } else {
            assetsDir = new File(context.getCacheDir(), "epub_assets/book_" + Math.abs(bookId));
        }
        BookContent content = EpubContentParser.parse(epubFile, bookId, assetsDir);
        if (content != null && content.getCoverImagePath() != null && !content.getCoverImagePath().isEmpty()) {
            try {
                BookEntity entity = bookDao.getBookSync(bookId);
                if (entity != null && (entity.getCoverImagePath() == null || entity.getCoverImagePath().trim().isEmpty())) {
                    entity.setCoverImagePath(content.getCoverImagePath());
                    bookDao.updateBook(entity);
                }
            } catch (Exception ignored) {
            }
        }
        return content;
    }

    public void deleteEpub(int bookId) {
        File file = getEpubFile(bookId);
        if (file.exists()) {
            file.delete();
        }
    }
}
