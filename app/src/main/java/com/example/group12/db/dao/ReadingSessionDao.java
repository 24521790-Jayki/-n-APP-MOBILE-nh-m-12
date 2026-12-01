package com.example.group12.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.group12.db.entity.ReadingSession;

import java.util.List;

// DAO truy van cac phien doc sach (cho Streak/Thong ke)
@Dao
public interface ReadingSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(ReadingSession session);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<ReadingSession> sessions);

    @Query("SELECT * FROM reading_sessions WHERE date = :date ORDER BY createdAt DESC")
    LiveData<List<ReadingSession>> getSessionsByDateLive(long date);

    @Query("SELECT * FROM reading_sessions WHERE date = :date ORDER BY createdAt DESC")
    List<ReadingSession> getSessionsByDate(long date);

    @Query("SELECT * FROM reading_sessions WHERE date >= :startDate AND date <= :endDate ORDER BY date DESC, createdAt DESC")
    LiveData<List<ReadingSession>> getSessionsInRangeLive(long startDate, long endDate);

    @Query("SELECT * FROM reading_sessions WHERE date >= :startDate AND date <= :endDate ORDER BY date DESC, createdAt DESC")
    List<ReadingSession> getSessionsInRange(long startDate, long endDate);

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId ORDER BY date DESC")
    LiveData<List<ReadingSession>> getSessionsByBookLive(int bookId);

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId ORDER BY date DESC")
    List<ReadingSession> getSessionsByBook(int bookId);

    @Query("SELECT COUNT(DISTINCT date) FROM reading_sessions WHERE date >= :startDate AND date <= :endDate")
    int countDistinctDaysInRange(long startDate, long endDate);

    @Query("SELECT SUM(durationMs) FROM reading_sessions WHERE date = :date")
    Long getTotalDurationByDate(long date);

    @Query("SELECT SUM(paragraphCount) FROM reading_sessions WHERE date = :date")
    Long getTotalParagraphsByDate(long date);

    @Query("DELETE FROM reading_sessions WHERE id = :id")
    void delete(int id);

    @Query("DELETE FROM reading_sessions")
    void deleteAll();
}