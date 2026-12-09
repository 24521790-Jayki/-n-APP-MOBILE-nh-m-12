package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityDashboardBinding;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.BookCoverHelper;
import com.example.group12.util.BottomNavHelper;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DashboardActivity extends BaseActivity {

    @Override
    protected boolean isDarkStatusBarHeader() {
        return true;
    }

    private ActivityDashboardBinding binding;
    private SessionManager sessionManager;
    private final List<Book> recommendedBooks = new ArrayList<>();
    private BookRepository repository;
    private boolean skipNextResumeFetch = false;
    private int recommendedFetchSeq = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        repository = BookRepository.getInstance(this);

        applyStandardInsets(
                binding.getRoot(),
                binding.topHeader,
                binding.scrollContent,
                binding.bottomNavContainer,
                true
        );
        applyStatusBarScrim(binding.statusBarScrim);

        // Hiển thị tên người dùng
        String fullName = sessionManager.getFullName();
        if (fullName != null && !fullName.trim().isEmpty()) {
            binding.tvGreeting.setText(getString(R.string.dashboard_greeting_format, fullName));
        }

        // Avatar -> Trang cá nhân
        binding.imgAvatar.setOnClickListener(v ->
                BottomNavHelper.navigateTo(DashboardActivity.this, R.id.navHome, R.id.navProfile));

        // Ô Tìm Kiếm -> Mở SearchActivity
        binding.edtSearch.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, SearchActivity.class);
            startActivity(intent);
        });
        binding.edtSearch.setFocusable(false);
        binding.edtSearch.setClickable(true);

        // Thẻ Nghe Âm Thanh / Sách Nói -> Mở Thư viện Audio
        binding.cardAudio.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, AudioLibraryActivity.class);
            startActivity(intent);
        });

        // Thẻ Tải Sách Lên
        binding.cardUpload.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, UploadBookActivity.class);
            startActivity(intent);
        });

        // Thẻ Thư Viện Ngoại Tuyến (Offline)
        binding.cardOffline.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, OfflineLibraryActivity.class);
            startActivity(intent);
        });

        // Thẻ Thời gian đọc hôm nay -> Mở ReadingTimeActivity
        binding.cardReadingTime.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, ReadingTimeActivity.class);
            startActivity(intent);
        });
        
        // Thẻ Lịch sử đọc (grid) -> Mở ReadingHistoryActivity
        binding.cardReadingTimeStats.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, ReadingHistoryActivity.class);
            startActivity(intent);
        });

        // Tải danh sách sách gợi ý từ Backend
        skipNextResumeFetch = true;
        fetchRecommendedBooks();
        
        // Load today's reading time
        loadTodayReadingTime();

        // Gợi ý sách AI -> Mở BookDetailActivity
        binding.cardRec1.setOnClickListener(v -> openBookDetail(0));
        binding.cardRec2.setOnClickListener(v -> openBookDetail(1));
        binding.cardRec3.setOnClickListener(v -> openBookDetail(2));

        // Chỉ báo chấm: cập nhật theo cuộn, tự ẩn khi không cuộn được
        binding.hsvRecommendations.setOnScrollChangeListener(
                (View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) -> updateDotsIndicator());
        binding.hsvRecommendations.post(this::updateDotsIndicator);

        // Thanh điều hướng dưới cùng (Bottom Navigation)
        // Xem tất cả gợi ý -> mở Tủ sách
        binding.tvSeeAllAi.setOnClickListener(v ->
                BottomNavHelper.navigateTo(DashboardActivity.this, R.id.navHome, R.id.navLibrary));

        BottomNavHelper.setup(
                this,
                binding.bottomNav,
                R.id.navHome,
                binding.bottomNavContainer,
                binding.scrollContent,
                binding.statusBarScrim
        );

        com.example.group12.ui.audio.GlobalAudioMiniBarHelper.attach(this, binding.getRoot());

        updateAdminUploadCardVisibility();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAdminUploadCardVisibility();
        if (skipNextResumeFetch) {
            skipNextResumeFetch = false;
        } else {
            fetchRecommendedBooks();
        }
    }

    private void updateAdminUploadCardVisibility() {
        boolean isAdmin = sessionManager != null && sessionManager.isAdmin();
        binding.cardUpload.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        ViewGroup.LayoutParams lp = binding.cardAudio.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMarginEnd(isAdmin ? dp(6) : 0);
            binding.cardAudio.setLayoutParams(lp);
        }
    }

    private void loadTodayReadingTime() {
        repository.getTodayReadingTimeLive().observe(this, durationMs -> {
            long duration = (durationMs != null) ? durationMs : 0L;
            binding.tvTodayReadingTime.setText(formatDuration(duration));
        });
    }

    private String formatDuration(long durationMs) {
        if (durationMs <= 0) return getString(R.string.duration_zero_min);

        long hours = durationMs / (1000 * 60 * 60);
        long minutes = (durationMs / (1000 * 60)) % 60;

        if (hours > 0) {
            return getString(R.string.duration_hours_minutes, hours, minutes);
        } else if (minutes > 0) {
            return getString(R.string.duration_minutes, minutes);
        } else {
            return getString(R.string.duration_less_than_one_min);
        }
    }

    private void openBookDetail(int index) {
        Intent intent = new Intent(DashboardActivity.this, BookDetailActivity.class);
        if (index < recommendedBooks.size()) {
            Book book = recommendedBooks.get(index);
            intent.putExtra("book_id", book.getBookID());
            intent.putExtra("book_title", book.getTitle());
            intent.putExtra("book_author", book.getAuthor());
            intent.putExtra("book_category", book.getCategoryName());
            intent.putExtra("book_description", book.getDescription());
            if (book.getEpubStoragePath() != null && !book.getEpubStoragePath().isEmpty()) {
                intent.putExtra("book_epub_path", book.getEpubStoragePath());
            }
            if (book.getEpubSizeBytes() != null && book.getEpubSizeBytes() > 0L) {
                intent.putExtra("book_epub_size", book.getEpubSizeBytes());
            }
            if (book.getCoverImagePath() != null && !book.getCoverImagePath().trim().isEmpty()) {
                intent.putExtra("book_cover_path", book.getCoverImagePath());
            }
        }
        startActivity(intent);
    }

    private void fetchRecommendedBooks() {
        String token = sessionManager.getToken();
        if (token == null || token.isEmpty()) return;

        final int seq = ++recommendedFetchSeq;
        BooksApi booksApi = ApiClient.getClient().create(BooksApi.class);
        booksApi.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {
            @Override
            public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                if (seq != recommendedFetchSeq) return;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    List<Book> books = response.body().getData();
                    if (books != null && !books.isEmpty()) {
                        recommendedBooks.clear();
                        recommendedBooks.addAll(books);
                        renderRecommendedBooks();
                        enrichAndRenderRecommendedCovers(seq);
                    }
                }
            }

            @Override
            public void onFailure(Call<BooksResponse> call, Throwable t) {
                // Keep default recommendation UI
            }
        });
    }

    private void renderRecommendedBooks() {
        if (binding == null || recommendedBooks.isEmpty()) return;
        String unknownAuthor = getString(R.string.unknown_author);
        Book b1 = recommendedBooks.get(0);
        binding.tvRec1Title.setText(b1.getTitle());
        binding.tvRec1Author.setText(b1.getAuthor() != null ? b1.getAuthor() : unknownAuthor);
        BookCoverHelper.loadCoverInto(binding.imgRec1Cover, binding.tvRec1Cover, b1.getTitle(), b1.getCoverImagePath());
        if (recommendedBooks.size() >= 2) {
            Book b2 = recommendedBooks.get(1);
            binding.tvRec2Title.setText(b2.getTitle());
            binding.tvRec2Author.setText(b2.getAuthor() != null ? b2.getAuthor() : unknownAuthor);
            BookCoverHelper.loadCoverInto(binding.imgRec2Cover, binding.tvRec2Cover, b2.getTitle(), b2.getCoverImagePath());
        }
        if (recommendedBooks.size() >= 3) {
            Book b3 = recommendedBooks.get(2);
            binding.tvRec3Title.setText(b3.getTitle());
            binding.tvRec3Author.setText(b3.getAuthor() != null ? b3.getAuthor() : unknownAuthor);
            BookCoverHelper.loadCoverInto(binding.imgRec3Cover, binding.tvRec3Cover, b3.getTitle(), b3.getCoverImagePath());
        }
    }

    private void enrichAndRenderRecommendedCovers(int seq) {
        final List<Book> snapshot = new ArrayList<>(recommendedBooks);
        AppExecutors.getInstance().io().execute(() -> {
            boolean updated = false;
            for (Book b : snapshot) {
                if (repository.enrichBookFromEpubCache(b)) {
                    updated = true;
                }
            }
            if (updated) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && seq == recommendedFetchSeq) {
                        renderRecommendedBooks();
                    }
                });
            }
        });
    }

    // Cap nhat chinh sach chấm: an khi khong cuon duoc, dong boi khi cuon
    private void updateDotsIndicator() {
        if (binding == null || binding.hsvRecommendations == null) return;
        View content = binding.hsvRecommendations.getChildAt(0);
        if (content == null) return;

        int viewport = binding.hsvRecommendations.getWidth();
        int contentWidth = content.getWidth();
        int maxScroll = Math.max(0, contentWidth - viewport);

        if (maxScroll <= 0) {
            // Khong vuot qua man hinh -> an han chi bao cho khoi gay hieu nham
            binding.dotsContainer.setVisibility(View.GONE);
            return;
        }

        binding.dotsContainer.setVisibility(View.VISIBLE);

        View[] dots = {binding.dotRec1, binding.dotRec2, binding.dotRec3};
        int dotCount = dots.length;
        int activeIndex = Math.round(
                ((float) binding.hsvRecommendations.getScrollX() / maxScroll) * (dotCount - 1));
        activeIndex = Math.max(0, Math.min(dotCount - 1, activeIndex));

        int activeColor = MaterialColors.getColor(
                binding.dotsContainer, androidx.appcompat.R.attr.colorPrimary);
        int inactiveColor = MaterialColors.getColor(
                binding.dotsContainer, com.google.android.material.R.attr.colorOutlineVariant);
        int activeWidth = dp(16);
        int inactiveWidth = dp(4);

        for (int i = 0; i < dotCount; i++) {
            View dot = dots[i];
            dot.setBackgroundTintList(ColorStateList.valueOf(i == activeIndex ? activeColor : inactiveColor));
            ViewGroup.LayoutParams lp = dot.getLayoutParams();
            if (lp != null) {
                lp.width = (i == activeIndex) ? activeWidth : inactiveWidth;
                dot.setLayoutParams(lp);
            }
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
