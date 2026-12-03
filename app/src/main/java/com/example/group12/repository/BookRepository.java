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
        AppDatabase db = AppDatabase.getInstance(this.context);
        this.progressDao = db.readingProgressDao();
        this.sessionDao = db.readingSessionDao();
        this.bookDao = db.bookDao();
        this.executor = Executors.newSingleThreadExecutor();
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
        return file.exists() && file.length() > 0;
    }

    public File getEpubFile(int bookId) {
        File dir = new File(context.getFilesDir(), "epubs");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "book_" + bookId + ".epub");
    }

    public void downloadEpub(int bookId, DownloadCallback callback) {
        executor.execute(() -> {
            try {
                Call<ResponseBody> call = booksApi.downloadEpubFile(bookId);
                Response<ResponseBody> response = call.execute();

                if (response.isSuccessful() && response.body() != null) {
                    InputStream is = response.body().byteStream();
                    File savedFile = saveEpubFromStream(bookId, is);

                    context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean("epub_downloaded_" + bookId, true).apply();

                    callback.onSuccess(savedFile);
                } else {
                    callback.onError("Khong the tai file epub tu server. Http code: " + response.code());
                }
            } catch (Exception e) {
                Log.e(TAG, "Loi khi download file epub: " + e.getMessage(), e);
                callback.onError("Loi ket noi tai file epub: " + e.getMessage());
            }
        });
    }

    public File saveEpubFromStream(int bookId, InputStream inputStream) throws IOException {
        File epubFile = getEpubFile(bookId);
        FileOutputStream fos = new FileOutputStream(epubFile);

        byte[] buffer = new byte[8192];
        int bytesRead;
        while ((bytesRead = inputStream.read(buffer)) != -1) {
            fos.write(buffer, 0, bytesRead);
        }
        fos.flush();
        fos.close();
        inputStream.close();

        return epubFile;
    }

    public BookContent parseEpub(int bookId) {
        File epubFile = getEpubFile(bookId);
        if (!epubFile.exists()) {
            return null;
        }
        return EpubContentParser.parse(epubFile, bookId);
    }

    public void deleteEpub(int bookId) {
        File file = getEpubFile(bookId);
        if (file.exists()) {
            file.delete();
        }
    }
}
