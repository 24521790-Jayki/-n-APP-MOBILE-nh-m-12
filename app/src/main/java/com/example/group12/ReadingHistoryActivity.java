package com.example.group12;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.ReadingHistoryAdapter;
import com.example.group12.adapter.ReadingHistoryItem;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityReadingHistoryBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.model.ReadingHistory;
import com.example.group12.model.ReadingHistoryResponse;
import com.example.group12.parser.EpubContentParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.LanguageManager;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ReadingHistoryActivity extends BaseActivity {

    private static final String TAG = "ReadingHistory";
    private static final long MIN_READING_DURATION_MS = 30_000L;

    private ActivityReadingHistoryBinding binding;
    private ReadingHistoryAdapter adapter;

    @Override
    protected boolean isDarkStatusBarHeader() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityReadingHistoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyStandardInsets(
                binding.getRoot(),
                binding.topHeader,
                binding.rvReadingHistory,
                binding.scrollEmptyState,
                null,
                false
        );

        adapter = new ReadingHistoryAdapter();
        binding.rvReadingHistory.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReadingHistory.setAdapter(adapter);

        adapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(ReadingHistoryActivity.this, BookLoadingActivity.class);
            intent.putExtra("book_id", item.getBookId());
            if (item.getTitle() != null && !item.getTitle().isEmpty()) {
                intent.putExtra("book_title", item.getTitle());
            }
            if (item.getAuthor() != null && !item.getAuthor().isEmpty()) {
                intent.putExtra("book_author", item.getAuthor());
            }
            if (item.getEpubStoragePath() != null && !item.getEpubStoragePath().isEmpty()) {
                intent.putExtra("book_epub_path", item.getEpubStoragePath());
            }
            startActivity(intent);
        });

        binding.btnBack.setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadHistoryData();
    }

    private void loadHistoryData() {
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.scrollEmptyState.setVisibility(View.GONE);

        AppExecutors.getInstance().io().execute(() -> {
            Map<Integer, ReadingHistoryItem> merged = buildLocalHistoryMap();

            SessionManager sessionManager = new SessionManager(ReadingHistoryActivity.this);
            String token = sessionManager.getToken();

            if (token != null && !token.isEmpty()) {
                ApiClient.getApiService()
                        .getReadingHistory("Bearer " + token)
                        .enqueue(new Callback<ReadingHistoryResponse>() {
                            @Override
                            public void onResponse(
                                    Call<ReadingHistoryResponse> call,
                                    Response<ReadingHistoryResponse> response
                            ) {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                if (response.isSuccessful()
                                        && response.body() != null
                                        && response.body().isSuccess()
                                        && response.body().getData() != null) {
                                    mergeServerHistory(merged, response.body().getData());
                                }
                                if (hasMissingBookMetadata(merged)) {
                                    enrichMissingBookMetadata(merged, token);
                                } else {
                                    renderHistoryList(merged);
                                }
                            }

                            @Override
                            public void onFailure(Call<ReadingHistoryResponse> call, Throwable t) {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                Log.w(TAG, "Khong tai duoc lich su tu server, hien du lieu local", t);
                                if (hasMissingBookMetadata(merged)) {
                                    enrichMissingBookMetadata(merged, token);
                                } else {
                                    renderHistoryList(merged);
                                }
                            }
                        });
            } else {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        renderHistoryList(merged);
                    }
                });
            }
        });
    }

    private Map<Integer, ReadingHistoryItem> buildLocalHistoryMap() {
        Map<Integer, ReadingHistoryItem> result = new LinkedHashMap<>();
        AppDatabase db = AppDatabase.getInstance(getApplicationContext());

        Map<Integer, BookEntity> bookMap = new HashMap<>();
        List<BookEntity> books = db.bookDao().getAllBooksSync();
        if (books != null) {
            for (BookEntity b : books) {
                bookMap.put(b.getBookId(), b);
            }
        }

        Map<Integer, Long> durationMap = new HashMap<>();
        Map<Integer, Long> latestSessionTimeMap = new HashMap<>();
        List<ReadingSession> sessions = db.readingSessionDao().getSessionsInRange(0L, Long.MAX_VALUE);
        if (sessions != null) {
            for (ReadingSession s : sessions) {
                int id = s.getBookId();
                if (id <= 0) {
                    continue;
                }
                Long prevDurObj = durationMap.get(id);
                long prevDur = prevDurObj != null ? prevDurObj : 0L;
                durationMap.put(id, prevDur + Math.max(0L, s.getDurationMs()));

                Long prevTsObj = latestSessionTimeMap.get(id);
                long prevTs = prevTsObj != null ? prevTsObj : 0L;
                long ts = s.getCreatedAt() > 0 ? s.getCreatedAt() : s.getDate();
                if (ts > prevTs) {
                    latestSessionTimeMap.put(id, ts);
                }
            }
        }

        android.content.Context loc = LanguageManager.getLocalizedContext(this);
        List<ReadingProgress> progressList = db.readingProgressDao().getAllProgressSync();
        BookRepository repo = BookRepository.getInstance(getApplicationContext());
        if (progressList != null) {
            for (ReadingProgress p : progressList) {
                int bookId = p.getBookId();
                if (bookId <= 0) {
                    continue;
                }
                BookEntity book = bookMap.get(bookId);
                BookRepository.CachedEpubMetadata meta = repo.ensureMetadataExtractedFromEpub(bookId);
                String title = (meta != null && EpubContentParser.isUsableTitle(meta.title))
                        ? meta.title
                        : ((book != null && EpubContentParser.isUsableTitle(book.getTitle()))
                            ? book.getTitle().trim()
                            : loc.getString(R.string.offline_book_fallback, bookId));
                String author = (meta != null && EpubContentParser.isUsableAuthor(meta.author))
                        ? meta.author
                        : ((book != null && EpubContentParser.isUsableAuthor(book.getAuthor()))
                            ? book.getAuthor().trim()
                            : loc.getString(R.string.unknown_author));
                String epubPath = book != null ? book.getEpubStoragePath() : null;

                int chapterNum = Math.max(1, p.getChapterIndex() + 1);
                String positionLabel = p.getParagraphIndex() > 0
                        ? loc.getString(R.string.history_reading_chap_para, chapterNum, p.getParagraphIndex() + 1)
                        : loc.getString(R.string.history_reading_chap, chapterNum);

                Long totalDurObj = durationMap.get(bookId);
                long totalDur = totalDurObj != null ? totalDurObj : 0L;
                if (totalDur < MIN_READING_DURATION_MS) {
                    continue;
                }
                Long sessionTsObj = latestSessionTimeMap.get(bookId);
                long sessionTs = sessionTsObj != null ? sessionTsObj : 0L;
                long lastReadTs = Math.max(p.getUpdatedAt(), sessionTs);

                result.put(bookId, new ReadingHistoryItem(
                        bookId,
                        title,
                        author,
                        epubPath,
                        positionLabel,
                        formatLastRead(loc, lastReadTs),
                        formatDuration(loc, totalDur),
                        lastReadTs
                ));
            }
        }

        // Bo sung sach co phien doc nhung chua co ReadingProgress
        for (Map.Entry<Integer, Long> entry : latestSessionTimeMap.entrySet()) {
            int bookId = entry.getKey();
            if (result.containsKey(bookId)) {
                continue;
            }
            Long totalDurObj = durationMap.get(bookId);
            long totalDur = totalDurObj != null ? totalDurObj : 0L;
            if (totalDur < MIN_READING_DURATION_MS) {
                continue;
            }
            BookEntity book = bookMap.get(bookId);
            BookRepository.CachedEpubMetadata meta = repo.ensureMetadataExtractedFromEpub(bookId);
            String title = (meta != null && EpubContentParser.isUsableTitle(meta.title))
                    ? meta.title
                    : ((book != null && EpubContentParser.isUsableTitle(book.getTitle()))
                        ? book.getTitle().trim()
                        : loc.getString(R.string.offline_book_fallback, bookId));
            String author = (meta != null && EpubContentParser.isUsableAuthor(meta.author))
                    ? meta.author
                    : ((book != null && EpubContentParser.isUsableAuthor(book.getAuthor()))
                        ? book.getAuthor().trim()
                        : loc.getString(R.string.unknown_author));
            String epubPath = book != null ? book.getEpubStoragePath() : null;
            long lastReadTs = entry.getValue();

            result.put(bookId, new ReadingHistoryItem(
                    bookId,
                    title,
                    author,
                    epubPath,
                    loc.getString(R.string.history_opened_recently),
                    formatLastRead(loc, lastReadTs),
                    formatDuration(loc, totalDur),
                    lastReadTs
            ));
        }

        return result;
    }

    private void mergeServerHistory(
            Map<Integer, ReadingHistoryItem> merged,
            List<ReadingHistory> serverItems
    ) {
        android.content.Context loc = LanguageManager.getLocalizedContext(this);
        String unknownAuthor = loc.getString(R.string.unknown_author);
        BookRepository repo = BookRepository.getInstance(getApplicationContext());
        for (ReadingHistory sh : serverItems) {
            int bookId = sh.getBookID();
            if (bookId <= 0) {
                continue;
            }
            long serverTs = parseServerTimestamp(
                    sh.getLastReadAt() != null ? sh.getLastReadAt() : sh.getUpdatedAt()
            );
            BookRepository.CachedEpubMetadata meta = repo.getCachedMetadata(bookId);
            String serverTitle = (meta != null && EpubContentParser.isUsableTitle(meta.title))
                    ? meta.title
                    : (sh.getTitle() != null ? sh.getTitle().trim() : "");
            String serverAuthor = (meta != null && EpubContentParser.isUsableAuthor(meta.author))
                    ? meta.author
                    : (sh.getAuthor() != null ? sh.getAuthor().trim() : "");
            String serverPos = buildServerPositionLabel(loc, sh);

            ReadingHistoryItem existing = merged.get(bookId);
            if (existing != null) {
                if (isFallbackTitle(existing.getTitle()) && !serverTitle.isEmpty()) {
                    existing.setTitle(serverTitle);
                }
                if (isFallbackAuthor(existing.getAuthor(), unknownAuthor) && !serverAuthor.isEmpty()) {
                    existing.setAuthor(serverAuthor);
                }
                if (serverTs > existing.getLastReadTimestamp()) {
                    existing.setLastReadTimestamp(serverTs);
                    existing.setLastReadLabel(formatLastRead(loc, serverTs));
                    if (!serverPos.isEmpty()) {
                        existing.setPositionLabel(serverPos);
                    }
                }
            } else {
                String title = !serverTitle.isEmpty() ? serverTitle : loc.getString(R.string.offline_book_fallback, bookId);
                String author = !serverAuthor.isEmpty() ? serverAuthor : unknownAuthor;
                String pos = !serverPos.isEmpty() ? serverPos : loc.getString(R.string.history_read_on_account);
                merged.put(bookId, new ReadingHistoryItem(
                        bookId,
                        title,
                        author,
                        null,
                        pos,
                        formatLastRead(loc, serverTs),
                        "",
                        serverTs
                ));
            }
        }
    }

    private boolean hasMissingBookMetadata(Map<Integer, ReadingHistoryItem> merged) {
        String unknownAuthor = LanguageManager.getLocalizedContext(this).getString(R.string.unknown_author);
        for (ReadingHistoryItem item : merged.values()) {
            if (isFallbackTitle(item.getTitle())
                    || isFallbackAuthor(item.getAuthor(), unknownAuthor)
                    || item.getEpubStoragePath() == null || item.getEpubStoragePath().trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void enrichMissingBookMetadata(Map<Integer, ReadingHistoryItem> merged, String token) {
        String unknownAuthor = LanguageManager.getLocalizedContext(this).getString(R.string.unknown_author);
        ApiClient.getApiService()
                .getBooks("Bearer " + token, null, null, null)
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        final List<Book> serverData = (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess())
                                ? response.body().getData()
                                : null;
                        AppExecutors.getInstance().io().execute(() -> {
                            if (serverData != null) {
                                BookRepository repo = BookRepository.getInstance(getApplicationContext());
                                Map<Integer, Book> bookMap = new HashMap<>();
                                for (Book b : serverData) {
                                    repo.enrichBookFromEpubCache(b);
                                    bookMap.put(b.getBookID(), b);
                                }
                                for (ReadingHistoryItem item : merged.values()) {
                                    Book b = bookMap.get(item.getBookId());
                                    if (b == null) {
                                        continue;
                                    }
                                    if (isFallbackTitle(item.getTitle())
                                            && b.getTitle() != null && !b.getTitle().trim().isEmpty()) {
                                        item.setTitle(b.getTitle().trim());
                                    }
                                    if (isFallbackAuthor(item.getAuthor(), unknownAuthor)
                                            && b.getAuthor() != null && !b.getAuthor().trim().isEmpty()) {
                                        item.setAuthor(b.getAuthor().trim());
                                    }
                                    if ((item.getEpubStoragePath() == null || item.getEpubStoragePath().trim().isEmpty())
                                            && b.getEpubStoragePath() != null && !b.getEpubStoragePath().trim().isEmpty()) {
                                        item.setEpubStoragePath(b.getEpubStoragePath().trim());
                                    }
                                }
                            }
                            runOnUiThread(() -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    renderHistoryList(merged);
                                }
                            });
                        });
                    }

                    @Override
                    public void onFailure(Call<BooksResponse> call, Throwable t) {
                        if (!isFinishing() && !isDestroyed()) {
                            renderHistoryList(merged);
                        }
                    }
                });
    }

    private static boolean isFallbackTitle(String title) {
        return title == null || title.trim().isEmpty()
                || title.startsWith("Sách #")
                || title.startsWith("Book #");
    }

    private static boolean isFallbackAuthor(String author, String unknownAuthor) {
        return author == null || author.trim().isEmpty()
                || "Khuyết danh".equals(author)
                || "Unknown author".equals(author)
                || (unknownAuthor != null && unknownAuthor.equals(author));
    }

    private void renderHistoryList(Map<Integer, ReadingHistoryItem> merged) {
        binding.progressBar.setVisibility(View.GONE);
        List<ReadingHistoryItem> list = new ArrayList<>(merged.values());
        list.sort((a, b) -> Long.compare(b.getLastReadTimestamp(), a.getLastReadTimestamp()));
        adapter.setItems(list);

        if (list.isEmpty()) {
            binding.rvReadingHistory.setVisibility(View.GONE);
            binding.scrollEmptyState.setVisibility(View.VISIBLE);
        } else {
            binding.scrollEmptyState.setVisibility(View.GONE);
            binding.rvReadingHistory.setVisibility(View.VISIBLE);
        }
    }

    private String buildServerPositionLabel(android.content.Context loc, ReadingHistory sh) {
        if (sh.getProgressPercent() > 0) {
            return loc.getString(R.string.history_progress_percent, Math.round(sh.getProgressPercent()));
        }
        if (sh.getLastReadPosition() != null && !sh.getLastReadPosition().trim().isEmpty()) {
            return loc.getString(R.string.history_position_prefix, sh.getLastReadPosition().trim());
        }
        return "";
    }

    private long parseServerTimestamp(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return 0L;
        }
        String value = raw.trim();
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd HH:mm:ss"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.US);
                if (pattern.endsWith("'Z'")) {
                    sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                }
                Date parsed = sdf.parse(value);
                if (parsed != null) {
                    return parsed.getTime();
                }
            } catch (ParseException ignored) {
            }
        }
        return 0L;
    }

    private String formatLastRead(android.content.Context loc, long timestampMs) {
        if (timestampMs <= 0L) {
            return loc.getString(R.string.history_recently);
        }
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(timestampMs);

        Calendar today = Calendar.getInstance();
        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);

        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
        SimpleDateFormat dateTimeFmt = new SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault());

        if (isSameDay(target, today)) {
            return loc.getString(R.string.history_today_format, timeFmt.format(target.getTime()));
        }
        if (isSameDay(target, yesterday)) {
            return loc.getString(R.string.history_yesterday_format, timeFmt.format(target.getTime()));
        }
        return dateTimeFmt.format(target.getTime());
    }

    private boolean isSameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private String formatDuration(android.content.Context loc, long durationMs) {
        if (durationMs <= 0L) {
            return "";
        }
        long hours = TimeUnit.MILLISECONDS.toHours(durationMs);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60;
        if (hours > 0) {
            return loc.getString(R.string.history_hours_mins_short, hours, minutes);
        }
        if (minutes > 0) {
            return loc.getString(R.string.duration_minutes, minutes);
        }
        return loc.getString(R.string.duration_less_than_one_min);
    }
}
