package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.group12.R;
import com.example.group12.util.BookCoverHelper;

import java.util.ArrayList;
import java.util.List;

public class AdvancedSearchAdapter extends RecyclerView.Adapter<AdvancedSearchAdapter.ViewHolder> {

    private final List<AdvancedSearchItem> items = new ArrayList<>();
    private OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(AdvancedSearchItem item);
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<AdvancedSearchItem> newItems) {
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
                .inflate(R.layout.item_advanced_search_result, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AdvancedSearchItem item = items.get(position);
        holder.tvBookTitle.setText(item.getTitle());
        holder.tvBookAuthor.setText(item.getAuthor());
        holder.tvBookCategory.setText(item.getCategory());
        holder.tvBookStatus.setText(item.getStatus());
        holder.tvBookRating.setText(item.getRating());
        holder.tvBookLanguage.setText("• " + item.getLanguage());
        holder.tvBookCoverInitial.setText(item.getInitial());

        Object coverModel = BookCoverHelper.resolveGlideModel(item.getCoverPath());
        if (holder.ivBookCover != null && coverModel != null) {
            holder.ivBookCover.setVisibility(View.VISIBLE);
            holder.tvBookCoverInitial.setVisibility(View.GONE);
            Glide.with(holder.ivBookCover).load(coverModel).centerCrop().into(holder.ivBookCover);
        } else if (holder.ivBookCover != null) {
            Glide.with(holder.ivBookCover).clear(holder.ivBookCover);
            holder.ivBookCover.setImageDrawable(null);
            holder.ivBookCover.setVisibility(View.GONE);
            holder.tvBookCoverInitial.setVisibility(View.VISIBLE);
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

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvBookTitle, tvBookAuthor, tvBookCategory, tvBookStatus, tvBookRating, tvBookLanguage, tvBookCoverInitial;
        ImageView ivBookCover, btnBookmark;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBookTitle = itemView.findViewById(R.id.tvBookTitle);
            tvBookAuthor = itemView.findViewById(R.id.tvBookAuthor);
            tvBookCategory = itemView.findViewById(R.id.tvBookCategory);
            tvBookStatus = itemView.findViewById(R.id.tvBookStatus);
            tvBookRating = itemView.findViewById(R.id.tvBookRating);
            tvBookLanguage = itemView.findViewById(R.id.tvBookLanguage);
            tvBookCoverInitial = itemView.findViewById(R.id.tvBookCoverInitial);
            ivBookCover = itemView.findViewById(R.id.ivBookCover);
            btnBookmark = itemView.findViewById(R.id.btnBookmark);
        }
    }
}
