
package com.example.group12;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.api.ApiClient;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityReadingHistoryBinding;
import com.example.group12.model.ReadingHistoryResponse;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ReadingHistoryActivity extends AppCompatActivity {

    private ActivityReadingHistoryBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityReadingHistoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.rvReadingHistory.setLayoutManager(
                new LinearLayoutManager(this)
        );

        // Nút quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Lấy JWT token
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        if (token == null || token.isEmpty()) {
            Toast.makeText(
                    this,
                    "Vui lòng đăng nhập lại",
                    Toast.LENGTH_SHORT
            ).show();
            finish();
            return;
        }

        fetchReadingHistory(token);
    }

    private void fetchReadingHistory(String token) {

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.tvEmpty.setVisibility(View.GONE);

        ApiClient.getApiService()
                .getReadingHistory("Bearer " + token)
                .enqueue(new Callback<ReadingHistoryResponse>() {

                    @Override
                    public void onResponse(
                            Call<ReadingHistoryResponse> call,
                            Response<ReadingHistoryResponse> response
                    ) {
                        binding.progressBar.setVisibility(View.GONE);

                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().isSuccess()) {

                            if (response.body().getData() != null
                                    && !response.body().getData().isEmpty()) {

                                // Sẽ gắn Adapter ở bước tiếp theo

                            } else {
                                binding.tvEmpty.setVisibility(View.VISIBLE);
                            }

                        } else {
                            Log.e(
                                    "ReadingHistory",
                                    "API Error: " + response.code()
                            );

                            Toast.makeText(
                                    ReadingHistoryActivity.this,
                                    "Không thể tải lịch sử đọc",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    }

                    @Override
                    public void onFailure(
                            Call<ReadingHistoryResponse> call,
                            Throwable t
                    ) {
                        binding.progressBar.setVisibility(View.GONE);

                        Log.e("ReadingHistory", "Connection error", t);

                        Toast.makeText(
                                ReadingHistoryActivity.this,
                                "Lỗi kết nối máy chủ",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                });
    }
}
