package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.MyUploadedBookAdapter;
import com.example.group12.adapter.MyUploadedBookItem;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityMyUploadedBooksBinding;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.UploadedBooksTracker;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MyUploadedBooksActivity extends BaseActivity {

    private static final String STATE_FILTER_TYPE = "state_filter_type";

    private ActivityMyUploadedBooksBinding binding;
    private MyUploadedBookAdapter adapter;
    private final List<MyUploadedBookItem> allBooks = new ArrayList<>();
    private String currentFilterType = "all";
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMyUploadedBooksBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.rvMyUploadedBooks,
                binding.scrollEmptyState,
                null,
                false
        );

        sessionManager = new SessionManager(this);

        if (savedInstanceState != null) {
            currentFilterType = savedInstanceState.getString(STATE_FILTER_TYPE, "all");
        }

        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnAddBook.setOnClickListener(v -> {
            Intent intent = new Intent(MyUploadedBooksActivity.this, UploadBookActivity.class);
            startActivity(intent);
        });

        adapter = new MyUploadedBookAdapter();
        binding.rvMyUploadedBooks.setLayoutManager(new LinearLayoutManager(this));
        binding.rvMyUploadedBooks.setAdapter(adapter);

        updateChipStyles(currentFilterType);
        updateChipCounts();
        filterBooks(currentFilterType);

        binding.chipAll.setOnClickListener(v -> {
            currentFilterType = "all";
            updateChipStyles(currentFilterType);
            filterBooks("all");
        });

        binding.chipApproved.setOnClickListener(v -> {
            currentFilterType = "approved";
            updateChipStyles(currentFilterType);
            filterBooks("approved");
        });

        binding.chipPending.setOnClickListener(v -> {
            currentFilterType = "pending";
            updateChipStyles(currentFilterType);
            filterBooks("pending");
        });

        adapter.setOnItemClickListener(this::openBookDetail);
        adapter.setOnMoreClickListener(this::showBookActionDialog);
        updateAdminUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAdminUi();
        loadMyUploadedBooks();
    }

    private void updateAdminUi() {
        boolean isAdmin = sessionManager != null && sessionManager.isAdmin();
        binding.btnAddBook.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        if (adapter != null) {
            adapter.setShowMoreButton(isAdmin);
        }
    }

    private void showBookActionDialog(MyUploadedBookItem item) {
        if (sessionManager == null || !sessionManager.isAdmin()) {
            openBookDetail(item);
            return;
        }
        String[] actions = {
                getString(R.string.uploaded_item_action_detail),
                getString(R.string.uploaded_item_action_edit)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.uploaded_item_action_title))
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        openBookDetail(item);
                    } else {
                        openEditBook(item);
                    }
                })
                .show();
    }

    private void openBookDetail(MyUploadedBookItem item) {
        Intent intent = new Intent(MyUploadedBooksActivity.this, BookDetailActivity.class);
        if (item.getBookId() > 0) {
            intent.putExtra("book_id", item.getBookId());
        }
        intent.putExtra("book_title", item.getTitle());
        intent.putExtra("book_author", item.getAuthor());
        intent.putExtra("book_category", item.getCategoryName());
        intent.putExtra("book_description", item.getDescription());
        intent.putExtra("book_epub_path", item.getEpubStoragePath());
        startActivity(intent);
    }

    private void openEditBook(MyUploadedBookItem item) {
        Intent intent = new Intent(MyUploadedBooksActivity.this, UploadBookActivity.class);
        intent.putExtra("bookId", item.getBookId());
        intent.putExtra("bookTitle", item.getTitle());
        intent.putExtra("bookAuthor", item.getAuthor());
        intent.putExtra("bookDescription", item.getDescription());
        intent.putExtra("categoryId", item.getCategoryId());
        intent.putExtra("bookLanguage", item.getLanguage());
        intent.putExtra("epubOriginalName", item.getEpubOriginalName());
        startActivity(intent);
    }

    private void loadMyUploadedBooks() {
        String token = sessionManager.getToken();
        Set<Integer> uploadedIds = UploadedBooksTracker.getUploadedBookIds(this, sessionManager.getUserId());

        if (token == null || token.trim().isEmpty() || uploadedIds.isEmpty()) {
            allBooks.clear();
            updateChipCounts();
            filterBooks(currentFilterType);
            return;
        }

        BooksApi api = ApiClient.getClient().create(BooksApi.class);
        api.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<BooksResponse> call,
                    @NonNull Response<BooksResponse> response
            ) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                final List<Book> serverBooks = (response.isSuccessful()
                        && response.body() != null
                        && response.body().isSuccess())
                        ? response.body().getData()
                        : null;
                AppExecutors.getInstance().io().execute(() -> {
                    List<MyUploadedBookItem> built = new ArrayList<>();
                    if (serverBooks != null) {
                        BookRepository repo = BookRepository.getInstance(getApplicationContext());
                        for (Book b : serverBooks) {
                            if (!uploadedIds.contains(b.getBookID())) {
                                continue;
                            }
                            repo.enrichBookFromEpubCache(b);
                            String title = (b.getTitle() != null && !b.getTitle().trim().isEmpty())
                                    ? b.getTitle().trim()
                                    : getString(R.string.book_untitled);
                            String author = (b.getAuthor() != null && !b.getAuthor().trim().isEmpty())
                                    ? b.getAuthor().trim()
                                    : getString(R.string.unknown_author);
                            String initial = buildInitial(title);
                            String dateStr = formatDate(b.getCreatedAt());
                            boolean hasEpub = b.getEpubStoragePath() != null && !b.getEpubStoragePath().trim().isEmpty();
                            String status = hasEpub ? "approved" : "no_epub";
                            String serverDesc = b.getServerDescription() != null
                                    ? b.getServerDescription()
                                    : b.getDescription();
                            built.add(new MyUploadedBookItem(
                                    b.getBookID(),
                                    title,
                                    author,
                                    dateStr,
                                    status,
                                    initial,
                                    b.getCategoryName(),
                                    serverDesc,
                                    b.getEpubStoragePath(),
                                    b.getCategoryID(),
                                    b.getLanguage(),
                                    b.getEpubOriginalName()
                            ));
                        }
                    }
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        allBooks.clear();
                        allBooks.addAll(built);
                        updateChipCounts();
                        filterBooks(currentFilterType);
                    });
                });
            }

            @Override
            public void onFailure(@NonNull Call<BooksResponse> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allBooks.clear();
                updateChipCounts();
                filterBooks(currentFilterType);
            }
        });
    }

    private void updateChipCounts() {
        int total = allBooks.size();
        int approved = 0;
        int pending = 0;
        for (MyUploadedBookItem item : allBooks) {
            if ("approved".equals(item.getStatus()) || "Đã duyệt".equals(item.getStatus())) {
                approved++;
            } else {
                pending++;
            }
        }
        binding.chipAll.setText(getString(R.string.uploaded_filter_all_count, total));
        binding.chipApproved.setText(getString(R.string.uploaded_filter_approved_count, approved));
        binding.chipPending.setText(getString(R.string.uploaded_filter_pending_count, pending));
    }

    private void updateChipStyles(String type) {
        int inactiveBg = MaterialColors.getColor(binding.getRoot(), com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int inactiveText = MaterialColors.getColor(binding.getRoot(), com.google.android.material.R.attr.colorOnSurfaceVariant);
        int activeBg = MaterialColors.getColor(binding.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        int activeText = MaterialColors.getColor(binding.getRoot(), com.google.android.material.R.attr.colorOnPrimary);

        binding.chipAll.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipAll.setTextColor(inactiveText);
        binding.chipAll.setTypeface(null, Typeface.NORMAL);

        binding.chipApproved.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipApproved.setTextColor(inactiveText);
        binding.chipApproved.setTypeface(null, Typeface.NORMAL);

        binding.chipPending.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipPending.setTextColor(inactiveText);
        binding.chipPending.setTypeface(null, Typeface.NORMAL);

        TextView activeChip = binding.chipAll;
        if ("approved".equals(type)) activeChip = binding.chipApproved;
        else if ("pending".equals(type)) activeChip = binding.chipPending;

        activeChip.setBackgroundTintList(ColorStateList.valueOf(activeBg));
        activeChip.setTextColor(activeText);
        activeChip.setTypeface(null, Typeface.BOLD);
    }

    private void filterBooks(String statusKey) {
        List<MyUploadedBookItem> filtered = new ArrayList<>();
        for (MyUploadedBookItem item : allBooks) {
            boolean isApproved = "approved".equals(item.getStatus()) || "Đã duyệt".equals(item.getStatus());
            if ("all".equals(statusKey)
                    || ("approved".equals(statusKey) && isApproved)
                    || ("pending".equals(statusKey) && !isApproved)) {
                filtered.add(item);
            }
        }
        adapter.setItems(filtered);

        if (!filtered.isEmpty()) {
            binding.rvMyUploadedBooks.setVisibility(View.VISIBLE);
            binding.scrollEmptyState.setVisibility(View.GONE);
        } else {
            binding.rvMyUploadedBooks.setVisibility(View.GONE);
            binding.scrollEmptyState.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_FILTER_TYPE, currentFilterType);
    }

    private String buildInitial(String title) {
        String trimmed = title != null ? title.trim() : "";
        if (trimmed.isEmpty()) {
            return "BK";
        }
        return trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase(Locale.getDefault());
    }

    private String formatDate(String rawIso) {
        if (rawIso == null || rawIso.trim().isEmpty()) {
            return getString(R.string.date_unknown);
        }
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd"
        };
        SimpleDateFormat out = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        for (String p : patterns) {
            try {
                SimpleDateFormat in = new SimpleDateFormat(p, Locale.US);
                if (p.endsWith("'Z'")) {
                    in.setTimeZone(TimeZone.getTimeZone("UTC"));
                }
                Date d = in.parse(rawIso.trim());
                if (d != null) {
                    return out.format(d);
                }
            } catch (ParseException ignored) {
            }
        }
        return rawIso.length() >= 10 ? rawIso.substring(0, 10) : rawIso;
    }
}
