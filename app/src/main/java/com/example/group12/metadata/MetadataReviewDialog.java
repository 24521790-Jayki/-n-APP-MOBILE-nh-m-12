package com.example.group12.metadata;

import android.app.Activity;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.group12.db.entity.BookEntity;
import com.example.group12.parser.EpubMetadata;
import com.example.group12.repository.BookRepository;
import com.google.android.material.button.MaterialButton;

import java.util.List;

/**
 * Review UI allowing users to inspect external metadata candidate search results,
 * view confidence scores, match reasons, and selectively apply/confirm metadata fields.
 */
public class MetadataReviewDialog {

    public interface OnMetadataAppliedListener {
        void onApplied(BookEntity updatedBook);
    }

    public static void show(Activity activity, BookEntity currentBook, OnMetadataAppliedListener listener) {
        EpubMetadata queryMetadata = new EpubMetadata();
        queryMetadata.setTitle(currentBook.getTitle(), EpubMetadata.Provenance.EPUB_OPF);
        queryMetadata.setAuthor(currentBook.getAuthor(), EpubMetadata.Provenance.EPUB_OPF);

        Toast.makeText(activity, "Đang tra cứu thông tin sách từ Internet...", Toast.LENGTH_SHORT).show();

        MetadataSearchCoordinator coordinator = new MetadataSearchCoordinator();
        coordinator.searchAsync(queryMetadata, candidates -> {
            activity.runOnUiThread(() -> {
                if (candidates == null || candidates.isEmpty()) {
                    Toast.makeText(activity, "Không tìm thấy thông tin tương thích từ Internet.", Toast.LENGTH_LONG).show();
                    return;
                }

                showCandidatesDialog(activity, currentBook, candidates, listener);
            });
        });
    }

    private static void showCandidatesDialog(
            Activity activity,
            BookEntity currentBook,
            List<BookMetadataCandidate> candidates,
            OnMetadataAppliedListener listener
    ) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Kết quả tìm kiếm sách (" + candidates.size() + " kết quả)");

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        container.setPadding(pad, pad, pad, pad);

        for (BookMetadataCandidate candidate : candidates) {
            View itemView = createCandidateItemView(activity, candidate, () -> {
                // Apply chosen metadata to currentBook
                if (candidate.getTitle() != null && !candidate.getTitle().isEmpty()) {
                    currentBook.setTitle(candidate.getTitle());
                }
                if (candidate.getAuthor() != null && !candidate.getAuthor().isEmpty()) {
                    currentBook.setAuthor(candidate.getAuthor());
                }
                if (candidate.getDescription() != null && !candidate.getDescription().isEmpty()) {
                    currentBook.setDescription(candidate.getDescription());
                }
                if (candidate.getCoverImageUrl() != null && !candidate.getCoverImageUrl().isEmpty()) {
                    currentBook.setCoverImagePath(candidate.getCoverImageUrl());
                }

                BookRepository.getInstance(activity).saveBookMetadata(currentBook);
                Toast.makeText(activity, "Đã cập nhật thông tin từ " + candidate.getProviderName(), Toast.LENGTH_SHORT).show();
                if (listener != null) {
                    listener.onApplied(currentBook);
                }
            });

            container.addView(itemView);
        }

        builder.setView(container);
        builder.setNegativeButton("Đóng", (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    private static View createCandidateItemView(Context context, BookMetadataCandidate candidate, Runnable onSelect) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(0, 0, 0, dp(context, 16));

        TextView txtTitle = new TextView(context);
        txtTitle.setText("• [" + candidate.getProviderName() + "] " + candidate.getTitle() + " (" + candidate.getConfidenceScore() + "% khớp)");
        txtTitle.setTextSize(15);
        txtTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        txtTitle.setTextColor(0xFF1E293B);

        TextView txtAuthor = new TextView(context);
        txtAuthor.setText("Tác giả: " + (candidate.getAuthor() != null ? candidate.getAuthor() : "Chưa rõ"));
        txtAuthor.setTextSize(13);
        txtAuthor.setTextColor(0xFF475569);

        TextView txtReasons = new TextView(context);
        txtReasons.setText("Lý do khớp: " + String.join(", ", candidate.getMatchReasons()));
        txtReasons.setTextSize(12);
        txtReasons.setTextColor(0xFF16A34A);

        MaterialButton btnApply = new MaterialButton(context);
        btnApply.setText("Áp dụng thông tin này");
        btnApply.setTextSize(12);
        btnApply.setOnClickListener(v -> onSelect.run());

        layout.addView(txtTitle);
        layout.addView(txtAuthor);
        layout.addView(txtReasons);
        layout.addView(btnApply);

        return layout;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density);
    }
}
