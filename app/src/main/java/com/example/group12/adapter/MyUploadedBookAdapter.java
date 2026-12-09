package com.example.group12.adapter;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;

import java.util.ArrayList;
import java.util.List;

public class MyUploadedBookAdapter extends RecyclerView.Adapter<MyUploadedBookAdapter.ViewHolder> {

    private final List<MyUploadedBookItem> items = new ArrayList<>();
    private OnItemClickListener listener;
    private OnMoreClickListener moreListener;
    private boolean showMoreButton = false;

    public interface OnItemClickListener {
        void onItemClick(MyUploadedBookItem item);
    }

    public interface OnMoreClickListener {
        void onMoreClick(MyUploadedBookItem item);
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public void setOnMoreClickListener(OnMoreClickListener moreListener) {
        this.moreListener = moreListener;
    }

    public void setShowMoreButton(boolean showMoreButton) {
        if (this.showMoreButton != showMoreButton) {
            this.showMoreButton = showMoreButton;
            notifyDataSetChanged();
        }
    }

    public void setItems(List<MyUploadedBookItem> newItems) {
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
                .inflate(R.layout.item_my_uploaded_book, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        android.content.Context ctx = holder.itemView.getContext();
        MyUploadedBookItem item = items.get(position);
        holder.tvBookTitle.setText(item.getTitle());
        holder.tvBookAuthor.setText(ctx.getString(R.string.uploaded_author_prefix, item.getAuthor()));
        holder.tvUploadDate.setText(ctx.getString(R.string.uploaded_date_prefix, item.getUploadDate()));
        holder.tvBookCoverInitial.setText(item.getInitial());

        boolean isApproved = "approved".equals(item.getStatus()) || "Đã duyệt".equals(item.getStatus());
        boolean isNoEpub = "no_epub".equals(item.getStatus());
        int statusTextRes = isApproved
                ? R.string.uploaded_status_approved
                : (isNoEpub ? R.string.uploaded_status_no_epub : R.string.uploaded_status_pending);
        holder.tvBookStatusBadge.setText(ctx.getString(statusTextRes));
        if (isApproved) {
            holder.tvBookStatusBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_success_bg)));
            holder.tvBookStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_success_fg));
        } else {
            holder.tvBookStatusBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_warning_bg)));
            holder.tvBookStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_warning_fg));
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onItemClick(item);
            }
        });

        holder.btnMore.setVisibility(showMoreButton ? View.VISIBLE : View.GONE);
        holder.btnMore.setOnClickListener(v -> {
            if (moreListener != null) {
                moreListener.onMoreClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvBookTitle, tvBookAuthor, tvUploadDate, tvBookStatusBadge, tvBookCoverInitial;
        ImageView btnMore;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBookTitle = itemView.findViewById(R.id.tvBookTitle);
            tvBookAuthor = itemView.findViewById(R.id.tvBookAuthor);
            tvUploadDate = itemView.findViewById(R.id.tvUploadDate);
            tvBookStatusBadge = itemView.findViewById(R.id.tvBookStatusBadge);
            tvBookCoverInitial = itemView.findViewById(R.id.tvBookCoverInitial);
            btnMore = itemView.findViewById(R.id.btnMore);
        }
    }
}
