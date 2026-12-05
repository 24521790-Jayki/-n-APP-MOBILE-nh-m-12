package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.databinding.ActivitySearchBinding;
import com.example.group12.databinding.ItemSearchHistoryBinding;
import com.example.group12.util.SearchHistoryStore;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;

import java.util.List;

public class SearchActivity extends AppCompatActivity {

    private static final String STATE_SEARCH_TYPE = "state_search_type";

    private ActivitySearchBinding binding;
    private String searchType = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.searchHeader,
                binding.nestedScrollView,
                null,
                true
        );

        if (savedInstanceState != null) {
            searchType = savedInstanceState.getString(STATE_SEARCH_TYPE, "all");
        }

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Hiển thị / ẩn nút xóa từ khóa khi gõ
        binding.edtSearchKey.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.btnClearSearch.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Nút Xóa từ khóa
        binding.btnClearSearch.setOnClickListener(v -> {
            binding.edtSearchKey.setText("");
            binding.edtSearchKey.requestFocus();
        });

        // Nút Tìm (Button "Tìm" + Click Icon kính lúp)
        binding.btnSubmitSearch.setOnClickListener(v ->
                performSearch(binding.edtSearchKey.getText().toString().trim())
        );

        binding.btnSearchIcon.setOnClickListener(v ->
                performSearch(binding.edtSearchKey.getText().toString().trim())
        );

        // Nhấn tìm kiếm từ bàn phím
        binding.edtSearchKey.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                performSearch(binding.edtSearchKey.getText().toString().trim());
                return true;
            }
            return false;
        });

        // Chọn loại tìm kiếm (Tất cả / Tên sách / Tác giả / Thể loại)
        binding.chipAll.setOnClickListener(v -> selectSearchType("all"));
        binding.chipTitle.setOnClickListener(v -> selectSearchType("title"));
        binding.chipAuthor.setOnClickListener(v -> selectSearchType("author"));
        binding.chipCategory.setOnClickListener(v -> selectSearchType("category"));
        updateSearchChipStyles(searchType);

        // Xóa toàn bộ lịch sử tìm kiếm
        binding.btnClearHistory.setOnClickListener(v -> {
            SearchHistoryStore.clearHistory(this);
            renderSearchHistory();
            Toast.makeText(this, getString(R.string.search_history_cleared), Toast.LENGTH_SHORT).show();
        });

        // Nút Mở Tìm kiếm Nâng cao
        binding.btnAdvancedSearch.setOnClickListener(v -> {
            Intent intent = new Intent(SearchActivity.this, AdvancedSearchActivity.class);
            startActivity(intent);
        });

        renderSearchHistory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderSearchHistory();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SEARCH_TYPE, searchType);
    }

    private void renderSearchHistory() {
        List<String> history = SearchHistoryStore.getHistory(this);
        binding.historyItemsContainer.removeAllViews();

        if (history.isEmpty()) {
            binding.btnClearHistory.setVisibility(View.GONE);
            binding.historyItemsContainer.setVisibility(View.GONE);
            binding.tvHistoryEmpty.setVisibility(View.VISIBLE);
            return;
        }

        binding.btnClearHistory.setVisibility(View.VISIBLE);
        binding.historyItemsContainer.setVisibility(View.VISIBLE);
        binding.tvHistoryEmpty.setVisibility(View.GONE);

        for (String query : history) {
            ItemSearchHistoryBinding itemBinding = ItemSearchHistoryBinding.inflate(
                    getLayoutInflater(),
                    binding.historyItemsContainer,
                    false
            );
            itemBinding.tvHistoryQuery.setText(query);
            itemBinding.getRoot().setOnClickListener(v -> {
                binding.edtSearchKey.setText(query);
                binding.edtSearchKey.setSelection(query.length());
                performSearch(query);
            });
            itemBinding.btnRemoveHistoryItem.setOnClickListener(v -> {
                SearchHistoryStore.removeQuery(this, query);
                renderSearchHistory();
            });
            binding.historyItemsContainer.addView(itemBinding.getRoot());
        }
    }

    private void selectSearchType(String type) {
        this.searchType = type;
        updateSearchChipStyles(type);
    }

    private void updateSearchChipStyles(String activeType) {
        setChipStyle(binding.chipAll, "all".equals(activeType));
        setChipStyle(binding.chipTitle, "title".equals(activeType));
        setChipStyle(binding.chipAuthor, "author".equals(activeType));
        setChipStyle(binding.chipCategory, "category".equals(activeType));
    }

    private void setChipStyle(Chip chip, boolean isActive) {
        if (chip == null) return;
        if (isActive) {
            int activeBg = MaterialColors.getColor(chip, com.google.android.material.R.attr.colorPrimaryContainer);
            int activeText = MaterialColors.getColor(chip, com.google.android.material.R.attr.colorOnPrimaryContainer);
            chip.setChipBackgroundColor(ColorStateList.valueOf(activeBg));
            chip.setTextColor(activeText);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setChipStrokeWidth(0f);
        } else {
            int inactiveBg = MaterialColors.getColor(chip, com.google.android.material.R.attr.colorSurfaceContainerLowest);
            int inactiveText = MaterialColors.getColor(chip, com.google.android.material.R.attr.colorOnSurfaceVariant);
            int strokeColor = MaterialColors.getColor(chip, com.google.android.material.R.attr.colorOutlineVariant);
            chip.setChipBackgroundColor(ColorStateList.valueOf(inactiveBg));
            chip.setTextColor(inactiveText);
            chip.setTypeface(null, Typeface.NORMAL);
            chip.setChipStrokeColor(ColorStateList.valueOf(strokeColor));
            chip.setChipStrokeWidth(getResources().getDisplayMetrics().density);
        }
    }

    private void performSearch(String query) {
        String trimmed = query != null ? query.trim() : "";
        if (!trimmed.isEmpty()) {
            SearchHistoryStore.addQuery(this, trimmed);
        }
        Intent intent = new Intent(SearchActivity.this, SearchResultsActivity.class);
        intent.putExtra("search_query", trimmed);
        intent.putExtra("filter_type", searchType);
        startActivity(intent);
    }
}
