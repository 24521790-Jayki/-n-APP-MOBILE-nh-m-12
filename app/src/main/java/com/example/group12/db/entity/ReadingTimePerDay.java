package com.example.group12.db.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;

// Data class for reading time per day query result
// Note: Not a full entity, just a POJO for query result
public class ReadingTimePerDay {
    
    @ColumnInfo(name = "date")
    public long date; // Timestamp ngay (00:00:00 local)
    
    @ColumnInfo(name = "totalDuration")
    public long totalDuration; // Tong thoi gian doc trong ngay (ms)
    
    public ReadingTimePerDay() {}
    
    @Ignore
    public ReadingTimePerDay(long date, long totalDuration) {
        this.date = date;
        this.totalDuration = totalDuration;
    }
    
    public long getDate() { return date; }
    public void setDate(long date) { this.date = date; }
    
    public long getTotalDuration() { return totalDuration; }
    public void setTotalDuration(long totalDuration) { this.totalDuration = totalDuration; }
}