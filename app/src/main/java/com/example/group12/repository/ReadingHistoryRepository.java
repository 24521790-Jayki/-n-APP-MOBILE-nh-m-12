package com.example.group12.repository;

import android.content.Context;

import com.example.group12.api.ApiClient;
import com.example.group12.api.SessionManager;
import com.example.group12.model.ReadingHistoryResponse;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ReadingHistoryRepository {

    private final SessionManager sessionManager;

    public ReadingHistoryRepository(Context context) {
        sessionManager = new SessionManager(context);
    }

    public void getReadingHistory(
            Callback<ReadingHistoryResponse> callback) {

        String token = sessionManager.getToken();

        if (token == null || token.isEmpty()) {
            return;
        }

        ApiClient.getApiService()
                .getReadingHistory("Bearer " + token)
                .enqueue(callback);
    }
}
