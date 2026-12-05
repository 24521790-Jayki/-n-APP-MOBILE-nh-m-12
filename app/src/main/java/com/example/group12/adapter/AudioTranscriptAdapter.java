package com.example.group12.adapter;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.model.Paragraph;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

// Adapter hien thi transcript truc tiep theo tung doan van, tu dong to sang doan dang doc va cho phep cham de tua
public class AudioTranscriptAdapter extends RecyclerView.Adapter<AudioTranscriptAdapter.ViewHolder> {

    public interface OnParagraphTapListener {
        void onParagraphTap(int originalParagraphIndex);
    }

    public static class TranscriptItem {
        public final int originalParagraphIndex;
        public final String text;

        public TranscriptItem(int originalParagraphIndex, String text) {
            this.originalParagraphIndex = originalParagraphIndex;
            this.text = text;
        }
    }

    private final List<TranscriptItem> items = new ArrayList<>();
    private int activeOriginalParagraphIndex = -1;
    private OnParagraphTapListener listener;

    public void setOnParagraphTapListener(OnParagraphTapListener listener) {
        this.listener = listener;
    }

    public void setParagraphs(List<Paragraph> paragraphs) {
        items.clear();
        if (paragraphs != null) {
            for (int i = 0; i < paragraphs.size(); i++) {
                Paragraph p = paragraphs.get(i);
                if (p == null) continue;
                if ("image".equals(p.getParagraphType()) || "divider".equals(p.getParagraphType())) {
                    continue;
                }
                String text = p.getFullText() != null ? p.getFullText().trim() : "";
                if (!text.isEmpty()) {
                    items.add(new TranscriptItem(i, text));
                }
            }
        }
        notifyDataSetChanged();
    }

    /**
     * Cap nhat doan dang doc va tra ve vi tri adapter de cuon toi neu can.
     */
    public int setActiveParagraphIndex(int originalParagraphIndex) {
        if (this.activeOriginalParagraphIndex == originalParagraphIndex) {
            return findAdapterPosition(originalParagraphIndex);
        }
        int prevAdapterPos = findAdapterPosition(this.activeOriginalParagraphIndex);
        this.activeOriginalParagraphIndex = originalParagraphIndex;
        int nextAdapterPos = findAdapterPosition(originalParagraphIndex);

        if (prevAdapterPos >= 0) {
            notifyItemChanged(prevAdapterPos);
        }
        if (nextAdapterPos >= 0) {
            notifyItemChanged(nextAdapterPos);
        }
        return nextAdapterPos;
    }

    public int findAdapterPosition(int originalParagraphIndex) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).originalParagraphIndex == originalParagraphIndex) {
                return i;
            }
        }
        return -1;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_audio_transcript, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TranscriptItem item = items.get(position);
        boolean isActive = (item.originalParagraphIndex == activeOriginalParagraphIndex);

        holder.tvLine.setText(item.text);
        if (isActive) {
            holder.itemView.setBackgroundColor(MaterialColors.getColor(
                    holder.itemView, com.google.android.material.R.attr.colorSecondaryContainer, Color.parseColor("#F5F3FF")));
            holder.indicator.setVisibility(View.VISIBLE);
            holder.tvLine.setTextColor(MaterialColors.getColor(
                    holder.tvLine, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.parseColor("#4C1D95")));
            holder.tvLine.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            holder.itemView.setBackgroundColor(Color.TRANSPARENT);
            holder.indicator.setVisibility(View.INVISIBLE);
            holder.tvLine.setTextColor(MaterialColors.getColor(
                    holder.tvLine, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.parseColor("#475569")));
            holder.tvLine.setTypeface(Typeface.DEFAULT);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onParagraphTap(item.originalParagraphIndex);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final View indicator;
        final TextView tvLine;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            indicator = itemView.findViewById(R.id.viewActiveIndicator);
            tvLine = itemView.findViewById(R.id.tvTranscriptLine);
        }
    }
}
