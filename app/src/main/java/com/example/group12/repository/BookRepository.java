package com.example.group12.repository;

import android.content.Context;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.example.group12.api.ApiClient;
import com.example.group12.api.BooksApi;
import com.example.group12.api.ProgressResponse;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.ReadingProgressDao;
import com.example.group12.db.dao.BookDao;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.dao.ReadingSessionDao;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.model.BookContent;
import com.example.group12.parser.EpubContentParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Date;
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
    private final ReadingProgressDao progressDao;
    private final ReadingSessionDao sessionDao;
    private final BookDao bookDao;
    private final Context context;
    private final ExecutorService executor;
    private final BooksApi booksApi;

    public interface DownloadCallback {
        void onSuccess(File file);
        void onError(String message);
    }

    public BookRepository(Context context) {
        this.context = context.getApplicationContext();
        AppDatabase db = AppDatabase.getInstance(this.context);
        this.progressDao = db.readingProgressDao();
        this.sessionDao = db.readingSessionDao();
        this.bookDao = db.bookDao();
        this.executor = Executors.newSingleThreadExecutor();
        this.booksApi = ApiClient.getClient().create(BooksApi.class);
    }

    // === Tien do doc ===

    // Lay tien do doc (LiveData - tu dong cap nhat UI)
    public LiveData<ReadingProgress> getProgressLive(int bookId) {
        return progressDao.getProgressLive(bookId);
    }

    // Luu tien do doc va dong bo voi server (background thread)
    public void saveProgress(ReadingProgress progress) {
        progress.setUpdatedAt(System.currentTimeMillis());
        executor.execute(() -> {
            progressDao.upsert(progress);
            syncProgressToServer(progress);
        });
    }

    // Luu thoi gian doc gan nhat cho sap xep "Doc gan day"
    public void saveLastReadTime(int bookId) {
        executor.execute(() -> {
            android.content.SharedPreferences prefs = context.getSharedPreferences("reading_history_prefs", Context.MODE_PRIVATE);
            prefs.edit().putLong("last_read_" + bookId, System.currentTimeMillis()).apply();
        });
    }

    // Lay thoi gian doc gan nhat
    public long getLastReadTime(int bookId) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("reading_history_prefs", Context.MODE_PRIVATE);
        return prefs.getLong("last_read_" + bookId, 0);
    }

    // Dong bo tien do doc len server API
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

    // === Reading Session (cho Streak/Thong ke) ===

    // Luu phien doc (khi nguoi dung doc xong mot phien)
    public void saveReadingSession(int bookId, int chaptersRead, int paragraphsRead, long durationMs) {
        executor.execute(() -> {
            ReadingSession session = new ReadingSession();
            session.setBookId(bookId);
            session.setChapterCount(chaptersRead);
            session.setParagraphCount(paragraphsRead);
            session.setDurationMs(durationMs);
            
            // Lay ngay hien tai (00:00:00 local)
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            session.setDate(cal.getTimeInMillis());
            
            sessionDao.insert(session);
            Log.d(TAG, "Da luu phien doc: book=" + bookId + ", paras=" + paragraphsRead + ", duration=" + durationMs + "ms");
        });
    }

    // Lay cac phien doc trong khoang ngay
    public LiveData<List<com.example.group12.db.entity.ReadingSession>> getSessionsInRangeLive(long startDate, long endDate) {
        return sessionDao.getSessionsInRangeLive(startDate, endDate);
    }

    // Lay tong so ngay doc trong khoang
    public int countDistinctDaysInRange(long startDate, long endDate) {
        try {
            return sessionDao.countDistinctDaysInRange(startDate, endDate);
        } catch (Exception e) {
            Log.e(TAG, "Loi dem ngay doc: " + e.getMessage());
            return 0;
        }
    }

    // Lay tong thoi gian doc trong ngay
    public Long getTotalDurationByDate(long date) {
        try {
            return sessionDao.getTotalDurationByDate(date);
        } catch (Exception e) {
            Log.e(TAG, "Loi lay tong thoi gian: " + e.getMessage());
            return 0L;
        }
    }

    // Lay thoi gian doc hom nay - LiveData version (non-blocking)
    public LiveData<Long> getTodayReadingTimeLive() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long todayStart = cal.getTimeInMillis();
        return Transformations.map(sessionDao.getTotalDurationByDateLive(todayStart), result -> 
            result != null ? result : 0L
        );
    }

    // Legacy synchronous version (deprecated - use getTodayReadingTimeLive())
    @Deprecated
    public long getTodayReadingTime() {
        try {
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            long todayStart = cal.getTimeInMillis();
            Long result = sessionDao.getTotalDurationByDate(todayStart);
            return result != null ? result : 0L;
        } catch (Exception e) {
            Log.e(TAG, "Loi lay thoi gian doc hom nay: " + e.getMessage());
            return 0L;
        }
    }

    // LiveData: Danh sach thoi gian doc tung ngay (de hien thi trong ReadingTimeActivity)
    public LiveData<List<com.example.group12.db.entity.ReadingTimePerDay>> getAllReadingTimePerDayLive() {
        return sessionDao.getAllReadingTimePerDayLive();
    }

    // Non-LiveData version
    public List<com.example.group12.db.entity.ReadingTimePerDay> getAllReadingTimePerDay() {
        return sessionDao.getAllReadingTimePerDay();
    }

    // Lay tong so doan doc trong ngay
    public Long getTotalParagraphsByDate(long date) {
        try {
            return sessionDao.getTotalParagraphsByDate(date);
        } catch (Exception e) {
            Log.e(TAG, "Loi lay tong doan: " + e.getMessage());
            return 0L;
        }
    }

    // === Quan ly va download file epub ===

    // Kiem tra file epub da duoc tai xuong chua
    public boolean isEpubDownloaded(int bookId) {
        File file = getEpubFile(bookId);
        return file.exists() && file.length() > 0;
    }

    // Lay duong dan file epub local
    public File getEpubFile(int bookId) {
        File dir = new File(context.getFilesDir(), "epubs");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "book_" + bookId + ".epub");
    }

    // Tai file epub tu server qua Retrofit @Streaming
    public void downloadEpub(int bookId, DownloadCallback callback) {
        executor.execute(() -> {
            try {
                Call<ResponseBody> call = booksApi.downloadEpubFile(bookId);
                Response<ResponseBody> response = call.execute();

                if (response.isSuccessful() && response.body() != null) {
                    InputStream is = response.body().byteStream();
                    File savedFile = saveEpubFromStream(bookId, is);

                    // Set offline flag in SharedPreferences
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

    // Luu file epub tu InputStream (download tu server)
    public File saveEpubFromStream(int bookId, InputStream inputStream)
            throws IOException {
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

        Log.d(TAG, "Da luu file epub: " + epubFile.getAbsolutePath()
                + " (" + epubFile.length() + " bytes)");
        return epubFile;
    }

    // Parse file epub thanh BookContent (Single Source of Truth)
    public BookContent parseEpub(int bookId) {
        File epubFile = getEpubFile(bookId);
        if (!epubFile.exists()) {
            Log.w(TAG, "File epub chua duoc tai: book_" + bookId);
            return null;
        }
        return EpubContentParser.parse(epubFile, bookId);
    }

    // Xoa file epub local
    public void deleteEpub(int bookId) {
        File file = getEpubFile(bookId);
        if (file.exists()) {
            file.delete();
            Log.d(TAG, "Da xoa file epub: book_" + bookId);
        }
    }

    // Luu thong tin sach (metadata + series) vao database local
    public void saveBookMetadata(BookEntity book) {
        executor.execute(() -> {
            book.setLastUpdated(System.currentTimeMillis());
            bookDao.insertBook(book);
            Log.d(TAG, "Da luu metadata sach: " + book.getTitle() + " (series: " + book.getSeriesName() + ")");
        });
    }

    // Lay thong tin sach tu database local
    public LiveData<BookEntity> getBookMetadataLive(int bookId) {
        return bookDao.getBookLive(bookId);
    }

    // Lay tat ca sach trong mot series
    public LiveData<List<BookEntity>> getBooksInSeriesLive(String seriesName) {
        return bookDao.getBooksInSeriesLive(seriesName);
    }

    // Lay tat ca ten series
    public LiveData<List<String>> getAllSeriesNamesLive() {
        return bookDao.getAllSeriesNamesLive();
    }
}

