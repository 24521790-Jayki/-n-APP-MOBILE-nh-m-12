package com.example.group12;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;

import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.CategoriesApi;
import com.example.group12.api.CategoriesResponse;
import com.example.group12.api.Category;
import com.example.group12.api.CreateBookRequest;
import com.example.group12.api.CreateBookResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityUploadBookBinding;
import com.example.group12.parser.EpubContentParser;
import com.example.group12.parser.EpubMetadata;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.EpubUploadValidator;
import com.example.group12.util.UploadedBooksTracker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class UploadBookActivity extends BaseActivity {

    private static final String STATE_CATEGORY_ID = "state_selected_category_id";
    private static final String STATE_EPUB_PATH = "state_selected_epub_path";
    private static final String STATE_EPUB_NAME = "state_selected_epub_name";
    private static final String STATE_EPUB_SIZE = "state_selected_epub_size";
    private static final String STATE_EXISTING_EPUB_NAME = "state_existing_epub_name";
    private static final String STATE_BOOK_ID = "state_book_id";
    private static final String STATE_IS_EDIT_MODE = "state_is_edit_mode";
    private static final String STATE_EPUB_RETRY = "state_epub_retry";

    private ActivityUploadBookBinding binding;
    private SessionManager sessionManager;

    private final List<Category> categoryList = new ArrayList<>();

    private boolean isEditMode = false;
    private int bookId = -1;
    private int selectedCategoryId = -1;
    private File selectedEpubFile = null;
    private String selectedEpubFileName = null;
    private long selectedEpubSizeBytes = 0L;
    private String existingEpubName = null;
    private boolean pendingEpubRetry = false;
    private boolean isBusy = false;

    private ActivityResultLauncher<Intent> epubPickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityUploadBookBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyStandardInsets(
                binding.getRoot(),
                binding.topHeader,
                binding.nestedScrollView,
                null,
                true
        );

        sessionManager = new SessionManager(this);

        // Chi Admin (role = "admin") moi duoc dang tai va quan ly sach EPUB tren he thong
        if (!sessionManager.isAdmin()) {
            Toast.makeText(
                    this,
                    getString(R.string.upload_admin_only),
                    Toast.LENGTH_LONG
            ).show();
            finish();
            return;
        }

        epubPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK
                            && result.getData() != null
                            && result.getData().getData() != null) {
                        handleSelectedEpubUri(result.getData().getData());
                    }
                }
        );

        binding.btnBack.setOnClickListener(v -> finish());

        bookId = getIntent().getIntExtra("bookId", -1);
        isEditMode = bookId > 0;
        existingEpubName = getIntent().getStringExtra("epubOriginalName");

        if (savedInstanceState != null) {
            bookId = savedInstanceState.getInt(STATE_BOOK_ID, bookId);
            isEditMode = savedInstanceState.getBoolean(STATE_IS_EDIT_MODE, bookId > 0);
            selectedCategoryId = savedInstanceState.getInt(STATE_CATEGORY_ID, -1);
            existingEpubName = savedInstanceState.getString(STATE_EXISTING_EPUB_NAME, existingEpubName);
            pendingEpubRetry = savedInstanceState.getBoolean(STATE_EPUB_RETRY, false);

            String epubPath = savedInstanceState.getString(STATE_EPUB_PATH);
            if (epubPath != null) {
                File restored = new File(epubPath);
                if (restored.exists() && restored.length() > 0) {
                    selectedEpubFile = restored;
                    selectedEpubFileName = savedInstanceState.getString(STATE_EPUB_NAME, restored.getName());
                    selectedEpubSizeBytes = savedInstanceState.getLong(STATE_EPUB_SIZE, restored.length());
                }
            }
        } else if (isEditMode) {
            String title = getIntent().getStringExtra("bookTitle");
            String author = getIntent().getStringExtra("bookAuthor");
            String description = getIntent().getStringExtra("bookDescription");
            String language = getIntent().getStringExtra("bookLanguage");
            selectedCategoryId = getIntent().getIntExtra("categoryId", -1);

            if (title != null) binding.etBookTitle.setText(title);
            if (author != null) binding.etAuthor.setText(author);
            if (description != null) binding.etDescription.setText(description);
            if (language != null) binding.etLanguage.setText(language);
        }

        binding.actvCategory.setOnClickListener(v -> {
            if (!categoryList.isEmpty()) {
                binding.actvCategory.showDropDown();
            }
        });
        binding.actvCategory.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !categoryList.isEmpty()) {
                binding.actvCategory.showDropDown();
            }
        });

        binding.btnSubmitReview.setOnClickListener(v -> saveBook());
        binding.btnDeleteBook.setOnClickListener(v -> confirmDeleteBook());
        binding.btnChooseFile.setOnClickListener(v -> selectEpubFile());
        binding.btnViewUploadedBooks.setOnClickListener(v ->
                startActivity(new Intent(UploadBookActivity.this, MyUploadedBooksActivity.class)));

        refreshModeAndFileUi();
        loadCategories();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sessionManager.isAdmin()) {
            Toast.makeText(this, getString(R.string.upload_admin_only), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_BOOK_ID, bookId);
        outState.putBoolean(STATE_IS_EDIT_MODE, isEditMode);
        outState.putInt(STATE_CATEGORY_ID, selectedCategoryId);
        outState.putBoolean(STATE_EPUB_RETRY, pendingEpubRetry);
        if (existingEpubName != null) {
            outState.putString(STATE_EXISTING_EPUB_NAME, existingEpubName);
        }
        if (selectedEpubFile != null) {
            outState.putString(STATE_EPUB_PATH, selectedEpubFile.getAbsolutePath());
            outState.putString(STATE_EPUB_NAME, selectedEpubFileName);
            outState.putLong(STATE_EPUB_SIZE, selectedEpubSizeBytes);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing() && !isChangingConfigurations()) {
            deleteFileQuietly(selectedEpubFile);
        }
    }

    private void refreshModeAndFileUi() {
        if (isEditMode) {
            binding.tvHeaderTitle.setText(getString(R.string.upload_title_edit));
            binding.btnSubmitReview.setText(getString(
                    pendingEpubRetry ? R.string.upload_btn_retry_epub : R.string.upload_btn_update));
            binding.btnDeleteBook.setVisibility(View.VISIBLE);
        } else {
            binding.tvHeaderTitle.setText(getString(R.string.upload_title));
            binding.btnSubmitReview.setText(getString(R.string.upload_btn_add));
            binding.btnDeleteBook.setVisibility(View.GONE);
        }

        if (selectedEpubFile != null && selectedEpubFile.exists()) {
            String displayName = selectedEpubFileName != null ? selectedEpubFileName : selectedEpubFile.getName();
            String sizeLabel = EpubUploadValidator.formatSizeKb(selectedEpubSizeBytes);
            binding.tvSelectedEpubInfo.setText(getString(R.string.upload_selected_file_format, displayName, sizeLabel));
            binding.tvSelectedEpubInfo.setVisibility(View.VISIBLE);
            binding.btnChooseFile.setText(getString(R.string.upload_change_file));
        } else {
            binding.btnChooseFile.setText(getString(R.string.upload_choose_file));
            if (isEditMode) {
                if (existingEpubName != null && !existingEpubName.trim().isEmpty()) {
                    binding.tvSelectedEpubInfo.setText(
                            getString(R.string.upload_existing_epub_format, existingEpubName.trim()));
                } else {
                    binding.tvSelectedEpubInfo.setText(getString(R.string.upload_no_epub_on_server));
                }
                binding.tvSelectedEpubInfo.setVisibility(View.VISIBLE);
            } else {
                binding.tvSelectedEpubInfo.setVisibility(View.GONE);
            }
        }
    }

    private void setBusy(boolean busy, String statusText) {
        isBusy = busy;
        binding.btnSubmitReview.setEnabled(!busy);
        binding.btnChooseFile.setEnabled(!busy);
        binding.btnDeleteBook.setEnabled(!busy);
        binding.btnViewUploadedBooks.setEnabled(!busy);

        if (busy && statusText != null && !statusText.isEmpty()) {
            binding.tvUploadStatus.setText(statusText);
            binding.layoutUploadProgress.setVisibility(View.VISIBLE);
        } else {
            binding.layoutUploadProgress.setVisibility(View.GONE);
        }
    }

    // Mo trinh chon file EPUB tu may
    private void selectEpubFile() {
        if (isBusy) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/epub+zip",
                "application/zip",
                "application/octet-stream"
        });
        epubPickerLauncher.launch(Intent.createChooser(intent, getString(R.string.upload_choose_epub_chooser)));
    }

    private void handleSelectedEpubUri(Uri uri) {
        String rawName = getFileName(uri);
        if (!EpubUploadValidator.isValidEpubFilename(rawName)) {
            Toast.makeText(this, getString(R.string.upload_err_invalid_epub_ext), Toast.LENGTH_LONG).show();
            return;
        }

        setBusy(true, getString(R.string.upload_status_parsing_epub));
        final String safeName = EpubUploadValidator.sanitizeFilename(rawName);

        AppExecutors.getInstance().io().execute(() -> {
            File tempFile = null;
            String errorMsg = null;
            EpubMetadata extractedMeta = null;
            long copiedBytes = 0L;

            try {
                File uploadDir = new File(getCacheDir(), "upload_epubs");
                if (!uploadDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    uploadDir.mkdirs();
                }
                tempFile = new File(uploadDir, System.currentTimeMillis() + "_" + safeName);

                try (InputStream is = getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(tempFile)) {
                    if (is == null) {
                        errorMsg = getString(R.string.upload_err_empty_file);
                    } else {
                        byte[] buffer = new byte[16384];
                        int read;
                        while ((read = is.read(buffer)) != -1) {
                            copiedBytes += read;
                            if (copiedBytes > EpubUploadValidator.MAX_EPUB_SIZE_BYTES) {
                                errorMsg = getString(R.string.upload_err_file_too_large);
                                break;
                            }
                            fos.write(buffer, 0, read);
                        }
                        fos.flush();
                    }
                }

                if (errorMsg == null) {
                    if (!EpubUploadValidator.isValidEpubSize(copiedBytes)) {
                        errorMsg = copiedBytes <= 0L
                                ? getString(R.string.upload_err_empty_file)
                                : getString(R.string.upload_err_file_too_large);
                    } else if (!BookRepository.isValidZipEpubFile(tempFile)) {
                        errorMsg = getString(R.string.upload_err_invalid_epub_zip);
                    } else {
                        extractedMeta = EpubContentParser.extractMetadataOnly(tempFile, null);
                    }
                }
            } catch (Exception e) {
                errorMsg = getString(R.string.connect_error_format, e.getMessage());
            }

            final String finalError = errorMsg;
            final File finalTemp = tempFile;
            final long finalSize = copiedBytes;
            final EpubMetadata finalMeta = extractedMeta;

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    deleteFileQuietly(finalTemp);
                    return;
                }
                setBusy(false, null);

                if (finalError != null) {
                    deleteFileQuietly(finalTemp);
                    Toast.makeText(this, finalError, Toast.LENGTH_LONG).show();
                    return;
                }

                if (selectedEpubFile != null && !selectedEpubFile.equals(finalTemp)) {
                    deleteFileQuietly(selectedEpubFile);
                }

                selectedEpubFile = finalTemp;
                selectedEpubFileName = rawName.trim();
                selectedEpubSizeBytes = finalSize;

                prefillFormFromMetadata(finalMeta, selectedEpubFileName);
                refreshModeAndFileUi();
            });
        });
    }

    private void prefillFormFromMetadata(EpubMetadata meta, String fileName) {
        if (binding.etBookTitle.getText() != null
                && binding.etBookTitle.getText().toString().trim().isEmpty()) {
            String title = (meta != null && EpubContentParser.isUsableTitle(meta.getTitle()))
                    ? meta.getTitle().trim()
                    : EpubUploadValidator.stripEpubExtension(fileName);
            if (!title.isEmpty()) {
                binding.etBookTitle.setText(title);
            }
        }

        if (meta != null) {
            if (binding.etAuthor.getText() != null
                    && binding.etAuthor.getText().toString().trim().isEmpty()
                    && EpubContentParser.isUsableAuthor(meta.getAuthor())) {
                binding.etAuthor.setText(meta.getAuthor().trim());
            }

            if (binding.etDescription.getText() != null
                    && binding.etDescription.getText().toString().trim().isEmpty()
                    && EpubContentParser.isUsableDescription(meta.getDescription())) {
                binding.etDescription.setText(meta.getDescription().trim());
            }

            if (binding.etLanguage.getText() != null
                    && binding.etLanguage.getText().toString().trim().isEmpty()
                    && meta.getLanguage() != null) {
                String lang = meta.getLanguage().trim();
                if (!lang.isEmpty() && lang.length() <= 10) {
                    binding.etLanguage.setText(lang);
                }
            }
        }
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
        CategoriesApi api = ApiClient.getClient().create(CategoriesApi.class);

        api.getCategories(token).enqueue(new Callback<CategoriesResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<CategoriesResponse> call,
                    @NonNull Response<CategoriesResponse> response
            ) {
                if (isFinishing() || isDestroyed()) return;

                if (response.isSuccessful()
                        && response.body() != null
                        && response.body().isSuccess()
                        && response.body().getData() != null) {

                    categoryList.clear();
                    categoryList.addAll(response.body().getData());

                    ArrayAdapter<Category> adapter = new ArrayAdapter<>(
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

                if (selectedCategoryId > 0) {
                    for (Category category : categoryList) {
                        if (category.getCategoryID() == selectedCategoryId) {
                            binding.actvCategory.setText(category.toString(), false);
                            break;
                        }
                    }
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<CategoriesResponse> call,
                    @NonNull Throwable t
            ) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(
                        UploadBookActivity.this,
                        getString(R.string.connect_error_format, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    private Integer getSelectedCategoryId() {
        String categoryName = binding.actvCategory.getText().toString().trim();
        if (categoryName.isEmpty()) {
            return null;
        }
        for (Category category : categoryList) {
            if (category.getCategoryName() != null
                    && category.getCategoryName().trim().equalsIgnoreCase(categoryName)) {
                return category.getCategoryID();
            }
        }
        return -1;
    }

    private void confirmDeleteBook() {
        if (isBusy) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.upload_delete_confirm_title))
                .setMessage(getString(R.string.upload_delete_confirm_msg))
                .setNegativeButton(getString(R.string.btn_cancel), (dialog, which) -> dialog.dismiss())
                .setPositiveButton(getString(R.string.btn_delete), (dialog, which) -> deleteBook())
                .show();
    }

    private void deleteBook() {
        if (bookId <= 0) {
            Toast.makeText(this, getString(R.string.upload_invalid_book_id), Toast.LENGTH_SHORT).show();
            return;
        }

        String token = "Bearer " + sessionManager.getToken();
        setBusy(true, null);

        BooksApi api = ApiClient.getClient().create(BooksApi.class);
        api.deleteBook(token, bookId).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false, null);

                if (response.isSuccessful()) {
                    UploadedBooksTracker.unmarkBookUploaded(
                            UploadBookActivity.this,
                            sessionManager.getUserId(),
                            bookId
                    );
                    BookRepository.getInstance(getApplicationContext()).deleteEpub(bookId);
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_deleted_success),
                            Toast.LENGTH_SHORT
                    ).show();
                    setResult(RESULT_OK);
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
                    String serverMsg = readErrorMessage(response.errorBody());
                    message = serverMsg != null ? serverMsg : getString(R.string.upload_delete_failed);
                }

                Toast.makeText(UploadBookActivity.this, message, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false, null);
                Toast.makeText(
                        UploadBookActivity.this,
                        getString(R.string.connect_error_format, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    // Gui thong tin sach va file EPUB len Backend
    private void saveBook() {
        if (isBusy) return;
        if (!sessionManager.isAdmin()) {
            Toast.makeText(this, getString(R.string.upload_admin_only), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        String title = binding.etBookTitle.getText() != null
                ? binding.etBookTitle.getText().toString().trim() : "";
        String author = binding.etAuthor.getText() != null
                ? binding.etAuthor.getText().toString().trim() : "";
        String language = binding.etLanguage.getText() != null
                ? binding.etLanguage.getText().toString().trim() : "";
        String description = binding.etDescription.getText() != null
                ? binding.etDescription.getText().toString().trim() : "";

        binding.etBookTitle.setError(null);
        binding.etAuthor.setError(null);
        binding.etLanguage.setError(null);

        if (title.isEmpty()) {
            binding.etBookTitle.setError(getString(R.string.upload_err_title_required));
            binding.etBookTitle.requestFocus();
            return;
        }

        if (title.length() > 250) {
            binding.etBookTitle.setError(getString(R.string.upload_err_title_max));
            binding.etBookTitle.requestFocus();
            return;
        }

        if (author.length() > 200) {
            binding.etAuthor.setError(getString(R.string.upload_err_author_max));
            binding.etAuthor.requestFocus();
            return;
        }

        if (language.length() > 10) {
            binding.etLanguage.setError(getString(R.string.upload_err_language_max));
            binding.etLanguage.requestFocus();
            return;
        }

        Integer categoryId = getSelectedCategoryId();
        if (categoryId == null || categoryId <= 0) {
            Toast.makeText(this, getString(R.string.upload_err_category_required), Toast.LENGTH_SHORT).show();
            return;
        }
        selectedCategoryId = categoryId;

        boolean hasSelectedEpub = selectedEpubFile != null
                && selectedEpubFile.exists()
                && EpubUploadValidator.isValidEpubSize(selectedEpubFile.length());

        if (!isEditMode && !hasSelectedEpub) {
            Toast.makeText(this, getString(R.string.upload_err_epub_required), Toast.LENGTH_LONG).show();
            return;
        }

        CreateBookRequest request = new CreateBookRequest(
                title,
                author.isEmpty() ? null : author,
                description.isEmpty() ? null : description,
                categoryId,
                language.isEmpty() ? null : language
        );

        String token = "Bearer " + sessionManager.getToken();
        BooksApi api = ApiClient.getClient().create(BooksApi.class);

        setBusy(true, getString(isEditMode ? R.string.upload_status_updating : R.string.upload_status_creating));

        Call<CreateBookResponse> call = isEditMode
                ? api.updateBook(token, bookId, request)
                : api.createBook(token, request);

        final boolean startedInEditMode = isEditMode;

        call.enqueue(new Callback<CreateBookResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<CreateBookResponse> call,
                    @NonNull Response<CreateBookResponse> response
            ) {
                if (isFinishing() || isDestroyed()) return;

                if (response.isSuccessful() && response.body() != null) {
                    Book returnedBook = response.body().getData();
                    int targetBookId = startedInEditMode
                            ? bookId
                            : (returnedBook != null ? returnedBook.getBookID() : -1);

                    if (targetBookId > 0) {
                        UploadedBooksTracker.markBookUploaded(
                                UploadBookActivity.this,
                                sessionManager.getUserId(),
                                targetBookId
                        );
                        bookId = targetBookId;
                        isEditMode = true;
                    }

                    if (hasSelectedEpub && targetBookId > 0) {
                        uploadEpubForBook(token, targetBookId, startedInEditMode);
                    } else {
                        setBusy(false, null);
                        Toast.makeText(
                                UploadBookActivity.this,
                                getString(startedInEditMode ? R.string.upload_updated_success : R.string.upload_added_success),
                                Toast.LENGTH_SHORT
                        ).show();
                        setResult(RESULT_OK);
                        finish();
                    }
                    return;
                }

                setBusy(false, null);
                handleApiError(
                        response.code(),
                        response.errorBody(),
                        getString(startedInEditMode ? R.string.upload_update_failed : R.string.upload_add_failed)
                );
            }

            @Override
            public void onFailure(@NonNull Call<CreateBookResponse> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false, null);
                Toast.makeText(
                        UploadBookActivity.this,
                        getString(R.string.connect_error_format, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    private void uploadEpubForBook(String token, int targetBookId, boolean wasAlreadyEditMode) {
        if (selectedEpubFile == null || !selectedEpubFile.exists()) {
            setBusy(false, null);
            Toast.makeText(this, getString(R.string.upload_err_epub_required), Toast.LENGTH_LONG).show();
            return;
        }

        setBusy(true, getString(R.string.upload_status_uploading_epub));

        String uploadName = EpubUploadValidator.sanitizeFilename(
                selectedEpubFileName != null ? selectedEpubFileName : selectedEpubFile.getName());
        RequestBody fileBody = RequestBody.create(MediaType.parse("application/epub+zip"), selectedEpubFile);
        MultipartBody.Part part = MultipartBody.Part.createFormData("epub", uploadName, fileBody);

        BooksApi api = ApiClient.getClient().create(BooksApi.class);
        api.uploadBookEpub(token, targetBookId, part).enqueue(new Callback<CreateBookResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<CreateBookResponse> call,
                    @NonNull Response<CreateBookResponse> response
            ) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false, null);

                if (response.isSuccessful()) {
                    pendingEpubRetry = false;
                    BookRepository.getInstance(getApplicationContext()).deleteEpub(targetBookId);
                    deleteFileQuietly(selectedEpubFile);
                    selectedEpubFile = null;

                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(wasAlreadyEditMode
                                    ? R.string.upload_updated_with_epub_success
                                    : R.string.upload_added_success),
                            Toast.LENGTH_SHORT
                    ).show();
                    setResult(RESULT_OK);
                    finish();
                    return;
                }

                String reason;
                if (response.code() == 413) {
                    reason = getString(R.string.upload_err_file_too_large);
                } else if (response.code() == 401) {
                    reason = getString(R.string.session_expired);
                } else if (response.code() == 403) {
                    reason = getString(R.string.upload_no_action_permission);
                } else {
                    String serverMsg = readErrorMessage(response.errorBody());
                    reason = serverMsg != null ? serverMsg : ("HTTP " + response.code());
                }

                if (!wasAlreadyEditMode) {
                    pendingEpubRetry = true;
                    refreshModeAndFileUi();
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_epub_retry_hint, targetBookId, reason),
                            Toast.LENGTH_LONG
                    ).show();
                } else {
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_epub_failed_format, reason),
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<CreateBookResponse> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false, null);
                String reason = t.getMessage() != null ? t.getMessage() : "";
                if (!wasAlreadyEditMode) {
                    pendingEpubRetry = true;
                    refreshModeAndFileUi();
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_epub_retry_hint, targetBookId, reason),
                            Toast.LENGTH_LONG
                    ).show();
                } else {
                    Toast.makeText(
                            UploadBookActivity.this,
                            getString(R.string.upload_epub_failed_format, reason),
                            Toast.LENGTH_LONG
                    ).show();
                }
            }
        });
    }

    private void handleApiError(int code, ResponseBody errorBody, String fallbackMsg) {
        if (code == 401) {
            Toast.makeText(this, getString(R.string.session_expired), Toast.LENGTH_SHORT).show();
        } else if (code == 403) {
            Toast.makeText(this, getString(R.string.upload_no_action_permission), Toast.LENGTH_SHORT).show();
        } else {
            String serverMsg = readErrorMessage(errorBody);
            Toast.makeText(this, serverMsg != null ? serverMsg : fallbackMsg, Toast.LENGTH_LONG).show();
        }
    }

    private String readErrorMessage(ResponseBody errorBody) {
        if (errorBody == null) return null;
        try (ResponseBody body = errorBody) {
            return EpubUploadValidator.extractServerErrorMessage(body.string());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void deleteFileQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
