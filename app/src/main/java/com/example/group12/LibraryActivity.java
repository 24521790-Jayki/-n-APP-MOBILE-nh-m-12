package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.adapter.BookAdapter;
import com.example.group12.adapter.BookGroup;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityLibraryBinding;
import com.example.group12.databinding.BottomSheetBookOptionsBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.repository.BookRepository;
import com.example.group12.ui.reader.ReaderContentCache;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.BottomNavHelper;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LibraryActivity extends BaseActivity {

    private ActivityLibraryBinding binding;
    private BookAdapter bookAdapter;
    private SharedPreferences libraryPrefs;
    private SessionManager sessionManager;
    private AlertDialog importProgressDialog;
    private final List<Book> lastServerBooks = new ArrayList<>();
    private boolean skipNextResumeFetch = false;

    private final ActivityResultLauncher<Intent> settingsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    applyLibraryPreferences();
                }
            }
    );

    private final ActivityResultLauncher<Intent> sortLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    int sortType = result.getData().getIntExtra(
                            LibrarySortActivity.EXTRA_SORT_TYPE,
                            BookAdapter.SORT_NEWEST
                    );
                    binding.txtCurrentSort.setText(LibrarySortActivity.getSortLabel(this, sortType));
                    bookAdapter.sortBooks(sortType);
                }
            }
    );

    private final ActivityResultLauncher<Intent> localEpubLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                    Uri uri = result.getData().getData();
                    importLocalEpub(uri);
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        libraryPrefs = getSharedPreferences(LibrarySettingsActivity.PREF_NAME, Context.MODE_PRIVATE);
        sessionManager = new SessionManager(this);

        applyStandardInsets(
                binding.getRoot(),
                binding.topHeader,
                binding.recyclerBooks,
                binding.bottomNavContainer,
                true
        );
        applyStatusBarScrim(binding.statusBarScrim);

        setupRecyclerView();
        setupSearch();

        binding.btnChipAll.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_ALL, this);
            bookAdapter.filterBooks("");
            updateBookCount();
            updateChipSelection(0);
        });

        binding.btnChipOffline.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_OFFLINE, this);
            updateBookCount();
            updateChipSelection(1);
        });

        binding.btnChipCommunity.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_COMMUNITY, this);
            updateBookCount();
            updateChipSelection(2);
        });

        binding.btnChipFavorite.setOnClickListener(v -> {
            bookAdapter.setFilterType(BookAdapter.FILTER_FAVORITE, this);
            updateBookCount();
            updateChipSelection(3);
        });

        updateChipSelection(0);

        binding.btnFilter.setOnClickListener(v ->
                settingsLauncher.launch(new Intent(LibraryActivity.this, LibrarySettingsActivity.class)));
        binding.btnSort.setOnClickListener(v ->
                sortLauncher.launch(new Intent(LibraryActivity.this, LibrarySortActivity.class)));

        // Show dialog choice when clicking Upload/Import button
        binding.btnUploadBook.setOnClickListener(v -> showAddBookDialog());

        binding.btnScrollTop.setOnClickListener(v -> binding.recyclerBooks.smoothScrollToPosition(0));

        binding.recyclerBooks.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                if (dy > 8) {
                    binding.btnUploadBook.setVisibility(View.GONE);
                    binding.btnScrollTop.setVisibility(View.GONE);
                } else if (dy < -8) {
                    binding.btnUploadBook.setVisibility(View.VISIBLE);
                    binding.btnScrollTop.setVisibility(View.VISIBLE);
                }
            }
        });

        BottomNavHelper.setup(
                this,
                binding.bottomNav,
                R.id.navLibrary,
                binding.bottomNavContainer,
                binding.contentCoordinator,
                binding.statusBarScrim
        );

        com.example.group12.ui.audio.GlobalAudioMiniBarHelper.attach(this, binding.getRoot());

        skipNextResumeFetch = true;
        fetchBooks();
    }

    private void showAddBookDialog() {
        boolean isAdmin = sessionManager != null && sessionManager.isAdmin();
        List<String> optionsList = new ArrayList<>();
        optionsList.add(getString(R.string.library_add_book_local));
        optionsList.add(getString(R.string.library_add_book_opds));
        if (isAdmin) {
            optionsList.add(getString(R.string.library_add_book_server));
        }
        String[] options = optionsList.toArray(new String[0]);
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.library_add_book_title))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        openLocalEpubPicker();
                    } else if (which == 1) {
                        startActivity(new Intent(LibraryActivity.this, OpdsBrowserActivity.class));
                    } else if (isAdmin) {
                        startActivity(new Intent(LibraryActivity.this, UploadBookActivity.class));
                    }
                })
                .show();
    }

    private void openLocalEpubPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        String[] mimeTypes = {"application/epub+zip", "application/zip", "application/octet-stream"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        localEpubLauncher.launch(intent);
    }

    private void importLocalEpub(Uri uri) {
        showImportProgressDialog();
        BookRepository.getInstance(this).importLocalEpub(uri, result -> {
            runOnUiThread(() -> {
                dismissImportProgressDialog();
                if (isFinishing() || isDestroyed()) return;
                if (result.success) {
                    if (result.isDuplicate) {
                        Toast.makeText(LibraryActivity.this, getString(R.string.library_import_duplicate), Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(LibraryActivity.this, getString(R.string.library_import_success, result.bookEntity.getTitle()), Toast.LENGTH_LONG).show();
                    }
                    synchronized (lastServerBooks) {
                        loadLocalBooksAndRender(new ArrayList<>(lastServerBooks));
                    }
                } else {
                    Toast.makeText(LibraryActivity.this, getString(R.string.library_import_error, result.errorMessage), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void showImportProgressDialog() {
        dismissImportProgressDialog();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(20);
        row.setPadding(pad, pad, pad, pad);

        ProgressBar pb = new ProgressBar(this);
        row.addView(pb);

        TextView msg = new TextView(this);
        msg.setText(getString(R.string.library_importing_book));
        msg.setTextSize(15);
        msg.setTextColor(MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginStart(dp(16));
        row.addView(msg, lp);

        importProgressDialog = new MaterialAlertDialogBuilder(this)
                .setView(row)
                .setCancelable(false)
                .create();
        importProgressDialog.show();
    }

    private void dismissImportProgressDialog() {
        if (importProgressDialog != null && importProgressDialog.isShowing()) {
            try {
                importProgressDialog.dismiss();
            } catch (Exception ignored) {
            }
        }
        importProgressDialog = null;
    }

    @Override
    protected void onDestroy() {
        dismissImportProgressDialog();
        super.onDestroy();
    }

    private void applyLibraryPreferences() {
        applyLayoutManager();
        if (bookAdapter != null) {
            bookAdapter.notifyDataSetChanged();
        }
    }

    private void setupRecyclerView() {
        bookAdapter = new BookAdapter();
        bookAdapter.setFilterType(BookAdapter.FILTER_ALL, this);
        int savedSort = libraryPrefs.getInt(LibrarySortActivity.KEY_SORT_TYPE, BookAdapter.SORT_NEWEST);
        binding.txtCurrentSort.setText(LibrarySortActivity.getSortLabel(this, savedSort));
        bookAdapter.sortBooks(savedSort);
        applyLayoutManager();
        binding.recyclerBooks.setAdapter(bookAdapter);

        bookAdapter.setOnBookClickListener(this::openBookDetail);
        bookAdapter.setOnMoreOptionsClickListener(new BookAdapter.OnMoreOptionsClickListener() {
            @Override
            public void onBookOptionsClick(Book book) {
                showBookOptionsBottomSheet(book, null);
            }

            @Override
            public void onGroupOptionsClick(BookGroup group) {
                if (group != null) {
                    showBookOptionsBottomSheet(group.representative, group);
                }
            }
        });
    }

    private void applyLayoutManager() {
        String displayMode = libraryPrefs.getString(LibrarySettingsActivity.KEY_DISPLAY_MODE, "grid");
        boolean isListMode = "list".equalsIgnoreCase(displayMode);
        RecyclerView.LayoutManager currentLm = binding.recyclerBooks.getLayoutManager();
        if (isListMode) {
            if (!(currentLm instanceof LinearLayoutManager) || currentLm instanceof GridLayoutManager) {
                binding.recyclerBooks.getRecycledViewPool().clear();
                binding.recyclerBooks.setLayoutManager(new LinearLayoutManager(this));
            }
            bookAdapter.setDisplayMode(BookAdapter.VIEW_TYPE_LIST);
        } else {
            if (!(currentLm instanceof GridLayoutManager)) {
                binding.recyclerBooks.getRecycledViewPool().clear();
                binding.recyclerBooks.setLayoutManager(new GridLayoutManager(this, 2));
            }
            bookAdapter.setDisplayMode(BookAdapter.VIEW_TYPE_GRID);
        }
    }

    private void showBookOptionsBottomSheet(Book targetBook, BookGroup seriesGroup) {
        if (targetBook == null && seriesGroup == null) {
            return;
        }
        boolean isSeries = seriesGroup != null && seriesGroup.isSeries;
        Book book = targetBook != null ? targetBook : seriesGroup.representative;
        if (book == null) {
            return;
        }

        BottomSheetDialog sheet = new BottomSheetDialog(this);
        BottomSheetBookOptionsBinding optBinding = BottomSheetBookOptionsBinding.inflate(getLayoutInflater());
        sheet.setContentView(optBinding.getRoot());
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        sheet.getBehavior().setSkipCollapsed(true);

        int bookId = book.getBookID();
        String title = isSeries
                ? (seriesGroup.seriesName != null ? seriesGroup.seriesName : book.getTitle())
                : (book.getTitle() != null ? book.getTitle() : getString(R.string.book_default_title));
        String author = (book.getAuthor() != null && !book.getAuthor().trim().isEmpty())
                ? book.getAuthor().trim()
                : getString(R.string.unknown_author);

        String trimmedTitle = title != null ? title.trim() : "";
        optBinding.tvOptionCoverInitial.setText(
                trimmedTitle.isEmpty()
                        ? "BK"
                        : trimmedTitle.substring(0, Math.min(2, trimmedTitle.length())).toUpperCase(Locale.getDefault())
        );
        optBinding.tvOptionBookTitle.setText(title);
        optBinding.tvOptionBookAuthor.setText(
                isSeries ? (author + " · " + getString(R.string.book_series_volumes_count, seriesGroup.volumes.size())) : author
        );

        SharedPreferences epubPrefs = getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
        SharedPreferences favPrefs = getSharedPreferences("favorite_books_prefs", Context.MODE_PRIVATE);
        boolean isDownloaded = epubPrefs.getBoolean("epub_downloaded_" + bookId, false);
        boolean isFavorite = favPrefs.getBoolean("fav_" + bookId, false);

        optBinding.tvOptionBadgeOffline.setVisibility(!isSeries && isDownloaded ? View.VISIBLE : View.GONE);
        optBinding.tvOptionBadgeFavorite.setVisibility(isFavorite ? View.VISIBLE : View.GONE);

        // 1. Doc ngay
        optBinding.tvOptionReadNow.setText(getString(isSeries ? R.string.library_option_read_first_volume : R.string.library_option_read_now));
        optBinding.optionReadNow.setOnClickListener(v -> {
            sheet.dismiss();
            openReaderDirectly(book);
        });

        // 2. Xem danh sach tap (cho Series)
        if (isSeries) {
            optBinding.optionViewVolumes.setVisibility(View.VISIBLE);
            optBinding.tvOptionViewVolumes.setText(getString(R.string.library_option_view_volumes_count, seriesGroup.volumes.size()));
            optBinding.optionViewVolumes.setOnClickListener(v -> {
                sheet.dismiss();
                showSeriesVolumes(seriesGroup);
            });
        } else {
            optBinding.optionViewVolumes.setVisibility(View.GONE);
        }

        // 3. Tai xuong / Xoa ban tai Offline (chi sach server bookId > 0)
        if (!isSeries && bookId > 0) {
            optBinding.optionDownload.setVisibility(View.VISIBLE);
            if (isDownloaded) {
                optBinding.ivOptionDownload.setImageResource(R.drawable.ic_remove);
                optBinding.tvOptionDownload.setText(getString(R.string.library_option_remove_offline));
                optBinding.optionDownload.setOnClickListener(v -> {
                    sheet.dismiss();
                    removeDownloadedEpub(book);
                });
            } else {
                optBinding.ivOptionDownload.setImageResource(R.drawable.ic_download);
                optBinding.tvOptionDownload.setText(getString(R.string.library_option_download_offline));
                optBinding.optionDownload.setOnClickListener(v -> {
                    sheet.dismiss();
                    downloadBookToOffline(book);
                });
            }
        } else {
            optBinding.optionDownload.setVisibility(View.GONE);
        }

        // 4. Yeu thich
        optBinding.ivOptionFavorite.setImageResource(
                isFavorite ? R.drawable.ic_favorite : R.drawable.ic_favorite_border
        );
        optBinding.tvOptionFavorite.setText(getString(isFavorite ? R.string.library_option_remove_favorite : R.string.library_option_add_favorite));
        optBinding.optionFavorite.setOnClickListener(v -> {
            boolean nextFav = !isFavorite;
            favPrefs.edit().putBoolean("fav_" + bookId, nextFav).apply();
            Toast.makeText(
                    LibraryActivity.this,
                    getString(nextFav ? R.string.library_favorite_added : R.string.library_favorite_removed),
                    Toast.LENGTH_SHORT
            ).show();
            sheet.dismiss();
            bookAdapter.refreshFilter();
            updateBookCount();
        });

        // 5. Nghe sach noi (TTS)
        optBinding.optionListenAudio.setVisibility(!isSeries ? View.VISIBLE : View.GONE);
        optBinding.optionListenAudio.setOnClickListener(v -> {
            sheet.dismiss();
            Intent intent = new Intent(LibraryActivity.this, AudioPlayerActivity.class);
            intent.putExtra("bookId", bookId);
            intent.putExtra("book_title", book.getTitle());
            intent.putExtra("book_author", author);
            startActivity(intent);
        });

        // 6. Xem chi tiet sach
        optBinding.optionBookDetail.setVisibility(!isSeries ? View.VISIBLE : View.GONE);
        optBinding.optionBookDetail.setOnClickListener(v -> {
            sheet.dismiss();
            openBookDetail(book);
        });

        // 6b. Chinh sua / Cap nhat EPUB tren Server (chi Admin voi sach server)
        boolean canAdminEdit = !isSeries && bookId > 0 && sessionManager != null && sessionManager.isAdmin();
        optBinding.optionEditServerBook.setVisibility(canAdminEdit ? View.VISIBLE : View.GONE);
        if (canAdminEdit) {
            optBinding.optionEditServerBook.setOnClickListener(v -> {
                sheet.dismiss();
                Intent editIntent = new Intent(LibraryActivity.this, UploadBookActivity.class);
                editIntent.putExtra("bookId", bookId);
                editIntent.putExtra("bookTitle", book.getTitle());
                editIntent.putExtra("bookAuthor", book.getAuthor());
                String serverDesc = book.getServerDescription() != null
                        ? book.getServerDescription()
                        : book.getDescription();
                editIntent.putExtra("bookDescription", serverDesc);
                editIntent.putExtra("categoryId", book.getCategoryID());
                editIntent.putExtra("bookLanguage", book.getLanguage());
                editIntent.putExtra("epubOriginalName", book.getEpubOriginalName());
                startActivity(editIntent);
            });
        }

        // 7. Dat lai tien do doc
        boolean hasProg = !isSeries && bookAdapter.hasProgress(bookId);
        optBinding.optionResetProgress.setVisibility(hasProg ? View.VISIBLE : View.GONE);
        optBinding.optionResetProgress.setOnClickListener(v -> {
            sheet.dismiss();
            resetReadingProgress(book);
        });

        // 8. Chia se sach
        optBinding.optionShare.setOnClickListener(v -> {
            sheet.dismiss();
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(
                    Intent.EXTRA_TEXT,
                    getString(R.string.library_share_text, title, author)
            );
            startActivity(Intent.createChooser(shareIntent, getString(R.string.library_share_chooser)));
        });

        // 9. Xoa sach cuc bo (chi danh cho sach import tu may bookId < 0)
        optBinding.optionDeleteLocal.setVisibility(!isSeries && bookId < 0 ? View.VISIBLE : View.GONE);
        optBinding.optionDeleteLocal.setOnClickListener(v -> {
            sheet.dismiss();
            confirmDeleteLocalBook(book);
        });

        sheet.show();
    }

    private void openReaderDirectly(Book book) {
        Intent intent = new Intent(LibraryActivity.this, BookLoadingActivity.class);
        intent.putExtra("book_id", book.getBookID());
        if (book.getTitle() != null && !book.getTitle().isEmpty()) {
            intent.putExtra("book_title", book.getTitle());
        }
        if (book.getAuthor() != null && !book.getAuthor().trim().isEmpty()) {
            intent.putExtra("book_author", book.getAuthor().trim());
        }
        if (book.getEpubStoragePath() != null && !book.getEpubStoragePath().isEmpty()) {
            intent.putExtra("book_epub_path", book.getEpubStoragePath());
        }
        if (book.getCoverImagePath() != null && !book.getCoverImagePath().trim().isEmpty()) {
            intent.putExtra("book_cover_path", book.getCoverImagePath().trim());
        }
        startActivity(intent);
    }

    private void downloadBookToOffline(Book book) {
        if (book == null || book.getBookID() <= 0) {
            Toast.makeText(this, getString(R.string.library_book_already_local), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, getString(R.string.library_downloading_book, book.getTitle()), Toast.LENGTH_SHORT).show();
        BookRepository.getInstance(this).downloadEpub(
                book.getBookID(),
                book.getEpubStoragePath(),
                new BookRepository.DownloadCallback() {
                    @Override
                    public void onSuccess(File file) {
                        BookRepository.getInstance(getApplicationContext()).enrichBookFromEpubCache(book);
                        runOnUiThread(() -> {
                            Toast.makeText(LibraryActivity.this, getString(R.string.library_downloaded_book, book.getTitle()), Toast.LENGTH_SHORT).show();
                            bookAdapter.refreshFilter();
                            updateBookCount();
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> Toast.makeText(LibraryActivity.this, message, Toast.LENGTH_LONG).show());
                    }
                }
        );
    }

    private void removeDownloadedEpub(Book book) {
        int bookId = book.getBookID();
        AppExecutors.getInstance().io().execute(() -> {
            BookRepository.getInstance(getApplicationContext()).deleteEpub(bookId);
            if (!com.example.group12.util.BookCoverHelper.isRemoteHttpUrl(book.getCoverImagePath())) {
                book.setCoverImagePath(null);
            }
            runOnUiThread(() -> {
                Toast.makeText(LibraryActivity.this, getString(R.string.library_removed_offline), Toast.LENGTH_SHORT).show();
                bookAdapter.refreshFilter();
                updateBookCount();
            });
        });
    }

    private void resetReadingProgress(Book book) {
        int bookId = book.getBookID();
        AppExecutors.getInstance().io().execute(() -> {
            AppDatabase.getInstance(getApplicationContext()).readingProgressDao().delete(bookId);
            runOnUiThread(() -> {
                Toast.makeText(LibraryActivity.this, getString(R.string.library_progress_reset), Toast.LENGTH_SHORT).show();
                fetchBooks();
            });
        });
    }

    private void confirmDeleteLocalBook(Book book) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.library_delete_local_title))
                .setMessage(getString(R.string.library_delete_local_message, book.getTitle()))
                .setPositiveButton(getString(R.string.btn_delete), (dialog, which) -> deleteLocalBook(book.getBookID()))
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void deleteLocalBook(int bookId) {
        AppExecutors.getInstance().io().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            db.bookDao().deleteBook(bookId);
            db.readingProgressDao().delete(bookId);
            File bookDir = new File(getFilesDir(), "books/" + bookId);
            deleteRecursive(bookDir);
            ReaderContentCache.getInstance(getApplicationContext()).invalidate(bookId);
            getSharedPreferences("epub_prefs", Context.MODE_PRIVATE)
                    .edit().remove("epub_downloaded_" + bookId).apply();
            getSharedPreferences("favorite_books_prefs", Context.MODE_PRIVATE)
                    .edit().remove("fav_" + bookId).apply();
            runOnUiThread(() -> {
                Toast.makeText(LibraryActivity.this, getString(R.string.library_local_deleted), Toast.LENGTH_SHORT).show();
                synchronized (lastServerBooks) {
                    loadLocalBooksAndRender(new ArrayList<>(lastServerBooks));
                }
            });
        });
    }

    private void deleteRecursive(File target) {
        if (target == null || !target.exists()) return;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        target.delete();
    }

    private void setupSearch() {
        binding.etSearchBook.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                bookAdapter.filterBooks(s.toString());
                updateBookCount();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void updateBookCount() {
        int totalBooks = bookAdapter.getItemCount();
        binding.txtBookCount.setText(getString(R.string.library_book_count_format, totalBooks));
    }

    private void updateChipSelection(int selectedIndex) {
        MaterialButton[] chips = {binding.btnChipAll, binding.btnChipOffline, binding.btnChipCommunity, binding.btnChipFavorite};
        int activeColor = MaterialColors.getColor(
                binding.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        int activeTextColor = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorOnPrimary);
        int inactiveBgColor = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int inactiveTextColor = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorOnSurfaceVariant);

        for (int i = 0; i < chips.length; i++) {
            if (i == selectedIndex) {
                chips[i].setBackgroundTintList(ColorStateList.valueOf(activeColor));
                chips[i].setTextColor(activeTextColor);
            } else {
                chips[i].setBackgroundTintList(ColorStateList.valueOf(inactiveBgColor));
                chips[i].setTextColor(inactiveTextColor);
            }
        }
    }

    private List<BookGroup> buildGroups(List<Book> books) {
        List<BookGroup> result = new ArrayList<>();
        if (books == null) return result;
        Map<String, List<Book>> bySeries = new LinkedHashMap<>();
        for (Book b : books) {
            String s = b.getSeriesName();
            if (s != null && !s.trim().isEmpty()) {
                bySeries.computeIfAbsent(s.trim(), k -> new ArrayList<>()).add(b);
            }
        }
        for (Map.Entry<String, List<Book>> e : bySeries.entrySet()) {
            List<Book> vols = e.getValue();
            vols.sort((x, y) -> {
                Integer xi = x.getSeriesIndex();
                Integer yi = y.getSeriesIndex();
                int a = xi != null ? xi : Integer.MAX_VALUE;
                int b = yi != null ? yi : Integer.MAX_VALUE;
                return Integer.compare(a, b);
            });
            result.add(new BookGroup(e.getKey(), vols.get(0), vols));
        }
        for (Book b : books) {
            String s = b.getSeriesName();
            if (s == null || s.trim().isEmpty()) {
                result.add(new BookGroup(b));
            }
        }
        return result;
    }

    private void showSeriesVolumes(BookGroup group) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        container.setPadding(pad, pad, pad, pad);
        for (Book vol : group.volumes) {
            TextView tv = new TextView(this);
            String idx = vol.getSeriesIndex() != null
                    ? getString(R.string.book_series_volume_prefix, vol.getSeriesIndex())
                    : "";
            tv.setText(idx + vol.getTitle());
            tv.setTextSize(15);
            tv.setTextColor(MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
            tv.setPadding(0, dp(6), 0, dp(6));
            tv.setOnClickListener(v -> {
                sheet.dismiss();
                openBookDetail(vol);
            });
            container.addView(tv);
        }
        sheet.setContentView(container);
        sheet.show();
    }

    private void openBookDetail(Book book) {
        Intent intent = new Intent(LibraryActivity.this, BookDetailActivity.class);
        intent.putExtra("book_id", book.getBookID());
        intent.putExtra("book_title", book.getTitle());
        intent.putExtra("book_author", book.getAuthor());
        intent.putExtra("book_category", book.getCategoryName());
        intent.putExtra("book_description", book.getDescription());
        if (book.getEpubStoragePath() != null && !book.getEpubStoragePath().isEmpty()) {
            intent.putExtra("book_epub_path", book.getEpubStoragePath());
        }
        if (book.getEpubSizeBytes() != null && book.getEpubSizeBytes() > 0L) {
            intent.putExtra("book_epub_size", book.getEpubSizeBytes());
        }
        if (book.getCoverImagePath() != null && !book.getCoverImagePath().trim().isEmpty()) {
            intent.putExtra("book_cover_path", book.getCoverImagePath());
        }
        startActivity(intent);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void fetchBooks() {
        String token = sessionManager != null ? sessionManager.getToken() : new SessionManager(this).getToken();

        BooksApi booksApi = ApiClient.getClient().create(BooksApi.class);
        Call<BooksResponse> apiCall = (token != null && !token.isEmpty()) ? booksApi.getBooks("Bearer " + token) : null;

        if (apiCall != null) {
            apiCall.enqueue(new Callback<BooksResponse>() {
                @Override
                public void onResponse(Call<BooksResponse> call, Response<BooksResponse> response) {
                    List<Book> combinedBooks = new ArrayList<>();
                    if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                        combinedBooks.addAll(response.body().getData());
                    }
                    synchronized (lastServerBooks) {
                        lastServerBooks.clear();
                        lastServerBooks.addAll(combinedBooks);
                    }
                    loadLocalBooksAndRender(combinedBooks);
                }

                @Override
                public void onFailure(Call<BooksResponse> call, Throwable t) {
                    synchronized (lastServerBooks) {
                        loadLocalBooksAndRender(new ArrayList<>(lastServerBooks));
                    }
                }
            });
        } else {
            loadLocalBooksAndRender(new ArrayList<>());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (libraryPrefs != null && bookAdapter != null) {
            int savedSort = libraryPrefs.getInt(LibrarySortActivity.KEY_SORT_TYPE, BookAdapter.SORT_NEWEST);
            binding.txtCurrentSort.setText(LibrarySortActivity.getSortLabel(this, savedSort));
            bookAdapter.sortBooks(savedSort);
        }
        if (skipNextResumeFetch) {
            skipNextResumeFetch = false;
        } else {
            fetchBooks();
        }
    }

    private void loadLocalBooksAndRender(List<Book> serverBooks) {
        AppExecutors.getInstance().io().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            BookRepository repo = BookRepository.getInstance(getApplicationContext());
            List<BookEntity> localEntities = db.bookDao().getAllBooksSync();
            List<com.example.group12.db.entity.ReadingProgress> progressList = db.readingProgressDao().getAllProgressSync();
            List<com.example.group12.db.entity.ReadingSession> sessionList =
                    db.readingSessionDao().getSessionsInRange(0L, Long.MAX_VALUE);

            Map<Integer, com.example.group12.db.entity.ReadingProgress> progressMap = new java.util.HashMap<>();
            Map<Integer, Long> lastReadMap = new java.util.HashMap<>();
            if (progressList != null) {
                for (com.example.group12.db.entity.ReadingProgress p : progressList) {
                    progressMap.put(p.getBookId(), p);
                    if (p.getUpdatedAt() > 0L) {
                        lastReadMap.merge(p.getBookId(), p.getUpdatedAt(), Math::max);
                    }
                }
            }
            if (sessionList != null) {
                for (com.example.group12.db.entity.ReadingSession s : sessionList) {
                    long ts = s.getCreatedAt() > 0L ? s.getCreatedAt() : s.getDate();
                    if (ts > 0L) {
                        lastReadMap.merge(s.getBookId(), ts, Math::max);
                    }
                }
            }

            Map<Integer, BookEntity> localMap = new java.util.HashMap<>();
            if (localEntities != null) {
                for (BookEntity entity : localEntities) {
                    localMap.put(entity.getBookId(), entity);
                }
            }

            for (Book b : serverBooks) {
                BookEntity matched = localMap.get(b.getBookID());
                if ((b.getCreatedAt() == null || b.getCreatedAt().trim().isEmpty()) && matched != null) {
                    if (matched.getCreatedAt() != null && !matched.getCreatedAt().trim().isEmpty()) {
                        b.setCreatedAt(matched.getCreatedAt().trim());
                    } else if (matched.getLastUpdated() > 0L) {
                        b.setCreatedAt(String.valueOf(matched.getLastUpdated()));
                    }
                }
                repo.enrichBookFromEpubCache(b);
                if (com.example.group12.util.BookCoverHelper.resolveGlideModel(b.getCoverImagePath()) == null) {
                    String resolvedCover = null;
                    if (matched != null && matched.getCoverImagePath() != null
                            && !matched.getCoverImagePath().trim().isEmpty()) {
                        resolvedCover = matched.getCoverImagePath().trim();
                    }
                    if (resolvedCover == null) {
                        resolvedCover = repo.getCachedCoverPath(b.getBookID());
                    }
                    if (resolvedCover != null && !resolvedCover.isEmpty()) {
                        b.setCoverImagePath(resolvedCover);
                    }
                }
            }

            List<Book> allBooks = new ArrayList<>(serverBooks);

            if (localEntities != null) {
                for (BookEntity entity : localEntities) {
                    // Avoid duplicating server books
                    boolean exists = false;
                    for (Book b : serverBooks) {
                        if (b.getBookID() == entity.getBookId()) {
                            exists = true;
                            break;
                        }
                    }

                    if (!exists) {
                        BookRepository.CachedEpubMetadata meta = repo.ensureMetadataExtractedFromEpub(entity.getBookId());
                        Book localBook = new Book();
                        localBook.setBookID(entity.getBookId());
                        localBook.setTitle((meta != null && com.example.group12.parser.EpubContentParser.isUsableTitle(meta.title))
                                ? meta.title : entity.getTitle());
                        localBook.setAuthor((meta != null && com.example.group12.parser.EpubContentParser.isUsableAuthor(meta.author))
                                ? meta.author : entity.getAuthor());
                        localBook.setDescription((meta != null && com.example.group12.parser.EpubContentParser.isUsableDescription(meta.description))
                                ? meta.description : entity.getDescription());
                        localBook.setCategoryName((meta != null && !meta.joinedGenres.isEmpty())
                                ? meta.joinedGenres
                                : (entity.getCategoryName() != null ? entity.getCategoryName() : getString(R.string.book_local_category)));
                        localBook.setEpubStoragePath(entity.getEpubStoragePath());
                        localBook.setCoverImagePath((entity.getCoverImagePath() != null && !entity.getCoverImagePath().trim().isEmpty())
                                ? entity.getCoverImagePath()
                                : (meta != null ? meta.coverPath : null));
                        localBook.setCreatedAt(
                                (entity.getCreatedAt() != null && !entity.getCreatedAt().trim().isEmpty())
                                        ? entity.getCreatedAt().trim()
                                        : (entity.getLastUpdated() > 0L ? String.valueOf(entity.getLastUpdated()) : null));
                        localBook.setUpdatedAt(entity.getUpdatedAt());
                        localBook.setSeriesName(entity.getSeriesName());
                        localBook.setSeriesIndex(entity.getSeriesIndex());
                        allBooks.add(localBook);
                    }
                }
            }

            runOnUiThread(() -> {
                bookAdapter.setOnGroupClickListener(grp -> showSeriesVolumes(grp));
                bookAdapter.setProgressMap(progressMap);
                bookAdapter.setLastReadMap(lastReadMap);
                bookAdapter.setGroups(buildGroups(allBooks));
                updateBookCount();
            });
        });
    }
}
