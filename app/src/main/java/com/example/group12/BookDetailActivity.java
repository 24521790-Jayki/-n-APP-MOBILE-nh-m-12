package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.api.ApiClient;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.metadata.MetadataReviewDialog;
import com.example.group12.repository.BookRepository;

import java.io.File;
import com.example.group12.databinding.ActivityBookDetailBinding;
import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.Chapter;
import com.example.group12.util.WindowInsetsHelper;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookDetailActivity extends AppCompatActivity {

    private ActivityBookDetailBinding binding;
    private boolean isFavorite = false;
    private int bookId = -1;
    private String bookTitle = "";
    private String bookAuthor = "";
    private String bookEpubPath = "";
    private SharedPreferences favPrefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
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
        bookEpubPath = getIntent().getStringExtra("book_epub_path");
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
        if (description != null && !description.isEmpty()) {
            binding.tvBookDescription.setText(description);
        }

        // Tải trạng thái yêu thích đã lưu
        if (bookId != -1) {
            isFavorite = favPrefs.getBoolean("fav_" + bookId, false);
            updateFavoriteIcon();
        }

        // Tải danh sách chương chi cho sach server (bookId > 0)
        if (bookId > 0) {
            loadBookChapters(bookId);
            preloadEpubCache(bookId);
        }

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Long click tên sách hoặc bấm nút Yêu thích long click để tìm thông tin sách trên Internet
        binding.tvBookTitle.setOnLongClickListener(v -> {
            triggerMetadataLookup();
            return true;
        });

        // Nút Yêu thích (Tim)
        binding.btnFavorite.setOnClickListener(v -> {
            isFavorite = !isFavorite;
            if (bookId != -1) {
                favPrefs.edit().putBoolean("fav_" + bookId, isFavorite).apply();
            }
            updateFavoriteIcon();
            Toast.makeText(
                    this,
                    isFavorite ? "Đã thêm vào danh sách yêu thích!" : "Đã bỏ khỏi danh sách yêu thích",
                    Toast.LENGTH_SHORT
            ).show();
        });

        // Nút Đọc sách ngay -> Chuyển sang ReaderActivity
        binding.btnReadNow.setOnClickListener(v -> {
            Intent intent = new Intent(BookDetailActivity.this, ReaderActivity.class);
            if (bookId != -1) intent.putExtra("bookId", bookId);
            intent.putExtra("book_title", bookTitle);
            if (bookEpubPath != null && !bookEpubPath.isEmpty()) {
                intent.putExtra("book_epub_path", bookEpubPath);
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

    private void triggerMetadataLookup() {
        BookEntity entity = new BookEntity();
        entity.setBookId(bookId);
        entity.setTitle(bookTitle);
        entity.setAuthor(bookAuthor);

        MetadataReviewDialog.show(this, entity, updated -> {
            if (updated.getTitle() != null) {
                bookTitle = updated.getTitle();
                binding.tvBookTitle.setText(bookTitle);
                binding.tvBookCoverTitle.setText(bookTitle);
            }
            if (updated.getAuthor() != null) {
                bookAuthor = updated.getAuthor();
                binding.tvBookAuthor.setText(bookAuthor);
            }
            if (updated.getDescription() != null) {
                binding.tvBookDescription.setText(updated.getDescription());
            }
        });
    }

    private void updateFavoriteIcon() {
        binding.btnFavorite.setImageResource(
                isFavorite ? R.drawable.ic_favorite : R.drawable.ic_favorite_border
        );
    }

    private void openReaderAtChapter(int chapterNumber, String chapterTitle) {
        Intent intent = new Intent(BookDetailActivity.this, ReaderActivity.class);
        if (bookId != -1) intent.putExtra("bookId", bookId);
        intent.putExtra("book_title", bookTitle);
        if (bookEpubPath != null && !bookEpubPath.isEmpty()) {
            intent.putExtra("book_epub_path", bookEpubPath);
        }
        intent.putExtra("chapter_number", chapterNumber);
        intent.putExtra("chapter_title", chapterTitle);
        startActivity(intent);
    }

    private void preloadEpubCache(int bookId) {
        if (bookId <= 0) return;
        new Thread(() -> {
            try {
                BookRepository repo = BookRepository.getInstance(this);
                if (!repo.isEpubDownloaded(bookId)) {
                    repo.downloadEpub(bookId, bookEpubPath, new BookRepository.DownloadCallback() {
                        @Override
                        public void onSuccess(File file) {}

                        @Override
                        public void onError(String message) {}
                    });
                }
            } catch (Exception ignored) {
            }
        }).start();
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
                            binding.tvChapter1Title.setText("Chương 1: " + chapters.get(0).getTitle());
                            binding.layoutChapter1.setVisibility(View.VISIBLE);
                        }
                        if (size >= 2) {
                            binding.tvChapter2Title.setText("Chương 2: " + chapters.get(1).getTitle());
                            binding.layoutChapter2.setVisibility(View.VISIBLE);
                        } else {
                            binding.layoutChapter2.setVisibility(View.GONE);
                        }
                        if (size >= 3) {
                            binding.tvChapter3Title.setText("Chương 3: " + chapters.get(2).getTitle());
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
