package com.example.group12.adapter;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.group12.R;
import com.example.group12.util.LanguageManager;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Adapter cho Thu vien Sach noi (Hero Tiep tuc nghe + danh sach sach TTS va file Audio)
public class AudioLibraryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public static final int FILTER_ALL = 0;
    public static final int FILTER_TTS = 1;
    public static final int FILTER_AUDIO_FILE = 2;
    public static final int FILTER_IN_PROGRESS = 3;
    public static final int FILTER_UNSTARTED = 4;

    public static final int SORT_RECENT = 0;
    public static final int SORT_TITLE = 1;
    public static final int SORT_PROGRESS = 2;

    private static final int VIEW_TYPE_HERO = 0;
    private static final int VIEW_TYPE_ITEM = 1;

    public static class AudioLibraryItem {
        public final boolean isAudioFile;
        public final long audiobookId;
        public final int bookId;
        public final String title;
        public final String author;
        public final String coverPath;
        public final String typeBadge;
        public final String statusMeta;
        public final int progressPercent;
        public final boolean hasProgress;
        public final long lastUpdatedAt;
        public final int chapterNumber;
        public final int paragraphIndex;

        public AudioLibraryItem(
                boolean isAudioFile,
                long audiobookId,
                int bookId,
                String title,
                String author,
                String coverPath,
                String typeBadge,
                String statusMeta,
                int progressPercent,
                boolean hasProgress,
                long lastUpdatedAt,
                int chapterNumber,
                int paragraphIndex
        ) {
            this.isAudioFile = isAudioFile;
            this.audiobookId = audiobookId;
            this.bookId = bookId;
            this.title = title != null ? title.trim() : "";
            this.author = author != null ? author.trim() : "";
            this.coverPath = coverPath;
            this.typeBadge = typeBadge != null ? typeBadge : "";
            this.statusMeta = statusMeta != null ? statusMeta : "";
            this.progressPercent = Math.max(0, Math.min(100, progressPercent));
            this.hasProgress = hasProgress;
            this.lastUpdatedAt = lastUpdatedAt;
            this.chapterNumber = Math.max(1, chapterNumber);
            this.paragraphIndex = Math.max(0, paragraphIndex);
        }
    }

    public interface OnItemActionListener {
        void onOpenPlayer(AudioLibraryItem item, boolean autoPlay);
        void onMoreClick(AudioLibraryItem item, View anchor);
    }

    private final List<AudioLibraryItem> allItems = new ArrayList<>();
    private final List<AudioLibraryItem> displayedItems = new ArrayList<>();
    private AudioLibraryItem heroItem = null;
    private int currentFilter = FILTER_ALL;
    private int currentSort = SORT_RECENT;
    private String currentQuery = "";
    private OnItemActionListener listener;

    public void setOnItemActionListener(OnItemActionListener listener) {
        this.listener = listener;
    }

    public void setItems(List<AudioLibraryItem> items) {
        allItems.clear();
        if (items != null) {
            allItems.addAll(items);
        }
        rebuildFilteredList();
    }

    public void setFilter(int filter) {
        this.currentFilter = filter;
        rebuildFilteredList();
    }

    public void setSort(int sort) {
        this.currentSort = sort;
        rebuildFilteredList();
    }

    public void setSearchQuery(String query) {
        this.currentQuery = query != null ? query.trim().toLowerCase(Locale.getDefault()) : "";
        rebuildFilteredList();
    }

    public int getFilteredCount() {
        return displayedItems.size();
    }

    private void rebuildFilteredList() {
        displayedItems.clear();
        heroItem = null;

        // Tim item nghe gan day nhat de hien thi Hero card (chi khi khong search)
        if (currentQuery.isEmpty() && (currentFilter == FILTER_ALL || currentFilter == FILTER_IN_PROGRESS)) {
            long bestTs = 0L;
            for (AudioLibraryItem item : allItems) {
                if (item.hasProgress && item.lastUpdatedAt >= bestTs) {
                    bestTs = item.lastUpdatedAt;
                    heroItem = item;
                }
            }
        }

        for (AudioLibraryItem item : allItems) {
            if (currentFilter == FILTER_TTS && item.isAudioFile) continue;
            if (currentFilter == FILTER_AUDIO_FILE && !item.isAudioFile) continue;
            if (currentFilter == FILTER_IN_PROGRESS && !item.hasProgress) continue;
            if (currentFilter == FILTER_UNSTARTED && item.hasProgress) continue;

            if (!currentQuery.isEmpty()) {
                boolean matchTitle = item.title.toLowerCase(Locale.getDefault()).contains(currentQuery);
                boolean matchAuthor = item.author.toLowerCase(Locale.getDefault()).contains(currentQuery);
                if (!matchTitle && !matchAuthor) continue;
            }
            displayedItems.add(item);
        }

        displayedItems.sort((a, b) -> {
            if (currentSort == SORT_TITLE) {
                return a.title.compareToIgnoreCase(b.title);
            } else if (currentSort == SORT_PROGRESS) {
                int cmp = Integer.compare(b.progressPercent, a.progressPercent);
                if (cmp != 0) return cmp;
                return Long.compare(b.lastUpdatedAt, a.lastUpdatedAt);
            } else {
                // SORT_RECENT: uu tien co tien do va thoi gian nghe gan nhat
                if (a.hasProgress != b.hasProgress) return a.hasProgress ? -1 : 1;
                int cmp = Long.compare(b.lastUpdatedAt, a.lastUpdatedAt);
                if (cmp != 0) return cmp;
                return a.title.compareToIgnoreCase(b.title);
            }
        });

        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (heroItem != null && position == 0) {
            return VIEW_TYPE_HERO;
        }
        return VIEW_TYPE_ITEM;
    }

    @Override
    public int getItemCount() {
        return displayedItems.size() + (heroItem != null ? 1 : 0);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_HERO) {
            View v = inflater.inflate(R.layout.item_audio_hero, parent, false);
            return new HeroViewHolder(v);
        }
        View v = inflater.inflate(R.layout.item_audio_book, parent, false);
        return new ItemViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof HeroViewHolder) {
            bindHero((HeroViewHolder) holder, heroItem);
        } else if (holder instanceof ItemViewHolder) {
            int dataIdx = heroItem != null ? position - 1 : position;
            if (dataIdx >= 0 && dataIdx < displayedItems.size()) {
                bindItem((ItemViewHolder) holder, displayedItems.get(dataIdx));
            }
        }
    }

    private void bindHero(HeroViewHolder h, AudioLibraryItem item) {
        if (item == null) return;
        android.content.Context loc = LanguageManager.getLocalizedContext(h.itemView.getContext());
        String displayTitle = !item.title.isEmpty() ? item.title : loc.getString(R.string.audio_lib_untitled);
        String displayMeta = !item.statusMeta.isEmpty() ? item.statusMeta : loc.getString(R.string.audio_lib_ready);
        h.tvTitle.setText(displayTitle);
        h.tvSubtitle.setText(displayMeta);
        h.progress.setProgress(Math.max(4, item.progressPercent));
        loadCoverOrInitial(h.ivCover, h.tvInitial, item.coverPath, displayTitle);

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOpenPlayer(item, false);
        });
        h.btnPlay.setOnClickListener(v -> {
            if (listener != null) listener.onOpenPlayer(item, true);
        });
    }

    private void bindItem(ItemViewHolder h, AudioLibraryItem item) {
        android.content.Context loc = LanguageManager.getLocalizedContext(h.itemView.getContext());
        String displayTitle = !item.title.isEmpty() ? item.title : loc.getString(R.string.audio_lib_untitled);
        String displayAuthor = !item.author.isEmpty() ? item.author : loc.getString(R.string.unknown_author);
        String displayBadge = !item.typeBadge.isEmpty() ? item.typeBadge : loc.getString(R.string.audio_lib_filter_tts);
        String displayMeta = !item.statusMeta.isEmpty() ? item.statusMeta : loc.getString(R.string.audio_lib_ready);

        h.tvTitle.setText(displayTitle);
        h.tvAuthor.setText(displayAuthor);
        h.tvTypeBadge.setText(displayBadge);
        h.tvStatusMeta.setText(displayMeta);

        if (item.isAudioFile) {
            ViewCompat.setBackgroundTintList(h.tvTypeBadge, ColorStateList.valueOf(MaterialColors.getColor(
                    h.tvTypeBadge, com.google.android.material.R.attr.colorPrimaryContainer)));
            h.tvTypeBadge.setTextColor(MaterialColors.getColor(
                    h.tvTypeBadge, com.google.android.material.R.attr.colorOnPrimaryContainer));
            h.btnMore.setVisibility(View.VISIBLE);
        } else {
            ViewCompat.setBackgroundTintList(h.tvTypeBadge, ColorStateList.valueOf(MaterialColors.getColor(
                    h.tvTypeBadge, com.google.android.material.R.attr.colorSecondaryContainer)));
            h.tvTypeBadge.setTextColor(MaterialColors.getColor(
                    h.tvTypeBadge, com.google.android.material.R.attr.colorOnSecondaryContainer));
            h.btnMore.setVisibility(View.GONE);
        }

        if (item.hasProgress && item.progressPercent > 0) {
            h.progress.setVisibility(View.VISIBLE);
            h.progress.setProgress(item.progressPercent);
        } else {
            h.progress.setVisibility(View.GONE);
        }

        loadCoverOrInitial(h.ivCover, h.tvInitial, item.coverPath, item.title);

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOpenPlayer(item, false);
        });
        h.btnQuickPlay.setOnClickListener(v -> {
            if (listener != null) listener.onOpenPlayer(item, true);
        });
        h.btnMore.setOnClickListener(v -> {
            if (listener != null) listener.onMoreClick(item, v);
        });
    }

    private void loadCoverOrInitial(ImageView iv, TextView tvInitial, String coverPath, String title) {
        String clean = title != null ? title.trim() : "";
        String initial = clean.isEmpty() ? "BK" : clean.substring(0, Math.min(2, clean.length())).toUpperCase(Locale.getDefault());
        tvInitial.setText(initial);

        if (coverPath == null || coverPath.trim().isEmpty()) {
            tvInitial.setVisibility(View.VISIBLE);
            iv.setImageDrawable(null);
            return;
        }
        String trimmed = coverPath.trim();
        Object model;
        if (trimmed.startsWith("content://") || trimmed.startsWith("file://")) {
            model = trimmed;
        } else {
            model = com.example.group12.util.BookCoverHelper.resolveGlideModel(trimmed);
            if (model == null) {
                tvInitial.setVisibility(View.VISIBLE);
                iv.setImageDrawable(null);
                return;
            }
        }
        Glide.with(iv.getContext())
                .load(model)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object m, @NonNull Target<Drawable> t, boolean isFirst) {
                        tvInitial.setVisibility(View.VISIBLE);
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m, Target<Drawable> t, @NonNull DataSource ds, boolean isFirst) {
                        tvInitial.setVisibility(View.GONE);
                        return false;
                    }
                })
                .into(iv);
    }

    static class HeroViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivCover;
        final TextView tvInitial;
        final TextView tvTitle;
        final TextView tvSubtitle;
        final ProgressBar progress;
        final ImageButton btnPlay;

        HeroViewHolder(@NonNull View itemView) {
            super(itemView);
            ivCover = itemView.findViewById(R.id.ivHeroCover);
            tvInitial = itemView.findViewById(R.id.tvHeroInitial);
            tvTitle = itemView.findViewById(R.id.tvHeroTitle);
            tvSubtitle = itemView.findViewById(R.id.tvHeroSubtitle);
            progress = itemView.findViewById(R.id.progressHero);
            btnPlay = itemView.findViewById(R.id.btnHeroPlay);
        }
    }

    static class ItemViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivCover;
        final TextView tvInitial;
        final TextView tvTypeBadge;
        final TextView tvStatusMeta;
        final TextView tvTitle;
        final TextView tvAuthor;
        final ProgressBar progress;
        final ImageButton btnQuickPlay;
        final ImageButton btnMore;

        ItemViewHolder(@NonNull View itemView) {
            super(itemView);
            ivCover = itemView.findViewById(R.id.ivAudioCover);
            tvInitial = itemView.findViewById(R.id.tvAudioInitial);
            tvTypeBadge = itemView.findViewById(R.id.tvAudioTypeBadge);
            tvStatusMeta = itemView.findViewById(R.id.tvAudioStatusMeta);
            tvTitle = itemView.findViewById(R.id.tvAudioTitle);
            tvAuthor = itemView.findViewById(R.id.tvAudioAuthor);
            progress = itemView.findViewById(R.id.progressAudioItem);
            btnQuickPlay = itemView.findViewById(R.id.btnQuickPlay);
            btnMore = itemView.findViewById(R.id.btnAudioItemMore);
        }
    }
}
