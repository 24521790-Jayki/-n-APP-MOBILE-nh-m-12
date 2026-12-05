package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.RadioButton;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.group12.databinding.ActivityLibrarySortBinding;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

public class LibrarySortActivity extends BaseActivity {

    public static final String PREF_NAME = "library_prefs";
    public static final String KEY_SORT_TYPE = "pref_sort_type";
    public static final String KEY_SORT_NAME = "pref_sort_name";

    public static final String EXTRA_SORT_TYPE = "extra_sort_type";
    public static final String EXTRA_SORT_NAME = "extra_sort_name";

    private static final int[] SORT_LABEL_RES = {
            R.string.library_sort_newest,
            R.string.library_sort_oldest,
            R.string.library_sort_title_az_short,
            R.string.library_sort_author_az_short,
            R.string.library_sort_recent
    };

    public static String getSortLabel(@NonNull Context context, int sortType) {
        int idx = (sortType >= 0 && sortType < SORT_LABEL_RES.length) ? sortType : 0;
        return context.getString(SORT_LABEL_RES[idx]);
    }

    private int selectedIndex = 0;
    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        ActivityLibrarySortBinding binding = ActivityLibrarySortBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyCenteredModalInsets(binding.getRoot());

        preferences = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);

        // Load saved sort index or from intent
        if (savedInstanceState != null) {
            selectedIndex = savedInstanceState.getInt("state_selected_index", 0);
        } else {
            selectedIndex = getIntent().getIntExtra(EXTRA_SORT_TYPE, preferences.getInt(KEY_SORT_TYPE, 0));
        }
        if (selectedIndex < 0 || selectedIndex >= SORT_LABEL_RES.length) {
            selectedIndex = 0;
        }

        binding.btnCloseSort.setOnClickListener(v -> finish());

        RadioButton[] rbs = {
                binding.rbNewest,
                binding.rbOldest,
                binding.rbTitleAZ,
                binding.rbAuthorAZ,
                binding.rbRecentRead
        };

        View[] layouts = {
                binding.layoutNewest,
                binding.layoutOldest,
                binding.layoutTitleAZ,
                binding.layoutAuthorAZ,
                binding.layoutRecentRead
        };

        setupSortClick(binding.layoutNewest, binding.rbNewest, 0, rbs, layouts);
        setupSortClick(binding.layoutOldest, binding.rbOldest, 1, rbs, layouts);
        setupSortClick(binding.layoutTitleAZ, binding.rbTitleAZ, 2, rbs, layouts);
        setupSortClick(binding.layoutAuthorAZ, binding.rbAuthorAZ, 3, rbs, layouts);
        setupSortClick(binding.layoutRecentRead, binding.rbRecentRead, 4, rbs, layouts);

        // Set initial selected state
        selectSortOption(selectedIndex, rbs, layouts);

        binding.btnApplySort.setOnClickListener(v -> {
            String selectedName = getSortLabel(this, selectedIndex);

            preferences.edit()
                    .putInt(KEY_SORT_TYPE, selectedIndex)
                    .putString(KEY_SORT_NAME, selectedName)
                    .apply();

            Intent resultIntent = new Intent();
            resultIntent.putExtra(EXTRA_SORT_TYPE, selectedIndex);
            resultIntent.putExtra(EXTRA_SORT_NAME, selectedName);
            setResult(RESULT_OK, resultIntent);

            Toast.makeText(this, getString(R.string.library_sort_applied, selectedName), Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("state_selected_index", selectedIndex);
    }

    private void applyCenteredModalInsets(View rootView) {
        WindowInsetsHelper.enableEdgeToEdge(this, rootView, rootView);
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int hPad = Math.max(bars.left, bars.right);
            int vPad = Math.max(bars.top, bars.bottom);
            v.setPadding(hPad, vPad, hPad, vPad);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(rootView);
    }

    private void setupSortClick(View layout, RadioButton rb, int index, RadioButton[] rbs, View[] layouts) {
        View.OnClickListener listener = v -> selectSortOption(index, rbs, layouts);
        layout.setOnClickListener(listener);
        rb.setOnClickListener(listener);
    }

    private void selectSortOption(int newIndex, RadioButton[] rbs, View[] layouts) {
        this.selectedIndex = newIndex;
        for (int i = 0; i < rbs.length; i++) {
            updateItem(i, newIndex, rbs, layouts);
        }
    }

    private void updateItem(int itemIndex, int curSelectedIndex, RadioButton[] rbs, View[] layouts) {
        boolean selected = (itemIndex == curSelectedIndex);
        rbs[itemIndex].setChecked(selected);
        int activeText = MaterialColors.getColor(
                rbs[itemIndex], com.google.android.material.R.attr.colorOnPrimaryContainer);
        int activeBg = MaterialColors.getColor(
                layouts[itemIndex], com.google.android.material.R.attr.colorPrimaryContainer);
        int inactiveText = MaterialColors.getColor(
                rbs[itemIndex], com.google.android.material.R.attr.colorOnSurface);

        if (selected) {
            rbs[itemIndex].setTextColor(activeText);
            rbs[itemIndex].setTypeface(null, Typeface.BOLD);
        } else {
            rbs[itemIndex].setTextColor(inactiveText);
            rbs[itemIndex].setTypeface(null, Typeface.NORMAL);
        }
        int bgColor = selected ? activeBg : Color.TRANSPARENT;
        if (layouts[itemIndex] instanceof MaterialCardView) {
            ((MaterialCardView) layouts[itemIndex]).setCardBackgroundColor(bgColor);
        } else {
            layouts[itemIndex].setBackgroundTintList(ColorStateList.valueOf(bgColor));
        }
    }
}
