package com.example.group12.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.group12.db.entity.ReadingSession;
import com.example.group12.db.entity.ReadingTimePerDay;

import java.util.List;

// DAO truy van cac phien doc sach (cho Streak/Thong ke)
@Dao
public interface ReadingSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(ReadingSession session);

    @Query("SELECT * FROM reading_sessions WHERE date >= :startDate AND date <= :endDate ORDER BY date DESC, createdAt DESC")
    List<ReadingSession> getSessionsInRange(long startDate, long endDate);

    @Query("SELECT SUM(durationMs) FROM reading_sessions WHERE date = :date")
    LiveData<Long> getTotalDurationByDateLive(long date);

    @Query("SELECT date, SUM(durationMs) as totalDuration FROM reading_sessions GROUP BY date ORDER BY date DESC")
    LiveData<List<ReadingTimePerDay>> getAllReadingTimePerDayLive();

    @Query("DELETE FROM reading_sessions WHERE id = :id")
    void delete(int id);
}