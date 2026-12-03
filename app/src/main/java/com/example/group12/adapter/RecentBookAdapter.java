package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.api.Book;

import java.util.ArrayList;
import java.util.List;

public class RecentBookAdapter extends RecyclerView.Adapter<RecentBookAdapter.BookViewHolder> {

    private final List<Book> books = new ArrayList<>();
    private final OnBookClickListener listener;

    public interface OnBookClickListener {
        void onBookClick(Book book);
    }

    public RecentBookAdapter(OnBookClickListener listener) {
        this.listener = listener;
    }

    public void setBooks(List<Book> newBooks) {
        books.clear();

        if (newBooks != null) {
            books.addAll(newBooks);
        }

        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BookViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recent_book, parent, false);

        return new BookViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull BookViewHolder holder,
            int position
    ) {
        Book book = books.get(position);

        String title = book.getTitle();
        String author = book.getAuthor();

        holder.tvTitle.setText(
                title != null ? title : "Chưa có tên sách"
        );

        holder.tvAuthor.setText(
                author != null && !author.isEmpty()
                        ? author
                        : "Chưa rõ tác giả"
        );

        holder.tvCover.setText(
                title != null && !title.isEmpty()
                        ? title
                        : "SÁCH MỚI"
        );

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onBookClick(book);
            }
        });
    }

    @Override
    public int getItemCount() {
        return books.size();
    }

    static class BookViewHolder extends RecyclerView.ViewHolder {

        TextView tvTitle;
        TextView tvAuthor;
        TextView tvCover;

        public BookViewHolder(@NonNull View itemView) {
            super(itemView);

            tvTitle = itemView.findViewById(R.id.tvRecentTitle);
            tvAuthor = itemView.findViewById(R.id.tvRecentAuthor);
            tvCover = itemView.findViewById(R.id.tvRecentCover);
        }
    }
}
