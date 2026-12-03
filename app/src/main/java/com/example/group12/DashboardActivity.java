package com.example.group12;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.RecentBookAdapter;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import com.example.group12.databinding.ActivityDashboardBinding;

public class DashboardActivity extends AppCompatActivity {

    private RecentBookAdapter recentBookAdapter;
    private BooksApi booksApi;

    private ActivityDashboardBinding binding;

    private RecentBookAdapter mostReadBookAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Khởi tạo API và Adapter sách mới
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        booksApi = ApiClient.getClient().create(BooksApi.class);

        recentBookAdapter = new RecentBookAdapter(book -> {
            Intent intent = new Intent(
                    DashboardActivity.this,
                    ReaderActivity.class
            );

            intent.putExtra("bookId", book.getBookID());
            startActivity(intent);
        });

        binding.rvRecentBooks.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        );

        binding.rvRecentBooks.setAdapter(recentBookAdapter);

        // Khởi tạo Adapter sách được đọc nhiều nhất
        mostReadBookAdapter = new RecentBookAdapter(book -> {
            Intent intent = new Intent(
                    DashboardActivity.this,
                    ReaderActivity.class
            );

            intent.putExtra("bookId", book.getBookID());
            startActivity(intent);
        });

        binding.rvMostReadBooks.setLayoutManager(
                new LinearLayoutManager(
                        this,
                        LinearLayoutManager.HORIZONTAL,
                        false
                )
        );

        binding.rvMostReadBooks.setAdapter(mostReadBookAdapter);

        // Tải sách mới từ Backend
        fetchRecentBooks(token);
        // Tải sách được đọc nhiều nhất từ Backend
        fetchMostReadBooks(token);

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Avatar -> Trang cá nhân
        binding.imgAvatar.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, ProfileActivity.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
            finish();
        });

        // Ô Tìm Kiếm -> Mở SearchActivity
        binding.edtSearch.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, SearchActivity.class);
            startActivity(intent);
        });
        binding.edtSearch.setFocusable(false);
        binding.edtSearch.setClickable(true);

        // Thẻ Nghe Âm Thanh / Sách Nói
        binding.cardAudio.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, AudioPlayerActivity.class);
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

        // Thẻ Streak & Thống kê -> Mở StreakActivity
        binding.cardStreak.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, StreakActivity.class);
            startActivity(intent);
        });

        // Thẻ Lịch sử đọc -> Mở ReadingHistoryActivity
        binding.cardReadingHistory.setOnClickListener(v -> {
            Intent intent = new Intent(
                    DashboardActivity.this,
                    ReadingHistoryActivity.class
            );
            startActivity(intent);
        });

        // Gợi ý sách AI -> Mở BookDetailActivity
        binding.cardRec1.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, BookDetailActivity.class);
            startActivity(intent);
        });

        binding.cardRec2.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, BookDetailActivity.class);
            startActivity(intent);
        });

        binding.cardRec3.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, BookDetailActivity.class);
            startActivity(intent);
        });

        // Thanh điều hướng dưới cùng (Bottom Navigation)
        binding.navHome.setOnClickListener(v -> {
            // Đang ở Trang chủ
        });

        binding.navLibrary.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, LibraryActivity.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
            finish();
        });

        binding.navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(DashboardActivity.this, ProfileActivity.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
            finish();
        });
    }

    private void fetchRecentBooks(String token) {

        if (token == null || token.isEmpty()) {
            return;
        }

        booksApi.getRecentBooks("Bearer " + token)
                .enqueue(new Callback<BooksResponse>() {

                    @Override
                    public void onResponse(
                            Call<BooksResponse> call,
                            Response<BooksResponse> response
                    ) {
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess()) {

                            List<Book> books = response.body().getData();

                            if (books != null && !books.isEmpty()) {

                                // Chỉ hiển thị tối đa 5 sách
                                if (books.size() > 5) {
                                    books = books.subList(0, 5);
                                }

                                recentBookAdapter.setBooks(books);
                                binding.tvRecentEmpty.setVisibility(View.GONE);

                            } else {
                                binding.tvRecentEmpty.setVisibility(View.VISIBLE);
                            }

                        } else {
                            Log.e("RecentBooks", "API Error: " + response.code());
                            binding.tvRecentEmpty.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<BooksResponse> call,
                            Throwable t
                    ) {
                        Log.e("RecentBooks", "Connection error", t);
                        binding.tvRecentEmpty.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void fetchMostReadBooks(String token) {

        if (token == null || token.isEmpty()) {
            return;
        }

        booksApi.getMostReadBooks("Bearer " + token)
                .enqueue(new Callback<BooksResponse>() {

                    @Override
                    public void onResponse(
                            Call<BooksResponse> call,
                            Response<BooksResponse> response
                    ) {
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess()) {

                            List<Book> books = response.body().getData();

                            if (books != null && !books.isEmpty()) {

                                // Chi hien thi toi da 5 sach
                                if (books.size() > 5) {
                                    books = books.subList(0, 5);
                                }

                                mostReadBookAdapter.setBooks(books);

                                binding.tvMostReadEmpty.setVisibility(View.GONE);

                            } else {
                                binding.tvMostReadEmpty.setVisibility(View.VISIBLE);
                            }

                        } else {
                            Log.e(
                                    "MostReadBooks",
                                    "API Error: " + response.code()
                            );

                            binding.tvMostReadEmpty.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<BooksResponse> call,
                            Throwable t
                    ) {
                        Log.e("MostReadBooks", "Connection error", t);

                        binding.tvMostReadEmpty.setVisibility(View.VISIBLE);
                    }
                });
    }
}
