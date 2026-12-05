package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.AuthorSearchAdapter;
import com.example.group12.adapter.AuthorSearchItem;
import com.example.group12.adapter.SearchResultAdapter;
import com.example.group12.adapter.SearchResultItem;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivitySearchResultsBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.parser.EpubContentParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.SearchHistoryStore;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SearchResultsActivity extends AppCompatActivity {

    private static final String STATE_FILTER = "state_filter";
    private static final String STATE_SORT_ASC = "state_sort_asc";
    private static final String STATE_HAS_CUSTOM_SORT = "state_has_custom_sort";

    private ActivitySearchResultsBinding binding;
    private SearchResultAdapter bookAdapter;
    private AuthorSearchAdapter authorAdapter;

    private final List<SearchResultItem> allBooks = new ArrayList<>();
    private final List<AuthorSearchItem> allAuthors = new ArrayList<>();

    private String currentFilter = "all";
    private boolean isSortedAsc = false;
    private boolean hasCustomSort = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchResultsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topContainer,
                binding.rvSearchResults,
                binding.scrollEmptyState,
                null,
                true
        );

        bookAdapter = new SearchResultAdapter();
        authorAdapter = new AuthorSearchAdapter();

        binding.rvSearchResults.setLayoutManager(new LinearLayoutManager(this));

        String query;
        if (savedInstanceState != null) {
            currentFilter = savedInstanceState.getString(STATE_FILTER, "all");
            isSortedAsc = savedInstanceState.getBoolean(STATE_SORT_ASC, false);
            hasCustomSort = savedInstanceState.getBoolean(STATE_HAS_CUSTOM_SORT, false);
            query = binding.edtSearchQuery.getText() != null
                    ? binding.edtSearchQuery.getText().toString().trim()
                    : "";
        } else {
            String incomingFilter = getIntent().getStringExtra("filter_type");
            if (incomingFilter != null && !incomingFilter.isEmpty()) {
                currentFilter = incomingFilter;
            }
            query = getIntent().getStringExtra("search_query");
            if (query != null && !query.isEmpty()) {
                binding.edtSearchQuery.setText(query);
            } else {
                query = "";
            }
        }

        setupChipFilters();

        // Tải dữ liệu thực tế từ backend
        fetchBackendBooksAndSearch(query);

        // Nút Back
        binding.btnBack.setOnClickListener(v -> finish());

        // Nút xóa search query
        binding.btnClearSearch.setOnClickListener(v -> {
            binding.edtSearchQuery.setText("");
            applyFilterAndSearch("", currentFilter);
        });

        // Xử lý tìm kiếm khi nhấn Enter trên bàn phím
        binding.edtSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                String newQuery = binding.edtSearchQuery.getText().toString().trim();
                if (!newQuery.isEmpty()) {
                    SearchHistoryStore.addQuery(this, newQuery);
                }
                applyFilterAndSearch(newQuery, currentFilter);
                return true;
            }
            return false;
        });

        // Click item sách -> Mở BookDetailActivity
        bookAdapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(SearchResultsActivity.this, BookDetailActivity.class);
            intent.putExtra("book_id", item.getBookId());
            intent.putExtra("book_title", item.getTitle());
            intent.putExtra("book_author", item.getAuthor());
            intent.putExtra("book_category", item.getTag());
            if (item.getDescription() != null && !item.getDescription().isEmpty()) {
                intent.putExtra("book_description", item.getDescription());
            }
            if (item.getEpubStoragePath() != null && !item.getEpubStoragePath().isEmpty()) {
                intent.putExtra("book_epub_path", item.getEpubStoragePath());
            }
            if (item.getCoverPath() != null && !item.getCoverPath().isEmpty()) {
                intent.putExtra("book_cover_path", item.getCoverPath());
            }
            startActivity(intent);
        });

        // Click tác giả -> Lọc sách của tác giả
        authorAdapter.setOnAuthorClickListener(author -> {
            binding.edtSearchQuery.setText(author.getAuthorName());
            switchFilter("all");
            Toast.makeText(this, getString(R.string.search_results_author_books_toast, author.getAuthorName()), Toast.LENGTH_SHORT).show();
        });

        // Nút Sắp xếp
        binding.btnSort.setOnClickListener(v -> {
            hasCustomSort = true;
            isSortedAsc = !isSortedAsc;
            applyCurrentSort();
            String sortMsg = getString(isSortedAsc ? R.string.search_results_sort_az : R.string.search_results_sort_za);
            Toast.makeText(this, sortMsg, Toast.LENGTH_SHORT).show();
            applyFilterAndSearch(binding.edtSearchQuery.getText().toString().trim(), currentFilter);
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_FILTER, currentFilter);
        outState.putBoolean(STATE_SORT_ASC, isSortedAsc);
        outState.putBoolean(STATE_HAS_CUSTOM_SORT, hasCustomSort);
    }

    private void applyCurrentSort() {
        if (!hasCustomSort) {
            return;
        }
        Collections.sort(allBooks, (b1, b2) -> {
            int cmp = b1.getTitle().compareToIgnoreCase(b2.getTitle());
            return isSortedAsc ? cmp : -cmp;
        });
    }

    private void fetchBackendBooksAndSearch(String initialQuery) {
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        if (token != null && !token.isEmpty()) {
            BooksApi api = ApiClient.getClient().create(BooksApi.class);
            api.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {
                @Override
                public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                    List<Book> books = (response.isSuccessful()
                            && response.body() != null
                            && response.body().isSuccess())
                            ? response.body().getData()
                            : null;
                    enrichAndBindSearchData(books, initialQuery);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    enrichAndBindSearchData(null, initialQuery);
                }
            });
        } else {
            enrichAndBindSearchData(null, initialQuery);
        }
    }

    private void enrichAndBindSearchData(List<Book> serverBooks, String initialQuery) {
        AppExecutors.getInstance().io().execute(() -> {
            BookRepository repo = BookRepository.getInstance(getApplicationContext());
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            List<SearchResultItem> builtBooks = new ArrayList<>();
            Map<String, Integer> authorBookCount = new HashMap<>();
            Set<Integer> seenIds = new HashSet<>();

            if (serverBooks != null) {
                for (Book b : serverBooks) {
                    seenIds.add(b.getBookID());
                    repo.enrichBookFromEpubCache(b);
                    String tag = (b.getCategoryName() != null && !b.getCategoryName().trim().isEmpty())
                            ? b.getCategoryName().trim() : getString(R.string.book_ebook_category);
                    String author = (b.getAuthor() != null && !b.getAuthor().trim().isEmpty())
                            ? b.getAuthor().trim() : getString(R.string.unknown_author);
                    String title = (b.getTitle() != null && !b.getTitle().trim().isEmpty())
                            ? b.getTitle().trim() : getString(R.string.book_untitled);
                    String initial = title.substring(0, Math.min(2, title.length())).toUpperCase(Locale.getDefault());

                    builtBooks.add(new SearchResultItem(
                            b.getBookID(),
                            title,
                            author,
                            tag,
                            b.getServerCategoryName(),
                            initial,
                            b.getCoverImagePath(),
                            b.getDescription(),
                            b.getEpubStoragePath()
                    ));
                    authorBookCount.put(author, authorBookCount.getOrDefault(author, 0) + 1);
                }
            }

            List<BookEntity> localEntities = db.bookDao().getAllBooksSync();
            if (localEntities != null) {
                for (BookEntity entity : localEntities) {
                    if (seenIds.contains(entity.getBookId())) continue;
                    seenIds.add(entity.getBookId());
                    BookRepository.CachedEpubMetadata meta = repo.ensureMetadataExtractedFromEpub(entity.getBookId());
                    String title = (meta != null && EpubContentParser.isUsableTitle(meta.title))
                            ? meta.title
                            : (entity.getTitle() != null && !entity.getTitle().trim().isEmpty() ? entity.getTitle().trim() : getString(R.string.book_untitled));
                    String author = (meta != null && EpubContentParser.isUsableAuthor(meta.author))
                            ? meta.author
                            : (entity.getAuthor() != null && !entity.getAuthor().trim().isEmpty() ? entity.getAuthor().trim() : getString(R.string.unknown_author));
                    String tag = (meta != null && !meta.joinedGenres.isEmpty())
                            ? meta.joinedGenres
                            : (entity.getCategoryName() != null && !entity.getCategoryName().trim().isEmpty() ? entity.getCategoryName().trim() : getString(R.string.book_local_category));
                    String coverPath = (entity.getCoverImagePath() != null && !entity.getCoverImagePath().trim().isEmpty())
                            ? entity.getCoverImagePath()
                            : (meta != null ? meta.coverPath : null);
                    String description = (meta != null && EpubContentParser.isUsableDescription(meta.description))
                            ? meta.description
                            : entity.getDescription();
                    String initial = title.substring(0, Math.min(2, title.length())).toUpperCase(Locale.getDefault());

                    builtBooks.add(new SearchResultItem(
                            entity.getBookId(),
                            title,
                            author,
                            tag,
                            null,
                            initial,
                            coverPath,
                            description,
                            entity.getEpubStoragePath()
                    ));
                    authorBookCount.put(author, authorBookCount.getOrDefault(author, 0) + 1);
                }
            }

            List<AuthorSearchItem> builtAuthors = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : authorBookCount.entrySet()) {
                String authorName = entry.getKey();
                String initial = getString(R.string.author_default_initial);
                if (authorName != null && !authorName.trim().isEmpty()) {
                    initial = authorName.trim().substring(0, Math.min(2, authorName.trim().length())).toUpperCase(Locale.getDefault());
                }
                builtAuthors.add(new AuthorSearchItem(
                        authorName,
                        getString(R.string.search_results_author_works_count, entry.getValue()),
                        initial
                ));
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                allBooks.clear();
                allBooks.addAll(builtBooks);
                allAuthors.clear();
                allAuthors.addAll(builtAuthors);
                applyCurrentSort();
                applyFilterAndSearch(
                        binding.edtSearchQuery.getText() != null
                                ? binding.edtSearchQuery.getText().toString().trim()
                                : initialQuery,
                        currentFilter
                );
            });
        });
    }

    private void setupChipFilters() {
        binding.chipAll.setOnClickListener(v -> switchFilter("all"));
        binding.chipAudio.setOnClickListener(v -> switchFilter("audio"));
        binding.chipEbook.setOnClickListener(v -> switchFilter("ebook"));
        binding.chipAuthor.setOnClickListener(v -> switchFilter("author"));
    }

    private void switchFilter(String filterType) {
        this.currentFilter = filterType;
        applyFilterAndSearch(binding.edtSearchQuery.getText().toString().trim(), filterType);
    }

    private void updateChipStyles(String activeType) {
        int inactiveBg = MaterialColors.getColor(binding.getRoot(), com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int inactiveText = MaterialColors.getColor(binding.getRoot(), com.google.android.material.R.attr.colorOnSurfaceVariant);
        int activeBg = MaterialColors.getColor(binding.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        int activeText = MaterialColors.getColor(binding.getRoot(), com.google.android.material.R.attr.colorOnPrimary);

        setChipInactive(binding.chipAll, inactiveBg, inactiveText);
        setChipInactive(binding.chipAudio, inactiveBg, inactiveText);
        setChipInactive(binding.chipEbook, inactiveBg, inactiveText);
        setChipInactive(binding.chipAuthor, inactiveBg, inactiveText);

        TextView activeChip = binding.chipAll;
        switch (activeType) {
            case "audio":
                activeChip = binding.chipAudio;
                break;
            case "ebook":
                activeChip = binding.chipEbook;
                break;
            case "author":
                activeChip = binding.chipAuthor;
                break;
        }

        activeChip.setBackgroundTintList(ColorStateList.valueOf(activeBg));
        activeChip.setTextColor(activeText);
        activeChip.setTypeface(null, Typeface.BOLD);
    }

    private void setChipInactive(TextView chip, int bg, int text) {
        chip.setBackgroundTintList(ColorStateList.valueOf(bg));
        chip.setTextColor(text);
        chip.setTypeface(null, Typeface.NORMAL);
    }

    private void applyFilterAndSearch(String query, String filterType) {
        updateChipStyles(filterType);
        String lowerQuery = query != null ? query.trim().toLowerCase(Locale.getDefault()) : "";

        if (filterType.equals("author")) {
            binding.rvSearchResults.setAdapter(authorAdapter);
            List<AuthorSearchItem> filteredAuthors = new ArrayList<>();
            for (AuthorSearchItem author : allAuthors) {
                if (lowerQuery.isEmpty() || author.getAuthorName().toLowerCase(Locale.getDefault()).contains(lowerQuery)) {
                    filteredAuthors.add(author);
                }
            }
            authorAdapter.setItems(filteredAuthors);

            int count = filteredAuthors.size();
            if (count > 0) {
                binding.tvResultCount.setText(getString(R.string.search_results_authors_found, count));
                binding.rvSearchResults.setVisibility(View.VISIBLE);
                binding.scrollEmptyState.setVisibility(View.GONE);
            } else {
                binding.tvResultCount.setText(getString(R.string.search_results_authors_not_found));
                binding.rvSearchResults.setVisibility(View.GONE);
                binding.scrollEmptyState.setVisibility(View.VISIBLE);
            }

        } else {
            binding.rvSearchResults.setAdapter(bookAdapter);
            List<SearchResultItem> filteredBooks = new ArrayList<>();
            for (SearchResultItem book : allBooks) {
                String lowerTag = book.getTag() != null ? book.getTag().toLowerCase(Locale.getDefault()) : "";
                String lowerServerCat = book.getServerCategory() != null
                        ? book.getServerCategory().toLowerCase(Locale.getDefault()) : "";

                boolean matchesQuery;
                if (lowerQuery.isEmpty()) {
                    matchesQuery = true;
                } else if ("title".equals(filterType)) {
                    matchesQuery = book.getTitle().toLowerCase(Locale.getDefault()).contains(lowerQuery);
                } else if ("category".equals(filterType)) {
                    matchesQuery = lowerTag.contains(lowerQuery) || lowerServerCat.contains(lowerQuery);
                } else {
                    matchesQuery = book.getTitle().toLowerCase(Locale.getDefault()).contains(lowerQuery)
                            || book.getAuthor().toLowerCase(Locale.getDefault()).contains(lowerQuery)
                            || lowerTag.contains(lowerQuery)
                            || lowerServerCat.contains(lowerQuery);
                }

                boolean matchesType = true;
                if (filterType.equals("audio")) {
                    matchesType = lowerTag.contains("audio") || lowerTag.contains("sách nói");
                } else if (filterType.equals("ebook")) {
                    matchesType = !lowerTag.contains("audio") && !lowerTag.contains("sách nói");
                }

                if (matchesQuery && matchesType) {
                    filteredBooks.add(book);
                }
            }
            bookAdapter.setItems(filteredBooks);

            int count = filteredBooks.size();
            String typeName = getString(R.string.search_chip_all);
            if ("audio".equals(filterType)) typeName = getString(R.string.search_results_chip_audio);
            else if ("ebook".equals(filterType)) typeName = getString(R.string.search_results_chip_ebook);
            else if ("category".equals(filterType)) typeName = getString(R.string.search_chip_category);
            else if ("title".equals(filterType)) typeName = getString(R.string.search_chip_title);

            if (count > 0) {
                String trimmedQuery = query != null ? query.trim() : "";
                binding.tvResultCount.setText(trimmedQuery.isEmpty()
                        ? getString(R.string.search_results_count_no_query, count, typeName)
                        : getString(R.string.search_results_count_with_query, count, typeName, trimmedQuery));
                binding.rvSearchResults.setVisibility(View.VISIBLE);
                binding.scrollEmptyState.setVisibility(View.GONE);
            } else {
                binding.tvResultCount.setText(getString(R.string.search_results_none));
                binding.rvSearchResults.setVisibility(View.GONE);
                binding.scrollEmptyState.setVisibility(View.VISIBLE);
            }
        }
    }
}
