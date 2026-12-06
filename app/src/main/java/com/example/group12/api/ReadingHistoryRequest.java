
package com.example.group12.api;

import com.google.gson.annotations.SerializedName;

public class ReadingHistoryRequest {

    @SerializedName("BookID")
    private final int bookID;

    @SerializedName("LastReadPosition")
    private final long lastReadPosition;

    @SerializedName("ProgressPercent")
    private final double progressPercent;

    public ReadingHistoryRequest(
            int bookID,
            long lastReadPosition,
            double progressPercent
    ) {
        this.bookID = bookID;
        this.lastReadPosition = lastReadPosition;
        this.progressPercent = progressPercent;
    }

    public int getBookID() {
        return bookID;
    }

    public long getLastReadPosition() {
        return lastReadPosition;
    }

    public double getProgressPercent() {
        return progressPercent;
    }
}
