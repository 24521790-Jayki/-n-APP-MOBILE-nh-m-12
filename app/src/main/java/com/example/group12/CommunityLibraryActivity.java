package com.example.group12;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.CommunityBookAdapter;
import com.example.group12.adapter.CommunityBookItem;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityCommunityLibraryBinding;
import com.example.group12.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CommunityLibraryActivity extends AppCompatActivity {

    private ActivityCommunityLibraryBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCommunityLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.rvCommunityBooks,
                null,
                false
        );

        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnUpload.setOnClickListener(v -> {
            Intent intent = new Intent(CommunityLibraryActivity.this, UploadBookActivity.class);
            startActivity(intent);
        });

        binding.rvCommunityBooks.setLayoutManager(new LinearLayoutManager(this));
        CommunityBookAdapter adapter = new CommunityBookAdapter();
        binding.rvCommunityBooks.setAdapter(adapter);

        fetchCommunityBooks(adapter);

        adapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(CommunityLibraryActivity.this, BookDetailActivity.class);
            if (item.getBookId() > 0) {
                intent.putExtra("book_id", item.getBookId());
            }
            intent.putExtra("book_title", item.getTitle());
            intent.putExtra("book_author", item.getAuthor());
            startActivity(intent);
        });
    }

    private void fetchCommunityBooks(CommunityBookAdapter adapter) {
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();
        List<CommunityBookItem> communityBooks = new ArrayList<>();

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
                                String initial = title.trim().isEmpty() ? "CC" : title.trim().substring(0, Math.min(2, title.trim().length())).toUpperCase(Locale.getDefault());
                                communityBooks.add(new CommunityBookItem(b.getBookID(), title, author, "Cộng đồng", initial));
                            }
                        }
                    }
                    adapter.setItems(communityBooks);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    adapter.setItems(communityBooks);
                }
            });
        } else {
            adapter.setItems(communityBooks);
        }
    }
}
