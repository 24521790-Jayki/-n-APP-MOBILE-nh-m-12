package com.example.group12.adapter;

public class CommunityBookItem {
    private final int bookId;
    private final String title;
    private final String author;
    private final String contributor;
    private final String initial;

    public CommunityBookItem(String title, String author, String contributor, String initial) {
        this(-1, title, author, contributor, initial);
    }

    public CommunityBookItem(int bookId, String title, String author, String contributor, String initial) {
        this.bookId = bookId;
        this.title = title;
        this.author = author;
        this.contributor = contributor;
        this.initial = initial;
    }

    public int getBookId() { return bookId; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public String getContributor() { return contributor; }
    public String getInitial() { return initial; }
}
