package com.example.group12.adapter;

public class ReadingHistoryItem {

    private final int bookId;
    private String title;
    private String author;
    private String epubStoragePath;
    private String positionLabel;
    private String lastReadLabel;
    private final String durationLabel;
    private long lastReadTimestamp;

    public ReadingHistoryItem(
            int bookId,
            String title,
            String author,
            String epubStoragePath,
            String positionLabel,
            String lastReadLabel,
            String durationLabel,
            long lastReadTimestamp
    ) {
        this.bookId = bookId;
        this.title = title;
        this.author = author;
        this.epubStoragePath = epubStoragePath;
        this.positionLabel = positionLabel;
        this.lastReadLabel = lastReadLabel;
        this.durationLabel = durationLabel;
        this.lastReadTimestamp = lastReadTimestamp;
    }

    public int getBookId() {
        return bookId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getEpubStoragePath() {
        return epubStoragePath;
    }

    public void setEpubStoragePath(String epubStoragePath) {
        this.epubStoragePath = epubStoragePath;
    }

    public String getPositionLabel() {
        return positionLabel;
    }

    public void setPositionLabel(String positionLabel) {
        this.positionLabel = positionLabel;
    }

    public String getLastReadLabel() {
        return lastReadLabel;
    }

    public void setLastReadLabel(String lastReadLabel) {
        this.lastReadLabel = lastReadLabel;
    }

    public String getDurationLabel() {
        return durationLabel;
    }

    public long getLastReadTimestamp() {
        return lastReadTimestamp;
    }

    public void setLastReadTimestamp(long lastReadTimestamp) {
        this.lastReadTimestamp = lastReadTimestamp;
    }
}
