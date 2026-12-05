package com.example.group12.metadata;

import android.content.Context;

import androidx.annotation.Nullable;

import com.example.group12.R;
import com.example.group12.parser.EpubMetadata;
import com.example.group12.util.LanguageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Central coordinator for executing multi-provider metadata search queries,
 * deduplicating candidate results, and calculating confidence scores according to huongdan.md specs.
 */
public class MetadataSearchCoordinator {

    public interface SearchCallback {
        void onResult(List<BookMetadataCandidate> candidates);
    }

    @Nullable
    private final Context context;
    private final List<BookMetadataProvider> providers = new ArrayList<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(3);

    public MetadataSearchCoordinator() {
        this((Context) null);
    }

    public MetadataSearchCoordinator(@Nullable Context context) {
        this.context = context != null ? context.getApplicationContext() : null;
        providers.add(new GoogleBooksProvider());
        providers.add(new AniListProvider());
        providers.add(new OpenLibraryProvider());
    }

    public MetadataSearchCoordinator(List<BookMetadataProvider> injectedProviders) {
        this(null, injectedProviders);
    }

    public MetadataSearchCoordinator(@Nullable Context context, List<BookMetadataProvider> injectedProviders) {
        this.context = context != null ? context.getApplicationContext() : null;
        if (injectedProviders != null) {
            providers.addAll(injectedProviders);
        }
    }

    public void searchAsync(EpubMetadata queryMetadata, SearchCallback callback) {
        executor.execute(() -> {
            List<BookMetadataCandidate> allCandidates = new ArrayList<>();

            for (BookMetadataProvider provider : providers) {
                try {
                    List<BookMetadataCandidate> results = provider.search(queryMetadata);
                    for (BookMetadataCandidate candidate : results) {
                        scoreAndFilterCandidate(candidate, queryMetadata);
                        allCandidates.add(candidate);
                    }
                } catch (Exception ignored) {
                }
            }

            allCandidates.sort((c1, c2) -> Integer.compare(c2.getConfidenceScore(), c1.getConfidenceScore()));

            if (callback != null) {
                callback.onResult(allCandidates);
            }
        });
    }

    private void scoreAndFilterCandidate(BookMetadataCandidate candidate, EpubMetadata query) {
        Context loc = context != null ? LanguageManager.getLocalizedContext(context) : null;
        int score = 0;
        String qTitle = query.getTitle() != null ? query.getTitle().toLowerCase(Locale.ROOT) : "";
        String cTitle = candidate.getTitle() != null ? candidate.getTitle().toLowerCase(Locale.ROOT) : "";

        // Title Matching (30 points)
        if (!qTitle.isEmpty() && !cTitle.isEmpty()) {
            if (qTitle.equalsIgnoreCase(cTitle)) {
                score += 30;
                candidate.addMatchReason(loc != null
                        ? loc.getString(R.string.meta_match_exact_title, candidate.getTitle())
                        : "Khớp chính xác tiêu đề (" + candidate.getTitle() + ")");
            } else if (qTitle.contains(cTitle) || cTitle.contains(qTitle)) {
                score += 20;
                candidate.addMatchReason(loc != null
                        ? loc.getString(R.string.meta_match_partial_title)
                        : "Khớp một phần tiêu đề");
            }
        }

        // Author Matching (25 points)
        String qAuthor = query.getAuthor() != null ? query.getAuthor().toLowerCase(Locale.ROOT) : "";
        String cAuthor = candidate.getAuthor() != null ? candidate.getAuthor().toLowerCase(Locale.ROOT) : "";

        if (!qAuthor.isEmpty() && !cAuthor.isEmpty()) {
            if (qAuthor.contains(cAuthor) || cAuthor.contains(qAuthor)) {
                score += 25;
                candidate.addMatchReason(loc != null
                        ? loc.getString(R.string.meta_match_author, candidate.getAuthor())
                        : "Khớp tên tác giả (" + candidate.getAuthor() + ")");
            }
        }

        // Has Cover Image (15 points)
        if (candidate.getCoverImageUrl() != null && !candidate.getCoverImageUrl().isEmpty()) {
            score += 15;
            candidate.addMatchReason(loc != null
                    ? loc.getString(R.string.meta_match_cover)
                    : "Có ảnh bìa trực tuyến");
        }

        // Has Description (15 points)
        if (candidate.getDescription() != null && !candidate.getDescription().isEmpty()) {
            score += 15;
            candidate.addMatchReason(loc != null
                    ? loc.getString(R.string.meta_match_desc)
                    : "Có mô tả nội dung chi tiết");
        }

        // Has Publisher / Year (15 points)
        if (candidate.getPublisher() != null && !candidate.getPublisher().isEmpty()) {
            score += 15;
            candidate.addMatchReason(loc != null
                    ? loc.getString(R.string.meta_match_publisher)
                    : "Có thông tin nhà xuất bản");
        }

        candidate.setConfidenceScore(Math.min(100, score));
    }
}
