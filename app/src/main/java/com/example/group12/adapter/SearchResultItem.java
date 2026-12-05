package com.example.group12.adapter;

public class SearchResultItem {
    private int bookId = -1;
    private final String title;
    private final String author;
    private final String tag;
    private final String serverCategory;
    private final String rating;
    private final String reviews;
    private final String initial;
    private final String coverPath;
    private final String description;
    private final String epubStoragePath;

    public SearchResultItem(String title, String author, String tag, String rating, String reviews, String initial) {
        this(-1, title, author, tag, null, rating, reviews, initial, null, null, null);
    }

    public SearchResultItem(int bookId, String title, String author, String tag, String rating, String reviews, String initial) {
        this(bookId, title, author, tag, null, rating, reviews, initial, null, null, null);
    }

    public SearchResultItem(
            int bookId,
            String title,
            String author,
            String tag,
            String serverCategory,
            String rating,
            String reviews,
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
        this.rating = rating;
        this.reviews = reviews;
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
    public String getRating() { return rating; }
    public String getReviews() { return reviews; }
    public String getInitial() { return initial; }
    public String getCoverPath() { return coverPath; }
    public String getDescription() { return description; }
    public String getEpubStoragePath() { return epubStoragePath; }
}
