package com.example.group12;

import android.content.Intent;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.annotation.NonNull;

import com.example.group12.api.ApiClient;
import com.example.group12.databinding.ActivityBookLoadingBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.parser.ApiChapterParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.ui.reader.ReaderContentCache;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.BookCoverHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Màn hình loading khi mở sách: hiển thị ảnh nền bìa truyện trong lúc tải xuống
 * và xử lý nội dung EPUB/chương sách trước khi mở ReaderActivity.
 */
public class BookLoadingActivity extends BaseActivity {

    private static final long MIN_LOADING_DISPLAY_MS = 280L;

    private ActivityBookLoadingBinding binding;
    private BookRepository bookRepository;
    private ReaderContentCache contentCache;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private int bookId = -1;
    private String bookTitle = "";
    private String bookAuthor = "";
    private String bookEpubPath = "";
    private Long bookEpubSizeBytes = null;
    private String bookCoverPath = "";
    private int targetChapterNumber = 1;
    private long startedAtMs = 0L;
    private volatile boolean isCancelled = false;
    private volatile boolean hasNavigated = false;

    @Override
    protected boolean isDarkStatusBarHeader() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookLoadingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.scrollLoadingContent,
                null,
                false
        );

        bookRepository = BookRepository.getInstance(this);
        contentCache = ReaderContentCache.getInstance(this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.imgCoverBackground.setRenderEffect(
                    RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
            );
        }

        readExtras();
        bindInitialMetadataAndCover();

        binding.btnBack.setOnClickListener(v -> cancelAndFinish());
        binding.btnErrorBack.setOnClickListener(v -> cancelAndFinish());
        binding.btnRetry.setOnClickListener(v -> startLoadingBook());

        startLoadingBook();
    }

    private void readExtras() {
        Intent intent = getIntent();
        bookId = intent.getIntExtra("bookId", intent.getIntExtra("book_id", -1));
        String t = intent.getStringExtra("book_title");
        bookTitle = t != null ? t.trim() : "";
        String a = intent.getStringExtra("book_author");
        bookAuthor = a != null ? a.trim() : "";
        String ep = intent.getStringExtra("book_epub_path");
        bookEpubPath = ep != null ? ep.trim() : "";
        long rawSize = intent.getLongExtra("book_epub_size", -1L);
        bookEpubSizeBytes = rawSize > 0L ? rawSize : null;
        String cp = intent.getStringExtra("book_cover_path");
        bookCoverPath = cp != null ? cp.trim() : "";
        targetChapterNumber = Math.max(1, intent.getIntExtra("chapter_number", 1));
    }

    private void bindInitialMetadataAndCover() {
        String displayTitle = !bookTitle.isEmpty() ? bookTitle : getString(R.string.book_loading_opening);
        binding.tvLoadingBookTitle.setText(displayTitle);
        binding.tvCoverCardTitle.setText(!bookTitle.isEmpty() ? bookTitle : getString(R.string.book_loading_cover_title_default));

        if (!bookAuthor.isEmpty()) {
            binding.tvLoadingBookAuthor.setText(bookAuthor);
            binding.tvLoadingBookAuthor.setVisibility(View.VISIBLE);
        } else {
            binding.tvLoadingBookAuthor.setVisibility(View.GONE);
        }

        applyCoverImage(bookCoverPath);

        if (bookId != -1) {
            AppExecutors.getInstance().io().execute(() -> {
                if (isCancelled) return;
                BookEntity entity = null;
                try {
                    entity = AppDatabase.getInstance(getApplicationContext()).bookDao().getBookSync(bookId);
                } catch (Exception ignored) {
                }
                BookRepository.CachedEpubMetadata cachedMeta = bookRepository.getCachedMetadata(bookId);
                String resolvedTitle = bookTitle;
                String resolvedAuthor = bookAuthor;
                String resolvedCover = BookCoverHelper.resolveGlideModel(bookCoverPath) != null ? bookCoverPath : null;

                if (cachedMeta != null) {
                    if (com.example.group12.parser.EpubContentParser.isUsableTitle(cachedMeta.title)) {
                        resolvedTitle = cachedMeta.title;
                    }
                    if (com.example.group12.parser.EpubContentParser.isUsableAuthor(cachedMeta.author)) {
                        resolvedAuthor = cachedMeta.author;
                    }
                    if (resolvedCover == null && !cachedMeta.coverPath.isEmpty()
                            && BookCoverHelper.resolveGlideModel(cachedMeta.coverPath) != null) {
                        resolvedCover = cachedMeta.coverPath;
                    }
                }

                if (entity != null) {
                    if (!com.example.group12.parser.EpubContentParser.isUsableTitle(resolvedTitle)
                            && com.example.group12.parser.EpubContentParser.isUsableTitle(entity.getTitle())) {
                        resolvedTitle = entity.getTitle().trim();
                    }
                    if (!com.example.group12.parser.EpubContentParser.isUsableAuthor(resolvedAuthor)
                            && com.example.group12.parser.EpubContentParser.isUsableAuthor(entity.getAuthor())) {
                        resolvedAuthor = entity.getAuthor().trim();
                    }
                    if (resolvedCover == null && entity.getCoverImagePath() != null
                            && BookCoverHelper.resolveGlideModel(entity.getCoverImagePath()) != null) {
                        resolvedCover = entity.getCoverImagePath().trim();
                    }
                }
                if (resolvedCover == null) {
                    String cached = bookRepository.getCachedCoverPath(bookId);
                    if (cached != null) {
                        resolvedCover = cached;
                    }
                }

                final String finalTitle = resolvedTitle;
                final String finalAuthor = resolvedAuthor;
                final String finalCover = resolvedCover;
                mainHandler.post(() -> {
                    if (isCancelled || isFinishing() || isDestroyed()) return;
                    if (!finalTitle.isEmpty()) {
                        bookTitle = finalTitle;
                        binding.tvLoadingBookTitle.setText(finalTitle);
                        binding.tvCoverCardTitle.setText(finalTitle);
                    }
                    if (!finalAuthor.isEmpty()) {
                        bookAuthor = finalAuthor;
                        binding.tvLoadingBookAuthor.setText(finalAuthor);
                        binding.tvLoadingBookAuthor.setVisibility(View.VISIBLE);
                    }
                    if (finalCover != null && (BookCoverHelper.resolveGlideModel(bookCoverPath) == null
                            || !BookCoverHelper.isRemoteHttpUrl(bookCoverPath))) {
                        bookCoverPath = finalCover;
                        applyCoverImage(finalCover);
                    }
                });
            });
        }
    }

    private void applyCoverImage(String coverPath) {
        if (binding == null) return;
        BookCoverHelper.loadCoverInto(binding.imgCoverCard, binding.tvCoverCardTitle, bookTitle, coverPath);
        BookCoverHelper.loadCoverInto(binding.imgCoverBackground, null, bookTitle, coverPath);
    }

    private void startLoadingBook() {
        if (bookId == -1) {
            showError(getString(R.string.book_loading_not_found_title), getString(R.string.book_loading_not_found_msg));
            return;
        }

        startedAtMs = System.currentTimeMillis();
        showLoading(getString(R.string.book_loading_preparing), getString(R.string.book_loading_short_wait));

        AppExecutors.getInstance().io().execute(() -> {
            if (isCancelled) return;

            if (bookId > 0) {
                boolean invalidated = bookRepository.syncServerBookFingerprint(bookId, bookEpubPath, bookEpubSizeBytes);
                if (invalidated && !BookCoverHelper.isRemoteHttpUrl(bookCoverPath)) {
                    mainHandler.post(() -> {
                        if (isCancelled || isFinishing() || isDestroyed()) return;
                        bookCoverPath = "";
                        applyCoverImage("");
                    });
                }
            }

            // 1. Kiểm tra cache trong RAM trước
            BookContent memCached = contentCache.getFromMemory(bookId);
            if (memCached != null && memCached.getChapters() != null && !memCached.getChapters().isEmpty()) {
                mainHandler.post(() -> {
                    if (!isCancelled && !isFinishing() && !isDestroyed()) {
                        onBookReady(memCached);
                    }
                });
                return;
            }

            // 2. Kiểm tra cache JSON trên đĩa hoặc EPUB cục bộ / tải từ server
            BookContent diskCached = contentCache.getFromDisk(bookId);
            if (diskCached != null) {
                mainHandler.post(() -> {
                    if (!isCancelled && !isFinishing() && !isDestroyed()) {
                        onBookReady(diskCached);
                    }
                });
                return;
            }

            if (bookRepository.isEpubDownloaded(bookId)) {
                updateCoverFromCacheIfNeeded();
                postStatus(getString(R.string.book_loading_processing), getString(R.string.book_loading_parsing_epub));
                parseLocalEpubAndFinish();
                return;
            }

            if (bookId <= 0) {
                mainHandler.post(() -> showError(
                        getString(R.string.book_loading_local_error_title),
                        getString(R.string.book_loading_local_missing_msg)
                ));
                return;
            }

            postStatus(getString(R.string.book_loading_downloading), getString(R.string.book_loading_downloading_hint));
            bookRepository.downloadEpub(bookId, bookEpubPath, bookEpubSizeBytes, new BookRepository.DownloadCallback() {
                @Override
                public void onSuccess(File file) {
                    if (isCancelled) return;
                    updateCoverFromCacheIfNeeded();
                    postStatus(getString(R.string.book_loading_processing), getString(R.string.book_loading_preparing_chapters));
                    parseLocalEpubAndFinish();
                }

                @Override
                public void onError(String message) {
                    if (isCancelled) return;
                    fallbackLoadChaptersFromApi(message);
                }
            });
        });
    }

    private void updateCoverFromCacheIfNeeded() {
        String cachedCover = bookRepository.ensureCoverExtractedFromEpub(bookId);
        if (cachedCover != null && !cachedCover.isEmpty()
                && (BookCoverHelper.resolveGlideModel(bookCoverPath) == null
                || !BookCoverHelper.isRemoteHttpUrl(bookCoverPath))) {
            mainHandler.post(() -> {
                if (isCancelled || isFinishing() || isDestroyed()) return;
                bookCoverPath = cachedCover;
                applyCoverImage(cachedCover);
            });
        }
    }

    private void parseLocalEpubAndFinish() {
        try {
            BookContent content = bookRepository.parseEpub(bookId);
            if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                contentCache.saveToDiskAsync(bookId, content);
                onBookReady(content);
            } else if (bookId > 0) {
                fallbackLoadChaptersFromApi(getString(R.string.book_loading_epub_parse_failed_short));
            } else {
                mainHandler.post(() -> showError(
                        getString(R.string.book_loading_cant_read_title),
                        getString(R.string.book_loading_cant_read_msg)
                ));
            }
        } catch (Exception e) {
            if (bookId > 0) {
                fallbackLoadChaptersFromApi(e.getMessage());
            } else {
                mainHandler.post(() -> showError(
                        getString(R.string.book_loading_parse_error_title),
                        e.getMessage() != null ? e.getMessage() : getString(R.string.unknown_error)
                ));
            }
        }
    }

    private void fallbackLoadChaptersFromApi(String downloadError) {
        if (isCancelled || bookId <= 0) return;
        postStatus(getString(R.string.book_loading_toc), getString(R.string.book_loading_toc_hint));
        ApiClient.getApiService().getBookChapters(bookId).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<BookChaptersResponse> call,
                    @NonNull Response<BookChaptersResponse> response
            ) {
                if (isCancelled || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getChapters() != null && !data.getChapters().isEmpty()) {
                        String resolvedTitle = (data.getBook() != null
                                && data.getBook().getTitle() != null
                                && !data.getBook().getTitle().trim().isEmpty())
                                ? data.getBook().getTitle().trim()
                                : bookTitle;
                        if (!resolvedTitle.isEmpty()) {
                            bookTitle = resolvedTitle;
                            binding.tvLoadingBookTitle.setText(resolvedTitle);
                            binding.tvCoverCardTitle.setText(resolvedTitle);
                        }

                        BookContent apiContent = new BookContent();
                        apiContent.setBookId(bookId);
                        apiContent.setTitle(resolvedTitle);
                        List<Chapter> stubs = new ArrayList<>();
                        List<Chapter> serverChapters = data.getChapters();
                        for (int i = 0; i < serverChapters.size(); i++) {
                            Chapter sc = serverChapters.get(i);
                            Chapter stub = new Chapter();
                            stub.setChapterIndex(i);
                            String chTitle = (sc != null && sc.getTitle() != null && !sc.getTitle().trim().isEmpty())
                                    ? sc.getTitle().trim()
                                    : getString(R.string.chapter_numbered_format, i + 1);
                            stub.setTitle(chTitle);
                            stub.setParagraphs(new ArrayList<>());
                            stubs.add(stub);
                        }
                        apiContent.setChapters(stubs);

                        int safeChapterNum = Math.max(1, Math.min(targetChapterNumber, stubs.size()));
                        loadInitialApiChapter(apiContent, safeChapterNum, downloadError);
                        return;
                    }
                    showError(getString(R.string.book_loading_empty_title), getString(R.string.book_loading_empty_msg));
                    return;
                }

                String apiErr = extractHttpError(response);
                showError(getString(R.string.book_loading_server_read_failed), buildServerErrorText(apiErr, downloadError));
            }

            @Override
            public void onFailure(@NonNull Call<BookChaptersResponse> call, @NonNull Throwable t) {
                if (isCancelled || isFinishing() || isDestroyed()) return;
                String netErr = t.getMessage() != null ? t.getMessage() : getString(R.string.network_error);
                showError(getString(R.string.server_connection_error), buildServerErrorText(netErr, downloadError));
            }
        });
    }

    private void loadInitialApiChapter(BookContent apiContent, int chapterNumber, String downloadError) {
        postStatus(getString(R.string.book_loading_chapter, chapterNumber), getString(R.string.book_loading_first_chapter_hint));
        ApiClient.getApiService().getChapterContent(bookId, chapterNumber).enqueue(new Callback<>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChapterContentResponse> call,
                    @NonNull Response<ChapterContentResponse> response
            ) {
                if (isCancelled || isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    ChapterContentResponse.Data data = response.body().getData();
                    if (data != null) {
                        AppExecutors.getInstance().cpu().execute(() -> {
                            if (isCancelled) return;
                            int targetIdx = Math.max(0, chapterNumber - 1);
                            BookContent single = ApiChapterParser.parseChapter(BookLoadingActivity.this, bookId, bookTitle, targetIdx, data);
                            Chapter parsedChapter = (single.getChapters() != null && !single.getChapters().isEmpty())
                                    ? single.getChapters().get(0) : null;
                            if (parsedChapter == null) {
                                mainHandler.post(() -> showError(
                                        getString(R.string.book_loading_no_content_title),
                                        getString(R.string.book_loading_chapter_parse_failed, chapterNumber)
                                ));
                                return;
                            }
                            parsedChapter.setChapterIndex(targetIdx);
                            apiContent.getChapters().set(targetIdx, parsedChapter);
                            contentCache.putInMemory(bookId, apiContent);
                            onBookReady(apiContent);
                        });
                        return;
                    }
                }
                String apiErr = extractHttpError(response);
                showError(getString(R.string.book_loading_chapter_load_failed, chapterNumber), buildServerErrorText(apiErr, downloadError));
            }

            @Override
            public void onFailure(@NonNull Call<ChapterContentResponse> call, @NonNull Throwable t) {
                if (isCancelled || isFinishing() || isDestroyed()) return;
                String netErr = t.getMessage() != null ? t.getMessage() : getString(R.string.network_error);
                showError(getString(R.string.server_connection_error), buildServerErrorText(netErr, downloadError));
            }
        });
    }

    private void onBookReady(BookContent content) {
        if (isCancelled || hasNavigated) return;
        contentCache.putInMemory(bookId, content);
        if (bookId != -1) {
            AppExecutors.getInstance().io().execute(() -> bookRepository.cacheMetadataFromContent(bookId, content));
        }

        if (com.example.group12.parser.EpubContentParser.isUsableTitle(content.getTitle())) {
            bookTitle = content.getTitle().trim();
        }
        if (com.example.group12.parser.EpubContentParser.isUsableAuthor(content.getAuthor())) {
            bookAuthor = content.getAuthor().trim();
        }
        if (content.getCoverImagePath() != null
                && !content.getCoverImagePath().trim().isEmpty()
                && (BookCoverHelper.resolveGlideModel(bookCoverPath) == null
                || !BookCoverHelper.isRemoteHttpUrl(bookCoverPath))) {
            bookCoverPath = content.getCoverImagePath().trim();
        }

        long elapsed = System.currentTimeMillis() - startedAtMs;
        long delayMs = Math.max(0L, MIN_LOADING_DISPLAY_MS - elapsed);

        mainHandler.postDelayed(() -> {
            if (isCancelled || hasNavigated || isFinishing() || isDestroyed()) return;
            hasNavigated = true;

            if (BookCoverHelper.resolveGlideModel(bookCoverPath) != null) {
                applyCoverImage(bookCoverPath);
            }

            Intent readerIntent = new Intent(BookLoadingActivity.this, ReaderActivity.class);
            if (getIntent().getExtras() != null) {
                readerIntent.putExtras(getIntent().getExtras());
            }
            readerIntent.putExtra("book_id", bookId);
            readerIntent.putExtra("bookId", bookId);
            if (!bookTitle.isEmpty()) {
                readerIntent.putExtra("book_title", bookTitle);
            }
            if (!bookAuthor.isEmpty()) {
                readerIntent.putExtra("book_author", bookAuthor);
            }
            if (!bookCoverPath.isEmpty()) {
                readerIntent.putExtra("book_cover_path", bookCoverPath);
            }
            startActivity(readerIntent);
            applyFadeTransition();
            finish();
        }, delayMs);
    }

    @SuppressWarnings("deprecation")
    private void applyFadeTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out);
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
    }

    private void postStatus(String status, String hint) {
        mainHandler.post(() -> {
            if (isCancelled || isFinishing() || isDestroyed()) return;
            showLoading(status, hint);
        });
    }

    private void showLoading(String status, String hint) {
        if (binding == null) return;
        binding.layoutLoadingProgress.setVisibility(View.VISIBLE);
        binding.layoutLoadingError.setVisibility(View.GONE);
        binding.tvLoadingStatus.setText(status);
        binding.tvLoadingSubHint.setText(hint);
    }

    private void showError(String title, String detail) {
        if (binding == null || isCancelled || isFinishing() || isDestroyed()) return;
        binding.layoutLoadingProgress.setVisibility(View.GONE);
        binding.layoutLoadingError.setVisibility(View.VISIBLE);
        binding.tvErrorTitle.setText(title != null ? title : getString(R.string.book_loading_error_title));
        binding.tvErrorMessage.setText(detail != null ? detail : "");
    }

    private void cancelAndFinish() {
        isCancelled = true;
        mainHandler.removeCallbacksAndMessages(null);
        finish();
    }

    @Override
    protected void onDestroy() {
        isCancelled = true;
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private String extractHttpError(Response<?> response) {
        if (response == null) return getString(R.string.unknown_error);
        String body = "";
        try {
            if (response.errorBody() != null) {
                body = response.errorBody().string();
            }
        } catch (Exception ignored) {
        }
        return BookRepository.extractServerErrorMessage(response.code(), body);
    }

    private String buildServerErrorText(String apiError, String downloadError) {
        StringBuilder sb = new StringBuilder(getString(R.string.book_loading_server_error_prefix));
        if (apiError != null && !apiError.isEmpty()) {
            sb.append(getString(R.string.book_loading_api_chapter_label)).append(apiError).append("\n");
        }
        if (downloadError != null && !downloadError.isEmpty()) {
            sb.append(getString(R.string.book_loading_download_epub_label)).append(downloadError);
        }
        return sb.toString().trim();
    }
}
