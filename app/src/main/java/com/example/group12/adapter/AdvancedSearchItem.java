package com.example.group12.adapter;

public class AdvancedSearchItem {
    private final int bookId;
    private final String title;
    private final String author;
    private final String category;
    private final String serverCategory;
    private final String status;
    private final String language;
    private final String initial;
    private final String coverPath;
    private final String description;
    private final String epubStoragePath;

    public AdvancedSearchItem(
            int bookId,
            String title,
            String author,
            String category,
            String serverCategory,
            String status,
            String language,
            String initial,
            String coverPath,
            String description,
            String epubStoragePath
    ) {
        this.bookId = bookId;
        this.title = title;
        this.author = author;
        this.category = category;
        this.serverCategory = serverCategory;
        this.status = status;
        this.language = language;
        this.initial = initial;
        this.coverPath = coverPath;
        this.description = description;
        this.epubStoragePath = epubStoragePath;
    }

    public int getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public String getCategory() { return category; }
    public String getServerCategory() { return serverCategory; }
    public String getStatus() { return status; }
    public String getLanguage() { return language; }
    public String getInitial() { return initial; }
    public String getCoverPath() { return coverPath; }
    public String getDescription() { return description; }
    public String getEpubStoragePath() { return epubStoragePath; }
}
