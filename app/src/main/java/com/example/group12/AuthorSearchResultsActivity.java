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
import com.example.group12.databinding.ActivityAuthorSearchResultsBinding;
import com.example.group12.util.WindowInsetsHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthorSearchResultsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityAuthorSearchResultsBinding binding = ActivityAuthorSearchResultsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.rvAuthorResults,
                null,
                false
        );

        binding.btnBack.setOnClickListener(v -> finish());

        binding.rvAuthorResults.setLayoutManager(new LinearLayoutManager(this));
        SearchResultAdapter adapter = new SearchResultAdapter();
        binding.rvAuthorResults.setAdapter(adapter);

        fetchAuthorResults(adapter);

        adapter.setOnItemClickListener(item -> {
            Intent intent = new Intent(AuthorSearchResultsActivity.this, BookDetailActivity.class);
            intent.putExtra("book_title", item.getTitle());
            intent.putExtra("book_author", item.getAuthor());
            startActivity(intent);
        });
    }

    private void fetchAuthorResults(SearchResultAdapter adapter) {
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();
        List<SearchResultItem> authorsBooks = new ArrayList<>();

        if (token != null && !token.isEmpty()) {
            BooksApi api = ApiClient.getClient().create(BooksApi.class);
            api.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {
                @Override
                public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                    if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                        List<Book> books = response.body().getData();
                        if (books != null) {
                            Set<String> seenAuthors = new HashSet<>();
                            for (Book b : books) {
                                String author = b.getAuthor() != null && !b.getAuthor().trim().isEmpty() ? b.getAuthor() : "Khuyết danh";
                                if (seenAuthors.add(author)) {
                                    String initial = author.trim().isEmpty() ? "TG" : author.trim().substring(0, Math.min(2, author.trim().length())).toUpperCase(Locale.getDefault());
                                    authorsBooks.add(new SearchResultItem(b.getBookID(), author + " (Tác giả)", author, "Tác giả", "4.9", "(Đã cập nhật)", initial));
                                }
                            }
                        }
                    }
                    adapter.setItems(authorsBooks);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    adapter.setItems(authorsBooks);
                }
            });
        } else {
            adapter.setItems(authorsBooks);
        }
    }
}
