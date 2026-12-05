package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.db.entity.ReadingTimePerDay;
import com.example.group12.util.LanguageManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class ReadingTimeAdapter extends RecyclerView.Adapter<ReadingTimeAdapter.ReadingTimeViewHolder> {

    private final List<ReadingTimePerDay> items = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

    @NonNull
    @Override
    public ReadingTimeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reading_time, parent, false);
        return new ReadingTimeViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReadingTimeViewHolder holder, int position) {
        ReadingTimePerDay item = items.get(position);
        android.content.Context rawCtx = holder.itemView.getContext();
        android.content.Context loc = LanguageManager.getLocalizedContext(rawCtx);
        Locale locale = LanguageManager.isEnglish(rawCtx)
                ? Locale.forLanguageTag("en-US")
                : Locale.forLanguageTag("vi-VN");

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(item.getDate());

        SimpleDateFormat dayOfWeekFormat = new SimpleDateFormat("EEEE", locale);
        String dayOfWeek = dayOfWeekFormat.format(cal.getTime());
        if (!dayOfWeek.isEmpty()) {
            dayOfWeek = dayOfWeek.substring(0, 1).toUpperCase(locale) + dayOfWeek.substring(1);
        }
        holder.tvDayOfWeek.setText(dayOfWeek);

        // Date (DD/MM/YYYY)
        holder.tvDate.setText(dateFormat.format(cal.getTime()));

        // Reading time formatted
        holder.tvReadingTime.setText(formatDuration(loc, item.getTotalDuration()));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void setItems(List<ReadingTimePerDay> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    static class ReadingTimeViewHolder extends RecyclerView.ViewHolder {
        TextView tvDayOfWeek;
        TextView tvDate;
        TextView tvReadingTime;

        ReadingTimeViewHolder(@NonNull View itemView) {
            super(itemView);
            tvDayOfWeek = itemView.findViewById(R.id.tvDayOfWeek);
            tvDate = itemView.findViewById(R.id.tvDate);
            tvReadingTime = itemView.findViewById(R.id.tvReadingTime);
        }
    }

    private String formatDuration(android.content.Context loc, long durationMs) {
        if (durationMs <= 0) return loc.getString(R.string.duration_zero_min);

        long hours = TimeUnit.MILLISECONDS.toHours(durationMs);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60;

        if (hours > 0) {
            return loc.getString(R.string.duration_hours_minutes, hours, minutes);
        } else if (minutes > 0) {
            return loc.getString(R.string.duration_minutes, minutes);
        } else {
            return loc.getString(R.string.duration_less_than_one_min);
        }
    }
}