package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.group12.api.ApiClient;
import com.example.group12.repository.BookRepository;

import java.io.File;
import com.example.group12.databinding.ActivityBookDetailBinding;
import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.Chapter;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.BookCoverHelper;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookDetailActivity extends BaseActivity {

    private ActivityBookDetailBinding binding;
    private boolean isFavorite = false;
    private int bookId = -1;
    private String bookTitle = "";
    private String bookAuthor = "";
    private String bookDescription = "";
    private String initialIntentTitle = "";
    private String initialIntentAuthor = "";
    private String bookEpubPath = "";
    private Long bookEpubSizeBytes = null;
    private String bookCoverPath = "";
    private SharedPreferences favPrefs;
    private boolean skipNextResumeRefresh = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.nestedScrollView,
                binding.bottomBarContainer,
                false
        );

        favPrefs = getSharedPreferences("favorite_books_prefs", Context.MODE_PRIVATE);

        // Nhận dữ liệu Tên sách, Tác giả, Category, Description, ID từ Intent
        bookId = getIntent().getIntExtra("book_id", getIntent().getIntExtra("bookId", -1));
        bookTitle = getIntent().getStringExtra("book_title");
        bookAuthor = getIntent().getStringExtra("book_author");
        initialIntentTitle = bookTitle != null ? bookTitle : "";
        initialIntentAuthor = bookAuthor != null ? bookAuthor : "";
        bookEpubPath = getIntent().getStringExtra("book_epub_path");
        long rawEpubSize = getIntent().getLongExtra("book_epub_size", -1L);
        bookEpubSizeBytes = rawEpubSize > 0L ? rawEpubSize : null;
        bookCoverPath = getIntent().getStringExtra("book_cover_path");
        String category = getIntent().getStringExtra("book_category");
        String description = getIntent().getStringExtra("book_description");

        if (bookTitle != null && !bookTitle.isEmpty()) {
            binding.tvBookTitle.setText(bookTitle);
            binding.tvBookCoverTitle.setText(bookTitle);
        }
        if (bookAuthor != null && !bookAuthor.isEmpty()) {
            binding.tvBookAuthor.setText(bookAuthor);
        }
        if (category != null && !category.isEmpty()) {
            binding.tvBookCategory.setText(category);
        }
        if (com.example.group12.parser.EpubContentParser.isUsableDescription(description)) {
            bookDescription = description.trim();
            binding.tvBookDescription.setText(bookDescription);
        } else {
            bookDescription = "";
            binding.tvBookDescription.setText(R.string.book_detail_no_description);
        }

        BookCoverHelper.loadCoverInto(binding.imgBookCover, binding.tvBookCoverTitle, bookTitle, bookCoverPath);

        // Tải trạng thái yêu thích đã lưu
        if (bookId != -1) {
            isFavorite = favPrefs.getBoolean("fav_" + bookId, false);
            updateFavoriteIcon();
        }

        // Tải danh sách chương chi cho sach server (bookId > 0) va đồng bộ/tải EPUB tuần tự
        if (bookId > 0) {
            loadBookChapters(bookId);
        }
        if (bookId != -1) {
            skipNextResumeRefresh = true;
            loadMetadataAndEnsureEpub(bookId);
        }

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Nút Yêu thích (Tim)
        binding.btnFavorite.setOnClickListener(v -> {
            isFavorite = !isFavorite;
            if (bookId != -1) {
                favPrefs.edit().putBoolean("fav_" + bookId, isFavorite).apply();
            }
            updateFavoriteIcon();
            Toast.makeText(
                    this,
                    getString(isFavorite ? R.string.book_detail_favorite_added : R.string.book_detail_favorite_removed),
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Nút Đọc sách ngay -> Chuyển sang màn hình loading với nền ảnh bìa sách
        binding.btnReadNow.setOnClickListener(v -> {
            Intent intent = new Intent(BookDetailActivity.this, BookLoadingActivity.class);
            if (bookId != -1) intent.putExtra("bookId", bookId);
            intent.putExtra("book_title", bookTitle);
            if (bookAuthor != null && !bookAuthor.isEmpty()) {
                intent.putExtra("book_author", bookAuthor);
            }
            if (bookEpubPath != null && !bookEpubPath.isEmpty()) {
                intent.putExtra("book_epub_path", bookEpubPath);
            }
            if (bookEpubSizeBytes != null && bookEpubSizeBytes > 0L) {
                intent.putExtra("book_epub_size", bookEpubSizeBytes);
            }
            if (bookCoverPath != null && !bookCoverPath.isEmpty()) {
                intent.putExtra("book_cover_path", bookCoverPath);
            }
            startActivity(intent);
        });

        // Click các chương sách -> Chuyển sang ReaderActivity
        binding.layoutChapter1.setOnClickListener(v -> openReaderAtChapter(1, binding.tvChapter1Title.getText().toString()));
        binding.layoutChapter2.setOnClickListener(v -> openReaderAtChapter(2, binding.tvChapter2Title.getText().toString()));
        binding.layoutChapter3.setOnClickListener(v -> openReaderAtChapter(3, binding.tvChapter3Title.getText().toString()));

        // Nút Nghe Audio -> Chuyển sang AudioPlayerActivity
        binding.btnListenAudio.setOnClickListener(v -> {
            Intent intent = new Intent(BookDetailActivity.this, AudioPlayerActivity.class);
            if (bookId != -1) intent.putExtra("bookId", bookId);
            intent.putExtra("book_title", bookTitle);
            intent.putExtra("book_author", bookAuthor);
            startActivity(intent);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (skipNextResumeRefresh) {
            skipNextResumeRefresh = false;
        } else if (bookId != -1) {
            resolveAndLoadCachedMetadata(bookId);
        }
    }

    private void loadMetadataAndEnsureEpub(int id) {
        AppExecutors.getInstance().io().execute(() -> {
            BookRepository repo = BookRepository.getInstance(getApplicationContext());
            boolean invalidated = id > 0 && repo.syncServerBookFingerprint(id, bookEpubPath, bookEpubSizeBytes);
            BookRepository.CachedEpubMetadata meta = repo.ensureMetadataExtractedFromEpub(id);
            String fallbackCover = meta != null && !meta.coverPath.isEmpty()
                    ? meta.coverPath
                    : repo.getCachedCoverPath(id);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (invalidated && !BookCoverHelper.isRemoteHttpUrl(bookCoverPath)) {
                    bookCoverPath = "";
                }
                applyExtractedMetadataToUi(meta, fallbackCover);
            });

            if (id > 0 && !repo.isEpubDownloaded(id)) {
                repo.downloadEpub(id, bookEpubPath, bookEpubSizeBytes, new BookRepository.DownloadCallback() {
                    @Override
                    public void onSuccess(File file) {
                        BookRepository.CachedEpubMetadata updatedMeta = repo.ensureMetadataExtractedFromEpub(id);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            applyExtractedMetadataToUi(updatedMeta, updatedMeta != null ? updatedMeta.coverPath : null);
                        });
                    }

                    @Override
                    public void onError(String message) {}
                });
            }
        });
    }

    private void resolveAndLoadCachedMetadata(int id) {
        AppExecutors.getInstance().io().execute(() -> {
            BookRepository repo = BookRepository.getInstance(getApplicationContext());
            boolean invalidated = id > 0 && repo.syncServerBookFingerprint(id, bookEpubPath, bookEpubSizeBytes);
            BookRepository.CachedEpubMetadata meta = repo.ensureMetadataExtractedFromEpub(id);
            String fallbackCover = meta != null && !meta.coverPath.isEmpty()
                    ? meta.coverPath
                    : repo.getCachedCoverPath(id);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (invalidated && !BookCoverHelper.isRemoteHttpUrl(bookCoverPath)) {
                    bookCoverPath = "";
                }
                applyExtractedMetadataToUi(meta, fallbackCover);
            });
        });
    }

    private void applyExtractedMetadataToUi(BookRepository.CachedEpubMetadata meta, String fallbackCover) {
        boolean coverNeedsReload = false;
        if (meta != null) {
            boolean hasUsableEpubTitle = com.example.group12.parser.EpubContentParser.isUsableTitle(meta.title);
            boolean titleMismatch = hasUsableEpubTitle
                    && com.example.group12.parser.EpubContentParser.isUsableTitle(initialIntentTitle)
                    && !BookRepository.areMetadataTextsRoughlyRelated(initialIntentTitle, meta.title);
            boolean authorMismatch = !hasUsableEpubTitle
                    && com.example.group12.parser.EpubContentParser.isUsableAuthor(meta.author)
                    && com.example.group12.parser.EpubContentParser.isUsableAuthor(initialIntentAuthor)
                    && !BookRepository.areMetadataTextsRoughlyRelated(initialIntentAuthor, meta.author);

            if (hasUsableEpubTitle) {
                bookTitle = meta.title;
                binding.tvBookTitle.setText(bookTitle);
                binding.tvBookCoverTitle.setText(bookTitle);
            }
            if (com.example.group12.parser.EpubContentParser.isUsableAuthor(meta.author)) {
                bookAuthor = meta.author;
                binding.tvBookAuthor.setText(bookAuthor);
            }
            if (!meta.joinedGenres.isEmpty()) {
                binding.tvBookCategory.setText(meta.joinedGenres);
            }
            if (com.example.group12.parser.EpubContentParser.isUsableDescription(meta.description)) {
                bookDescription = meta.description;
                binding.tvBookDescription.setText(bookDescription);
            } else if (titleMismatch || authorMismatch) {
                bookDescription = "";
                binding.tvBookDescription.setText(R.string.book_detail_no_description);
            } else if (bookDescription.isEmpty()) {
                binding.tvBookDescription.setText(R.string.book_detail_no_description);
            }
        }
        String candidateCover = (meta != null && !meta.coverPath.isEmpty()) ? meta.coverPath : fallbackCover;
        boolean currentValid = BookCoverHelper.resolveGlideModel(bookCoverPath) != null;
        boolean currentRemote = BookCoverHelper.isRemoteHttpUrl(bookCoverPath);
        if (candidateCover != null && !candidateCover.isEmpty()
                && BookCoverHelper.resolveGlideModel(candidateCover) != null) {
            if (!currentValid || !currentRemote) {
                bookCoverPath = candidateCover;
                coverNeedsReload = true;
            }
        } else if (!currentValid) {
            bookCoverPath = "";
            coverNeedsReload = true;
        }
        if (coverNeedsReload) {
            BookCoverHelper.loadCoverInto(binding.imgBookCover, binding.tvBookCoverTitle, bookTitle, bookCoverPath);
        } else if (meta != null && com.example.group12.parser.EpubContentParser.isUsableTitle(meta.title)) {
            binding.tvBookCoverTitle.setText(bookTitle != null ? bookTitle : "");
        }
    }

    private void updateFavoriteIcon() {
        binding.btnFavorite.setImageResource(
                isFavorite ? R.drawable.ic_favorite : R.drawable.ic_favorite_border
        );
    }

    private void openReaderAtChapter(int chapterNumber, String chapterTitle) {
        Intent intent = new Intent(BookDetailActivity.this, BookLoadingActivity.class);
        if (bookId != -1) intent.putExtra("bookId", bookId);
        intent.putExtra("book_title", bookTitle);
        if (bookAuthor != null && !bookAuthor.isEmpty()) {
            intent.putExtra("book_author", bookAuthor);
        }
        if (bookEpubPath != null && !bookEpubPath.isEmpty()) {
            intent.putExtra("book_epub_path", bookEpubPath);
        }
        if (bookEpubSizeBytes != null && bookEpubSizeBytes > 0L) {
            intent.putExtra("book_epub_size", bookEpubSizeBytes);
        }
        if (bookCoverPath != null && !bookCoverPath.isEmpty()) {
            intent.putExtra("book_cover_path", bookCoverPath);
        }
        intent.putExtra("chapter_number", chapterNumber);
        intent.putExtra("chapter_title", chapterTitle);
        startActivity(intent);
    }

    private void loadBookChapters(int id) {
        ApiClient.getApiService().getBookChapters(id).enqueue(new Callback<BookChaptersResponse>() {
            @Override
            public void onResponse(Call<BookChaptersResponse> call, Response<BookChaptersResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getChapters() != null) {
                        List<Chapter> chapters = data.getChapters();
                        int size = chapters.size();

                        if (size >= 1) {
                            binding.tvChapter1Title.setText(getString(R.string.chapter_numbered_title_format, 1, chapters.get(0).getTitle()));
                            binding.layoutChapter1.setVisibility(View.VISIBLE);
                        }
                        if (size >= 2) {
                            binding.tvChapter2Title.setText(getString(R.string.chapter_numbered_title_format, 2, chapters.get(1).getTitle()));
                            binding.layoutChapter2.setVisibility(View.VISIBLE);
                        } else {
                            binding.layoutChapter2.setVisibility(View.GONE);
                        }
                        if (size >= 3) {
                            binding.tvChapter3Title.setText(getString(R.string.chapter_numbered_title_format, 3, chapters.get(2).getTitle()));
                            binding.layoutChapter3.setVisibility(View.VISIBLE);
                        } else {
                            binding.layoutChapter3.setVisibility(View.GONE);
                        }
                    }
                }
            }

            @Override
            public void onFailure(Call<BookChaptersResponse> call, Throwable t) {
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("state_is_favorite", isFavorite);
        outState.putInt("state_book_id", bookId);
    }
}
