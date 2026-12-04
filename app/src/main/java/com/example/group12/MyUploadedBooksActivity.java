package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.MyUploadedBookAdapter;
import com.example.group12.adapter.MyUploadedBookItem;
import com.example.group12.databinding.ActivityMyUploadedBooksBinding;
import com.example.group12.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.List;

public class MyUploadedBooksActivity extends AppCompatActivity {

    private static final String STATE_FILTER_TYPE = "state_filter_type";

    private ActivityMyUploadedBooksBinding binding;
    private MyUploadedBookAdapter adapter;
    private List<MyUploadedBookItem> allBooks = new ArrayList<>();
    private String currentFilterType = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMyUploadedBooksBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.rvMyUploadedBooks,
                binding.scrollEmptyState,
                null,
                false
        );

        if (savedInstanceState != null) {
            currentFilterType = savedInstanceState.getString(STATE_FILTER_TYPE, "all");
        }

        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnAddBook.setOnClickListener(v -> {
            Intent intent = new Intent(MyUploadedBooksActivity.this, UploadBookActivity.class);
            startActivity(intent);
        });

        adapter = new MyUploadedBookAdapter();
        binding.rvMyUploadedBooks.setLayoutManager(new LinearLayoutManager(this));
        binding.rvMyUploadedBooks.setAdapter(adapter);

        updateChipStyles(currentFilterType);
        filterBooks(statusForType(currentFilterType));

        binding.chipAll.setOnClickListener(v -> {
            currentFilterType = "all";
            updateChipStyles(currentFilterType);
            filterBooks("all");
        });

        binding.chipApproved.setOnClickListener(v -> {
            currentFilterType = "approved";
            updateChipStyles(currentFilterType);
            filterBooks("Đã duyệt");
        });

        binding.chipPending.setOnClickListener(v -> {
            currentFilterType = "pending";
            updateChipStyles(currentFilterType);
            filterBooks("Đang chờ duyệt");
        });

        adapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(MyUploadedBooksActivity.this, BookDetailActivity.class);
            intent.putExtra("book_title", item.getTitle());
            intent.putExtra("book_author", item.getAuthor());
            startActivity(intent);
        });
    }

    // Da xoa du lieu mau - chi su dung du lieu tu API

    private void updateChipStyles(String type) {
        int inactiveBg = Color.parseColor("#F1F5F9");
        int inactiveText = Color.parseColor("#4B5563");

        binding.chipAll.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipAll.setTextColor(inactiveText);
        binding.chipAll.setTypeface(null, Typeface.NORMAL);

        binding.chipApproved.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipApproved.setTextColor(inactiveText);
        binding.chipApproved.setTypeface(null, Typeface.NORMAL);

        binding.chipPending.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipPending.setTextColor(inactiveText);
        binding.chipPending.setTypeface(null, Typeface.NORMAL);

        TextView activeChip = binding.chipAll;
        if (type.equals("approved")) activeChip = binding.chipApproved;
        else if (type.equals("pending")) activeChip = binding.chipPending;

        activeChip.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2563EB")));
        activeChip.setTextColor(Color.parseColor("#FFFFFF"));
        activeChip.setTypeface(null, Typeface.BOLD);
    }

    private void filterBooks(String status) {
        List<MyUploadedBookItem> filtered = new ArrayList<>();
        for (MyUploadedBookItem item : allBooks) {
            if (status.equals("all") || item.getStatus().equals(status)) {
                filtered.add(item);
            }
        }
        adapter.setItems(filtered);

        if (!filtered.isEmpty()) {
            binding.rvMyUploadedBooks.setVisibility(View.VISIBLE);
            binding.scrollEmptyState.setVisibility(View.GONE);
        } else {
            binding.rvMyUploadedBooks.setVisibility(View.GONE);
            binding.scrollEmptyState.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_FILTER_TYPE, currentFilterType);
    }

    private String statusForType(String type) {
        if ("approved".equals(type)) {
            return "Đã duyệt";
        }
        if ("pending".equals(type)) {
            return "Đang chờ duyệt";
        }
        return "all";
    }
}
