package com.example.group12;

import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import android.view.View;

import com.example.group12.api.ApiClient;
import com.example.group12.api.BooksApi;
import com.example.group12.api.CategoriesApi;
import com.example.group12.api.CategoriesResponse;
import com.example.group12.api.Category;
import com.example.group12.api.CreateBookRequest;
import com.example.group12.api.CreateBookResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.repository.BookRepository;
import com.example.group12.databinding.ActivityUploadBookBinding;
import com.example.group12.util.FileUtil;
import com.example.group12.util.WindowInsetsHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class UploadBookActivity extends AppCompatActivity {

    private ActivityUploadBookBinding binding;
    private SessionManager sessionManager;
    private BookRepository bookRepository;

    private final List<Category> categoryList = new ArrayList<>();

    private boolean isEditMode = false;
    private int bookId = -1;
    private int selectedCategoryId = -1;
    private File selectedEpubFile = null;
    private ActivityResultLauncher<Intent> epubPickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityUploadBookBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topHeader,
                binding.nestedScrollView,
                null,
                true
        );

        epubPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                        Uri uri = result.getData().getData();
                        String name = getFileName(uri);
                        selectedEpubFile = uri.getPath() != null ? new File(uri.getPath()) : null;
                        if (name != null && binding.etBookTitle.getText().toString().trim().isEmpty()) {
                            int dot = name.lastIndexOf('.');
                            binding.etBookTitle.setText(dot > 0 ? name.substring(0, dot) : name);
                        }
                        extractAndFillSeriesInfo();
                    }
                }
        );

        sessionManager = new SessionManager(this);
        bookRepository = BookRepository.getInstance(this);

        // Chi Admin moi duoc them sach
        if (!sessionManager.isLoggedIn()
                || !"admin".equalsIgnoreCase(sessionManager.getRole())) {

            Toast.makeText(
                    this,
                    getString(R.string.upload_admin_only),
                    Toast.LENGTH_LONG
            ).show();

            finish();
            return;
        }

        binding.btnBack.setOnClickListener(v -> finish());

        // Kiem tra co dang o che do cap nhat sach hay khong
        bookId = getIntent().getIntExtra("bookId", -1);
        isEditMode = bookId != -1;

        if (savedInstanceState != null) {
            selectedCategoryId = savedInstanceState.getInt("state_selected_category_id", -1);
            String epubPath = savedInstanceState.getString("state_selected_epub_path");
            if (epubPath != null) {
                selectedEpubFile = new File(epubPath);
            }
        } else if (isEditMode) {
            // Dien thong tin sach cu vao form
            binding.etBookTitle.setText(
                    getIntent().getStringExtra("bookTitle")
            );

            binding.etAuthor.setText(
                    getIntent().getStringExtra("bookAuthor")
            );

            binding.etDescription.setText(
                    getIntent().getStringExtra("bookDescription")
            );

            selectedCategoryId = getIntent().getIntExtra(
                    "categoryId", -1
            );
        }

        if (isEditMode) {
            binding.btnSubmitReview.setText(getString(R.string.upload_btn_update));
            binding.btnDeleteBook.setVisibility(View.VISIBLE);
        } else {
            binding.btnSubmitReview.setText(getString(R.string.upload_btn_add));
            binding.btnDeleteBook.setVisibility(View.GONE);
        }

        // Tai danh sach the loai
        loadCategories();

        // Them hoac cap nhat sach
        binding.btnSubmitReview.setOnClickListener(v -> saveBook());
        binding.btnDeleteBook.setOnClickListener(v -> confirmDeleteBook());

        // Nut chon file EPUB
        binding.btnChooseFile.setOnClickListener(v -> selectEpubFile());

        // Neu co file EPUB da chon, trich xuat series info
        if (selectedEpubFile != null) {
            extractAndFillSeriesInfo();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("state_selected_category_id", selectedCategoryId);
        if (selectedEpubFile != null) {
            outState.putString("state_selected_epub_path", selectedEpubFile.getAbsolutePath());
        }
    }

    // Trich xuat thong tin series tu ten file EPUB da chon (vd: Hyouka - Tap 1)
    private void extractAndFillSeriesInfo() {
        if (selectedEpubFile == null) return;
        String name = selectedEpubFile.getName();
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        // Ten series la phan truoc dau gach ngang hoac "Tap"
        String series = name;
        int sep = name.indexOf(" - ");
        if (sep > 0) series = name.substring(0, sep).trim();
        if (series.isEmpty()) series = name.trim();
        // Ten series detect duoc se dung khi luu metadata sach
    }

    // Mo trinh chon file EPUB tu may
    private void selectEpubFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        epubPickerLauncher.launch(Intent.createChooser(intent, getString(R.string.upload_choose_epub_chooser)));
    }

    private String getFileName(Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            Cursor cursor = getContentResolver().query(uri, null, null, null, null);
            try {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) result = cursor.getString(idx);
                }
            } finally {
                if (cursor != null) cursor.close();
            }
        }
        if (result == null) result = uri.getLastPathSegment();
        return result;
    }

    // Lay danh sach the loai tu Backend
    private void loadCategories() {

        String token = "Bearer " + sessionManager.getToken();

        CategoriesApi api = ApiClient.getClient()
                .create(CategoriesApi.class);

        api.getCategories(token).enqueue(new Callback<CategoriesResponse>() {
            @Override
            public void onResponse(
                    Call<CategoriesResponse> call,
                    Response<CategoriesResponse> response
            ) {
                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().isSuccess()) {

                    categoryList.clear();
                    categoryList.addAll(response.body().getData());

                    ArrayAdapter<Category> adapter =
                            new ArrayAdapter<>(
                                    UploadBookActivity.this,
                                    android.R.layout.simple_dropdown_item_1line,
                                    categoryList
                            );

                    binding.actvCategory.setAdapter(adapter);
                    binding.actvCategory.setThreshold(0);

                } else {
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_categories_load_failed),
                            Toast.LENGTH_SHORT
                    ).show();
                }

                if (isEditMode && selectedCategoryId > 0) {
                    for (Category category : categoryList) {
                        if (category.getCategoryID() == selectedCategoryId) {
                            binding.actvCategory.setText(
                                    category.toString(), false
                            );
                            break;
                        }
                    }
                }
            }

            @Override
            public void onFailure(
                    Call<CategoriesResponse> call,
                    Throwable t
            ) {
                Toast.makeText(
                        UploadBookActivity.this,
                        getString(R.string.connect_error_format, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    // Tim CategoryID theo ten the loai da chon
    private Integer getSelectedCategoryId() {

        String categoryName =
                binding.actvCategory.getText().toString().trim();

        if (categoryName.isEmpty()) {
            return null;
        }

        for (Category category : categoryList) {
            if (category.getCategoryName().equals(categoryName)) {
                return category.getCategoryID();
            }
        }

        return -1;
    }

    private void confirmDeleteBook() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.upload_delete_confirm_title))
                .setMessage(getString(R.string.upload_delete_confirm_msg))
                .setNegativeButton(getString(R.string.btn_cancel), (dialog, which) -> {
                    dialog.dismiss();
                })
                .setPositiveButton(getString(R.string.btn_delete), (dialog, which) -> {
                    deleteBook();
                })
                .show();
    }

    private void deleteBook() {
        if (bookId <= 0) {
            Toast.makeText(
                    this,
                    getString(R.string.upload_invalid_book_id),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        String token = "Bearer " + sessionManager.getToken();

        binding.btnDeleteBook.setEnabled(false);

        BooksApi api = ApiClient.getClient()
                .create(BooksApi.class);

        api.deleteBook(token, bookId).enqueue(new Callback<Void>() {

            @Override
            public void onResponse(
                    Call<Void> call,
                    Response<Void> response
            ) {
                binding.btnDeleteBook.setEnabled(true);

                if (response.isSuccessful()) {
                    com.example.group12.util.UploadedBooksTracker.unmarkBookUploaded(
                            UploadBookActivity.this,
                            sessionManager.getUserId(),
                            bookId
                    );
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_deleted_success),
                            Toast.LENGTH_SHORT
                    ).show();

                    finish();
                    return;
                }

                String message;

                if (response.code() == 401) {
                    message = getString(R.string.session_expired);
                } else if (response.code() == 403) {
                    message = getString(R.string.upload_no_delete_permission);
                } else if (response.code() == 404) {
                    message = getString(R.string.upload_book_not_found);
                } else {
                    message = getString(R.string.upload_delete_failed);
                }

                Toast.makeText(
                        UploadBookActivity.this,
                        message,
                        Toast.LENGTH_SHORT
                ).show();
            }

            @Override
            public void onFailure(
                    Call<Void> call,
                    Throwable t
            ) {
                binding.btnDeleteBook.setEnabled(true);

                Toast.makeText(
                        UploadBookActivity.this,
                        getString(R.string.connect_error_format, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    // Gui thong tin sach len Backend
    private void saveBook() {
        String title = binding.etBookTitle.getText().toString().trim();
        String author = binding.etAuthor.getText().toString().trim();
        String description = binding.etDescription.getText().toString().trim();

        Integer categoryId = getSelectedCategoryId();

        if (title.isEmpty()) {
            binding.etBookTitle.setError(getString(R.string.upload_err_title_required));
            return;
        }

        if (title.length() > 250) {
            binding.etBookTitle.setError(getString(R.string.upload_err_title_max));
            return;
        }

        if (author.length() > 200) {
            binding.etAuthor.setError(getString(R.string.upload_err_author_max));
            return;
        }

        if (categoryId == null || categoryId == -1) {
            Toast.makeText(
                    this,
                    getString(R.string.upload_err_category_required),
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        CreateBookRequest request = new CreateBookRequest(
                title,
                author.isEmpty() ? null : author,
                description.isEmpty() ? null : description,
                categoryId,
                null
        );

        String token = "Bearer " + sessionManager.getToken();

        binding.btnSubmitReview.setEnabled(false);

        BooksApi api = ApiClient.getClient().create(BooksApi.class);

        Call<CreateBookResponse> call;

        if (isEditMode) {
            call = api.updateBook(token, bookId, request);
        } else {
            call = api.createBook(token, request);
        }

        call.enqueue(new Callback<CreateBookResponse>() {
            @Override
            public void onResponse(
                    Call<CreateBookResponse> call,
                    Response<CreateBookResponse> response
            ) {
                binding.btnSubmitReview.setEnabled(true);

                if (response.isSuccessful() && response.body() != null) {
                    if (!isEditMode && response.body().getData() != null) {
                        com.example.group12.util.UploadedBooksTracker.markBookUploaded(
                                UploadBookActivity.this,
                                sessionManager.getUserId(),
                                response.body().getData().getBookID()
                        );
                    }
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(isEditMode ? R.string.upload_updated_success : R.string.upload_added_success),
                            Toast.LENGTH_SHORT
                    ).show();

                    finish();
                    return;
                }

                if (response.code() == 401) {
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.session_expired),
                            Toast.LENGTH_SHORT
                    ).show();
                } else if (response.code() == 403) {
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_no_action_permission),
                            Toast.LENGTH_SHORT
                    ).show();
                } else {
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(isEditMode ? R.string.upload_update_failed : R.string.upload_add_failed),
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }

            @Override
            public void onFailure(
                    Call<CreateBookResponse> call,
                    Throwable t
            ) {
                binding.btnSubmitReview.setEnabled(true);

                Toast.makeText(
                        UploadBookActivity.this,
                        getString(R.string.connect_error_format, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }
}

