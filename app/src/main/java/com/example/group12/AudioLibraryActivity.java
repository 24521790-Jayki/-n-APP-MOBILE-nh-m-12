package com.example.group12;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.SearchResultAdapter;
import com.example.group12.adapter.SearchResultItem;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityAudioLibraryBinding;
import com.example.group12.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AudioLibraryActivity extends AppCompatActivity {

    private ActivityAudioLibraryBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAudioLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.rvAudioBooks,
                null,
                false
        );

        binding.btnBack.setOnClickListener(v -> finish());

        binding.rvAudioBooks.setLayoutManager(new LinearLayoutManager(this));
        SearchResultAdapter adapter = new SearchResultAdapter();
        binding.rvAudioBooks.setAdapter(adapter);

        fetchAudioBooks(adapter);

        adapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(AudioLibraryActivity.this, AudioPlayerActivity.class);
            startActivity(intent);
        });
    }

    private void fetchAudioBooks(SearchResultAdapter adapter) {
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();
        List<SearchResultItem> audioBooks = new ArrayList<>();

        if (token != null && !token.isEmpty()) {
            BooksApi api = ApiClient.getClient().create(BooksApi.class);
            api.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {
                @Override
                public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                    if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                        List<Book> books = response.body().getData();
                        if (books != null) {
                            for (Book b : books) {
                                String title = b.getTitle() != null ? b.getTitle() : "Không tiêu đề";
                                String author = b.getAuthor() != null && !b.getAuthor().trim().isEmpty() ? b.getAuthor() : "Khuyết danh";
                                String initial = title.trim().isEmpty() ? "AK" : title.trim().substring(0, Math.min(2, title.trim().length())).toUpperCase(Locale.getDefault());
                                audioBooks.add(new SearchResultItem(b.getBookID(), title, author, "Sách nói", "4.9", "(Đã cập nhật)", initial));
                            }
                        }
                    }
                    adapter.setItems(audioBooks);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    adapter.setItems(audioBooks);
                }
            });
        } else {
            adapter.setItems(audioBooks);
        }
    }
}
