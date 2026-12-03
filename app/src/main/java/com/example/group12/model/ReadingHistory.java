package com.example.group12.model;

import com.google.gson.annotations.SerializedName;

public class ReadingHistory {

    @SerializedName("HistoryID")
    private int historyID;

    @SerializedName("UserID")
    private int userID;

    @SerializedName("FullName")
    private String fullName;

    @SerializedName("BookID")
    private int bookID;

    @SerializedName("Title")
    private String title;

    @SerializedName("Author")
    private String author;

    @SerializedName("LastReadPosition")
    private String lastReadPosition;

    @SerializedName("ProgressPercent")
    private double progressPercent;

    @SerializedName("LastReadAt")
    private String lastReadAt;

    @SerializedName("CreatedAt")
    private String createdAt;

    @SerializedName("UpdatedAt")
    private String updatedAt;

    public int getHistoryID() {
        return historyID;
    }

    public int getUserID() {
        return userID;
    }

    public String getFullName() {
        return fullName;
    }

    public int getBookID() {
        return bookID;
    }

    public String getTitle() {
        return title;
    }

    public String getAuthor() {
        return author;
    }

    public String getLastReadPosition() {
        return lastReadPosition;
    }

    public double getProgressPercent() {
        return progressPercent;
    }

    public String getLastReadAt() {
        return lastReadAt;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }
}
