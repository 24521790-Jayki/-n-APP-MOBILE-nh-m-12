package com.example.group12.api;

public class Book {

    private int BookID;
    private String Title;
    private String Author;
    private String Description;
    private int CategoryID;
    private String CategoryName;
    private String Language;
    private String EpubStoragePath;
    private String EpubOriginalName;
    private Long EpubSizeBytes;
    private String CoverImagePath;
    private String CreatedAt;
    private String UpdatedAt;

    // Series/Collection fields for grouping books like Hyouka volumes
    private String SeriesName;
    private Integer SeriesIndex;
    private String ServerCategoryName;
    private String ServerDescription;
    private transient boolean epubMetadataMismatch;

    public int getBookID() {
        return BookID;
    }
    public void setBookID(int bookID) {
        this.BookID = bookID;
    }

    public String getTitle() {
        return Title;
    }
    public void setTitle(String title) {
        this.Title = title;
    }

    public String getAuthor() {
        return Author;
    }
    public void setAuthor(String author) {
        this.Author = author;
    }

    public String getDescription() {
        return Description;
    }
    public void setDescription(String description) {
        this.Description = description;
    }

    public String getServerDescription() {
        return ServerDescription;
    }
    public void setServerDescription(String serverDescription) {
        this.ServerDescription = serverDescription;
    }

    public boolean isEpubMetadataMismatch() {
        return epubMetadataMismatch;
    }
    public void setEpubMetadataMismatch(boolean epubMetadataMismatch) {
        this.epubMetadataMismatch = epubMetadataMismatch;
    }

    public int getCategoryID() {
        return CategoryID;
    }
    public void setCategoryID(int categoryID) {
        this.CategoryID = categoryID;
    }

    public String getCategoryName() {
        return CategoryName;
    }
    public void setCategoryName(String categoryName) {
        this.CategoryName = categoryName;
    }

    public String getServerCategoryName() {
        return ServerCategoryName;
    }
    public void setServerCategoryName(String serverCategoryName) {
        this.ServerCategoryName = serverCategoryName;
    }

    public String getLanguage() {
        return Language;
    }
    public void setLanguage(String language) {
        this.Language = language;
    }

    public String getEpubStoragePath() {
        return EpubStoragePath;
    }
    public void setEpubStoragePath(String epubStoragePath) {
        this.EpubStoragePath = epubStoragePath;
    }

    public String getEpubOriginalName() {
        return EpubOriginalName;
    }
    public void setEpubOriginalName(String epubOriginalName) {
        this.EpubOriginalName = epubOriginalName;
    }

    public Long getEpubSizeBytes() {
        return EpubSizeBytes;
    }
    public void setEpubSizeBytes(Long epubSizeBytes) {
        this.EpubSizeBytes = epubSizeBytes;
    }

    public String getCoverImagePath() {
        return CoverImagePath;
    }
    public void setCoverImagePath(String coverImagePath) {
        this.CoverImagePath = coverImagePath;
    }

    public String getCreatedAt() {
        return CreatedAt;
    }
    public void setCreatedAt(String createdAt) {
        this.CreatedAt = createdAt;
    }

    public String getUpdatedAt() {
        return UpdatedAt;
    }
    public void setUpdatedAt(String updatedAt) {
        this.UpdatedAt = updatedAt;
    }

    // Series/Collection getters & setters
    public String getSeriesName() {
        return SeriesName;
    }

    public void setSeriesName(String seriesName) {
        this.SeriesName = seriesName;
    }

    public Integer getSeriesIndex() {
        return SeriesIndex;
    }

    public void setSeriesIndex(Integer seriesIndex) {
        this.SeriesIndex = seriesIndex;
    }
}
