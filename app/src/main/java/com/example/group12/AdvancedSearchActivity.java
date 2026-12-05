package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.api.ApiClient;
import com.example.group12.api.CategoriesApi;
import com.example.group12.api.CategoriesResponse;
import com.example.group12.api.Category;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityAdvancedSearchBinding;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdvancedSearchActivity extends AppCompatActivity {

    private ActivityAdvancedSearchBinding binding;
    private final List<String> categoryNames = new ArrayList<>();
    private final List<String> serverCategories = new ArrayList<>();
    private final List<String> discoveredEpubGenres = new ArrayList<>();
    private final LinkedHashSet<String> selectedGenres = new LinkedHashSet<>();

    private String selectedSort = "Liên quan nhất";
    private String selectedStatus = "Tất cả";
    private String selectedRating = "Mọi đánh giá";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdvancedSearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (savedInstanceState != null) {
            selectedSort = savedInstanceState.getString("selectedSort", "Liên quan nhất");
            selectedStatus = savedInstanceState.getString("selectedStatus", "Tất cả");
            selectedRating = savedInstanceState.getString("selectedRating", "Mọi đánh giá");
            ArrayList<String> savedGenres = savedInstanceState.getStringArrayList("selectedGenres");
            if (savedGenres != null) {
                selectedGenres.addAll(savedGenres);
            }
        }

        com.example.group12.util.WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.nestedScrollView,
                binding.bottomBarContainer,
                true
        );

        binding.btnBack.setOnClickListener(v -> finish());

        // Thiết lập dropdown thể loại & danh sách chip thể loại
        binding.dropdownCategory.setOnClickListener(v -> binding.dropdownCategory.showDropDown());
        binding.dropdownCategory.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                binding.dropdownCategory.showDropDown();
            }
        });
        binding.dropdownCategory.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < categoryNames.size()) {
                String picked = categoryNames.get(position);
                selectedGenres.clear();
                if (!"Tất cả thể loại".equalsIgnoreCase(picked)) {
                    selectedGenres.add(picked);
                }
                refreshGenreChipsSelection();
                updateDropdownSummaryText();
            }
        });

        loadCategories();

        setupSortChips();
        setupStatusChips();
        setupRatingButtons();

        binding.btnReset.setOnClickListener(v -> resetFilters());
        binding.btnApplyFilter.setOnClickListener(v -> applyFilters());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDiscoveredEpubGenres();
    }

    @Override
    protected void onSaveInstanceState(@androidx.annotation.NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("selectedSort", selectedSort);
        outState.putString("selectedStatus", selectedStatus);
        outState.putString("selectedRating", selectedRating);
        outState.putStringArrayList("selectedGenres", new ArrayList<>(selectedGenres));
    }

    private void setupSortChips() {
        binding.chipSortRelevant.setOnClickListener(v -> selectSort("Liên quan nhất"));
        binding.chipSortUpdated.setOnClickListener(v -> selectSort("Mới cập nhật"));
        binding.chipSortRating.setOnClickListener(v -> selectSort("Đánh giá cao"));
        binding.chipSortViews.setOnClickListener(v -> selectSort("Lượt xem nhiều"));
        updateSortChipStyles();
    }

    private void selectSort(String sort) {
        selectedSort = sort;
        updateSortChipStyles();
    }

    private void updateSortChipStyles() {
        setChipStyle(binding.chipSortRelevant, "Liên quan nhất".equals(selectedSort));
        setChipStyle(binding.chipSortUpdated, "Mới cập nhật".equals(selectedSort));
        setChipStyle(binding.chipSortRating, "Đánh giá cao".equals(selectedSort));
        setChipStyle(binding.chipSortViews, "Lượt xem nhiều".equals(selectedSort));
    }

    private void setupStatusChips() {
        binding.chipStatusAll.setOnClickListener(v -> selectStatus("Tất cả"));
        binding.chipStatusCompleted.setOnClickListener(v -> selectStatus("Đã hoàn thành"));
        binding.chipStatusOngoing.setOnClickListener(v -> selectStatus("Đang ra"));
        updateStatusChipStyles();
    }

    private void selectStatus(String status) {
        selectedStatus = status;
        updateStatusChipStyles();
    }

    private void updateStatusChipStyles() {
        setChipStyle(binding.chipStatusAll, "Tất cả".equals(selectedStatus));
        setChipStyle(binding.chipStatusCompleted, "Đã hoàn thành".equals(selectedStatus));
        setChipStyle(binding.chipStatusOngoing, "Đang ra".equals(selectedStatus));
    }

    private void setChipStyle(Chip chip, boolean isActive) {
        if (chip == null) return;
        if (isActive) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
            chip.setTextColor(Color.parseColor("#2563EB"));
            chip.setTypeface(null, Typeface.BOLD);
            chip.setChipStrokeWidth(0);
        } else {
            chip.setChipBackgroundColor(ColorStateList.valueOf(Color.parseColor("#FFFFFF")));
            chip.setTextColor(Color.parseColor("#4B5563"));
            chip.setTypeface(null, Typeface.NORMAL);
            chip.setChipStrokeColor(ColorStateList.valueOf(Color.parseColor("#E5E7EB")));
            chip.setChipStrokeWidth(1);
        }
    }

    private void setupRatingButtons() {
        binding.btnRating4.setOnClickListener(v -> selectRating("⭐ 4+"));
        binding.btnRating3.setOnClickListener(v -> selectRating("⭐ 3+"));
        binding.btnRatingAll.setOnClickListener(v -> selectRating("Mọi đánh giá"));
        updateRatingButtonStyles();
    }

    private void selectRating(String rating) {
        selectedRating = rating;
        updateRatingButtonStyles();
    }

    private void updateRatingButtonStyles() {
        setRatingButtonStyle(binding.btnRating4, "⭐ 4+".equals(selectedRating));
        setRatingButtonStyle(binding.btnRating3, "⭐ 3+".equals(selectedRating));
        setRatingButtonStyle(binding.btnRatingAll, "Mọi đánh giá".equals(selectedRating));
    }

    private void setRatingButtonStyle(MaterialButton button, boolean isActive) {
        if (button == null) return;
        if (isActive) {
            button.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#DBEAFE")));
            button.setTextColor(Color.parseColor("#2563EB"));
            button.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#2563EB")));
            button.setStrokeWidth(1);
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            button.setTextColor(Color.parseColor("#4B5563"));
            button.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#E5E7EB")));
            button.setStrokeWidth(1);
        }
    }

    private void resetFilters() {
        if (binding.edtKeyword != null) {
            binding.edtKeyword.setText("");
        }
        selectedGenres.clear();
        if (binding.dropdownCategory != null) {
            binding.dropdownCategory.setText("", false);
        }
        refreshGenreChipsSelection();

        selectedSort = "Liên quan nhất";
        selectedStatus = "Tất cả";
        selectedRating = "Mọi đánh giá";

        updateSortChipStyles();
        updateStatusChipStyles();
        updateRatingButtonStyles();

        Toast.makeText(this, "Đã đặt lại bộ lọc", Toast.LENGTH_SHORT).show();
    }

    private void applyFilters() {
        String query = binding.edtKeyword != null && binding.edtKeyword.getText() != null
                ? binding.edtKeyword.getText().toString().trim() : "";

        ArrayList<String> genresToSend = new ArrayList<>(selectedGenres);
        if (genresToSend.isEmpty() && binding.dropdownCategory != null && binding.dropdownCategory.getText() != null) {
            String typed = binding.dropdownCategory.getText().toString().trim();
            if (!typed.isEmpty() && !"Tất cả thể loại".equalsIgnoreCase(typed)) {
                genresToSend.add(typed);
            }
        }
        String categorySummary = genresToSend.isEmpty()
                ? "Tất cả thể loại"
                : String.join(", ", genresToSend);

        Intent intent = new Intent(AdvancedSearchActivity.this, AdvancedSearchResultsActivity.class);
        intent.putExtra("query", query);
        intent.putExtra("category", categorySummary);
        intent.putStringArrayListExtra("categories", genresToSend);
        intent.putExtra("sort_by", selectedSort);
        intent.putExtra("status", selectedStatus);
        intent.putExtra("rating", selectedRating);
        startActivity(intent);
    }

    private void loadCategories() {
        refreshDiscoveredEpubGenres();

        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        if (token != null && !token.isEmpty()) {
            CategoriesApi api = ApiClient.getClient().create(CategoriesApi.class);
            api.getCategories("Bearer " + token).enqueue(new Callback<CategoriesResponse>() {
                @Override
                public void onResponse(Call<CategoriesResponse> call, Response<CategoriesResponse> response) {
                    if (isFinishing() || isDestroyed()) return;
                    serverCategories.clear();
                    if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                        List<Category> list = response.body().getData();
                        if (list != null) {
                            for (Category cat : list) {
                                if (cat.getCategoryName() != null && !cat.getCategoryName().trim().isEmpty()) {
                                    serverCategories.add(cat.getCategoryName().trim());
                                }
                            }
                        }
                    }
                    rebuildCategoryOptionsAndChips();
                }

                @Override
                public void onFailure(Call<CategoriesResponse> call, Throwable t) {
                    if (!isFinishing() && !isDestroyed()) {
                        rebuildCategoryOptionsAndChips();
                    }
                }
            });
        } else {
            rebuildCategoryOptionsAndChips();
        }
    }

    private void refreshDiscoveredEpubGenres() {
        AppExecutors.getInstance().io().execute(() -> {
            List<String> discovered = BookRepository.getInstance(getApplicationContext()).getAllDiscoveredGenres();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                discoveredEpubGenres.clear();
                discoveredEpubGenres.addAll(discovered);
                rebuildCategoryOptionsAndChips();
            });
        });
    }

    private void rebuildCategoryOptionsAndChips() {
        Map<String, String> mergedMap = new LinkedHashMap<>();
        for (String cat : serverCategories) {
            if (cat != null && !cat.trim().isEmpty()) {
                mergedMap.putIfAbsent(cat.trim().toLowerCase(Locale.ROOT), cat.trim());
            }
        }
        for (String g : discoveredEpubGenres) {
            if (g != null && !g.trim().isEmpty()) {
                mergedMap.putIfAbsent(g.trim().toLowerCase(Locale.ROOT), g.trim());
            }
        }

        List<String> sortedGenres = new ArrayList<>(mergedMap.values());
        sortedGenres.sort(String.CASE_INSENSITIVE_ORDER);

        categoryNames.clear();
        categoryNames.add("Tất cả thể loại");
        categoryNames.addAll(sortedGenres);

        if (binding.dropdownCategory != null) {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    categoryNames
            );
            binding.dropdownCategory.setAdapter(adapter);
            updateDropdownSummaryText();
        }

        if (binding.chipGroupGenres != null && binding.tvGenreQuickPickLabel != null) {
            binding.chipGroupGenres.removeAllViews();
            if (sortedGenres.isEmpty()) {
                binding.tvGenreQuickPickLabel.setVisibility(View.GONE);
                binding.chipGroupGenres.setVisibility(View.GONE);
            } else {
                binding.tvGenreQuickPickLabel.setVisibility(View.VISIBLE);
                binding.chipGroupGenres.setVisibility(View.VISIBLE);
                for (String genre : sortedGenres) {
                    Chip chip = new Chip(this);
                    chip.setText(genre);
                    chip.setTextSize(12f);
                    chip.setChipCornerRadius(18f * getResources().getDisplayMetrics().density);
                    chip.setEnsureMinTouchTargetSize(false);
                    chip.setCheckable(false);
                    chip.setClickable(true);
                    chip.setFocusable(true);
                    chip.setTag(genre);
                    setChipStyle(chip, isGenreSelected(genre));
                    chip.setOnClickListener(v -> {
                        toggleGenreSelection(genre);
                        refreshGenreChipsSelection();
                        updateDropdownSummaryText();
                    });
                    binding.chipGroupGenres.addView(chip);
                }
            }
        }
    }

    private boolean isGenreSelected(String genre) {
        if (genre == null) return false;
        for (String s : selectedGenres) {
            if (s.equalsIgnoreCase(genre)) {
                return true;
            }
        }
        return false;
    }

    private void toggleGenreSelection(String genre) {
        String existingMatch = null;
        for (String s : selectedGenres) {
            if (s.equalsIgnoreCase(genre)) {
                existingMatch = s;
                break;
            }
        }
        if (existingMatch != null) {
            selectedGenres.remove(existingMatch);
        } else {
            selectedGenres.add(genre);
        }
    }

    private void refreshGenreChipsSelection() {
        if (binding.chipGroupGenres == null) return;
        for (int i = 0; i < binding.chipGroupGenres.getChildCount(); i++) {
            View child = binding.chipGroupGenres.getChildAt(i);
            if (child instanceof Chip) {
                Object tag = child.getTag();
                String genre = tag != null ? tag.toString() : ((Chip) child).getText().toString();
                setChipStyle((Chip) child, isGenreSelected(genre));
            }
        }
    }

    private void updateDropdownSummaryText() {
        if (binding.dropdownCategory == null) return;
        if (selectedGenres.isEmpty()) {
            binding.dropdownCategory.setText("", false);
        } else {
            binding.dropdownCategory.setText(String.join(", ", selectedGenres), false);
        }
    }
}
