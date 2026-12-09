package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.util.BookCoverHelper;

import java.util.ArrayList;
import java.util.List;

public class SearchResultAdapter extends RecyclerView.Adapter<SearchResultAdapter.ViewHolder> {

    private final List<SearchResultItem> items = new ArrayList<>();
    private OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(SearchResultItem item);
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<SearchResultItem> newItems) {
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
                .inflate(R.layout.item_search_result, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SearchResultItem item = items.get(position);
        holder.tvBookTitle.setText(item.getTitle());
        holder.tvBookAuthor.setText(item.getAuthor());
        holder.tvBookTag.setText(item.getTag());
        holder.tvBookCoverInitial.setText(item.getInitial());
        BookCoverHelper.loadCoverWithPresetFallback(
                holder.ivBookCover,
                holder.tvBookCoverInitial,
                item.getCoverPath()
        );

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

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvBookTitle, tvBookAuthor, tvBookTag, tvBookCoverInitial;
        ImageView ivBookCover, btnBookmark;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBookTitle = itemView.findViewById(R.id.tvBookTitle);
            tvBookAuthor = itemView.findViewById(R.id.tvBookAuthor);
            tvBookTag = itemView.findViewById(R.id.tvBookTag);
            tvBookCoverInitial = itemView.findViewById(R.id.tvBookCoverInitial);
            ivBookCover = itemView.findViewById(R.id.ivBookCover);
            btnBookmark = itemView.findViewById(R.id.btnBookmark);
        }
    }
}
