package com.example.group12;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.ReadingSessionDao;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.databinding.ActivityStreakBinding;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.WindowInsetsHelper;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StreakActivity extends AppCompatActivity {

    private ActivityStreakBinding binding;
    private BookRepository repository;
    private ExecutorService executor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityStreakBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.nestedScrollView,
                binding.bottomBarContainer,
                false
        );

        repository = BookRepository.getInstance(this);
        executor = Executors.newSingleThreadExecutor();

        // Back button
        binding.btnBack.setOnClickListener(v -> finish());

        // Share button
        binding.btnShare.setOnClickListener(v -> 
            Toast.makeText(this, "Share reading streak!", Toast.LENGTH_SHORT).show()
        );

        // Read now button
        binding.btnReadNow.setOnClickListener(v -> {
            Intent intent = new Intent(StreakActivity.this, ReaderActivity.class);
            startActivity(intent);
        });

        // Load streak data from database
        loadStreakData();
    }

    private void loadStreakData() {
        // Calculate start of current week (Monday)
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        long weekStart = cal.getTimeInMillis();
        
        // Calculate end of week (Sunday)
        cal.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY);
        long weekEnd = cal.getTimeInMillis();

        // Load sessions for this week
        repository.getSessionsInRangeLive(weekStart, weekEnd).observe(this, sessions -> {
            if (sessions == null) return;
            
            // Calculate current streak
            int currentStreak = calculateCurrentStreak(sessions);
            binding.tvCurrentStreak.setText(String.valueOf(currentStreak));
            
            // Calculate days read this week
            int daysThisWeek = countDaysWithReading(sessions);
            binding.tvDaysThisWeek.setText(daysThisWeek + "/7 days");
            
            // Update week days UI
            updateWeekDaysUI(sessions);
            updateBarChart(sessions);
            
            // Total stats
            long totalDuration = sessions.stream().mapToLong(ReadingSession::getDurationMs).sum();
            long totalParagraphs = sessions.stream().mapToLong(ReadingSession::getParagraphCount).sum();
            long totalChapters = sessions.stream().mapToLong(ReadingSession::getChapterCount).sum();
            
            binding.tvTotalTime.setText(formatDuration(totalDuration));
            binding.tvTotalParagraphs.setText(String.valueOf(totalParagraphs));
            binding.tvTotalChapters.setText(String.valueOf(totalChapters));
        });
    }

    private int calculateCurrentStreak(List<ReadingSession> sessions) {
        if (sessions == null || sessions.isEmpty()) return 0;
        
        // Get distinct reading days
        java.util.Set<Long> readingDays = new java.util.HashSet<>();
        for (ReadingSession session : sessions) {
            readingDays.add(session.getDate());
        }
        
        if (readingDays.isEmpty()) return 0;
        
        // Get today at 00:00:00
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        long todayMs = today.getTimeInMillis();
        
        // Check if read today
        boolean readToday = readingDays.contains(todayMs);
        
        // If not read today, check yesterday
        if (!readToday) {
            Calendar yesterday = (Calendar) today.clone();
            yesterday.add(Calendar.DAY_OF_MONTH, -1);
            if (!readingDays.contains(yesterday.getTimeInMillis())) {
                return 0; // Lost streak
            }
        }
        
        // Count backwards from today (or yesterday if not read today)
        int streak = readToday ? 1 : 0;
        Calendar checkDay = (Calendar) today.clone();
        if (!readToday) {
            checkDay.add(Calendar.DAY_OF_MONTH, -1); // Start from yesterday
        } else {
            checkDay.add(Calendar.DAY_OF_MONTH, -1); // Start from yesterday
        }
        
        while (readingDays.contains(checkDay.getTimeInMillis())) {
            streak++;
            checkDay.add(Calendar.DAY_OF_MONTH, -1);
        }
        
        return streak;
    }

    private int countDaysWithReading(List<ReadingSession> sessions) {
        if (sessions == null || sessions.isEmpty()) return 0;
        java.util.Set<Long> uniqueDays = new java.util.HashSet<>();
        for (ReadingSession session : sessions) {
            uniqueDays.add(session.getDate());
        }
        return uniqueDays.size();
    }

    private void updateWeekDaysUI(List<ReadingSession> sessions) {
        if (sessions == null) return;
        
        // Create set of reading days in week
        java.util.Set<Long> readingDays = new java.util.HashSet<>();
        for (ReadingSession session : sessions) {
            readingDays.add(session.getDate());
        }
        
        // Update UI for each day of week (Mon-Sun)
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        
        int[] dayViews = {R.id.tvMon, R.id.tvTue, R.id.tvWed, R.id.tvThu, R.id.tvFri, R.id.tvSat, R.id.tvSun};
        int[] dayDots = {R.id.dotMon, R.id.dotTue, R.id.dotWed, R.id.dotThu, R.id.dotFri, R.id.dotSat, R.id.dotSun};
        
        for (int i = 0; i < 7; i++) {
            long dayMs = cal.getTimeInMillis();
            boolean hasReading = readingDays.contains(dayMs);
            
            // Update text color
            int color = hasReading ? 0xFFEA580C : 0xFF9CA3AF; // Orange if read, gray if not
            binding.getRoot().findViewById(dayViews[i]).setBackgroundColor(color);
            
            // Update dot
            int dotColor = hasReading ? 0xFFEA580C : 0xFFE5E7EB;
            binding.getRoot().findViewById(dayDots[i]).setBackgroundColor(dotColor);
            
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    // Ve chieu cao cot theo thoi gian doc tung ngay (truc tung = thoi gian)
    // Sua loi: cot khong de che nhan ngay, can chinh layout_params de cot nam duoi textview ngay
    private void updateBarChart(List<ReadingSession> sessions) {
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
        View[] bars = {binding.barMon, binding.barTue, binding.barWed, binding.barThu, binding.barFri, binding.barSat, binding.barSun};
        int maxHeight = dp(120); // Giam chut de de khong gian cho nhan gia tri
        for (int i = 0; i < 7; i++) {
            int h = 0;
            if (max > 0L && durs[i] > 0L) {
                h = Math.round(((float) durs[i] / max) * maxHeight);
                h = Math.max(dp(8), h); // Chieu cao toi thieu 8dp neu co du lieu
            }
            // Neu khong co du lieu -> h = 0 (an cot di)
            android.view.ViewGroup.LayoutParams lp = bars[i].getLayoutParams();
            if (lp != null) {
                lp.height = h;
                bars[i].setLayoutParams(lp);
            }
            // Hien thi gia tri thoi gian tren dinh cot neu co du lieu
            if (h > 0) {
                // TODO: Them TextView hien thi gia tri tren cot
            }
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private String formatDuration(long durationMs) {
        long minutes = durationMs / (1000 * 60);
        long hours = minutes / 60;
        minutes = minutes % 60;
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        } else {
            return minutes + " min";
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null) {
            executor.shutdown();
        }
    }
}
