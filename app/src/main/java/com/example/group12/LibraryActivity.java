    package com.example.group12;
    
    import com.example.group12.api.SessionManager;
    
    import android.text.Editable;
    import android.text.TextWatcher;
    
    import android.content.Intent;
    import android.os.Bundle;
    import android.view.View;
    import android.widget.Toast;
    import android.os.Handler;
    import android.os.Looper;

    import java.util.ArrayList;
    import java.util.LinkedHashMap;
    import java.util.Map;
    
    import androidx.activity.EdgeToEdge;
    import androidx.annotation.NonNull;
    import androidx.appcompat.app.AppCompatActivity;
    import androidx.recyclerview.widget.GridLayoutManager;
    import androidx.recyclerview.widget.RecyclerView;
    import androidx.core.graphics.Insets;
    import androidx.core.view.ViewCompat;
    import androidx.core.view.WindowInsetsCompat;
    
    import com.example.group12.adapter.BookAdapter;
    import com.example.group12.api.ApiClient;
    import com.example.group12.api.Book;
    import com.example.group12.api.BooksApi;
    import com.example.group12.api.BooksResponse;
    import com.example.group12.databinding.ActivityLibraryBinding;
    
    import java.util.List;
    
    import retrofit2.Call;
    import retrofit2.Callback;
    import retrofit2.Response;
    
    public class LibraryActivity extends AppCompatActivity {
    
    private ActivityLibraryBinding binding;
        private BookAdapter bookAdapter;

        // Debounce tìm kiếm và kiểm soát các yêu cầu API
        private final Handler searchHandler = new Handler(Looper.getMainLooper());
        private int searchRequestId = 0;
        @Override

        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            EdgeToEdge.enable(this);
    
            binding = ActivityLibraryBinding.inflate(getLayoutInflater());
            setContentView(binding.getRoot());
    
            ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
    
        // Khoi tao danh sach sach
            setupRecyclerView();
    
        // Khoi tao chuc nang tim kiem
            setupSearch();
    
        // Tai danh sach sach tu Backend
            fetchBooks(++searchRequestId);
    
            // Nút Lọc (Filter) -> Cài đặt thư viện Pop-up
            binding.btnFilter.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        LibrarySettingsActivity.class
                );
                startActivity(intent);
                overridePendingTransition(
                        android.R.anim.fade_in,
                        android.R.anim.fade_out
                );
            });
    
            // Sort
            binding.btnSort.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        LibrarySortActivity.class
                );
                startActivity(intent);
                overridePendingTransition(
                        android.R.anim.fade_in,
                        android.R.anim.fade_out
                );
            });
    
            // Upload
            binding.btnUploadBook.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        UploadBookActivity.class
                );
                startActivity(intent);
            });
    
            // Audio
            binding.btnChipAudio.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        AudioLibraryActivity.class
                );
                startActivity(intent);
            });
    
            // Offline
            binding.btnChipOffline.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        OfflineLibraryActivity.class
                );
                startActivity(intent);
            });
    
            // Community
            binding.btnChipCommunity.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        CommunityLibraryActivity.class
                );
                startActivity(intent);
            });
    
            binding.btnScrollTop.setOnClickListener(v -> binding.recyclerBooks.smoothScrollToPosition(0));
    
            // Lắng nghe sự kiện cuộn để ẩn/hiện nút Upload và nút ScrollTop
            binding.recyclerBooks.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    super.onScrolled(recyclerView, dx, dy);
                    if (dy > 8) {
                        // Cuộn xuống -> Ẩn nút
                        binding.btnUploadBook.setVisibility(View.GONE);
                        binding.btnScrollTop.setVisibility(View.GONE);
                    } else if (dy < -8) {
                        // Cuộn lên -> Hiện nút
                        binding.btnUploadBook.setVisibility(View.VISIBLE);
                        binding.btnScrollTop.setVisibility(View.VISIBLE);
                    }
                }
            });
    
            // Thanh điều hướng dưới cùng (Bottom navigation)
            binding.navHome.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        DashboardActivity.class
                );
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
    
            binding.navLibrary.setOnClickListener(v -> {
                // Dang o man hinh Library
            });
    
            binding.navProfile.setOnClickListener(v -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        ProfileActivity.class
                );
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

    // Cau hinh chuc nang tim kiem sach
    // Tim kiem sach tu Backend
    private void setupSearch() {
        binding.etSearchBook.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(
                    CharSequence s,
                    int start,
                    int count,
                    int after
            ) {
            }

            @Override
            public void onTextChanged(
                    CharSequence s,
                    int start,
                    int before,
                    int count
            ) {
                String keyword = s.toString().trim();

                // Huy yeu cau tim kiem dang cho
                searchHandler.removeCallbacksAndMessages(null);

                // Tang ID de bo qua ket qua cua yeu cau cu
                int currentRequestId = ++searchRequestId;

                // Cho nguoi dung nhap xong 500ms moi goi API
                searchHandler.postDelayed(() -> {
                    if (keyword.isEmpty()) {
                        fetchBooks(currentRequestId);
                    } else {
                        searchBooks(keyword, currentRequestId);
                    }
                }, 500);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

        // Tim sach theo ten va tac gia
        private void searchBooks(String keyword, int currentRequestId) {

            SessionManager sessionManager = new SessionManager(this);
            String token = sessionManager.getToken();

            if (token == null || token.isEmpty()) {
                Toast.makeText(
                        this,
                        "Vui long dang nhap lai",
                        Toast.LENGTH_LONG
                ).show();
                return;
            }

            BooksApi booksApi = ApiClient.getClient()
                    .create(BooksApi.class);

            SearchState state = new SearchState();

            // Tim theo ten sach
            booksApi.searchBooks(
                    "Bearer " + token,
                    keyword,
                    null
            ).enqueue(new Callback<BooksResponse>() {

                @Override
                public void onResponse(
                        Call<BooksResponse> call,
                        Response<BooksResponse> response
                ) {
                    handleSearchResponse(response, state, currentRequestId);
                }

                @Override
                public void onFailure(
                        Call<BooksResponse> call,
                        Throwable t
                ) {
                    handleSearchFailure(state, currentRequestId);
                }
            });

            // Tim theo ten tac gia
            booksApi.searchBooks(
                    "Bearer " + token,
                    null,
                    keyword
            ).enqueue(new Callback<BooksResponse>() {

                @Override
                public void onResponse(
                        Call<BooksResponse> call,
                        Response<BooksResponse> response
                ) {
                    handleSearchResponse(response, state, currentRequestId);
                }

                @Override
                public void onFailure(
                        Call<BooksResponse> call,
                        Throwable t
                ) {
                    handleSearchFailure(state, currentRequestId);
                }
            });
        }

        // Luu ket qua tim kiem
        private static class SearchState {
            List<Book> books = new ArrayList<>();
            int completedRequests = 0;
            boolean hasError = false;
        }

        // Xu ly ket qua cua tung API
        private void handleSearchResponse(
                Response<BooksResponse> response,
                SearchState state,
                int currentRequestId
        ) {
            if (currentRequestId != searchRequestId) {
                return;
            }

            if (response.isSuccessful()
                    && response.body() != null
                    && response.body().isSuccess()) {

                List<Book> books = response.body().getData();

                if (books != null) {
                    state.books.addAll(books);
                }

            } else {
                state.hasError = true;
            }

            state.completedRequests++;

            finishSearch(state, currentRequestId);
        }

        // Xu ly loi ket noi
        private void handleSearchFailure(
                SearchState state,
                int currentRequestId
        ) {
            if (currentRequestId != searchRequestId) {
                return;
            }

            state.hasError = true;
            state.completedRequests++;

            finishSearch(state, currentRequestId);
        }

        // Gop ket qua va loai sach trung
        private void finishSearch(
                SearchState state,
                int currentRequestId
        ) {
            if (state.completedRequests < 2) {
                return;
            }

            if (currentRequestId != searchRequestId) {
                return;
            }

            if (state.hasError) {
                Toast.makeText(
                        this,
                        "Không thể tìm kiếm sách. Vui lòng thử lại.",
                        Toast.LENGTH_SHORT
                ).show();
                return;
            }

            // Dung BookID lam khoa de loai sach trung
            Map<Integer, Book> uniqueBooks = new LinkedHashMap<>();

            for (Book book : state.books) {
                uniqueBooks.put(book.getBookID(), book);
            }

            List<Book> resultBooks = new ArrayList<>(uniqueBooks.values());

            bookAdapter.setBooks(resultBooks);
            updateBookCount();
        }

    // Cap nhat so luong sach dang hien thi
    private void updateBookCount() {
        int totalBooks = bookAdapter.getItemCount();

        binding.txtBookCount.setText(
                totalBooks + " cuốn sách"
        );
    }

    // Cau hinh RecyclerView hien thi 2 cot

    private void setupRecyclerView() {
        bookAdapter = new BookAdapter();

        binding.recyclerBooks.setLayoutManager(
                new GridLayoutManager(this, 2)
        );

        binding.recyclerBooks.setAdapter(bookAdapter);

        // Chi Admin moi duoc mo sach de chinh sua
        SessionManager sessionManager = new SessionManager(this);

        if ("admin".equalsIgnoreCase(sessionManager.getRole())) {

            // Khi nhấn vào sách: mở màn hình đọc sách
            bookAdapter.setOnBookClickListener(book -> {
                Intent intent = new Intent(
                        LibraryActivity.this,
                        ReaderActivity.class
                );

                // Truyền ID sách sang ReaderActivity
                intent.putExtra("bookId", book.getBookID());

                startActivity(intent);
            });
        }
    }


    // Goi API lay danh sach sach
    private void fetchBooks(int currentRequestId) {

        // Lay JWT token da luu sau khi dang nhap
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        // Kiem tra token
        if (token == null || token.isEmpty()) {
            Toast.makeText(
                    this,
                    "Vui long dang nhap lai",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        BooksApi booksApi = ApiClient.getClient()
                .create(BooksApi.class);

        // Gui JWT token len Backend
        booksApi.getBooks("Bearer " + token)
                .enqueue(new Callback<BooksResponse>() {

                    @Override
                    public void onResponse(
                            Call<BooksResponse> call,
                            Response<BooksResponse> response
                    ) {
                        if (currentRequestId != searchRequestId) {
                            return;
                        }

                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess()) {

                            List<Book> books = response.body().getData();

                            bookAdapter.setBooks(books);

                            updateBookCount();

                        } else {
                            Toast.makeText(
                                    LibraryActivity.this,
                                    "Không thể tải sách - HTTP "
                                            + response.code(),
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<BooksResponse> call,
                            Throwable t
                    ) {
                        if (currentRequestId != searchRequestId) {
                            return;
                        }

                        Toast.makeText(
                                LibraryActivity.this,
                                "Lỗi kết nối: " + t.getMessage(),
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

        // Goi API lay danh sach sach moi nhat
        private void fetchRecentBooks() {

            SessionManager sessionManager = new SessionManager(this);
            String token = sessionManager.getToken();

            if (token == null || token.isEmpty()) {
                Toast.makeText(
                        this,
                        "Vui long dang nhap lai",
                        Toast.LENGTH_LONG
                ).show();
                return;
            }

            BooksApi booksApi = ApiClient.getClient()
                    .create(BooksApi.class);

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

                                bookAdapter.setBooks(books);
                                updateBookCount();

                                Toast.makeText(
                                        LibraryActivity.this,
                                        "Đã tải sách mới nhất",
                                        Toast.LENGTH_SHORT
                                ).show();

                            } else {
                                Toast.makeText(
                                        LibraryActivity.this,
                                        "Không thể tải sách mới nhất - HTTP "
                                                + response.code(),
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }

                        @Override
                        public void onFailure(
                                Call<BooksResponse> call,
                                Throwable t
                        ) {
                            Toast.makeText(
                                    LibraryActivity.this,
                                    "Lỗi kết nối: " + t.getMessage(),
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });
        }


    }


