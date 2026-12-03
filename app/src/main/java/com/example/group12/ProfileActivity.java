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

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.group12.api.ApiClient;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.repository.BookRepository;
import com.example.group12.api.SessionManager;
import com.example.group12.api.User;
import com.example.group12.api.UserResponse;
import com.example.group12.api.UsersApi;
import com.example.group12.databinding.ActivityProfileBinding;
import com.example.group12.LibraryActivity;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.Calendar;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfileActivity extends AppCompatActivity {

    private ActivityProfileBinding binding;
    private SessionManager sessionManager;
    private BookRepository repository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        binding = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        repository = BookRepository.getInstance(this);

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    systemBars.bottom
            );
            return insets;
        });

        // Hiển thị thông tin đã lưu trong phiên đăng nhập
        displaySessionInfo();

        // Lấy thông tin mới nhất từ Backend
        fetchUserProfile();

        // Load today's reading time
        loadTodayReadingTime();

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

        // Bộ sưu tập ảnh Quote
        binding.cardQuotes.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, QuoteGeneratorActivity.class);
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

                Toast.makeText(ProfileActivity.this, "Đã lưu cài đặt đọc sách", Toast.LENGTH_SHORT).show();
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
                    "Vui lòng đăng nhập lại.",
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
                                    "Phiên đăng nhập hết hạn. Vui lòng đăng nhập lại.",
                                    Toast.LENGTH_LONG
                            ).show();
                        } else if (response.code() == 403) {
                            Toast.makeText(
                                    ProfileActivity.this,
                                    "Bạn không có quyền xem hồ sơ này.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        } else {
                            Toast.makeText(
                                    ProfileActivity.this,
                                    "Không thể tải thông tin hồ sơ.",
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
                                "Không thể kết nối Backend: " + t.getMessage(),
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
        if (durationMs <= 0) return "0 phút";
        
        long hours = durationMs / (1000 * 60 * 60);
        long minutes = (durationMs / (1000 * 60)) % 60;
        
        if (hours > 0) {
            return hours + " giờ " + minutes + " phút";
        } else {
            return minutes + " phút";
        }
    }

    private void displayRole(String role) {
        if ("admin".equalsIgnoreCase(role)) {
            binding.tvUserRole.setText("Quản trị viên");
        } else {
            binding.tvUserRole.setText("Độc giả");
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

