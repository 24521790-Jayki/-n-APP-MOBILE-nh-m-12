package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.util.LanguageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ReadingHistoryAdapter extends RecyclerView.Adapter<ReadingHistoryAdapter.HistoryViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(ReadingHistoryItem item);
    }

    private final List<ReadingHistoryItem> items = new ArrayList<>();
    private OnItemClickListener listener;

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<ReadingHistoryItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reading_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        ReadingHistoryItem item = items.get(position);
        android.content.Context loc = LanguageManager.getLocalizedContext(holder.itemView.getContext());
        String title = item.getTitle() != null && !item.getTitle().trim().isEmpty()
                ? item.getTitle().trim()
                : loc.getString(R.string.offline_book_fallback, item.getBookId());
        String author = item.getAuthor() != null && !item.getAuthor().trim().isEmpty()
                ? item.getAuthor().trim()
                : loc.getString(R.string.unknown_author);

        holder.tvBookTitle.setText(title);
        holder.tvBookAuthor.setText(author);
        holder.tvCoverInitial.setText(extractInitials(title));
        holder.tvReadingPosition.setText(item.getPositionLabel());
        holder.tvLastReadTime.setText(item.getLastReadLabel());

        if (item.getDurationLabel() != null && !item.getDurationLabel().isEmpty()) {
            holder.tvReadingDuration.setVisibility(View.VISIBLE);
            holder.tvReadingDuration.setText(item.getDurationLabel());
        } else {
            holder.tvReadingDuration.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onItemClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private String extractInitials(String title) {
        String trimmed = title.trim();
        if (trimmed.isEmpty()) {
            return "BK";
        }
        return trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase(Locale.getDefault());
    }

    public static class HistoryViewHolder extends RecyclerView.ViewHolder {
        final TextView tvCoverInitial;
        final TextView tvBookTitle;
        final TextView tvBookAuthor;
        final TextView tvReadingPosition;
        final TextView tvLastReadTime;
        final TextView tvReadingDuration;

        HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCoverInitial = itemView.findViewById(R.id.tvCoverInitial);
            tvBookTitle = itemView.findViewById(R.id.tvBookTitle);
            tvBookAuthor = itemView.findViewById(R.id.tvBookAuthor);
            tvReadingPosition = itemView.findViewById(R.id.tvReadingPosition);
            tvLastReadTime = itemView.findViewById(R.id.tvLastReadTime);
            tvReadingDuration = itemView.findViewById(R.id.tvReadingDuration);
        }
    }
}
