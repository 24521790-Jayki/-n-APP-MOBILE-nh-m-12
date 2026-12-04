package com.example.group12.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.db.entity.ReadingTimePerDay;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class ReadingTimeAdapter extends RecyclerView.Adapter<ReadingTimeAdapter.ReadingTimeViewHolder> {

    private final List<ReadingTimePerDay> items = new ArrayList<>();
    private final SimpleDateFormat dayOfWeekFormat = new SimpleDateFormat("EEEE", Locale.forLanguageTag("vi-VN"));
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
        
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(item.getDate());
        
        // Day of week (Thứ 2, Thứ 3, ...)
        String dayOfWeek = dayOfWeekFormat.format(cal.getTime());
        // Capitalize first letter
        dayOfWeek = dayOfWeek.substring(0, 1).toUpperCase(Locale.getDefault()) + dayOfWeek.substring(1);
        holder.tvDayOfWeek.setText(dayOfWeek);
        
        // Date (DD/MM/YYYY)
        holder.tvDate.setText(dateFormat.format(cal.getTime()));
        
        // Reading time formatted
        holder.tvReadingTime.setText(formatDuration(item.getTotalDuration()));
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

    private String formatDuration(long durationMs) {
        if (durationMs <= 0) return "0 phút";

        long hours = TimeUnit.MILLISECONDS.toHours(durationMs);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60;

        if (hours > 0) {
            return String.format(Locale.getDefault(), "%d giờ %d phút", hours, minutes);
        } else if (minutes > 0) {
            return String.format(Locale.getDefault(), "%d phút", minutes);
        } else {
            return "< 1 phút";
        }
    }
}