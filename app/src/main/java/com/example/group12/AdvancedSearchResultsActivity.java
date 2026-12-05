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
    private String category = "Tất cả thể loại";
    private final List<String> selectedCategories = new ArrayList<>();
    private String sortBy = "Liên quan nhất";
    private String status = "Tất cả";
    private String ratingFilter = "Mọi đánh giá";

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
        String incomingRating = getIntent().getStringExtra("rating");

        if (incomingQuery != null) query = incomingQuery;
        if (incomingCategories != null && !incomingCategories.isEmpty()) {
            for (String g : incomingCategories) {
                if (g != null && !g.trim().isEmpty() && !"Tất cả thể loại".equalsIgnoreCase(g.trim())) {
                    selectedCategories.add(g.trim());
                }
            }
        } else if (incomingCategory != null && !incomingCategory.trim().isEmpty()
                && !"Tất cả thể loại".equalsIgnoreCase(incomingCategory.trim())) {
            selectedCategories.addAll(EpubContentParser.parseGenreTokens(incomingCategory));
        }

        if (!selectedCategories.isEmpty()) {
            category = String.join(", ", selectedCategories);
        }
        if (incomingSortBy != null) sortBy = incomingSortBy;
        if (incomingStatus != null && !incomingStatus.isEmpty()) status = incomingStatus;
        if (incomingRating != null && !incomingRating.isEmpty()) ratingFilter = incomingRating;

        String summary = "Từ khóa: \"" + (query.isEmpty() ? "Tất cả" : query) + "\"" +
                " • Thể loại: " + category +
                " • Trạng thái: " + status +
                " • Sắp xếp: " + sortBy;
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
                            : "Không tiêu đề";
                    String author = (b.getAuthor() != null && !b.getAuthor().trim().isEmpty())
                            ? b.getAuthor().trim()
                            : "Khuyết danh";
                    String catName = (b.getCategoryName() != null && !b.getCategoryName().trim().isEmpty())
                            ? b.getCategoryName().trim()
                            : "Tổng hợp";
                    String initial = buildInitial(title);

                    built.add(new AdvancedSearchItem(
                            b.getBookID(),
                            title,
                            author,
                            catName,
                            b.getServerCategoryName(),
                            "Đã hoàn thành",
                            "4.8",
                            "Tiếng Việt",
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
                            : (entity.getTitle() != null && !entity.getTitle().trim().isEmpty() ? entity.getTitle().trim() : "Không tiêu đề");
                    String author = (meta != null && EpubContentParser.isUsableAuthor(meta.author))
                            ? meta.author
                            : (entity.getAuthor() != null && !entity.getAuthor().trim().isEmpty() ? entity.getAuthor().trim() : "Khuyết danh");
                    String catName = (meta != null && !meta.joinedGenres.isEmpty())
                            ? meta.joinedGenres
                            : (entity.getCategoryName() != null && !entity.getCategoryName().trim().isEmpty() ? entity.getCategoryName().trim() : "Cục bộ");
                    String coverPath = (entity.getCoverImagePath() != null && !entity.getCoverImagePath().trim().isEmpty())
                            ? entity.getCoverImagePath()
                            : (meta != null ? meta.coverPath : null);
                    built.add(new AdvancedSearchItem(
                            entity.getBookId(),
                            title,
                            author,
                            catName,
                            null,
                            "Đã hoàn thành",
                            "4.8",
                            "Tiếng Việt",
                            buildInitial(title),
                            coverPath,
                            entity.getDescription(),
                            entity.getEpubStoragePath()
                    ));
                }
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                allItems.clear();
                allItems.addAll(built);
                filterAdvancedResults(query, selectedCategories, status, ratingFilter, sortBy);
            });
        });
    }

    private String buildInitial(String title) {
        if (title == null || title.trim().isEmpty()) return "BK";
        String t = title.trim();
        return t.substring(0, Math.min(2, t.length())).toUpperCase(Locale.getDefault());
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
            if (req == null) continue;
            String trimmed = req.trim();
            if (trimmed.isEmpty() || "Tất cả thể loại".equalsIgnoreCase(trimmed)) {
                continue;
            }
            if (!availableTokensLower.contains(trimmed.toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesRating(String itemRating, String filter) {
        if (filter == null || filter.isEmpty() || "Mọi đánh giá".equals(filter)) {
            return true;
        }
        double minScore = 0.0;
        if (filter.contains("4+")) minScore = 4.0;
        else if (filter.contains("3+")) minScore = 3.0;
        try {
            return Double.parseDouble(itemRating) >= minScore;
        } catch (Exception e) {
            return true;
        }
    }

    private void filterAdvancedResults(
            String q,
            List<String> genres,
            String st,
            String rating,
            String sort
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
            boolean matchesStatus = "Tất cả".equals(st) || item.getStatus().equalsIgnoreCase(st);
            boolean matchesRating = matchesRating(item.getRating(), rating);

            if (matchesQuery && matchesCategory && matchesStatus && matchesRating) {
                matched.add(item);
            }
        }

        if ("Mới cập nhật".equals(sort) || "Lượt xem nhiều".equals(sort)) {
            matched.sort((a, b) -> Integer.compare(b.getBookId(), a.getBookId()));
        } else if ("Đánh giá cao".equals(sort)) {
            matched.sort((a, b) -> b.getRating().compareToIgnoreCase(a.getRating()));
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
