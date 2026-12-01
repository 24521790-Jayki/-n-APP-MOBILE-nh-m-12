package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.Index;

// Entity luu thong tin phien doc sach (cho Streak/Thong ke)
@Entity(tableName = "reading_sessions",
        indices = {@Index(value = "date", unique = false),
                   @Index(value = "bookId", unique = false)})
public class ReadingSession {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private long date; // Timestamp ngay (00:00:00 local)
    private int bookId;
    private int chapterCount;
    private int paragraphCount;
    private long durationMs; // Tong thoi gian doc (ms)
    private long createdAt;

    public ReadingSession() {
        this.createdAt = System.currentTimeMillis();
    }

    // Getters
    public int getId() { return id; }
    public long getDate() { return date; }
    public int getBookId() { return bookId; }
    public int getChapterCount() { return chapterCount; }
    public int getParagraphCount() { return paragraphCount; }
    public long getDurationMs() { return durationMs; }
    public long getCreatedAt() { return createdAt; }

    // Setters
    public void setId(int id) { this.id = id; }
    public void setDate(long date) { this.date = date; }
    public void setBookId(int bookId) { this.bookId = bookId; }
    public void setChapterCount(int chapterCount) { this.chapterCount = chapterCount; }
    public void setParagraphCount(int paragraphCount) { this.paragraphCount = paragraphCount; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}