package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.databinding.ActivityOfflineLibraryBinding;
import com.example.group12.util.WindowInsetsHelper;

import java.io.File;

public class OfflineLibraryActivity extends AppCompatActivity {

    private static final String STATE_CATEGORY = "state_category";

    private ActivityOfflineLibraryBinding binding;
    private String currentCategory = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOfflineLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topHeader,
                binding.nestedScrollView,
                null,
                false
        );

        if (savedInstanceState != null) {
            currentCategory = savedInstanceState.getString(STATE_CATEGORY, "all");
        }

        binding.btnBack.setOnClickListener(v -> finish());

        // Tính toán bộ nhớ thực tế
        updateStorageInfo();
        filterBooks(currentCategory, binding);

        // Gán sự kiện cho các chip lọc
        binding.chipAll.setOnClickListener(v -> {
            currentCategory = "all";
            filterBooks(currentCategory, binding);
            Toast.makeText(this, "Hiển thị tất cả sách offline", Toast.LENGTH_SHORT).show();
        });

        binding.chipTextBooks.setOnClickListener(v -> {
            currentCategory = "text";
            filterBooks(currentCategory, binding);
            Toast.makeText(this, "Hiển thị Sách chữ", Toast.LENGTH_SHORT).show();
        });

        binding.chipAudioBooks.setOnClickListener(v -> {
            currentCategory = "audio";
            filterBooks(currentCategory, binding);
            Toast.makeText(this, "Hiển thị Sách nói / Audio", Toast.LENGTH_SHORT).show();
        });

        // Nút 3 chấm tùy chọn -> PopupMenu (Xem chi tiết, Báo cáo, Xóa khỏi offline)
        binding.btnMore1.setOnClickListener(v -> showBookPopupMenu(v, binding.cardBookOffline1));
        binding.btnMore2.setOnClickListener(v -> showBookPopupMenu(v, binding.cardBookOffline2));
        binding.btnMore3.setOnClickListener(v -> showBookPopupMenu(v, binding.cardBookOffline3));

        // Xóa cache
        binding.btnClearCache.setOnClickListener(v -> Toast.makeText(this, "Đã xóa bộ nhớ đệm thành công!", Toast.LENGTH_SHORT).show());

        // Nút Đọc/Nghe sách -> Chuyển đến AudioPlayerActivity hoặc ReaderActivity
        binding.btnRead1.setOnClickListener(v -> {
            Intent intent = new Intent(OfflineLibraryActivity.this, ReaderActivity.class);
            startActivity(intent);
        });

        binding.btnRead2.setOnClickListener(v -> {
            Intent intent = new Intent(OfflineLibraryActivity.this, ReaderActivity.class);
            startActivity(intent);
        });

        binding.btnRead3.setOnClickListener(v -> {
            Intent intent = new Intent(OfflineLibraryActivity.this, AudioLibraryActivity.class);
            startActivity(intent);
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CATEGORY, currentCategory);
    }

    private void updateStorageInfo() {
        // Tính dung lượng file EPUB trong thư mục app
        File epubDir = new File(getFilesDir(), "epubs");
        long appUsedBytes = 0;
        if (epubDir.exists()) {
            File[] files = epubDir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isFile() && file.getName().endsWith(".epub")) {
                        appUsedBytes += file.length();
                    }
                }
            }
        }

        // Lấy tổng và còn trống của thiết bị
        long totalBytes = 0;
        long freeBytes = 0;
        try {
            android.os.StatFs statFs = new android.os.StatFs(Environment.getDataDirectory().getPath());
            totalBytes = (long) statFs.getBlockCountLong() * statFs.getBlockSizeLong();
            freeBytes = (long) statFs.getAvailableBlocksLong() * statFs.getBlockSizeLong();
        } catch (Exception e) {
            // Fallback
            totalBytes = 32L * 1024 * 1024 * 1024; // 32GB
            freeBytes = 20L * 1024 * 1024 * 1024; // 20GB
        }

        long appUsedMB = appUsedBytes / (1024 * 1024);
        long freeMB = freeBytes / (1024 * 1024);
        long totalGB = totalBytes / (1024 * 1024 * 1024);
        int percent = totalBytes > 0 ? (int) ((appUsedBytes * 100) / totalBytes) : 0;

        binding.progressStorage.setProgress(percent);
        binding.tvStorageInfo.setText("App: " + appUsedMB + " MB / Thiết bị: " + freeMB + " MB trống (" + totalGB + " GB tổng)");
    }

    private void showBookPopupMenu(View anchorView, View cardView) {
        PopupMenu popup = new PopupMenu(this, anchorView);
        popup.getMenu().add("Xem chi tiết sách");
        popup.getMenu().add("Báo cáo vi phạm / lỗi");
        popup.getMenu().add("Xóa khỏi bộ nhớ offline");

        popup.setOnMenuItemClickListener(item -> {
            String title = item.getTitle() != null ? item.getTitle().toString() : "";
            if ("Xem chi tiết sách".equals(title)) {
                Intent intent = new Intent(OfflineLibraryActivity.this, BookDetailActivity.class);
                startActivity(intent);
                return true;
            } else if ("Báo cáo vi phạm / lỗi".equals(title)) {
                Intent intent = new Intent(OfflineLibraryActivity.this, ReportActivity.class);
                startActivity(intent);
                return true;
            } else if ("Xóa khỏi bộ nhớ offline".equals(title)) {
                if (cardView != null) {
                    cardView.setVisibility(View.GONE);
                }
                Toast.makeText(this, "Đã xóa sách khỏi bộ nhớ offline!", Toast.LENGTH_SHORT).show();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void filterBooks(String category, ActivityOfflineLibraryBinding binding) {
        int activeBg = Color.parseColor("#059669");
        int activeText = Color.parseColor("#FFFFFF");
        int inactiveBg = Color.parseColor("#F1F5F9");
        int inactiveText = Color.parseColor("#4B5563");

        // Reset màu tất cả chip
        binding.chipAll.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipAll.setTextColor(inactiveText);
        binding.chipTextBooks.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipTextBooks.setTextColor(inactiveText);
        binding.chipAudioBooks.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipAudioBooks.setTextColor(inactiveText);

        switch (category) {
            case "text":
                binding.chipTextBooks.setBackgroundTintList(ColorStateList.valueOf(activeBg));
                binding.chipTextBooks.setTextColor(activeText);

                binding.cardBookOffline1.setVisibility(View.VISIBLE);
                binding.cardBookOffline2.setVisibility(View.VISIBLE);
                binding.cardBookOffline3.setVisibility(View.GONE);
                break;

            case "audio":
                binding.chipAudioBooks.setBackgroundTintList(ColorStateList.valueOf(activeBg));
                binding.chipAudioBooks.setTextColor(activeText);

                binding.cardBookOffline1.setVisibility(View.VISIBLE);
                binding.cardBookOffline2.setVisibility(View.GONE);
                binding.cardBookOffline3.setVisibility(View.VISIBLE);
                break;

            case "all":
            default:
                binding.chipAll.setBackgroundTintList(ColorStateList.valueOf(activeBg));
                binding.chipAll.setTextColor(activeText);

                binding.cardBookOffline1.setVisibility(View.VISIBLE);
                binding.cardBookOffline2.setVisibility(View.VISIBLE);
                binding.cardBookOffline3.setVisibility(View.VISIBLE);
                break;
        }
    }
}
