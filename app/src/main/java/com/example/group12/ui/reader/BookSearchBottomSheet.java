package com.example.group12.ui.reader;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.Paragraph;
import com.example.group12.util.AppExecutors;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-text in-book search BottomSheet running off the main thread on AppExecutors.cpu().
 */
public class BookSearchBottomSheet extends BottomSheetDialogFragment {

    public interface OnSearchResultClickListener {
        void onResultSelected(int chapterIndex, int paragraphIndex);
    }

    public static class SearchHit {
        public final int chapterIndex;
        public final String chapterTitle;
        public final int paragraphIndex;
        public final String snippet;
        public final int matchStartInSnippet;
        public final int matchLength;

        public SearchHit(int chapterIndex, String chapterTitle, int paragraphIndex,
                         String snippet, int matchStartInSnippet, int matchLength) {
            this.chapterIndex = chapterIndex;
            this.chapterTitle = chapterTitle;
            this.paragraphIndex = paragraphIndex;
            this.snippet = snippet;
            this.matchStartInSnippet = matchStartInSnippet;
            this.matchLength = matchLength;
        }
    }

    private BookContent bookContent;
    private OnSearchResultClickListener listener;
    private TextView txtStatus;
    private SearchResultAdapter adapter;

    public void setData(BookContent bookContent, OnSearchResultClickListener listener) {
        this.bookContent = bookContent;
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_book_search, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        EditText edtQuery = view.findViewById(R.id.edtSearchInBook);
        MaterialButton btnRun = view.findViewById(R.id.btnRunBookSearch);
        txtStatus = view.findViewById(R.id.txtSearchStatus);
        RecyclerView rv = view.findViewById(R.id.rvBookSearchResults);

        adapter = new SearchResultAdapter();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        Runnable doSearch = () -> {
            String query = edtQuery.getText() != null ? edtQuery.getText().toString().trim() : "";
            if (query.length() < 2) {
                txtStatus.setText(R.string.book_search_min_chars_err);
                adapter.setHits(new ArrayList<>());
                return;
            }
            runSearchAsync(query);
        };

        btnRun.setOnClickListener(v -> doSearch.run());
        edtQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch.run();
                return true;
            }
            return false;
        });
    }

    private void runSearchAsync(String query) {
        if (bookContent == null || bookContent.getChapters() == null) {
            txtStatus.setText(R.string.book_search_no_content);
            return;
        }
        txtStatus.setText(getString(R.string.book_search_searching, query));
        AppExecutors.getInstance().cpu().execute(() -> {
            List<SearchHit> hits = searchContent(bookContent, query, 120);
            AppExecutors.getInstance().main().execute(() -> {
                if (!isAdded()) return;
                if (hits.isEmpty()) {
                    txtStatus.setText(getString(R.string.book_search_no_results, query));
                } else if (hits.size() >= 120) {
                    txtStatus.setText(getString(R.string.book_search_found_limited, hits.size()));
                } else {
                    txtStatus.setText(getString(R.string.book_search_found_count, hits.size()));
                }
                adapter.setHits(hits);
            });
        });
    }

    public static List<SearchHit> searchContent(BookContent content, String query, int maxHits) {
        List<SearchHit> hits = new ArrayList<>();
        if (content == null || content.getChapters() == null || query == null || query.trim().isEmpty()) {
            return hits;
        }
        String lowerQuery = query.trim().toLowerCase(Locale.ROOT);
        int qLen = lowerQuery.length();

        List<Chapter> chapters = content.getChapters();
        for (int c = 0; c < chapters.size(); c++) {
            Chapter ch = chapters.get(c);
            List<Paragraph> paras = ch.getParagraphs();
            if (paras == null) continue;
            for (int p = 0; p < paras.size(); p++) {
                String text = paras.get(p).getFullText();
                if (text == null || text.isEmpty()) continue;
                String lowerText = text.toLowerCase(Locale.ROOT);
                int idx = lowerText.indexOf(lowerQuery);
                if (idx >= 0) {
                    int start = Math.max(0, idx - 35);
                    int end = Math.min(text.length(), idx + qLen + 65);
                    String prefix = start > 0 ? "…" : "";
                    String suffix = end < text.length() ? "…" : "";
                    String snippet = prefix + text.substring(start, end) + suffix;
                    int matchStartInSnippet = prefix.length() + (idx - start);
                    hits.add(new SearchHit(
                            c,
                            ch.getTitle() != null ? ch.getTitle() : "",
                            p,
                            snippet,
                            matchStartInSnippet,
                            qLen
                    ));
                    if (hits.size() >= maxHits) {
                        return hits;
                    }
                }
            }
        }
        return hits;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private class SearchResultAdapter extends RecyclerView.Adapter<SearchResultAdapter.VH> {
        private List<SearchHit> hits = new ArrayList<>();

        void setHits(List<SearchHit> hits) {
            this.hits = hits != null ? hits : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView tvChapter = new TextView(parent.getContext());
            tvChapter.setTextSize(12f);
            tvChapter.setTypeface(null, Typeface.BOLD);
            tvChapter.setTextColor(MaterialColors.getColor(
                    parent, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#2563EB")));

            TextView tvSnippet = new TextView(parent.getContext());
            tvSnippet.setTextSize(13.5f);
            tvSnippet.setTextColor(MaterialColors.getColor(
                    parent, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#1F2937")));
            tvSnippet.setMaxLines(3);

            row.addView(tvChapter);
            row.addView(tvSnippet);
            return new VH(row, tvChapter, tvSnippet);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            SearchHit hit = hits.get(position);
            String chTitle = (hit.chapterTitle != null && !hit.chapterTitle.trim().isEmpty())
                    ? hit.chapterTitle
                    : getString(R.string.mini_bar_chapter_format, hit.chapterIndex + 1);
            holder.tvChapter.setText(getString(R.string.book_search_hit_header,
                    hit.chapterIndex + 1, chTitle, hit.paragraphIndex + 1));

            SpannableStringBuilder ssb = new SpannableStringBuilder(hit.snippet);
            int s = Math.max(0, Math.min(hit.matchStartInSnippet, ssb.length()));
            int e = Math.max(s, Math.min(s + hit.matchLength, ssb.length()));
            if (e > s) {
                int matchHighlightBg = MaterialColors.getColor(
                        holder.itemView, com.google.android.material.R.attr.colorPrimaryContainer, Color.parseColor("#FEF08A"));
                ssb.setSpan(new BackgroundColorSpan(matchHighlightBg), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StyleSpan(Typeface.BOLD), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            holder.tvSnippet.setText(ssb);

            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onResultSelected(hit.chapterIndex, hit.paragraphIndex);
                dismiss();
            });
        }

        @Override
        public int getItemCount() {
            return hits.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tvChapter, tvSnippet;
            VH(View v, TextView tvChapter, TextView tvSnippet) {
                super(v);
                this.tvChapter = tvChapter;
                this.tvSnippet = tvSnippet;
            }
        }
    }
}
