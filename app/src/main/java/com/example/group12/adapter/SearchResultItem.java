package com.example.group12.adapter;

public class SearchResultItem {
    private final int bookId;
    private final String title;
    private final String author;
    private final String tag;
    private final String serverCategory;
    private final String initial;
    private final String coverPath;
    private final String description;
    private final String epubStoragePath;

    public SearchResultItem(
            int bookId,
            String title,
            String author,
            String tag,
            String serverCategory,
            String initial,
            String coverPath,
            String description,
            String epubStoragePath
    ) {
        this.bookId = bookId;
        this.title = title;
        this.author = author;
        this.tag = tag;
        this.serverCategory = serverCategory;
        this.initial = initial;
        this.coverPath = coverPath;
        this.description = description;
        this.epubStoragePath = epubStoragePath;
    }

    public int getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public String getTag() { return tag; }
    public String getServerCategory() { return serverCategory; }
    public String getInitial() { return initial; }
    public String getCoverPath() { return coverPath; }
    public String getDescription() { return description; }
    public String getEpubStoragePath() { return epubStoragePath; }
}
