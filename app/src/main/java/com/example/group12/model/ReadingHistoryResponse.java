package com.example.group12.model;

import java.util.List;

public class ReadingHistoryResponse {

    private boolean success;
    private String message;
    private List<ReadingHistory> data;

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public List<ReadingHistory> getData() {
        return data;
    }
}
