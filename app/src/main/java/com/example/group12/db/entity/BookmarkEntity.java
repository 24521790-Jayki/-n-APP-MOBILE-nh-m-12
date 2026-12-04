package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Persistent reading bookmark pointing to an exact (bookId, chapterIndex, paragraphIndex).
 */
@Entity(
        tableName = "bookmarks",
        indices = {
                @Index(value = "bookId"),
                @Index(value = {"bookId", "chapterIndex", "paragraphIndex"})
        }
)
public class BookmarkEntity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private int bookId;
    private int chapterIndex;
    private int paragraphIndex;
    private String chapterTitle;
    private String snippet;
    private long createdAt;

    public BookmarkEntity() {
        this.createdAt = System.currentTimeMillis();
    }

    @Ignore
    public BookmarkEntity(int bookId, int chapterIndex, int paragraphIndex, String chapterTitle, String snippet) {
        this.bookId = bookId;
        this.chapterIndex = chapterIndex;
        this.paragraphIndex = paragraphIndex;
        this.chapterTitle = chapterTitle;
        this.snippet = snippet;
        this.createdAt = System.currentTimeMillis();
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public int getBookId() { return bookId; }
    public void setBookId(int bookId) { this.bookId = bookId; }

    public int getChapterIndex() { return chapterIndex; }
    public void setChapterIndex(int chapterIndex) { this.chapterIndex = chapterIndex; }

    public int getParagraphIndex() { return paragraphIndex; }
    public void setParagraphIndex(int paragraphIndex) { this.paragraphIndex = paragraphIndex; }

    public String getChapterTitle() { return chapterTitle; }
    public void setChapterTitle(String chapterTitle) { this.chapterTitle = chapterTitle; }

    public String getSnippet() { return snippet; }
    public void setSnippet(String snippet) { this.snippet = snippet; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
