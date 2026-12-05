package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.api.ApiClient;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.repository.BookRepository;
import com.example.group12.api.SessionManager;
import com.example.group12.api.User;
import com.example.group12.api.UserResponse;
import com.example.group12.api.UsersApi;
import com.example.group12.databinding.ActivityProfileBinding;
import com.example.group12.LibraryActivity;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.LanguageManager;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Calendar;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfileActivity extends BaseActivity {

    private ActivityProfileBinding binding;
    private SessionManager sessionManager;
    private BookRepository repository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        repository = BookRepository.getInstance(this);

        applyStandardInsets(
                binding.getRoot(),
                null,
                binding.nestedScrollView,
                binding.bottomNavContainer,
                false
        );

        // Hiển thị thông tin đã lưu trong phiên đăng nhập
        displaySessionInfo();

        // Lấy thông tin mới nhất từ Backend
        fetchUserProfile();

        // Load today's reading time
        loadTodayReadingTime();

        // Hiển thị ngôn ngữ hiện tại
        updateLanguageDisplay();

        // Chọn ngôn ngữ
        binding.cardLanguage.setOnClickListener(v -> showLanguagePickerDialog());

        // Sách đã tải lên
        binding.cardUploadedBooks.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, MyUploadedBooksActivity.class);
            startActivity(intent);
        });

        // Thư viện offline / Lưu trữ
        binding.cardOfflineStorage.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, OfflineLibraryActivity.class);
            startActivity(intent);
        });

        // Thời gian đọc hôm nay -> Mở ReadingTimeActivity
        binding.cardReadingTime.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, ReadingTimeActivity.class);
            startActivity(intent);
        });

        // Cài đặt chế độ đọc
        binding.cardSettings.setOnClickListener(v -> {
            BottomSheetDialog sheetDialog = new BottomSheetDialog(ProfileActivity.this);
            View view = LayoutInflater.from(ProfileActivity.this)
                    .inflate(R.layout.dialog_reading_settings, findViewById(android.R.id.content), false);
            sheetDialog.setContentView(view);
            sheetDialog.show();

            // Tu dong mo rong bottom sheet de hien thi day du cac tuy chon
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }

            // Lấy SharedPreferences để load setting hiện tại
            SharedPreferences prefs = getSharedPreferences("reader_prefs", Context.MODE_PRIVATE);
            String currentTheme = prefs.getString("reader_theme", "sepia");
            float fontScale = prefs.getFloat("reader_font_scale", 1.0f);

            // Map theme đến view ID
            int selectedThemeResId;
            switch (currentTheme) {
                case "light": selectedThemeResId = R.id.optionLight; break;
                case "dark": selectedThemeResId = R.id.optionDark; break;
                case "sepia": selectedThemeResId = R.id.optionSepia; break;
                case "system": selectedThemeResId = R.id.optionSystem; break;
                default: selectedThemeResId = R.id.optionSepia; break;
            }

            // Highlight theme đang chọn
            highlightSelectedTheme(view, selectedThemeResId);

            // Xử lý click chọn theme
            View.OnClickListener themeListener = themeView -> {
                highlightSelectedTheme(view, themeView.getId());
            };
            view.findViewById(R.id.optionLight).setOnClickListener(themeListener);
            view.findViewById(R.id.optionDark).setOnClickListener(themeListener);
            view.findViewById(R.id.optionSepia).setOnClickListener(themeListener);
            view.findViewById(R.id.optionSystem).setOnClickListener(themeListener);

            // Setup SeekBar font size
            SeekBar seekFontSize = view.findViewById(R.id.seekFontSize);
            seekFontSize.setProgress(Math.round((fontScale - 0.75f) / 0.5f * 100f));

            // Chon font chu
            String currentFont = prefs.getString("reader_font", "serif");
            int selectedFontResId;
            switch (currentFont) {
                case "sans-serif": selectedFontResId = R.id.fontDialogSans; break;
                case "monospace": selectedFontResId = R.id.fontDialogMono; break;
                case "cursive": selectedFontResId = R.id.fontDialogCursive; break;
                default: selectedFontResId = R.id.fontDialogSerif; break;
            }
            highlightFont(view, selectedFontResId);
            View.OnClickListener fontListener = fontView -> highlightFont(view, fontView.getId());
            view.findViewById(R.id.fontDialogSerif).setOnClickListener(fontListener);
            view.findViewById(R.id.fontDialogSans).setOnClickListener(fontListener);
            view.findViewById(R.id.fontDialogMono).setOnClickListener(fontListener);
            view.findViewById(R.id.fontDialogCursive).setOnClickListener(fontListener);

            // Nút Lưu
            view.findViewById(R.id.btnSaveReadingSettings).setOnClickListener(saveView -> {
                int highlightedId = getHighlightedThemeId(view);
                String savedTheme;
                if (highlightedId == R.id.optionLight) {
                    savedTheme = "light";
                } else if (highlightedId == R.id.optionDark) {
                    savedTheme = "dark";
                } else if (highlightedId == R.id.optionSepia) {
                    savedTheme = "sepia";
                } else if (highlightedId == R.id.optionSystem) {
                    savedTheme = "system";
                } else {
                    savedTheme = "sepia";
                }
                float savedFontScale = 0.75f + (seekFontSize.getProgress() / 100f) * 0.5f;

                int highlightedFontId = getHighlightedFontId(view);
                String savedFont;
                if (highlightedFontId == R.id.fontDialogSans) {
                    savedFont = "sans-serif";
                } else if (highlightedFontId == R.id.fontDialogMono) {
                    savedFont = "monospace";
                } else if (highlightedFontId == R.id.fontDialogCursive) {
                    savedFont = "cursive";
                } else {
                    savedFont = "serif";
                }

                prefs.edit()
                        .putString("reader_theme", savedTheme)
                        .putFloat("reader_font_scale", savedFontScale)
                        .putString("reader_font", savedFont)
                        .apply();

                Toast.makeText(ProfileActivity.this, getString(R.string.profile_reading_settings_saved), Toast.LENGTH_SHORT).show();
                sheetDialog.dismiss();
            });
        });

        // Agents (cấu hình AI)
        binding.cardAgents.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, AgentsActivity.class);
            startActivity(intent);
        });

        // Hỗ trợ & Đóng góp
        binding.cardSupport.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, ReportActivity.class);
            startActivity(intent);
        });

        // Đăng xuất
        binding.btnLogout.setOnClickListener(v -> {
            sessionManager.clearSession();

            Intent intent = new Intent(ProfileActivity.this, LoginActivity.class);
            intent.setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK |
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
            );
            startActivity(intent);
            finishAffinity();
        });

        // Bottom navigation
        binding.navHome.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, DashboardActivity.class);
            startActivity(intent);
            disableTransitionAnimation();
            finish();
        });

        binding.navLibrary.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, LibraryActivity.class);
            startActivity(intent);
            disableTransitionAnimation();
            finish();
        });

        binding.navProfile.setOnClickListener(v -> {
            // Đang ở Cá nhân
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateLanguageDisplay();
        refreshRealProfileCounts();
    }

    private void updateLanguageDisplay() {
        String currentLang = LanguageManager.getCurrentLanguage(this);
        binding.tvCurrentLanguage.setText(LanguageManager.getDisplayName(currentLang));
    }

    private void showLanguagePickerDialog() {
        String[] labels = {
                getString(R.string.language_option_vi),
                getString(R.string.language_option_en)
        };
        String[] codes = {
                LanguageManager.LANG_VI,
                LanguageManager.LANG_EN
        };
        String currentCode = LanguageManager.getCurrentLanguage(this);
        int checkedItem = LanguageManager.LANG_EN.equals(currentCode) ? 1 : 0;

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.language_dialog_title)
                .setSingleChoiceItems(labels, checkedItem, (dialog, which) -> {
                    dialog.dismiss();
                    String chosenCode = codes[which];
                    if (!chosenCode.equals(currentCode)) {
                        LanguageManager.setLanguage(ProfileActivity.this, chosenCode);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void refreshRealProfileCounts() {
        // 1. Dem sach & audio offline thuc te tren thiet bi
        com.example.group12.util.AppExecutors.getInstance().io().execute(() -> {
            com.example.group12.db.AppDatabase db =
                    com.example.group12.db.AppDatabase.getInstance(getApplicationContext());
            java.util.Set<Integer> offlineBookIds = new java.util.HashSet<>();
            for (com.example.group12.db.entity.BookEntity b : db.bookDao().getAllBooksSync()) {
                java.io.File epub = repository.getEpubFile(b.getBookId());
                if (epub != null && epub.exists() && BookRepository.isValidZipEpubFile(epub)) {
                    offlineBookIds.add(b.getBookId());
                }
            }
            java.io.File epubDir = new java.io.File(getFilesDir(), "epubs");
            java.io.File[] epubFiles = epubDir.exists() ? epubDir.listFiles() : null;
            if (epubFiles != null) {
                for (java.io.File f : epubFiles) {
                    String name = f.getName();
                    if (name.startsWith("book_") && name.endsWith(".epub")
                            && BookRepository.isValidZipEpubFile(f)) {
                        try {
                            int id = Integer.parseInt(name.substring(5, name.length() - 5));
                            offlineBookIds.add(id);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
            int audioCount = 0;
            for (com.example.group12.db.entity.LocalAudiobookEntity audio : db.audiobookDao().getAllSync()) {
                String path = audio.getFilePath();
                boolean hasFile = path != null && new java.io.File(path).exists();
                if (hasFile || (audio.getUriString() != null && !audio.getUriString().trim().isEmpty())) {
                    audioCount++;
                }
            }
            final int totalOfflineBooks = offlineBookIds.size();
            final int totalOfflineAudios = audioCount;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                binding.tvOfflineSummary.setText(
                        getString(R.string.profile_offline_summary, totalOfflineBooks, totalOfflineAudios));
            });
        });

        // 2. Dem sach toi da tai len thuc te tu API + tracker
        java.util.Set<Integer> uploadedIds =
                com.example.group12.util.UploadedBooksTracker.getUploadedBookIds(
                        this, sessionManager.getUserId());
        String token = sessionManager.getToken();
        if (token == null || token.trim().isEmpty() || uploadedIds.isEmpty()) {
            binding.tvUploadedApprovedBadge.setText(getString(R.string.profile_uploaded_approved, 0));
            binding.tvUploadedPendingBadge.setVisibility(View.GONE);
            return;
        }
        com.example.group12.api.BooksApi booksApi =
                ApiClient.getClient().create(com.example.group12.api.BooksApi.class);
        booksApi.getBooks("Bearer " + token).enqueue(new Callback<com.example.group12.api.BooksResponse>() {
            @Override
            public void onResponse(
                    Call<com.example.group12.api.BooksResponse> call,
                    Response<com.example.group12.api.BooksResponse> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                int approved = 0;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    List<com.example.group12.api.Book> list = response.body().getData();
                    if (list != null) {
                        for (com.example.group12.api.Book b : list) {
                            if (uploadedIds.contains(b.getBookID())) {
                                approved++;
                            }
                        }
                    }
                }
                binding.tvUploadedApprovedBadge.setText(getString(R.string.profile_uploaded_approved, approved));
                binding.tvUploadedPendingBadge.setVisibility(View.GONE);
            }

            @Override
            public void onFailure(Call<com.example.group12.api.BooksResponse> call, Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                binding.tvUploadedApprovedBadge.setText(
                        getString(R.string.profile_uploaded_approved, uploadedIds.size()));
                binding.tvUploadedPendingBadge.setVisibility(View.GONE);
            }
        });
    }

    private void disableTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
        } else {
            disableLegacyTransition();
        }
    }

    @SuppressWarnings("deprecation")
    private void disableLegacyTransition() {
        overridePendingTransition(0, 0);
    }

    private void displaySessionInfo() {
        binding.tvUserName.setText(sessionManager.getFullName());
        binding.tvUserEmail.setText(sessionManager.getEmail());

        displayRole(sessionManager.getRole());
    }

    private void fetchUserProfile() {
        int userId = sessionManager.getUserId();
        String token = sessionManager.getToken();

        if (userId <= 0 || token == null || token.isEmpty()) {
            Toast.makeText(
                    this,
                    getString(R.string.profile_relogin_required),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        UsersApi usersApi = ApiClient.getClient().create(UsersApi.class);

        usersApi.getUserById("Bearer " + token, userId)
                .enqueue(new Callback<UserResponse>() {
                    @Override
                    public void onResponse(
                            Call<UserResponse> call,
                            Response<UserResponse> response
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess()) {

                            User user = response.body().getData();

                            if (user != null) {
                                binding.tvUserName.setText(user.getFullName());
                                binding.tvUserEmail.setText(user.getEmail());
                                displayRole(user.getRole());
                            }
                        } else if (response.code() == 401) {
                            Toast.makeText(
                                    ProfileActivity.this,
                                    getString(R.string.profile_session_expired),
                                    Toast.LENGTH_LONG
                            ).show();
                        } else if (response.code() == 403) {
                            Toast.makeText(
                                    ProfileActivity.this,
                                    getString(R.string.profile_forbidden),
                                    Toast.LENGTH_SHORT
                            ).show();
                        } else {
                            Toast.makeText(
                                    ProfileActivity.this,
                                    getString(R.string.profile_load_failed),
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<UserResponse> call,
                            Throwable t
                    ) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        Toast.makeText(
                                ProfileActivity.this,
                                getString(R.string.profile_connect_failed, t.getMessage()),
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void loadTodayReadingTime() {
        repository.getTodayReadingTimeLive().observe(this, durationMs -> {
            long duration = (durationMs != null) ? durationMs : 0L;
            String timeText = formatDuration(duration);
            binding.tvTodayReadingTime.setText(timeText);
            binding.tvTodayReadingTimeBottom.setText(timeText);
        });
    }

    private String formatDuration(long durationMs) {
        if (durationMs <= 0) return getString(R.string.duration_zero_min);

        long hours = durationMs / (1000 * 60 * 60);
        long minutes = (durationMs / (1000 * 60)) % 60;

        if (hours > 0) {
            return getString(R.string.duration_hours_minutes, hours, minutes);
        } else {
            return getString(R.string.duration_minutes, minutes);
        }
    }

    private void displayRole(String role) {
        if ("admin".equalsIgnoreCase(role)) {
            binding.tvUserRole.setText(R.string.role_admin);
        } else {
            binding.tvUserRole.setText(R.string.role_reader);
        }
    }

    // Màu gốc của swatch từng theme (dùng để khôi phục khi KHÔNG được chọn, tránh bị bôi đen)
    private int getThemeSwatchColor(int id) {
        if (id == R.id.optionLight) return Color.parseColor("#FFFFFF");
        if (id == R.id.optionDark) return Color.parseColor("#1F2937");
        if (id == R.id.optionSystem) return Color.parseColor("#F8FAFC");
        return Color.parseColor("#FDF6E2"); // sepia
    }

    // Highlight theme được chọn trong dialog
    private void highlightSelectedTheme(View dialogView, int selectedId) {
        int[] themeIds = {R.id.optionLight, R.id.optionDark, R.id.optionSepia, R.id.optionSystem};
        for (int id : themeIds) {
            View optionView = dialogView.findViewById(id);
            if (optionView instanceof LinearLayout) {
                View colorView = ((LinearLayout) optionView).getChildAt(0);
                if (colorView != null) {
                    if (id == selectedId) {
                        colorView.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2563EB")));
                        colorView.setScaleX(1.1f);
                        colorView.setScaleY(1.1f);
                    } else {
                        colorView.setBackgroundTintList(ColorStateList.valueOf(getThemeSwatchColor(id)));
                        colorView.setScaleX(1.0f);
                        colorView.setScaleY(1.0f);
                    }
                }
            }
        }
    }

    // Lấy ID theme đang được highlight
    private int getHighlightedThemeId(View dialogView) {
        int[] themeIds = {R.id.optionLight, R.id.optionDark, R.id.optionSepia, R.id.optionSystem};
        for (int id : themeIds) {
            View optionView = dialogView.findViewById(id);
            if (optionView instanceof LinearLayout) {
                View colorView = ((LinearLayout) optionView).getChildAt(0);
                if (colorView != null && colorView.getScaleX() > 1.0f) {
                    return id;
                }
            }
        }
        return R.id.optionSepia; // default
    }

    // Highlight font được chọn trong dialog
    private void highlightFont(View dialogView, int selectedId) {
        int[] fontIds = {R.id.fontDialogSerif, R.id.fontDialogSans, R.id.fontDialogMono, R.id.fontDialogCursive};
        int selectedColor = Color.parseColor("#DBEAFE");
        for (int id : fontIds) {
            View v = dialogView.findViewById(id);
            if (v != null) {
                v.setBackgroundColor(id == selectedId ? selectedColor : Color.TRANSPARENT);
            }
        }
    }

    // Lấy ID font đang được highlight
    private int getHighlightedFontId(View dialogView) {
        int[] fontIds = {R.id.fontDialogSerif, R.id.fontDialogSans, R.id.fontDialogMono, R.id.fontDialogCursive};
        int selectedColor = Color.parseColor("#DBEAFE");
        for (int id : fontIds) {
            View v = dialogView.findViewById(id);
            if (v != null && v.getBackground() instanceof android.graphics.drawable.ColorDrawable) {
                int c = ((android.graphics.drawable.ColorDrawable) v.getBackground()).getColor();
                if (c == selectedColor) {
                    return id;
                }
            }
        }
        return R.id.fontDialogSerif;
    }

    // Nap phien doc 7 ngay va ve bieu do cot (dong bo) - DISABLED: Streak feature removed
    /*
    private void setupStreakChart() {
        BookRepository repo = BookRepository.getInstance(this);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        long weekStart = cal.getTimeInMillis();
        Calendar end = (Calendar) cal.clone();
        end.add(Calendar.DAY_OF_MONTH, 6);
        long weekEnd = end.getTimeInMillis();
        repo.getSessionsInRangeLive(weekStart, weekEnd).observe(this, this::updateProfileChart);
    }

    // Sua loi: cot khong de che nhan ngay, can chinh layout_params de cot nam duoi textview ngay
    private void updateProfileChart(List<ReadingSession> sessions) {
        java.util.Map<Long, Long> durByDate = new java.util.HashMap<>();
        if (sessions != null) {
            for (ReadingSession s : sessions) {
                Long prev = durByDate.get(s.getDate());
                durByDate.put(s.getDate(), (prev != null ? prev : 0L) + s.getDurationMs());
            }
        }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        long[] dayMs = new long[7];
        for (int i = 0; i < 7; i++) {
            dayMs[i] = cal.getTimeInMillis();
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        long[] durs = new long[7];
        long max = 0L;
        for (int i = 0; i < 7; i++) {
            Long d = durByDate.get(dayMs[i]);
            durs[i] = d != null ? d : 0L;
            if (durs[i] > max) max = durs[i];
        }
        View[] bars = {binding.profileBar1, binding.profileBar2, binding.profileBar3, binding.profileBar4,
                binding.profileBar5, binding.profileBar6, binding.profileBar7};
        int maxHeight = dp(70); // Giam de de khong gian cho nhan gia tri
        for (int i = 0; i < 7; i++) {
            int h = 0;
            if (max > 0L && durs[i] > 0L) {
                h = Math.round(((float) durs[i] / max) * maxHeight);
                h = Math.max(dp(6), h); // Chieu cao toi thieu 6dp neu co du lieu
            }
            // Neu khong co du lieu -> h = 0 (an cot di)
            android.view.ViewGroup.LayoutParams lp = bars[i].getLayoutParams();
            if (lp != null) {
                lp.height = h;
                bars[i].setLayoutParams(lp);
            }
        }
    }
    */

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}

