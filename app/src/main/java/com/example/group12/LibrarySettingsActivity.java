package com.example.group12;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.group12.databinding.ActivityLibrarySettingsBinding;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.color.MaterialColors;

public class LibrarySettingsActivity extends BaseActivity {

    public static final String PREF_NAME = "library_prefs";
    public static final String KEY_DISPLAY_MODE = "pref_display_mode";
    public static final String KEY_SHOW_PROGRESS = "pref_show_progress";
    public static final String KEY_WIFI_ONLY = "pref_wifi_only";

    private ActivityLibrarySettingsBinding binding;
    private boolean isGridMode = true;
    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        binding = ActivityLibrarySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyCenteredModalInsets(binding.getRoot());

        preferences = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);

        if (savedInstanceState != null) {
            isGridMode = savedInstanceState.getBoolean("state_is_grid_mode", true);
        } else {
            // Load saved preferences
            String savedMode = preferences.getString(KEY_DISPLAY_MODE, "grid");
            isGridMode = !"list".equalsIgnoreCase(savedMode);
        }

        binding.switchShowProgress.setChecked(preferences.getBoolean(KEY_SHOW_PROGRESS, true));
        binding.switchWifiOnly.setChecked(preferences.getBoolean(KEY_WIFI_ONLY, false));

        updateDisplayModeUI();

        binding.btnCloseSettings.setOnClickListener(v -> finish());

        // Chuyển đổi Grid vs List mode
        binding.btnGridMode.setOnClickListener(v -> {
            isGridMode = true;
            updateDisplayModeUI();
        });

        binding.btnListMode.setOnClickListener(v -> {
            isGridMode = false;
            updateDisplayModeUI();
        });

        binding.btnSaveSettings.setOnClickListener(v -> {
            preferences.edit()
                    .putString(KEY_DISPLAY_MODE, isGridMode ? "grid" : "list")
                    .putBoolean(KEY_SHOW_PROGRESS, binding.switchShowProgress.isChecked())
                    .putBoolean(KEY_WIFI_ONLY, binding.switchWifiOnly.isChecked())
                    .apply();

            Toast.makeText(this, getString(R.string.library_settings_saved), Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("state_is_grid_mode", isGridMode);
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

    private void updateDisplayModeUI() {
        int primaryColor = MaterialColors.getColor(
                binding.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        int onPrimaryColor = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorOnPrimary);
        int mutedColor = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorOnSurfaceVariant);

        if (isGridMode) {
            binding.btnGridMode.setBackgroundTintList(ColorStateList.valueOf(primaryColor));
            binding.btnGridMode.setTextColor(onPrimaryColor);
            binding.btnGridMode.setIconTint(ColorStateList.valueOf(onPrimaryColor));
            binding.btnGridMode.setTypeface(null, Typeface.BOLD);

            binding.btnListMode.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            binding.btnListMode.setTextColor(mutedColor);
            binding.btnListMode.setIconTint(ColorStateList.valueOf(mutedColor));
            binding.btnListMode.setTypeface(null, Typeface.NORMAL);
        } else {
            binding.btnListMode.setBackgroundTintList(ColorStateList.valueOf(primaryColor));
            binding.btnListMode.setTextColor(onPrimaryColor);
            binding.btnListMode.setIconTint(ColorStateList.valueOf(onPrimaryColor));
            binding.btnListMode.setTypeface(null, Typeface.BOLD);

            binding.btnGridMode.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            binding.btnGridMode.setTextColor(mutedColor);
            binding.btnGridMode.setIconTint(ColorStateList.valueOf(mutedColor));
            binding.btnGridMode.setTypeface(null, Typeface.NORMAL);
        }
    }
}
