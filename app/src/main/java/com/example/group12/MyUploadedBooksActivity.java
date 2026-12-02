package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.MyUploadedBookAdapter;
import com.example.group12.adapter.MyUploadedBookItem;
import com.example.group12.databinding.ActivityMyUploadedBooksBinding;

import java.util.ArrayList;
import java.util.List;

public class MyUploadedBooksActivity extends AppCompatActivity {

    private ActivityMyUploadedBooksBinding binding;
    private MyUploadedBookAdapter adapter;
    private List<MyUploadedBookItem> allBooks = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMyUploadedBooksBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnAddBook.setOnClickListener(v -> {
            Intent intent = new Intent(MyUploadedBooksActivity.this, UploadBookActivity.class);
            startActivity(intent);
        });

        adapter = new MyUploadedBookAdapter();
        binding.rvMyUploadedBooks.setLayoutManager(new LinearLayoutManager(this));
        binding.rvMyUploadedBooks.setAdapter(adapter);

        // Khong can du lieu mau - chi tai tu API
        // initSampleData();
        filterBooks("all");

        binding.chipAll.setOnClickListener(v -> {
            updateChipStyles("all");
            filterBooks("all");
        });

        binding.chipApproved.setOnClickListener(v -> {
            updateChipStyles("approved");
            filterBooks("Đã duyệt");
        });

        binding.chipPending.setOnClickListener(v -> {
            updateChipStyles("pending");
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
    // private void initSampleData() {
    //     allBooks = new ArrayList<>();
    //     // Da duyet (8)
    //     allBooks.add(new MyUploadedBookItem("Lich su kinh te Viet Nam the ky 20", "Tran Van A", "10/11/2024", "Da duyet", "LS"));
    //     allBooks.add(new MyUploadedBookItem("Cam nang lap trinh Kotlin nang cao", "Nguyen Van B", "05/11/2024", "Da duyet", "KT"));
    //     allBooks.add(new MyUploadedBookItem("Tuyen tap tho tinh xuan thu", "Le Thi C", "01/11/2024", "Da duyet", "TH"));
    //     allBooks.add(new MyUploadedBookItem("Phuong phap hoc tap thong minh", "Pham Van D", "28/10/2024", "Da duyet", "PP"));
    //     allBooks.add(new MyUploadedBookItem("Nhap mon Tri tue nhan tao", "Hoang Van E", "20/10/2024", "Da duyet", "AI"));
    //     allBooks.add(new MyUploadedBookItem("Ky nang thuyet trinh truoc dam dong", "Vu Thi F", "15/10/2024", "Da duyet", "KN"));
    //     allBooks.add(new MyUploadedBookItem("Nghe thuat quan ly thoi gian", "Do Van G", "10/10/2024", "Da duyet", "QT"));
    //     allBooks.add(new MyUploadedBookItem("Hanh trinh kham pha vu tru", "Bui Thi H", "05/10/2024", "Da duyet", "VT"));
    //     // Dang cho duyet (2)
    //     allBooks.add(new MyUploadedBookItem("Tu duy phan bien trong thoi dai so", "Nguyen Van A", "12/11/2024", "Dang cho duyet", "TD"));
    //     allBooks.add(new MyUploadedBookItem("Kinh nghiem thuc chien DevOps cho Startup", "Tran Van B", "11/11/2024", "Dang cho duyet", "DV"));
    // }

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
            binding.layoutEmptyState.setVisibility(View.GONE);
        } else {
            binding.rvMyUploadedBooks.setVisibility(View.GONE);
            binding.layoutEmptyState.setVisibility(View.VISIBLE);
        }
    }
}
