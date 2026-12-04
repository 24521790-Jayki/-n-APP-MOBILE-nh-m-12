package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Persistent text highlight with optional user note anchored to a paragraph character range.
 */
@Entity(
        tableName = "highlights",
        indices = {
                @Index(value = "bookId"),
                @Index(value = {"bookId", "chapterIndex"})
        }
)
public class HighlightEntity {

    public static final String COLOR_YELLOW = "#FEF08A";
    public static final String COLOR_GREEN = "#BBF7D0";
    public static final String COLOR_BLUE = "#BFDBFE";
    public static final String COLOR_PINK = "#FBCFE8";

    @PrimaryKey(autoGenerate = true)
    private long id;

    private int bookId;
    private int chapterIndex;
    private int paragraphIndex;
    private int charStart;
    private int charEnd;
    private String selectedText;
    private String colorHex = COLOR_YELLOW;
    private String note;
    private long createdAt;

    public HighlightEntity() {
        this.createdAt = System.currentTimeMillis();
    }

    @Ignore
    public HighlightEntity(int bookId, int chapterIndex, int paragraphIndex,
                           int charStart, int charEnd, String selectedText,
                           String colorHex, String note) {
        this.bookId = bookId;
        this.chapterIndex = chapterIndex;
        this.paragraphIndex = paragraphIndex;
        this.charStart = charStart;
        this.charEnd = charEnd;
        this.selectedText = selectedText;
        this.colorHex = (colorHex != null && !colorHex.isEmpty()) ? colorHex : COLOR_YELLOW;
        this.note = note;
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

    public int getCharStart() { return charStart; }
    public void setCharStart(int charStart) { this.charStart = charStart; }

    public int getCharEnd() { return charEnd; }
    public void setCharEnd(int charEnd) { this.charEnd = charEnd; }

    public String getSelectedText() { return selectedText; }
    public void setSelectedText(String selectedText) { this.selectedText = selectedText; }

    public String getColorHex() { return colorHex; }
    public void setColorHex(String colorHex) { this.colorHex = colorHex; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }
}
