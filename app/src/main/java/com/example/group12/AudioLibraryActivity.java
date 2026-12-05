package com.example.group12;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.AudioLibraryAdapter;
import com.example.group12.api.ApiClient;
import com.example.group12.api.Book;
import com.example.group12.api.BooksApi;
import com.example.group12.api.BooksResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityAudioLibraryBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.LocalAudiobookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.service.AudiobookPlaybackService;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.AudioImportValidator;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.LanguageManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AudioLibraryActivity extends BaseActivity {

    private ActivityAudioLibraryBinding binding;
    private AudioLibraryAdapter adapter;

    private final ActivityResultLauncher<String[]> audioFilePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    importAudioFile(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAudioLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.rvAudioBooks,
                binding.layoutEmptyAudio,
                null,
                true
        );

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnImportAudio.setOnClickListener(v -> openAudioFilePicker());
        binding.btnSortAudio.setOnClickListener(v -> showSortDialog());

        adapter = new AudioLibraryAdapter();
        binding.rvAudioBooks.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAudioBooks.setAdapter(adapter);

        adapter.setOnItemActionListener(new AudioLibraryAdapter.OnItemActionListener() {
            @Override
            public void onOpenPlayer(AudioLibraryAdapter.AudioLibraryItem item, boolean autoPlay) {
                openPlayerForItem(item, autoPlay);
            }

            @Override
            public void onMoreClick(AudioLibraryAdapter.AudioLibraryItem item, View anchor) {
                showAudioItemMenu(item, anchor);
            }
        });

        setupSearchAndChips();
        updateChipSelection(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAudioLibraryData();
    }

    private void setupSearchAndChips() {
        binding.etSearchAudio.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.setSearchQuery(s != null ? s.toString() : "");
                updateEmptyAndCountState();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.chipAll.setOnClickListener(v -> {
            adapter.setFilter(AudioLibraryAdapter.FILTER_ALL);
            updateChipSelection(0);
            updateEmptyAndCountState();
        });
        binding.chipTts.setOnClickListener(v -> {
            adapter.setFilter(AudioLibraryAdapter.FILTER_TTS);
            updateChipSelection(1);
            updateEmptyAndCountState();
        });
        binding.chipAudioFiles.setOnClickListener(v -> {
            adapter.setFilter(AudioLibraryAdapter.FILTER_AUDIO_FILE);
            updateChipSelection(2);
            updateEmptyAndCountState();
        });
        binding.chipInProgress.setOnClickListener(v -> {
            adapter.setFilter(AudioLibraryAdapter.FILTER_IN_PROGRESS);
            updateChipSelection(3);
            updateEmptyAndCountState();
        });
        binding.chipUnstarted.setOnClickListener(v -> {
            adapter.setFilter(AudioLibraryAdapter.FILTER_UNSTARTED);
            updateChipSelection(4);
            updateEmptyAndCountState();
        });
    }

    private void updateChipSelection(int selectedIdx) {
        MaterialButton[] chips = {
                binding.chipAll,
                binding.chipTts,
                binding.chipAudioFiles,
                binding.chipInProgress,
                binding.chipUnstarted
        };
        int activeBg = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorSecondary);
        int activeText = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorOnSecondary);
        int inactiveBg = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorSurfaceContainerHigh);
        int inactiveText = MaterialColors.getColor(
                binding.getRoot(), com.google.android.material.R.attr.colorOnSurfaceVariant);

        for (int i = 0; i < chips.length; i++) {
            chips[i].setBackgroundTintList(ColorStateList.valueOf(i == selectedIdx ? activeBg : inactiveBg));
            chips[i].setTextColor(i == selectedIdx ? activeText : inactiveText);
        }
    }

    private void showSortDialog() {
        String[] options = {
                getString(R.string.audio_lib_sort_recent),
                getString(R.string.audio_lib_sort_az),
                getString(R.string.audio_lib_sort_progress)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.audio_lib_sort_title))
                .setItems(options, (d, which) -> {
                    adapter.setSort(which);
                    updateEmptyAndCountState();
                })
                .show();
    }

    private void openPlayerForItem(AudioLibraryAdapter.AudioLibraryItem item, boolean autoPlay) {
        Intent intent = new Intent(AudioLibraryActivity.this, AudioPlayerActivity.class);
        if (item.isAudioFile) {
            intent.putExtra(AudioPlayerActivity.EXTRA_AUDIOBOOK_ID, item.audiobookId);
        } else {
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_ID, item.bookId);
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_TITLE, item.title);
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_AUTHOR, item.author);
            if (item.hasProgress) {
                intent.putExtra(AudioPlayerActivity.EXTRA_CHAPTER_NUMBER, item.chapterNumber);
                intent.putExtra(AudioPlayerActivity.EXTRA_PARAGRAPH_INDEX, item.paragraphIndex);
            }
            intent.putExtra("auto_play", autoPlay);
        }
        startActivity(intent);
    }

    private void showAudioItemMenu(AudioLibraryAdapter.AudioLibraryItem item, View anchor) {
        if (!item.isAudioFile) return;
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, getString(R.string.audio_lib_menu_play));
        popup.getMenu().add(0, 2, 1, getString(R.string.audio_lib_menu_delete));
        popup.setOnMenuItemClickListener(menuItem -> {
            if (menuItem.getItemId() == 1) {
                openPlayerForItem(item, true);
                return true;
            } else if (menuItem.getItemId() == 2) {
                confirmDeleteAudioFile(item);
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void confirmDeleteAudioFile(AudioLibraryAdapter.AudioLibraryItem item) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.audio_lib_delete_title))
                .setMessage(getString(R.string.audio_lib_delete_msg, item.title))
                .setPositiveButton(getString(R.string.btn_delete), (d, w) -> AppExecutors.getInstance().io().execute(() -> {
                    AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                    if (svc != null && svc.getCurrentEntity() != null
                            && svc.getCurrentEntity().getId() == item.audiobookId) {
                        runOnUiThread(svc::stopAndClear);
                    }
                    AppDatabase db = AppDatabase.getInstance(getApplicationContext());
                    LocalAudiobookEntity entity = db.audiobookDao().getByIdSync(item.audiobookId);
                    if (entity != null) {
                        if (entity.getFilePath() != null) {
                            File f = new File(entity.getFilePath());
                            if (f.exists()) f.delete();
                        }
                        if (entity.getCoverPath() != null) {
                            File c = new File(entity.getCoverPath());
                            if (c.exists()) c.delete();
                        }
                        db.audiobookDao().deleteById(entity.getId());
                    }
                    runOnUiThread(() -> {
                        Toast.makeText(this, getString(R.string.audio_lib_deleted), Toast.LENGTH_SHORT).show();
                        loadAudioLibraryData();
                    });
                }))
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void openAudioFilePicker() {
        audioFilePickerLauncher.launch(AudioImportValidator.PICKER_MIME_TYPES);
    }

    private void importAudioFile(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }

        String mimeType = null;
        try {
            mimeType = getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }
        String previewName = queryDisplayName(uri);
        if (!AudioImportValidator.isSupportedAudioCandidate(mimeType, previewName)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.audio_lib_invalid_type_title))
                    .setMessage(getString(R.string.audio_lib_invalid_type_msg))
                    .setPositiveButton(getString(R.string.btn_close), null)
                    .show();
            return;
        }

        Toast.makeText(this, getString(R.string.audio_lib_importing), Toast.LENGTH_SHORT).show();
        AppExecutors.getInstance().io().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            LocalAudiobookEntity existing = db.audiobookDao().findByUriSync(uri.toString());
            if (existing != null) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(
                            this,
                            getString(R.string.audio_lib_already_exists, existing.getTitle()),
                            Toast.LENGTH_SHORT
                    ).show();
                });
                return;
            }

            String ext = AudioImportValidator.extractExtension(previewName);
            if (ext.isEmpty()) ext = "mp3";

            File audioDir = new File(getFilesDir(), "audiobooks");
            if (!audioDir.exists()) audioDir.mkdirs();
            long now = System.currentTimeMillis();
            File destFile = new File(audioDir, "audio_" + now + "." + ext);

            boolean copied = false;
            try (InputStream is = getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(destFile)) {
                if (is != null) {
                    byte[] buf = new byte[16384];
                    int read;
                    while ((read = is.read(buf)) != -1) {
                        fos.write(buf, 0, read);
                    }
                    fos.flush();
                    copied = destFile.exists() && destFile.length() > 0;
                }
            } catch (Exception e) {
                deleteQuietly(destFile);
            }

            if (!copied) {
                deleteQuietly(destFile);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, getString(R.string.audio_lib_read_failed), Toast.LENGTH_LONG).show();
                });
                return;
            }

            android.content.Context loc = LanguageManager.getLocalizedContext(this);
            String title = AudioImportValidator.stripExtension(previewName);
            String author = loc.getString(R.string.audio_lib_audio_file_author);
            long durationMs = 0L;
            String hasAudioFlag = null;
            String coverPath = null;
            File coverFile = null;
            boolean metadataReadable;

            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(destFile.getAbsolutePath());
                hasAudioFlag = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO);
                String metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                if (metaTitle != null && !metaTitle.trim().isEmpty()) {
                    title = metaTitle.trim();
                }
                String metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                if (metaArtist == null || metaArtist.trim().isEmpty()) {
                    metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
                }
                if (metaArtist != null && !metaArtist.trim().isEmpty()) {
                    author = metaArtist.trim();
                }
                String durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (durStr != null) {
                    durationMs = Long.parseLong(durStr);
                }
                metadataReadable = true;
                byte[] pic = retriever.getEmbeddedPicture();
                if (pic != null && pic.length > 0) {
                    File coverDir = new File(getFilesDir(), "audiobook_covers");
                    if (!coverDir.exists()) coverDir.mkdirs();
                    coverFile = new File(coverDir, "cover_" + now + ".jpg");
                    try (FileOutputStream cfos = new FileOutputStream(coverFile)) {
                        cfos.write(pic);
                        coverPath = coverFile.getAbsolutePath();
                    }
                }
            } catch (Exception ignored) {
                metadataReadable = false;
            } finally {
                try {
                    retriever.release();
                } catch (Exception ignored) {
                }
            }

            if (!metadataReadable || !AudioImportValidator.isValidAudioMetadata(hasAudioFlag, durationMs)) {
                deleteQuietly(destFile);
                deleteQuietly(coverFile);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(getString(R.string.audio_lib_corrupt_title))
                            .setMessage(getString(R.string.audio_lib_corrupt_msg))
                            .setPositiveButton(getString(R.string.btn_close), null)
                            .show();
                });
                return;
            }

            LocalAudiobookEntity entity = new LocalAudiobookEntity();
            entity.setTitle(title != null && !title.isEmpty() ? title : loc.getString(R.string.audio_lib_new_audiobook));
            entity.setAuthor(author);
            entity.setUriString(uri.toString());
            entity.setFilePath(destFile.getAbsolutePath());
            entity.setFormat(ext.toUpperCase(Locale.ROOT));
            entity.setDurationMs(durationMs);
            entity.setPositionMs(0L);
            entity.setPlaybackSpeed(1.0f);
            entity.setCoverPath(coverPath);
            entity.setAddedAt(now);
            entity.setLastListenedAt(0L);

            if (AudioImportValidator.isShortAudioTrack(durationMs)) {
                final File tempAudio = destFile;
                final File tempCover = coverFile;
                final long dur = durationMs;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        AppExecutors.getInstance().io().execute(() -> {
                            deleteQuietly(tempAudio);
                            deleteQuietly(tempCover);
                        });
                        return;
                    }
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(getString(R.string.audio_lib_short_title))
                            .setMessage(getString(R.string.audio_lib_short_msg, entity.getTitle(), AudioImportValidator.formatShortTime(dur)))
                            .setPositiveButton(getString(R.string.audio_lib_still_add), (d, w) -> persistImportedAudiobook(entity, tempAudio, tempCover))
                            .setNegativeButton(getString(R.string.btn_cancel), (d, w) -> AppExecutors.getInstance().io().execute(() -> {
                                deleteQuietly(tempAudio);
                                deleteQuietly(tempCover);
                            }))
                            .setOnCancelListener(d -> AppExecutors.getInstance().io().execute(() -> {
                                deleteQuietly(tempAudio);
                                deleteQuietly(tempCover);
                            }))
                            .show();
                });
                return;
            }

            persistImportedAudiobook(entity, destFile, coverFile);
        });
    }

    private void persistImportedAudiobook(LocalAudiobookEntity entity, File audioFile, File coverFile) {
        AppExecutors.getInstance().io().execute(() -> {
            long insertedId = AppDatabase.getInstance(getApplicationContext())
                    .audiobookDao()
                    .insert(entity);

            if (insertedId <= 0L) {
                deleteQuietly(audioFile);
                deleteQuietly(coverFile);
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (insertedId > 0L) {
                    Toast.makeText(this, getString(R.string.audio_lib_added, entity.getTitle()), Toast.LENGTH_SHORT).show();
                    loadAudioLibraryData();
                } else {
                    Toast.makeText(this, getString(R.string.audio_lib_import_failed), Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private void loadAudioLibraryData() {
        SessionManager sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        if (token != null && !token.isEmpty()) {
            BooksApi api = ApiClient.getClient().create(BooksApi.class);
            api.getBooks("Bearer " + token).enqueue(new Callback<BooksResponse>() {
                @Override
                public void onResponse(@NonNull Call<BooksResponse> call, @NonNull Response<BooksResponse> response) {
                    List<Book> serverBooks = new ArrayList<>();
                    if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                            && response.body().getData() != null) {
                        serverBooks.addAll(response.body().getData());
                    }
                    mergeLocalAndRender(serverBooks);
                }

                @Override
                public void onFailure(@NonNull Call<BooksResponse> call, @NonNull Throwable t) {
                    mergeLocalAndRender(new ArrayList<>());
                }
            });
        } else {
            mergeLocalAndRender(new ArrayList<>());
        }
    }

    private void mergeLocalAndRender(List<Book> serverBooks) {
        AppExecutors.getInstance().io().execute(() -> {
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            List<LocalAudiobookEntity> audioFiles = db.audiobookDao().getAllSync();
            List<BookEntity> localBooks = db.bookDao().getAllBooksSync();
            List<ReadingProgress> progressList = db.readingProgressDao().getAllProgressSync();

            Map<Integer, ReadingProgress> progressMap = new HashMap<>();
            if (progressList != null) {
                for (ReadingProgress p : progressList) {
                    progressMap.put(p.getBookId(), p);
                }
            }

            List<AudioLibraryAdapter.AudioLibraryItem> items = new ArrayList<>();

            android.content.Context loc = LanguageManager.getLocalizedContext(this);
            // 1. File audio that (.mp3, .m4a, .m4b)
            if (audioFiles != null) {
                for (LocalAudiobookEntity a : audioFiles) {
                    boolean hasProg = a.getPositionMs() > 0L || a.getLastListenedAt() > 0L;
                    int pct = a.getDurationMs() > 0L
                            ? (int) Math.min(100, Math.max(0, (a.getPositionMs() * 100L) / a.getDurationMs()))
                            : 0;
                    String meta = a.getDurationMs() > 0L
                            ? (hasProg ? formatShortTime(a.getPositionMs()) + " / " + formatShortTime(a.getDurationMs())
                            : loc.getString(R.string.audio_lib_duration_format, formatShortTime(a.getDurationMs())))
                            : loc.getString(R.string.audio_lib_audio_file_author);
                    String fmt = a.getFormat() != null && !a.getFormat().isEmpty() ? a.getFormat() : "AUDIO";
                    items.add(new AudioLibraryAdapter.AudioLibraryItem(
                            true,
                            a.getId(),
                            0,
                            a.getTitle(),
                            a.getAuthor(),
                            a.getCoverPath(),
                            fmt,
                            meta,
                            pct,
                            hasProg,
                            Math.max(a.getLastListenedAt(), a.getAddedAt()),
                            1,
                            0
                    ));
                }
            }

            // 2. Sach chu local + server cho nghe TTS
            Set<Integer> seenBookIds = new HashSet<>();
            if (localBooks != null) {
                for (BookEntity entity : localBooks) {
                    seenBookIds.add(entity.getBookId());
                    items.add(buildTtsItem(
                            loc,
                            entity.getBookId(),
                            entity.getTitle(),
                            entity.getAuthor(),
                            entity.getCoverImagePath(),
                            entity.getLastUpdated(),
                            progressMap.get(entity.getBookId())
                    ));
                }
            }
            if (serverBooks != null) {
                com.example.group12.repository.BookRepository repo =
                        com.example.group12.repository.BookRepository.getInstance(getApplicationContext());
                for (Book b : serverBooks) {
                    if (seenBookIds.contains(b.getBookID())) continue;
                    seenBookIds.add(b.getBookID());
                    repo.enrichBookFromEpubCache(b);
                    String coverPath = b.getCoverImagePath();
                    if (com.example.group12.util.BookCoverHelper.resolveGlideModel(coverPath) == null) {
                        String cached = repo.getCachedCoverPath(b.getBookID());
                        if (cached != null) {
                            coverPath = cached;
                        }
                    }
                    items.add(buildTtsItem(
                            loc,
                            b.getBookID(),
                            b.getTitle(),
                            b.getAuthor(),
                            coverPath,
                            0L,
                            progressMap.get(b.getBookID())
                    ));
                }
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                adapter.setItems(items);
                updateEmptyAndCountState();
            });
        });
    }

    private AudioLibraryAdapter.AudioLibraryItem buildTtsItem(
            android.content.Context loc,
            int bookId,
            String title,
            String author,
            String coverPath,
            long fallbackUpdatedAt,
            ReadingProgress progress
    ) {
        boolean hasProg = progress != null && (progress.getChapterIndex() > 0 || progress.getParagraphIndex() > 0);
        int chapNum = progress != null ? Math.max(1, progress.getChapterIndex() + 1) : 1;
        int paraIdx = progress != null ? Math.max(0, progress.getParagraphIndex()) : 0;
        String meta = hasProg
                ? loc.getString(R.string.audio_lib_chapter_para_format, chapNum, paraIdx + 1)
                : loc.getString(R.string.audio_lib_ready_tts);
        int pct = hasProg ? Math.min(95, Math.max(8, chapNum * 10)) : 0;
        long updatedAt = progress != null ? Math.max(progress.getUpdatedAt(), fallbackUpdatedAt) : fallbackUpdatedAt;

        return new AudioLibraryAdapter.AudioLibraryItem(
                false,
                -1L,
                bookId,
                title,
                author,
                coverPath,
                loc.getString(R.string.audio_lib_filter_tts),
                meta,
                pct,
                hasProg,
                updatedAt,
                chapNum,
                paraIdx
        );
    }

    private void updateEmptyAndCountState() {
        int count = adapter.getFilteredCount();
        binding.tvAudioCount.setText(getString(R.string.audio_lib_count_format, count));
        if (count == 0) {
            binding.layoutEmptyAudio.setVisibility(View.VISIBLE);
            binding.rvAudioBooks.setVisibility(View.GONE);
        } else {
            binding.layoutEmptyAudio.setVisibility(View.GONE);
            binding.rvAudioBooks.setVisibility(View.VISIBLE);
        }
    }

    private String queryDisplayName(Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) result = cursor.getString(idx);
                }
            } catch (Exception ignored) {
            }
        }
        if (result == null) {
            String path = uri.getPath();
            if (path != null) {
                int cut = path.lastIndexOf('/');
                result = cut != -1 ? path.substring(cut + 1) : path;
            }
        }
        return result != null ? result : "audiobook.mp3";
    }

    private String formatShortTime(long ms) {
        return AudioImportValidator.formatShortTime(ms);
    }
}
