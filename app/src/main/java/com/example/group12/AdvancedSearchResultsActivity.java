package com.example.group12;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.AdvancedSearchAdapter;
import com.example.group12.adapter.AdvancedSearchItem;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityAdvancedSearchResultsBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.parser.EpubContentParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdvancedSearchResultsActivity extends AppCompatActivity {

    private ActivityAdvancedSearchResultsBinding binding;
    private AdvancedSearchAdapter adapter;
    private final List<AdvancedSearchItem> allItems = new ArrayList<>();

    private String query = "";
    private String category = "";
    private final List<String> selectedCategories = new ArrayList<>();
    private String sortBy = AdvancedSearchActivity.SORT_RELEVANT;
    private String status = AdvancedSearchActivity.STATUS_ALL;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdvancedSearchResultsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.rvAdvancedSearchResults,
                binding.scrollEmptyState,
                null,
                false
        );

        adapter = new AdvancedSearchAdapter();
        binding.rvAdvancedSearchResults.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAdvancedSearchResults.setAdapter(adapter);

        String incomingQuery = getIntent().getStringExtra("query");
        String incomingCategory = getIntent().getStringExtra("category");
        ArrayList<String> incomingCategories = getIntent().getStringArrayListExtra("categories");
        String incomingSortBy = getIntent().getStringExtra("sort_by");
        String incomingStatus = getIntent().getStringExtra("status");

        if (incomingQuery != null) query = incomingQuery;
        if (incomingCategories != null && !incomingCategories.isEmpty()) {
            for (String g : incomingCategories) {
                if (g != null && !isAllCategoriesToken(g)) {
                    selectedCategories.add(g.trim());
                }
            }
        } else if (incomingCategory != null && !isAllCategoriesToken(incomingCategory)) {
            selectedCategories.addAll(EpubContentParser.parseGenreTokens(incomingCategory));
        }

        category = !selectedCategories.isEmpty()
                ? String.join(", ", selectedCategories)
                : getString(R.string.adv_search_all_categories);
        sortBy = normalizeSortKey(incomingSortBy);
        status = normalizeStatusKey(incomingStatus);

        String summary = getString(
                R.string.adv_search_summary_format,
                query.isEmpty() ? getString(R.string.adv_search_status_all) : query,
                category,
                getStatusDisplayLabel(status),
                getSortDisplayLabel(sortBy)
        );
        binding.tvFilterSummaryText.setText(summary);

        fetchBooksAndFilter();

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnEditFilter.setOnClickListener(v -> finish());

        adapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(AdvancedSearchResultsActivity.this, BookDetailActivity.class);
            intent.putExtra("book_id", item.getBookId());
            intent.putExtra("book_title", item.getTitle());
            intent.putExtra("book_author", item.getAuthor());
            intent.putExtra("book_category", item.getCategory());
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
    }

    private void fetchBooksAndFilter() {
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
                    enrichAndPopulateItems(books);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    enrichAndPopulateItems(null);
                }
            });
        } else {
            enrichAndPopulateItems(null);
        }
    }

    private void enrichAndPopulateItems(List<Book> serverBooks) {
        AppExecutors.getInstance().io().execute(() -> {
            BookRepository repo = BookRepository.getInstance(getApplicationContext());
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());

            List<AdvancedSearchItem> built = new ArrayList<>();
            Set<Integer> seenIds = new HashSet<>();

            if (serverBooks != null) {
                for (Book b : serverBooks) {
                    seenIds.add(b.getBookID());
                    repo.enrichBookFromEpubCache(b);
                    String title = (b.getTitle() != null && !b.getTitle().trim().isEmpty())
                            ? b.getTitle().trim()
                            : getString(R.string.book_untitled);
                    String author = (b.getAuthor() != null && !b.getAuthor().trim().isEmpty())
                            ? b.getAuthor().trim()
                            : getString(R.string.unknown_author);
                    String catName = (b.getCategoryName() != null && !b.getCategoryName().trim().isEmpty())
                            ? b.getCategoryName().trim()
                            : getString(R.string.book_general_category);
                    String initial = buildInitial(title);

                    built.add(new AdvancedSearchItem(
                            b.getBookID(),
                            title,
                            author,
                            catName,
                            b.getServerCategoryName(),
                            getString(R.string.adv_search_status_completed),
                            getString(R.string.language_option_vi),
                            initial,
                            b.getCoverImagePath(),
                            b.getDescription(),
                            b.getEpubStoragePath()
                    ));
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
                    String catName = (meta != null && !meta.joinedGenres.isEmpty())
                            ? meta.joinedGenres
                            : (entity.getCategoryName() != null && !entity.getCategoryName().trim().isEmpty() ? entity.getCategoryName().trim() : getString(R.string.book_local_category));
                    String coverPath = (entity.getCoverImagePath() != null && !entity.getCoverImagePath().trim().isEmpty())
                            ? entity.getCoverImagePath()
                            : (meta != null ? meta.coverPath : null);
                    String description = (meta != null && EpubContentParser.isUsableDescription(meta.description))
                            ? meta.description
                            : entity.getDescription();
                    built.add(new AdvancedSearchItem(
                            entity.getBookId(),
                            title,
                            author,
                            catName,
                            null,
                            getString(R.string.adv_search_status_completed),
                            getString(R.string.language_option_vi),
                            buildInitial(title),
                            coverPath,
                            description,
                            entity.getEpubStoragePath()
                    ));
                }
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                allItems.clear();
                allItems.addAll(built);
                filterAdvancedResults(query, selectedCategories, status, sortBy);
            });
        });
    }

    private String buildInitial(String title) {
        if (title == null || title.trim().isEmpty()) return "BK";
        String t = title.trim();
        return t.substring(0, Math.min(2, t.length())).toUpperCase(Locale.getDefault());
    }

    private static boolean isAllCategoriesToken(String raw) {
        if (raw == null) return true;
        String trimmed = raw.trim();
        return trimmed.isEmpty()
                || AdvancedSearchActivity.ALL_CATEGORIES_KEY.equalsIgnoreCase(trimmed)
                || "Tất cả thể loại".equalsIgnoreCase(trimmed)
                || "All categories".equalsIgnoreCase(trimmed);
    }

    private static String normalizeSortKey(String raw) {
        if (raw == null) return AdvancedSearchActivity.SORT_RELEVANT;
        String trimmed = raw.trim();
        if (AdvancedSearchActivity.SORT_UPDATED.equalsIgnoreCase(trimmed)
                || "Mới cập nhật".equalsIgnoreCase(trimmed)) {
            return AdvancedSearchActivity.SORT_UPDATED;
        }
        if (AdvancedSearchActivity.SORT_VIEWS.equalsIgnoreCase(trimmed)
                || "Lượt xem nhiều".equalsIgnoreCase(trimmed)) {
            return AdvancedSearchActivity.SORT_VIEWS;
        }
        return AdvancedSearchActivity.SORT_RELEVANT;
    }

    private static String normalizeStatusKey(String raw) {
        if (raw == null) return AdvancedSearchActivity.STATUS_ALL;
        String trimmed = raw.trim();
        if (AdvancedSearchActivity.STATUS_COMPLETED.equalsIgnoreCase(trimmed)
                || "Đã hoàn thành".equalsIgnoreCase(trimmed)
                || "Completed".equalsIgnoreCase(trimmed)) {
            return AdvancedSearchActivity.STATUS_COMPLETED;
        }
        if (AdvancedSearchActivity.STATUS_ONGOING.equalsIgnoreCase(trimmed)
                || "Đang ra".equalsIgnoreCase(trimmed)
                || "Ongoing".equalsIgnoreCase(trimmed)) {
            return AdvancedSearchActivity.STATUS_ONGOING;
        }
        return AdvancedSearchActivity.STATUS_ALL;
    }

    private String getSortDisplayLabel(String key) {
        if (AdvancedSearchActivity.SORT_UPDATED.equals(key)) {
            return getString(R.string.adv_search_sort_updated);
        }
        if (AdvancedSearchActivity.SORT_VIEWS.equals(key)) {
            return getString(R.string.adv_search_sort_views);
        }
        return getString(R.string.adv_search_sort_relevant);
    }

    private String getStatusDisplayLabel(String key) {
        if (AdvancedSearchActivity.STATUS_COMPLETED.equals(key)) {
            return getString(R.string.adv_search_status_completed);
        }
        if (AdvancedSearchActivity.STATUS_ONGOING.equals(key)) {
            return getString(R.string.adv_search_status_ongoing);
        }
        return getString(R.string.adv_search_status_all);
    }

    public static boolean matchesAllGenres(String category, String serverCategory, List<String> requiredGenres) {
        if (requiredGenres == null || requiredGenres.isEmpty()) {
            return true;
        }
        Set<String> availableTokensLower = new HashSet<>();
        for (String token : EpubContentParser.parseGenreTokens(category)) {
            availableTokensLower.add(token.toLowerCase(Locale.ROOT));
        }
        for (String token : EpubContentParser.parseGenreTokens(serverCategory)) {
            availableTokensLower.add(token.toLowerCase(Locale.ROOT));
        }
        if (category != null && !category.trim().isEmpty()) {
            availableTokensLower.add(category.trim().toLowerCase(Locale.ROOT));
        }
        if (serverCategory != null && !serverCategory.trim().isEmpty()) {
            availableTokensLower.add(serverCategory.trim().toLowerCase(Locale.ROOT));
        }

        for (String req : requiredGenres) {
            if (isAllCategoriesToken(req)) {
                continue;
            }
            if (!availableTokensLower.contains(req.trim().toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }

    private void filterAdvancedResults(
            String q,
            List<String> genres,
            String statusKey,
            String sortKey
    ) {
        List<AdvancedSearchItem> matched = new ArrayList<>();
        String lowerQuery = q != null ? q.trim().toLowerCase(Locale.getDefault()) : "";

        for (AdvancedSearchItem item : allItems) {
            boolean matchesQuery = lowerQuery.isEmpty()
                    || item.getTitle().toLowerCase(Locale.getDefault()).contains(lowerQuery)
                    || item.getAuthor().toLowerCase(Locale.getDefault()).contains(lowerQuery)
                    || (item.getCategory() != null && item.getCategory().toLowerCase(Locale.getDefault()).contains(lowerQuery))
                    || (item.getServerCategory() != null && item.getServerCategory().toLowerCase(Locale.getDefault()).contains(lowerQuery));

            boolean matchesCategory = matchesAllGenres(item.getCategory(), item.getServerCategory(), genres);
            String itemStatusKey = normalizeStatusKey(item.getStatus());
            boolean matchesStatus = AdvancedSearchActivity.STATUS_ALL.equals(statusKey) || itemStatusKey.equals(statusKey);

            if (matchesQuery && matchesCategory && matchesStatus) {
                matched.add(item);
            }
        }

        if (AdvancedSearchActivity.SORT_UPDATED.equals(sortKey) || AdvancedSearchActivity.SORT_VIEWS.equals(sortKey)) {
            matched.sort((a, b) -> Integer.compare(b.getBookId(), a.getBookId()));
        } else if (!lowerQuery.isEmpty()) {
            matched.sort((a, b) -> {
                boolean aTitle = a.getTitle().toLowerCase(Locale.getDefault()).contains(lowerQuery);
                boolean bTitle = b.getTitle().toLowerCase(Locale.getDefault()).contains(lowerQuery);
                if (aTitle != bTitle) return aTitle ? -1 : 1;
                return Integer.compare(b.getBookId(), a.getBookId());
            });
        }

        adapter.setItems(matched);

        if (!matched.isEmpty()) {
            binding.rvAdvancedSearchResults.setVisibility(View.VISIBLE);
            binding.scrollEmptyState.setVisibility(View.GONE);
        } else {
            binding.rvAdvancedSearchResults.setVisibility(View.GONE);
            binding.scrollEmptyState.setVisibility(View.VISIBLE);
        }
    }
}
