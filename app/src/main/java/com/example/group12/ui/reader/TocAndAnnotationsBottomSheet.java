package com.example.group12.ui.reader;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.AnnotationDao;
import com.example.group12.db.entity.BookmarkEntity;
import com.example.group12.db.entity.HighlightEntity;
import com.example.group12.model.Chapter;
import com.example.group12.util.AppExecutors;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Unified 3-tab BottomSheet for EPUB Table of Contents (nested depth), Bookmarks, and Highlights/Notes.
 */
public class TocAndAnnotationsBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onChapterSelected(int chapterIndex);
        void onBookmarkSelected(BookmarkEntity bookmark);
        void onHighlightSelected(HighlightEntity highlight);
        void onJumpBackRequested();
    }

    private int bookId = -1;
    private int currentChapterIndex = 0;
    private boolean canJumpBack = false;
    private List<Chapter> chapters = new ArrayList<>();
    private List<BookmarkEntity> bookmarks = new ArrayList<>();
    private List<HighlightEntity> highlights = new ArrayList<>();
    private Listener listener;

    private RecyclerView rvList;
    private TextView txtEmpty;
    private int selectedTab = 0;

    public void setData(int bookId, List<Chapter> chapters, int currentChapterIndex, boolean canJumpBack, Listener listener) {
        this.bookId = bookId;
        this.chapters = chapters != null ? chapters : new ArrayList<>();
        this.currentChapterIndex = currentChapterIndex;
        this.canJumpBack = canJumpBack;
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_toc_annotations, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        rvList = view.findViewById(R.id.rvTocList);
        txtEmpty = view.findViewById(R.id.txtEmptyTab);
        TabLayout tabLayout = view.findViewById(R.id.tabLayoutToc);
        MaterialButton btnJumpBack = view.findViewById(R.id.btnJumpBack);

        rvList.setLayoutManager(new LinearLayoutManager(requireContext()));

        if (canJumpBack) {
            btnJumpBack.setVisibility(View.VISIBLE);
            btnJumpBack.setOnClickListener(v -> {
                if (listener != null) listener.onJumpBackRequested();
                dismiss();
            });
        }

        tabLayout.addTab(tabLayout.newTab().setText(getString(R.string.toc_tab_toc, chapters.size())));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.toc_tab_bookmarks));
        tabLayout.addTab(tabLayout.newTab().setText(R.string.toc_tab_highlights));

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                selectedTab = tab.getPosition();
                renderCurrentTab();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        if (bookId != -1) {
            AnnotationDao dao = AppDatabase.getInstance(requireContext()).annotationDao();
            dao.getBookmarksForBookLive(bookId).observe(getViewLifecycleOwner(), list -> {
                bookmarks = list != null ? list : new ArrayList<>();
                TabLayout.Tab tab = tabLayout.getTabAt(1);
                if (tab != null) tab.setText(getString(R.string.toc_tab_bookmarks_count, bookmarks.size()));
                if (selectedTab == 1) renderCurrentTab();
            });
            dao.getHighlightsForBookLive(bookId).observe(getViewLifecycleOwner(), list -> {
                highlights = list != null ? list : new ArrayList<>();
                TabLayout.Tab tab = tabLayout.getTabAt(2);
                if (tab != null) tab.setText(getString(R.string.toc_tab_highlights_count, highlights.size()));
                if (selectedTab == 2) renderCurrentTab();
            });
        }

        renderCurrentTab();
    }

    private void renderCurrentTab() {
        if (rvList == null) return;
        if (selectedTab == 0) {
            if (chapters.isEmpty()) {
                showEmpty(getString(R.string.toc_empty_chapters));
            } else {
                hideEmpty();
                rvList.setAdapter(new TocChapterAdapter(chapters, currentChapterIndex));
                if (currentChapterIndex >= 0 && currentChapterIndex < chapters.size()) {
                    rvList.scrollToPosition(Math.max(0, currentChapterIndex - 2));
                }
            }
        } else if (selectedTab == 1) {
            if (bookmarks.isEmpty()) {
                showEmpty(getString(R.string.toc_empty_bookmarks));
            } else {
                hideEmpty();
                rvList.setAdapter(new BookmarkListAdapter(bookmarks));
            }
        } else {
            if (highlights.isEmpty()) {
                showEmpty(getString(R.string.toc_empty_highlights));
            } else {
                hideEmpty();
                rvList.setAdapter(new HighlightListAdapter(highlights));
            }
        }
    }

    private void showEmpty(String msg) {
        txtEmpty.setText(msg);
        txtEmpty.setVisibility(View.VISIBLE);
        rvList.setVisibility(View.GONE);
    }

    private void hideEmpty() {
        txtEmpty.setVisibility(View.GONE);
        rvList.setVisibility(View.VISIBLE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String formatTime(long millis) {
        return new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(new Date(millis));
    }

    // === Tab 1: Chapters ===

    private class TocChapterAdapter extends RecyclerView.Adapter<TocChapterAdapter.VH> {
        private final List<Chapter> items;
        private final int activeIdx;

        TocChapterAdapter(List<Chapter> items, int activeIdx) {
            this.items = items;
            this.activeIdx = activeIdx;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView tv = new TextView(parent.getContext());
            tv.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tv.setTextSize(14f);
            return new VH(tv);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            Chapter ch = items.get(position);
            int indent = dp(12 + Math.min(3, ch.getDepth()) * 16);
            holder.tv.setPadding(indent, dp(12), dp(12), dp(12));
            String title = ch.getTitle() != null && !ch.getTitle().isEmpty()
                    ? ch.getTitle() : getString(R.string.chapter_numbered_format, position + 1);
            holder.tv.setText((position + 1) + ". " + title);

            boolean isActive = (position == activeIdx);
            int primaryColor = MaterialColors.getColor(
                    holder.tv, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#2563EB"));
            int onSurfaceColor = MaterialColors.getColor(
                    holder.tv, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#1F2937"));
            int primaryContainerColor = MaterialColors.getColor(
                    holder.tv, com.google.android.material.R.attr.colorPrimaryContainer, Color.parseColor("#EFF6FF"));
            holder.tv.setTextColor(isActive ? primaryColor : onSurfaceColor);
            holder.tv.setTypeface(null, isActive ? Typeface.BOLD : Typeface.NORMAL);
            holder.tv.setBackgroundColor(isActive ? primaryContainerColor : Color.TRANSPARENT);

            holder.tv.setOnClickListener(v -> {
                if (listener != null) listener.onChapterSelected(position);
                dismiss();
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tv;
            VH(TextView tv) {
                super(tv);
                this.tv = tv;
            }
        }
    }

    // === Tab 2: Bookmarks ===

    private class BookmarkListAdapter extends RecyclerView.Adapter<BookmarkListAdapter.VH> {
        private final List<BookmarkEntity> items;

        BookmarkListAdapter(List<BookmarkEntity> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView title = new TextView(parent.getContext());
            title.setTextSize(13f);
            title.setTypeface(null, Typeface.BOLD);
            title.setTextColor(MaterialColors.getColor(
                    parent, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#111827")));

            TextView snippet = new TextView(parent.getContext());
            snippet.setTextSize(13f);
            snippet.setTextColor(MaterialColors.getColor(
                    parent, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.parseColor("#4B5563")));
            snippet.setMaxLines(2);

            TextView meta = new TextView(parent.getContext());
            meta.setTextSize(11f);
            meta.setTextColor(MaterialColors.getColor(
                    parent, com.google.android.material.R.attr.colorOutline, Color.parseColor("#9CA3AF")));

            row.addView(title);
            row.addView(snippet);
            row.addView(meta);
            return new VH(row, title, snippet, meta);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            BookmarkEntity bm = items.get(position);
            holder.title.setText(bm.getChapterTitle() != null && !bm.getChapterTitle().isEmpty()
                    ? getString(R.string.chapter_numbered_title_format, bm.getChapterIndex() + 1, bm.getChapterTitle())
                    : getString(R.string.chapter_numbered_format, bm.getChapterIndex() + 1));
            holder.snippet.setText(bm.getSnippet() != null && !bm.getSnippet().isEmpty()
                    ? bm.getSnippet() : getString(R.string.toc_para_label, bm.getParagraphIndex() + 1));
            holder.meta.setText(getString(R.string.toc_bookmark_meta, bm.getParagraphIndex() + 1, formatTime(bm.getCreatedAt())));

            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onBookmarkSelected(bm);
                dismiss();
            });
            holder.itemView.setOnLongClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.toc_delete_bookmark_title)
                        .setMessage(R.string.toc_delete_bookmark_msg)
                        .setPositiveButton(R.string.btn_delete, (d, w) -> AppExecutors.getInstance().io().execute(() ->
                                AppDatabase.getInstance(requireContext()).annotationDao().deleteBookmarkById(bm.getId())))
                        .setNegativeButton(R.string.btn_cancel, null)
                        .show();
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView title, snippet, meta;
            VH(View v, TextView title, TextView snippet, TextView meta) {
                super(v);
                this.title = title;
                this.snippet = snippet;
                this.meta = meta;
            }
        }
    }

    // === Tab 3: Highlights & Notes ===

    private class HighlightListAdapter extends RecyclerView.Adapter<HighlightListAdapter.VH> {
        private final List<HighlightEntity> items;

        HighlightListAdapter(List<HighlightEntity> items) {
            this.items = items;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout root = new LinearLayout(parent.getContext());
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setPadding(dp(8), dp(10), dp(12), dp(10));
            root.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View colorBar = new View(parent.getContext());
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(4), ViewGroup.LayoutParams.MATCH_PARENT);
            barLp.setMarginEnd(dp(10));
            colorBar.setLayoutParams(barLp);

            LinearLayout col = new LinearLayout(parent.getContext());
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView quote = new TextView(parent.getContext());
            quote.setTextSize(13.5f);
            quote.setTextColor(MaterialColors.getColor(
                    parent, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#111827")));
            quote.setMaxLines(3);

            TextView note = new TextView(parent.getContext());
            note.setTextSize(12.5f);
            note.setTypeface(null, Typeface.ITALIC);
            note.setTextColor(MaterialColors.getColor(
                    parent, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#2563EB")));

            TextView meta = new TextView(parent.getContext());
            meta.setTextSize(11f);
            meta.setTextColor(MaterialColors.getColor(
                    parent, com.google.android.material.R.attr.colorOutline, Color.parseColor("#9CA3AF")));

            col.addView(quote);
            col.addView(note);
            col.addView(meta);
            root.addView(colorBar);
            root.addView(col);
            return new VH(root, colorBar, quote, note, meta);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            HighlightEntity hl = items.get(position);
            try {
                holder.colorBar.setBackgroundColor(Color.parseColor(hl.getColorHex()));
            } catch (Exception e) {
                holder.colorBar.setBackgroundColor(Color.parseColor(HighlightEntity.COLOR_YELLOW));
            }
            holder.quote.setText("“" + (hl.getSelectedText() != null ? hl.getSelectedText() : "") + "”");
            if (hl.getNote() != null && !hl.getNote().trim().isEmpty()) {
                holder.note.setVisibility(View.VISIBLE);
                holder.note.setText(getString(R.string.toc_highlight_note_prefix, hl.getNote().trim()));
            } else {
                holder.note.setVisibility(View.GONE);
            }
            holder.meta.setText(getString(R.string.toc_highlight_meta,
                    hl.getChapterIndex() + 1, hl.getParagraphIndex() + 1, formatTime(hl.getCreatedAt())));

            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onHighlightSelected(hl);
                dismiss();
            });
            holder.itemView.setOnLongClickListener(v -> {
                showHighlightEditDialog(hl);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final View colorBar;
            final TextView quote, note, meta;
            VH(View v, View colorBar, TextView quote, TextView note, TextView meta) {
                super(v);
                this.colorBar = colorBar;
                this.quote = quote;
                this.note = note;
                this.meta = meta;
            }
        }
    }

    private void showHighlightEditDialog(HighlightEntity hl) {
        EditText editNote = new EditText(requireContext());
        editNote.setHint(R.string.toc_edit_highlight_hint);
        editNote.setText(hl.getNote() != null ? hl.getNote() : "");
        int pad = dp(16);
        editNote.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.toc_edit_highlight_title)
                .setView(editNote)
                .setPositiveButton(R.string.toc_save_note, (d, w) -> {
                    String newNote = editNote.getText().toString().trim();
                    AppExecutors.getInstance().io().execute(() ->
                            AppDatabase.getInstance(requireContext()).annotationDao().updateHighlightNote(hl.getId(), newNote));
                })
                .setNegativeButton(R.string.toc_delete_highlight, (d, w) -> AppExecutors.getInstance().io().execute(() ->
                        AppDatabase.getInstance(requireContext()).annotationDao().deleteHighlightById(hl.getId())))
                .setNeutralButton(R.string.btn_cancel, null)
                .show();
    }
}
