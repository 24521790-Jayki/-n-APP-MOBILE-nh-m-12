package com.example.group12.adapter;

public class AdvancedSearchItem {
    private int bookId = -1;
    private final String title;
    private final String author;
    private final String category;
    private final String serverCategory;
    private final String status;
    private final String rating;
    private final String language;
    private final String initial;
    private final String coverPath;
    private final String description;
    private final String epubStoragePath;

    public AdvancedSearchItem(String title, String author, String category, String status, String rating, String language, String initial) {
        this(-1, title, author, category, null, status, rating, language, initial, null, null, null);
    }

    public AdvancedSearchItem(int bookId, String title, String author, String category, String status, String rating, String language, String initial) {
        this(bookId, title, author, category, null, status, rating, language, initial, null, null, null);
    }

    public AdvancedSearchItem(
            int bookId,
            String title,
            String author,
            String category,
            String serverCategory,
            String status,
            String rating,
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
        this.rating = rating;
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
    public String getRating() { return rating; }
    public String getLanguage() { return language; }
    public String getInitial() { return initial; }
    public String getCoverPath() { return coverPath; }
    public String getDescription() { return description; }
    public String getEpubStoragePath() { return epubStoragePath; }
}
