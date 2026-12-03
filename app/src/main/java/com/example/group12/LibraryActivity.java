package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.adapter.BookAdapter;
import com.example.group12.adapter.BookGroup;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityLibraryBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.repository.BookRepository;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.example.group12.util.AppExecutors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LibraryActivity extends AppCompatActivity {

    private ActivityLibraryBinding binding;
    private BookAdapter bookAdapter;
    private SharedPreferences libraryPrefs;

    private final ActivityResultLauncher<Intent> settingsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    applyLibraryPreferences();
                }
            }
    );

    private final ActivityResultLauncher<Intent> sortLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    int sortType = result.getData().getIntExtra(
                            LibrarySortActivity.EXTRA_SORT_TYPE,
                            BookAdapter.SORT_NEWEST
                    );
                    String sortName = result.getData().getStringExtra(
                            LibrarySortActivity.EXTRA_SORT_NAME
                    );
                    if (sortName != null) {
                        binding.txtCurrentSort.setText(sortName);
                    }
                    bookAdapter.sortBooks(sortType);
                }
            }
    );

    private final ActivityResultLauncher<Intent> localEpubLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                    Uri uri = result.getData().getData();
                    importLocalEpub(uri);
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        binding = ActivityLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        libraryPrefs = getSharedPreferences(LibrarySettingsActivity.PREF_NAME, Context.MODE_PRIVATE);

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        setupRecyclerView();
        setupSearch();

        binding.btnChipAll.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_ALL, this);
            bookAdapter.filterBooks("");
            updateBookCount();
            updateChipSelection(0);
        });

        binding.btnChipOffline.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_OFFLINE, this);
            updateBookCount();
            updateChipSelection(1);
        });

        binding.btnChipCommunity.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_COMMUNITY, this);
            updateBookCount();
            updateChipSelection(2);
        });

        binding.btnChipFavorite.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_FAVORITE, this);
            updateBookCount();
            updateChipSelection(3);
        });

        updateChipSelection(0);

        binding.btnFilter.setOnClickListener(v ->
                settingsLauncher.launch(new Intent(LibraryActivity.this, LibrarySettingsActivity.class)));
        binding.btnSort.setOnClickListener(v ->
                sortLauncher.launch(new Intent(LibraryActivity.this, LibrarySortActivity.class)));

        // Show dialog choice when clicking Upload/Import button
        binding.btnUploadBook.setOnClickListener(v -> showAddBookDialog());

        binding.btnScrollTop.setOnClickListener(v -> binding.recyclerBooks.smoothScrollToPosition(0));

        binding.recyclerBooks.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                if (dy > 8) {
                    binding.btnUploadBook.setVisibility(View.GONE);
                    binding.btnScrollTop.setVisibility(View.GONE);
                } else if (dy < -8) {
                    binding.btnUploadBook.setVisibility(View.VISIBLE);
                    binding.btnScrollTop.setVisibility(View.VISIBLE);
                }
            }
        });

        binding.navHome.setOnClickListener(v -> {
            Intent intent = new Intent(LibraryActivity.this, DashboardActivity.class);
            startActivity(intent);
            disableTransitionAnimation();
            finish();
        });

        binding.navLibrary.setOnClickListener(v -> {});

        binding.navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(LibraryActivity.this, ProfileActivity.class);
            startActivity(intent);
            disableTransitionAnimation();
            finish();
        });

        fetchBooks();
    }

    private void disableTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
        } else {
            disableLegacyTransition();
        }
    }

    @SuppressWarnings("deprecation")
    private void disableLegacyTransition() {
        overridePendingTransition(0, 0);
    }

    private void showAddBookDialog() {
        String[] options = {
                "Thêm truyện từ thiết bị (EPUB)",
                "Tải sách miễn phí từ thư viện OPDS",
                "Đăng tải sách lên Server (Admin)"
        };
        new AlertDialog.Builder(this)
                .setTitle("Thêm sách mới")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        openLocalEpubPicker();
                    } else if (which == 1) {
                        startActivity(new Intent(LibraryActivity.this, OpdsBrowserActivity.class));
                    } else {
                        startActivity(new Intent(LibraryActivity.this, UploadBookActivity.class));
                    }
                })
                .show();
    }

    private void openLocalEpubPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        String[] mimeTypes = {"application/epub+zip", "application/zip", "application/octet-stream"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        localEpubLauncher.launch(intent);
    }

    private void importLocalEpub(Uri uri) {
        Toast.makeText(this, "Đang nhập sách từ thiết bị...", Toast.LENGTH_SHORT).show();
        BookRepository.getInstance(this).importLocalEpub(uri, result -> {
            runOnUiThread(() -> {
                if (result.success) {
                    if (result.isDuplicate) {
                        Toast.makeText(LibraryActivity.this, "Sách này đã có trong tủ sách!", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(LibraryActivity.this, "Nhập sách thành công: " + result.bookEntity.getTitle(), Toast.LENGTH_LONG).show();
                    }
                    fetchBooks();
                } else {
                    Toast.makeText(LibraryActivity.this, "Lỗi nhập sách: " + result.errorMessage, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void applyLibraryPreferences() {
        String displayMode = libraryPrefs.getString(LibrarySettingsActivity.KEY_DISPLAY_MODE, "grid");
        if (bookAdapter != null) {
            bookAdapter.setDisplayMode("list".equalsIgnoreCase(displayMode) ? BookAdapter.VIEW_TYPE_LIST : BookAdapter.VIEW_TYPE_GRID);
        }
    }

    private void setupRecyclerView() {
        bookAdapter = new BookAdapter();
        applyLayoutManager();
        binding.recyclerBooks.setAdapter(bookAdapter);

        bookAdapter.setOnBookClickListener(this::openBookDetail);
        bookAdapter.setOnDownloadClickListener(book -> {
            if (book == null || book.getBookID() <= 0) {
                Toast.makeText(LibraryActivity.this, "Sách này đã có sẵn trên thiết bị.", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(LibraryActivity.this, "Đang tải sách: " + book.getTitle(), Toast.LENGTH_SHORT).show();
            BookRepository.getInstance(LibraryActivity.this).downloadEpub(
                    book.getBookID(),
                    book.getEpubStoragePath(),
                    new BookRepository.DownloadCallback() {
                        @Override
                        public void onSuccess(java.io.File file) {
                            runOnUiThread(() -> {
                                Toast.makeText(LibraryActivity.this, "Đã tải xong: " + book.getTitle(), Toast.LENGTH_SHORT).show();
                                bookAdapter.notifyDataSetChanged();
                            });
                        }

                        @Override
                        public void onError(String message) {
                            runOnUiThread(() -> Toast.makeText(LibraryActivity.this, message, Toast.LENGTH_LONG).show());
                        }
                    }
            );
        });
    }

    private void applyLayoutManager() {
        String displayMode = libraryPrefs.getString(LibrarySettingsActivity.KEY_DISPLAY_MODE, "grid");
        if ("list".equalsIgnoreCase(displayMode)) {
            binding.recyclerBooks.setLayoutManager(new LinearLayoutManager(this));
            bookAdapter.setDisplayMode(BookAdapter.VIEW_TYPE_LIST);
        } else {
            binding.recyclerBooks.setLayoutManager(new GridLayoutManager(this, 2));
            bookAdapter.setDisplayMode(BookAdapter.VIEW_TYPE_GRID);
        }
    }

    private void setupSearch() {
        binding.etSearchBook.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                bookAdapter.filterBooks(s.toString());
                updateBookCount();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void updateBookCount() {
        int totalBooks = bookAdapter.getItemCount();
        binding.txtBookCount.setText(totalBooks + " cuốn sách");
    }

    private void updateChipSelection(int selectedIndex) {
        MaterialButton[] chips = {binding.btnChipAll, binding.btnChipOffline, binding.btnChipCommunity, binding.btnChipFavorite};
        int activeColor = Color.parseColor("#2563EB");
        int activeTextColor = Color.parseColor("#FFFFFF");
        int inactiveBgColor = Color.parseColor("#F1F5F9");
        int inactiveTextColor = Color.parseColor("#64748B");

        for (int i = 0; i < chips.length; i++) {
            if (i == selectedIndex) {
                chips[i].setBackgroundTintList(ColorStateList.valueOf(activeColor));
                chips[i].setTextColor(activeTextColor);
            } else {
                chips[i].setBackgroundTintList(ColorStateList.valueOf(inactiveBgColor));
                chips[i].setTextColor(inactiveTextColor);
            }
        }
    }

    private List<BookGroup> buildGroups(List<Book> books) {
        List<BookGroup> result = new ArrayList<>();
        if (books == null) return result;
        Map<String, List<Book>> bySeries = new LinkedHashMap<>();
        for (Book b : books) {
            String s = b.getSeriesName();
            if (s != null && !s.trim().isEmpty()) {
                bySeries.computeIfAbsent(s.trim(), k -> new ArrayList<>()).add(b);
            }
        }
        for (Map.Entry<String, List<Book>> e : bySeries.entrySet()) {
            List<Book> vols = e.getValue();
            vols.sort((x, y) -> {
                Integer xi = x.getSeriesIndex();
                Integer yi = y.getSeriesIndex();
                int a = xi != null ? xi : Integer.MAX_VALUE;
                int b = yi != null ? yi : Integer.MAX_VALUE;
                return Integer.compare(a, b);
            });
            result.add(new BookGroup(e.getKey(), vols.get(0), vols));
        }
        for (Book b : books) {
            String s = b.getSeriesName();
            if (s == null || s.trim().isEmpty()) {
                result.add(new BookGroup(b));
            }
        }
        return result;
    }

    private void showSeriesVolumes(BookGroup group) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        container.setPadding(pad, pad, pad, pad);
        for (Book vol : group.volumes) {
            TextView tv = new TextView(this);
            String idx = vol.getSeriesIndex() != null ? "Tập " + vol.getSeriesIndex() + " · " : "";
            tv.setText(idx + vol.getTitle());
            tv.setTextSize(15);
            tv.setTextColor(Color.parseColor("#111827"));
            tv.setPadding(0, dp(6), 0, dp(6));
            tv.setOnClickListener(v -> {
                sheet.dismiss();
                openBookDetail(vol);
            });
            container.addView(tv);
        }
        sheet.setContentView(container);
        sheet.show();
    }

    private void openBookDetail(Book book) {
        Intent intent = new Intent(LibraryActivity.this, BookDetailActivity.class);
        intent.putExtra("book_id", book.getBookID());
        intent.putExtra("book_title", book.getTitle());
        intent.putExtra("book_author", book.getAuthor());
        intent.putExtra("book_category", book.getCategoryName());
        intent.putExtra("book_description", book.getDescription());
        if (book.getEpubStoragePath() != null && !book.getEpubStoragePath().isEmpty()) {
            intent.putExtra("book_epub_path", book.getEpubStoragePath());
        }
        startActivity(intent);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void fetchBooks() {
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        BooksApi booksApi = ApiClient.getClient().create(BooksApi.class);
        Call<BooksResponse> apiCall = (token != null && !token.isEmpty()) ? booksApi.getBooks("Bearer " + token) : null;

        if (apiCall != null) {
            apiCall.enqueue(new Callback<BooksResponse>() {
                @Override
                public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                    List<Book> combinedBooks = new ArrayList<>();
                    if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                        combinedBooks.addAll(response.body().getData());
                    }
                    loadLocalBooksAndRender(combinedBooks);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    loadLocalBooksAndRender(new ArrayList<>());
                }
            });
        } else {
            loadLocalBooksAndRender(new ArrayList<>());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        fetchBooks();
    }

    private void loadLocalBooksAndRender(List<Book> serverBooks) {
        AppExecutors.getInstance().io().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            List<BookEntity> localEntities = db.bookDao().getAllBooksSync();
            List<com.example.group12.db.entity.ReadingProgress> progressList = db.readingProgressDao().getAllProgressSync();

            Map<Integer, com.example.group12.db.entity.ReadingProgress> progressMap = new java.util.HashMap<>();
            if (progressList != null) {
                for (com.example.group12.db.entity.ReadingProgress p : progressList) {
                    progressMap.put(p.getBookId(), p);
                }
            }

            List<Book> allBooks = new ArrayList<>(serverBooks);

            if (localEntities != null) {
                for (BookEntity entity : localEntities) {
                    // Avoid duplicating server books
                    boolean exists = false;
                    for (Book b : serverBooks) {
                        if (b.getBookID() == entity.getBookId()) {
                            exists = true;
                            break;
                        }
                    }

                    if (!exists) {
                        Book localBook = new Book();
                        localBook.setBookID(entity.getBookId());
                        localBook.setTitle(entity.getTitle());
                        localBook.setAuthor(entity.getAuthor());
                        localBook.setDescription(entity.getDescription());
                        localBook.setCategoryName(entity.getCategoryName() != null ? entity.getCategoryName() : "Cục bộ");
                        localBook.setEpubStoragePath(entity.getEpubStoragePath());
                        localBook.setCoverImagePath(entity.getCoverImagePath());
                        localBook.setSeriesName(entity.getSeriesName());
                        localBook.setSeriesIndex(entity.getSeriesIndex());
                        allBooks.add(localBook);
                    }
                }
            }

            runOnUiThread(() -> {
                bookAdapter.setOnGroupClickListener(grp -> showSeriesVolumes(grp));
                bookAdapter.setProgressMap(progressMap);
                bookAdapter.setGroups(buildGroups(allBooks));
                updateBookCount();
            });
        });
    }
}
