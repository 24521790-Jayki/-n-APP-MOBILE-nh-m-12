package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.Index;
import androidx.annotation.Nullable;

// Entity luu thong tin sach local va server (metadata, series info, local import fields)
@Entity(tableName = "books",
        indices = {
            @Index(value = "bookId", unique = true),
            @Index(value = "seriesName"),
            @Index(value = "sha256Hash")
        })
public class BookEntity {

    public static final String SOURCE_SERVER = "SERVER";
    public static final String SOURCE_LOCAL = "LOCAL";

    @PrimaryKey(autoGenerate = false)
    private int bookId;

    private String title;
    private String author;
    private String description;
    private int categoryId;
    private String categoryName;
    private String language;
    private String epubStoragePath;
    private String epubOriginalName;
    private Long epubSizeBytes;
    private String coverImagePath;
    private String createdAt;
    private String updatedAt;

    // Series/Collection fields for grouping books like Hyouka volumes
    private String seriesName;
    @Nullable
    private Integer seriesIndex;

    // Local Import & Source Separation fields
    private String sourceType = SOURCE_SERVER; // "SERVER" or "LOCAL"
    private String sha256Hash;
    private String originalFilename;
    private String parsedStatus = "PARSED";

    private long lastUpdated;

    public BookEntity() {
        this.lastUpdated = System.currentTimeMillis();
    }

    // Getters
    public int getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public String getDescription() { return description; }
    public int getCategoryId() { return categoryId; }
    public String getCategoryName() { return categoryName; }
    public String getLanguage() { return language; }
    public String getEpubStoragePath() { return epubStoragePath; }
    public String getEpubOriginalName() { return epubOriginalName; }
    public Long getEpubSizeBytes() { return epubSizeBytes; }
    public String getCoverImagePath() { return coverImagePath; }
    public String getCreatedAt() { return createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public String getSeriesName() { return seriesName; }
    public Integer getSeriesIndex() { return seriesIndex; }
    public String getSourceType() { return sourceType; }
    public String getSha256Hash() { return sha256Hash; }
    public String getOriginalFilename() { return originalFilename; }
    public String getParsedStatus() { return parsedStatus; }
    public long getLastUpdated() { return lastUpdated; }

    // Setters
    public void setBookId(int bookId) { this.bookId = bookId; }
    public void setTitle(String title) { this.title = title; }
    public void setAuthor(String author) { this.author = author; }
    public void setDescription(String description) { this.description = description; }
    public void setCategoryId(int categoryId) { this.categoryId = categoryId; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public void setLanguage(String language) { this.language = language; }
    public void setEpubStoragePath(String epubStoragePath) { this.epubStoragePath = epubStoragePath; }
    public void setEpubOriginalName(String epubOriginalName) { this.epubOriginalName = epubOriginalName; }
    public void setEpubSizeBytes(Long epubSizeBytes) { this.epubSizeBytes = epubSizeBytes; }
    public void setCoverImagePath(String coverImagePath) { this.coverImagePath = coverImagePath; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
    public void setSeriesName(String seriesName) { this.seriesName = seriesName; }
    public void setSeriesIndex(Integer seriesIndex) { this.seriesIndex = seriesIndex; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public void setSha256Hash(String sha256Hash) { this.sha256Hash = sha256Hash; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public void setParsedStatus(String parsedStatus) { this.parsedStatus = parsedStatus; }
    public void setLastUpdated(long lastUpdated) { this.lastUpdated = lastUpdated; }

    public boolean isLocal() {
        return SOURCE_LOCAL.equalsIgnoreCase(sourceType);
    }
}
