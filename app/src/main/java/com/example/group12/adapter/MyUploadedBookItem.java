package com.example.group12.adapter;

public class MyUploadedBookItem {
    private final int bookId;
    private final String title;
    private final String author;
    private final String uploadDate;
    private final String status; // "Đã duyệt" hoặc "Đang chờ duyệt"
    private final String initial;
    private final String categoryName;
    private final String description;
    private final String epubStoragePath;
    private final int categoryId;
    private final String language;
    private final String epubOriginalName;

    public MyUploadedBookItem(
            int bookId,
            String title,
            String author,
            String uploadDate,
            String status,
            String initial,
            String categoryName,
            String description,
            String epubStoragePath,
            int categoryId,
            String language,
            String epubOriginalName
    ) {
        this.bookId = bookId;
        this.title = title;
        this.author = author;
        this.uploadDate = uploadDate;
        this.status = status;
        this.initial = initial;
        this.categoryName = categoryName;
        this.description = description;
        this.epubStoragePath = epubStoragePath;
        this.categoryId = categoryId;
        this.language = language;
        this.epubOriginalName = epubOriginalName;
    }

    public int getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public String getUploadDate() { return uploadDate; }
    public String getStatus() { return status; }
    public String getInitial() { return initial; }
    public String getCategoryName() { return categoryName; }
    public String getDescription() { return description; }
    public String getEpubStoragePath() { return epubStoragePath; }
    public int getCategoryId() { return categoryId; }
    public String getLanguage() { return language; }
    public String getEpubOriginalName() { return epubOriginalName; }
}
