package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.group12.R;
import com.example.group12.util.LanguageManager;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OfflineBookAdapter extends RecyclerView.Adapter<OfflineBookAdapter.ViewHolder> {

    public static class OfflineItem {
        public final boolean isAudio;
        public final int bookId;
        public final long audiobookId;
        public final String title;
        public final String author;
        public final String metaInfo;
        public final String epubPath;
        public final String coverPath;
        public final boolean isLocalBook;

        public OfflineItem(
                boolean isAudio,
                int bookId,
                long audiobookId,
                String title,
                String author,
                String metaInfo,
                String epubPath,
                String coverPath,
                boolean isLocalBook
        ) {
            this.isAudio = isAudio;
            this.bookId = bookId;
            this.audiobookId = audiobookId;
            this.title = title;
            this.author = author;
            this.metaInfo = metaInfo;
            this.epubPath = epubPath;
            this.coverPath = coverPath;
            this.isLocalBook = isLocalBook;
        }
    }

    public interface Listener {
        void onOpenItem(OfflineItem item);
        void onMoreClick(View anchor, OfflineItem item);
    }

    private final List<OfflineItem> items = new ArrayList<>();
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<OfflineItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_offline_book, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        OfflineItem item = items.get(position);
        holder.tvTitle.setText(item.title);
        holder.tvAuthor.setText(item.author);
        holder.tvMetaInfo.setText(item.metaInfo);

        String trimmed = item.title != null ? item.title.trim() : "";
        String initial = trimmed.isEmpty()
                ? (item.isAudio ? "AU" : "BK")
                : trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase(Locale.getDefault());
        holder.tvCoverInitial.setText(initial);

        Object coverModel = com.example.group12.util.BookCoverHelper.resolveGlideModel(item.coverPath);
        if (coverModel != null) {
            holder.ivCover.setVisibility(View.VISIBLE);
            holder.tvCoverInitial.setVisibility(View.GONE);
            Glide.with(holder.ivCover).load(coverModel).centerCrop().into(holder.ivCover);
        } else {
            Glide.with(holder.ivCover).clear(holder.ivCover);
            holder.ivCover.setImageDrawable(null);
            holder.ivCover.setVisibility(View.GONE);
            holder.tvCoverInitial.setVisibility(View.VISIBLE);
        }

        android.content.Context loc = LanguageManager.getLocalizedContext(holder.itemView.getContext());
        if (item.isAudio) {
            holder.btnPrimaryAction.setText(loc.getString(R.string.offline_action_listen));
            holder.ivFormatIcon.setImageResource(R.drawable.ic_audio_badge);
        } else {
            holder.btnPrimaryAction.setText(loc.getString(R.string.offline_action_read));
            holder.ivFormatIcon.setImageResource(R.drawable.ic_book_open);
        }

        holder.btnPrimaryAction.setOnClickListener(v -> {
            if (listener != null) listener.onOpenItem(item);
        });
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOpenItem(item);
        });
        holder.btnMore.setOnClickListener(v -> {
            if (listener != null) listener.onMoreClick(v, item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvCoverInitial;
        final ImageView ivCover;
        final TextView tvTitle;
        final TextView tvAuthor;
        final TextView tvMetaInfo;
        final MaterialButton btnPrimaryAction;
        final ImageButton btnMore;
        final ImageView ivFormatIcon;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCoverInitial = itemView.findViewById(R.id.tvCoverInitial);
            ivCover = itemView.findViewById(R.id.ivCover);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvAuthor = itemView.findViewById(R.id.tvAuthor);
            tvMetaInfo = itemView.findViewById(R.id.tvMetaInfo);
            btnPrimaryAction = itemView.findViewById(R.id.btnPrimaryAction);
            btnMore = itemView.findViewById(R.id.btnMore);
            ivFormatIcon = itemView.findViewById(R.id.ivFormatIcon);
        }
    }
}
