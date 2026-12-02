package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.adapter.BookAdapter;
import com.example.group12.adapter.BookGroup;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityLibraryBinding;
import com.example.group12.LibrarySettingsActivity;
import com.example.group12.BookDetailActivity;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import android.widget.LinearLayout;
import android.widget.TextView;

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

        // Khoi tao danh sach sach
        setupRecyclerView();

        // Khoi tao chuc nang tim kiem
        setupSearch();

        // Filter chips navigation / filter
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

        // Trang thai ban dau: dong bo dinh dang 4 nut (Tat ca active)
        updateChipSelection(0);

        // Nut loc (settings) va sap xep (sort) o tren cung
        binding.btnFilter.setOnClickListener(v ->
                settingsLauncher.launch(new Intent(LibraryActivity.this, LibrarySettingsActivity.class)));
        binding.btnSort.setOnClickListener(v ->
                sortLauncher.launch(new Intent(LibraryActivity.this, LibrarySortActivity.class)));

        // Nut tai sach len (upload)
        binding.btnUploadBook.setOnClickListener(v ->
                startActivity(new Intent(LibraryActivity.this, UploadBookActivity.class)));

        binding.btnScrollTop.setOnClickListener(v -> binding.recyclerBooks.smoothScrollToPosition(0));

        // Lang nghe su kien cuon de an/hien nut Upload va nut ScrollTop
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

        // Thanh dieu huong duoi cung (Bottom navigation)
        binding.navHome.setOnClickListener(v -> {
            Intent intent = new Intent(LibraryActivity.this, DashboardActivity.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
            finish();        });

        binding.navLibrary.setOnClickListener(v -> {
            // Dang o man hinh Library
        });

        binding.navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(LibraryActivity.this, ProfileActivity.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
            finish();        });

        // Goi API lay danh sach sach
        fetchBooks();    }

    private void applyLibraryPreferences() {
        String displayMode = libraryPrefs.getString(LibrarySettingsActivity.KEY_DISPLAY_MODE, "grid");
        boolean showAudio = libraryPrefs.getBoolean(LibrarySettingsActivity.KEY_SHOW_AUDIO, true);
        boolean showProgress = libraryPrefs.getBoolean(LibrarySettingsActivity.KEY_SHOW_PROGRESS, true);
        boolean wifiOnly = libraryPrefs.getBoolean(LibrarySettingsActivity.KEY_WIFI_ONLY, false);

        if (bookAdapter != null) {            bookAdapter.setDisplayMode("list".equalsIgnoreCase(displayMode) ? BookAdapter.VIEW_TYPE_LIST : BookAdapter.VIEW_TYPE_GRID);
            bookAdapter.setShowAudioBadge(showAudio);        }    }

    private void setupRecyclerView() {
        bookAdapter = new BookAdapter();
        applyLayoutManager();
        binding.recyclerBooks.setAdapter(bookAdapter);

        // Tat ca nguoi dung (ca Admin va Doc gia) deu co the mo xem chi tiet va doc sach
        bookAdapter.setOnBookClickListener(book -> {
            Intent intent = new Intent(LibraryActivity.this, BookDetailActivity.class);
            intent.putExtra("book_id", book.getBookID());
            intent.putExtra("book_title", book.getTitle());
            intent.putExtra("book_author", book.getAuthor());
            intent.putExtra("book_category", book.getCategoryName());
            intent.putExtra("book_description", book.getDescription());            startActivity(intent);        });    }

    private void applyLayoutManager() {
        String displayMode = libraryPrefs.getString(LibrarySettingsActivity.KEY_DISPLAY_MODE, "grid");
        if ("list".equalsIgnoreCase(displayMode)) {
            binding.recyclerBooks.setLayoutManager(new LinearLayoutManager(this));            bookAdapter.setDisplayMode(BookAdapter.VIEW_TYPE_LIST);        } else {
            binding.recyclerBooks.setLayoutManager(new GridLayoutManager(this, 2));            bookAdapter.setDisplayMode(BookAdapter.VIEW_TYPE_GRID);        }    }

    private void setupSearch() {
        binding.etSearchBook.addTextChangedListener(new TextWatcher() {            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                bookAdapter.filterBooks(s.toString());                updateBookCount();            }

            @Override
            public void afterTextChanged(Editable s) {}        });    }

    private void updateBookCount() {
        int totalBooks = bookAdapter.getItemCount();
        binding.txtBookCount.setText(totalBooks + " cuốn sách");    }

    private void updateChipSelection(int selectedIndex) {
        MaterialButton[] chips = {binding.btnChipAll, binding.btnChipOffline, binding.btnChipCommunity, binding.btnChipFavorite};
        int activeColor = Color.parseColor("#2563EB");
        int activeTextColor = Color.parseColor("#FFFFFF");
        int inactiveBgColor = Color.parseColor("#F1F5F9");
        int inactiveTextColor = Color.parseColor("#64748B");

        for (int i = 0; i < chips.length; i++) {            if (i == selectedIndex) {                chips[i].setBackgroundTintList(ColorStateList.valueOf(activeColor));                chips[i].setTextColor(activeTextColor);            } else {                chips[i].setBackgroundTintList(ColorStateList.valueOf(inactiveBgColor));                chips[i].setTextColor(inactiveTextColor);            }        }    }

    // Goi API lay danh sach sach
    // Gom sach theo bo (series); sach khong co series la the don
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

    // Mo BottomSheet liet ke cac tap trong mot bo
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
        startActivity(intent);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void fetchBooks() {
        SessionManager sessionManager = new SessionManager(this);        String token = sessionManager.getToken();

        if (token == null || token.isEmpty()) {            Toast.makeText(this, "Vui lòng đăng nhập lại", Toast.LENGTH_LONG).show();            return;        }

        BooksApi booksApi = ApiClient.getClient().create(BooksApi.class);        booksApi.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {            @Override
            public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {                    List<Book> books = response.body().getData();                    bookAdapter.setOnGroupClickListener(grp -> showSeriesVolumes(grp));
                    bookAdapter.setGroups(buildGroups(books));                    updateBookCount();                } else {                    Toast.makeText(                            LibraryActivity.this,                            "Không thể tải sách - HTTP " + response.code(),                            Toast.LENGTH_LONG                    ).show();                }            }
            @Override
            public void onFailure(Call<BooksResponse> call, Throwable t) {                Toast.makeText(                        LibraryActivity.this,                        "Lỗi kết nối: " + t.getMessage(),                        Toast.LENGTH_LONG                ).show();            }        });    }}
