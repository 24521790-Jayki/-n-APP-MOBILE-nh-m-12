package com.example.group12.adapter;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.model.Chapter;
import com.example.group12.util.LanguageManager;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

// Adapter hien thi danh sach chuong trong AudioPlayerActivity
public class AudioChapterAdapter extends RecyclerView.Adapter<AudioChapterAdapter.ViewHolder> {

    public interface OnChapterClickListener {
        void onChapterClick(int chapterIndex);
    }

    private final List<Chapter> chapters = new ArrayList<>();
    private int activeChapterIndex = 0;
    private OnChapterClickListener listener;

    public void setOnChapterClickListener(OnChapterClickListener listener) {
        this.listener = listener;
    }

    public void setChapters(List<Chapter> list) {
        chapters.clear();
        if (list != null) {
            chapters.addAll(list);
        }
        notifyDataSetChanged();
    }

    public void setActiveChapterIndex(int index) {
        int prev = activeChapterIndex;
        activeChapterIndex = index;
        if (prev >= 0 && prev < chapters.size()) notifyItemChanged(prev);
        if (index >= 0 && index < chapters.size()) notifyItemChanged(index);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_audio_chapter, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Chapter chapter = chapters.get(position);
        boolean isActive = (position == activeChapterIndex);

        holder.tvNumber.setText(String.valueOf(position + 1));
        String title = chapter.getTitle() != null && !chapter.getTitle().trim().isEmpty()
                ? chapter.getTitle().trim()
                : LanguageManager.getLocalizedContext(holder.itemView.getContext())
                        .getString(R.string.audio_chapter_format, position + 1);
        holder.tvName.setText(title);

        if (isActive) {
            holder.itemView.setBackgroundColor(MaterialColors.getColor(
                    holder.itemView, com.google.android.material.R.attr.colorSecondaryContainer, Color.parseColor("#F5F3FF")));
            holder.tvName.setTextColor(MaterialColors.getColor(
                    holder.tvName, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.parseColor("#6D28D9")));
            holder.tvName.setTypeface(Typeface.DEFAULT_BOLD);
            holder.ivPlaying.setVisibility(View.VISIBLE);
        } else {
            holder.itemView.setBackgroundColor(Color.TRANSPARENT);
            holder.tvName.setTextColor(MaterialColors.getColor(
                    holder.tvName, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#1E293B")));
            holder.tvName.setTypeface(Typeface.DEFAULT);
            holder.ivPlaying.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onChapterClick(position);
            }
        });
    }

    @Override
    public int getItemCount() {
        return chapters.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvNumber;
        final TextView tvName;
        final ImageView ivPlaying;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvNumber = itemView.findViewById(R.id.tvChapterNumberBadge);
            tvName = itemView.findViewById(R.id.tvChapterName);
            ivPlaying = itemView.findViewById(R.id.ivChapterPlaying);
        }
    }
}
