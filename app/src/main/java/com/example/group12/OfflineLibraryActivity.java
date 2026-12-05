package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.StatFs;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.group12.adapter.OfflineBookAdapter;
import com.example.group12.adapter.OfflineBookAdapter.OfflineItem;
import com.example.group12.databinding.ActivityOfflineLibraryBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.LocalAudiobookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.repository.BookRepository;
import com.example.group12.repository.LocalBookStorageManager;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.LanguageManager;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class OfflineLibraryActivity extends BaseActivity {

    private static final String STATE_CATEGORY = "state_category";

    private ActivityOfflineLibraryBinding binding;
    private OfflineBookAdapter adapter;
    private BookRepository bookRepository;
    private String currentCategory = "all";
    private final List<OfflineItem> allOfflineItems = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOfflineLibraryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyStandardInsets(
                binding.getRoot(),
                binding.topHeader,
                binding.nestedScrollView,
                null,
                false
        );

        bookRepository = BookRepository.getInstance(this);

        if (savedInstanceState != null) {
            currentCategory = savedInstanceState.getString(STATE_CATEGORY, "all");
        }

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new OfflineBookAdapter();
        binding.rvOfflineBooks.setLayoutManager(new LinearLayoutManager(this));
        binding.rvOfflineBooks.setAdapter(adapter);
        adapter.setListener(new OfflineBookAdapter.Listener() {
            @Override
            public void onOpenItem(OfflineItem item) {
                openOfflineItem(item);
            }

            @Override
            public void onMoreClick(View anchor, OfflineItem item) {
                showBookPopupMenu(anchor, item);
            }
        });

        binding.chipAll.setOnClickListener(v -> {
            currentCategory = "all";
            applyCategoryFilter();
        });
        binding.chipTextBooks.setOnClickListener(v -> {
            currentCategory = "text";
            applyCategoryFilter();
        });
        binding.chipAudioBooks.setOnClickListener(v -> {
            currentCategory = "audio";
            applyCategoryFilter();
        });

        binding.btnClearCache.setOnClickListener(v -> clearAppCache());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadOfflineData();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_CATEGORY, currentCategory);
    }

    private void loadOfflineData() {
        AppExecutors.getInstance().io().execute(() -> {
            Context loc = LanguageManager.getLocalizedContext(this);
            AppDatabase db = AppDatabase.getInstance(getApplicationContext());
            List<OfflineItem> loaded = new ArrayList<>();
            Set<Integer> seenBookIds = new HashSet<>();

            // 1. Sach chu offline tu Room (sach server da tai epub + sach local import)
            List<BookEntity> bookEntities = db.bookDao().getAllBooksSync();
            for (BookEntity entity : bookEntities) {
                int bookId = entity.getBookId();
                File epubFile = bookRepository.getEpubFile(bookId);
                if (epubFile == null || !epubFile.exists() || !BookRepository.isValidZipEpubFile(epubFile)) {
                    continue;
                }
                seenBookIds.add(bookId);
                BookRepository.CachedEpubMetadata meta = bookRepository.ensureMetadataExtractedFromEpub(bookId);
                long sizeBytes = epubFile.length();
                if (entity.isLocal()) {
                    sizeBytes = Math.max(sizeBytes, folderSize(new File(getFilesDir(), "books/" + bookId)));
                }
                ReadingProgress progress = db.readingProgressDao().getProgress(bookId);
                String progressPart = formatBookProgress(loc, progress);
                String metaInfo = progressPart + " · " + formatSize(sizeBytes);
                String title = (meta != null && com.example.group12.parser.EpubContentParser.isUsableTitle(meta.title))
                        ? meta.title
                        : nonEmpty(entity.getTitle(), loc.getString(R.string.offline_book_fallback, bookId));
                String author = (meta != null && com.example.group12.parser.EpubContentParser.isUsableAuthor(meta.author))
                        ? meta.author
                        : nonEmpty(entity.getAuthor(), loc.getString(R.string.unknown_author));
                String coverPath = (entity.getCoverImagePath() != null && !entity.getCoverImagePath().trim().isEmpty())
                        ? entity.getCoverImagePath()
                        : (meta != null ? meta.coverPath : null);
                loaded.add(new OfflineItem(
                        false,
                        bookId,
                        -1L,
                        title,
                        author,
                        metaInfo,
                        epubFile.getAbsolutePath(),
                        coverPath,
                        entity.isLocal()
                ));
            }

            // Quet them file EPUB hop le trong files/epubs/ neu chua co trong Room
            File epubDir = new File(getFilesDir(), "epubs");
            File[] epubFiles = epubDir.exists() ? epubDir.listFiles() : null;
            if (epubFiles != null) {
                for (File f : epubFiles) {
                    Integer parsedId = parseBookIdFromFilename(f.getName());
                    if (parsedId == null || seenBookIds.contains(parsedId)) {
                        continue;
                    }
                    if (!f.isFile() || !BookRepository.isValidZipEpubFile(f)) {
                        continue;
                    }
                    seenBookIds.add(parsedId);
                    ReadingProgress progress = db.readingProgressDao().getProgress(parsedId);
                    String progressPart = formatBookProgress(loc, progress);
                    BookRepository.CachedEpubMetadata meta = bookRepository.ensureMetadataExtractedFromEpub(parsedId);
                    String cachedCover = (meta != null && !meta.coverPath.isEmpty())
                            ? meta.coverPath
                            : bookRepository.getCachedCoverPath(parsedId);
                    String title = (meta != null && com.example.group12.parser.EpubContentParser.isUsableTitle(meta.title))
                            ? meta.title
                            : loc.getString(R.string.offline_book_fallback, parsedId);
                    String author = (meta != null && com.example.group12.parser.EpubContentParser.isUsableAuthor(meta.author))
                            ? meta.author
                            : loc.getString(R.string.unknown_author);
                    loaded.add(new OfflineItem(
                            false,
                            parsedId,
                            -1L,
                            title,
                            author,
                            progressPart + " · " + formatSize(f.length()),
                            f.getAbsolutePath(),
                            cachedCover,
                            false
                    ));
                }
            }

            // 2. Sach noi / Audio offline tu Room
            List<LocalAudiobookEntity> audioList = db.audiobookDao().getAllSync();
            for (LocalAudiobookEntity audio : audioList) {
                String path = audio.getFilePath();
                File audioFile = (path != null && !path.trim().isEmpty()) ? new File(path) : null;
                boolean hasFile = audioFile != null && audioFile.exists() && audioFile.isFile();
                if (!hasFile && (audio.getUriString() == null || audio.getUriString().trim().isEmpty())) {
                    continue;
                }
                long sizeBytes = hasFile ? audioFile.length() : 0L;
                String progressPart = formatAudioProgress(loc, audio.getPositionMs(), audio.getDurationMs());
                String meta = sizeBytes > 0 ? (progressPart + " · " + formatSize(sizeBytes)) : progressPart;
                loaded.add(new OfflineItem(
                        true,
                        -1,
                        audio.getId(),
                        nonEmpty(audio.getTitle(), loc.getString(R.string.offline_audiobook_fallback)),
                        nonEmpty(audio.getAuthor(), loc.getString(R.string.offline_audio_author_fallback)),
                        meta,
                        null,
                        audio.getCoverPath(),
                        false
                ));
            }

            // 3. Thong ke bo nho thuc te
            long offlineBytes = folderSize(new File(getFilesDir(), "epubs"))
                    + folderSize(new File(getFilesDir(), "books"))
                    + folderSize(new File(getFilesDir(), "audiobooks"))
                    + folderSize(new File(getFilesDir(), "audiobook_covers"));
            long cacheBytes = folderSize(getCacheDir());
            long totalBytes = 0L;
            long freeBytes = 0L;
            try {
                StatFs statFs = new StatFs(getFilesDir().getAbsolutePath());
                totalBytes = statFs.getBlockCountLong() * statFs.getBlockSizeLong();
                freeBytes = statFs.getAvailableBlocksLong() * statFs.getBlockSizeLong();
            } catch (Exception ignored) {
            }

            final int percent = totalBytes > 0
                    ? (int) Math.min(100L, ((offlineBytes + cacheBytes) * 100L) / totalBytes)
                    : 0;
            final String storageSummary = buildStorageText(loc, offlineBytes, cacheBytes, freeBytes, totalBytes);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allOfflineItems.clear();
                allOfflineItems.addAll(loaded);
                binding.progressStorage.setProgress(percent);
                binding.tvStorageInfo.setText(storageSummary);
                updateChipCounts();
                applyCategoryFilter();
            });
        });
    }

    private void clearAppCache() {
        binding.btnClearCache.setEnabled(false);
        AppExecutors.getInstance().io().execute(() -> {
            long beforeBytes = folderSize(getCacheDir());
            deleteChildrenRecursively(getCacheDir());
            long afterBytes = folderSize(getCacheDir());
            long freed = Math.max(0L, beforeBytes - afterBytes);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                binding.btnClearCache.setEnabled(true);
                Toast.makeText(
                        this,
                        getString(R.string.offline_cache_freed, formatSize(freed)),
                        Toast.LENGTH_SHORT
                ).show();
                loadOfflineData();
            });
        });
    }

    private void openOfflineItem(OfflineItem item) {
        if (item.isAudio) {
            Intent intent = new Intent(OfflineLibraryActivity.this, AudioPlayerActivity.class);
            intent.putExtra(AudioPlayerActivity.EXTRA_AUDIOBOOK_ID, item.audiobookId);
            startActivity(intent);
        } else {
            Intent intent = new Intent(OfflineLibraryActivity.this, BookLoadingActivity.class);
            intent.putExtra("book_id", item.bookId);
            intent.putExtra("book_title", item.title);
            intent.putExtra("book_author", item.author);
            if (item.epubPath != null) {
                intent.putExtra("book_epub_path", item.epubPath);
            }
            if (item.coverPath != null) {
                intent.putExtra("book_cover_path", item.coverPath);
            }
            startActivity(intent);
        }
    }

    private void showBookPopupMenu(View anchorView, OfflineItem item) {
        PopupMenu popup = new PopupMenu(this, anchorView);
        if (!item.isAudio && item.bookId > 0) {
            popup.getMenu().add(0, 1, 0, getString(R.string.offline_menu_detail));
            popup.getMenu().add(0, 2, 1, getString(R.string.offline_menu_report));
        }
        popup.getMenu().add(0, 3, 2, getString(R.string.offline_menu_delete));

        popup.setOnMenuItemClickListener(menuItem -> {
            int id = menuItem.getItemId();
            if (id == 1) {
                Intent intent = new Intent(OfflineLibraryActivity.this, BookDetailActivity.class);
                intent.putExtra("book_id", item.bookId);
                intent.putExtra("book_title", item.title);
                intent.putExtra("book_author", item.author);
                if (item.epubPath != null) {
                    intent.putExtra("book_epub_path", item.epubPath);
                }
                if (item.coverPath != null) {
                    intent.putExtra("book_cover_path", item.coverPath);
                }
                startActivity(intent);
                return true;
            } else if (id == 2) {
                Intent intent = new Intent(OfflineLibraryActivity.this, ReportActivity.class);
                intent.putExtra("book_id", item.bookId);
                startActivity(intent);
                return true;
            } else if (id == 3) {
                confirmDeleteOfflineItem(item);
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void confirmDeleteOfflineItem(OfflineItem item) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.offline_delete_title))
                .setMessage(getString(R.string.offline_delete_msg, item.title))
                .setPositiveButton(getString(R.string.btn_delete), (d, w) -> deleteOfflineItem(item))
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void deleteOfflineItem(OfflineItem item) {
        AppExecutors.getInstance().io().execute(() -> {
            if (item.isAudio) {
                AppDatabase db = AppDatabase.getInstance(getApplicationContext());
                LocalAudiobookEntity entity = db.audiobookDao().getByIdSync(item.audiobookId);
                if (entity != null) {
                    if (entity.getFilePath() != null) {
                        new File(entity.getFilePath()).delete();
                    }
                    if (entity.getCoverPath() != null) {
                        new File(entity.getCoverPath()).delete();
                    }
                    db.audiobookDao().deleteById(entity.getId());
                }
            } else if (item.isLocalBook) {
                new LocalBookStorageManager(getApplicationContext()).deleteLocalBook(item.bookId);
            } else {
                bookRepository.deleteEpub(item.bookId);
                getSharedPreferences("epub_prefs", Context.MODE_PRIVATE)
                        .edit()
                        .remove("epub_downloaded_" + item.bookId)
                        .apply();
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(this, getString(R.string.offline_deleted), Toast.LENGTH_SHORT).show();
                loadOfflineData();
            });
        });
    }

    private void updateChipCounts() {
        int total = allOfflineItems.size();
        int textCount = 0;
        int audioCount = 0;
        for (OfflineItem item : allOfflineItems) {
            if (item.isAudio) {
                audioCount++;
            } else {
                textCount++;
            }
        }
        binding.chipAll.setText(getString(R.string.offline_chip_all, total));
        binding.chipTextBooks.setText(getString(R.string.offline_chip_text, textCount));
        binding.chipAudioBooks.setText(getString(R.string.offline_chip_audio, audioCount));
    }

    private void applyCategoryFilter() {
        int activeBg = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorTertiary, 0xFF0F766E);
        int activeText = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnTertiary, 0xFFFFFFFF);
        int inactiveBg = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorSurfaceContainer, 0xFFF1F5F9);
        int inactiveText = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF475569);

        binding.chipAll.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipAll.setTextColor(inactiveText);
        binding.chipTextBooks.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipTextBooks.setTextColor(inactiveText);
        binding.chipAudioBooks.setBackgroundTintList(ColorStateList.valueOf(inactiveBg));
        binding.chipAudioBooks.setTextColor(inactiveText);

        if ("text".equals(currentCategory)) {
            binding.chipTextBooks.setBackgroundTintList(ColorStateList.valueOf(activeBg));
            binding.chipTextBooks.setTextColor(activeText);
        } else if ("audio".equals(currentCategory)) {
            binding.chipAudioBooks.setBackgroundTintList(ColorStateList.valueOf(activeBg));
            binding.chipAudioBooks.setTextColor(activeText);
        } else {
            binding.chipAll.setBackgroundTintList(ColorStateList.valueOf(activeBg));
            binding.chipAll.setTextColor(activeText);
        }

        List<OfflineItem> filtered = new ArrayList<>();
        for (OfflineItem item : allOfflineItems) {
            if ("text".equals(currentCategory) && item.isAudio) continue;
            if ("audio".equals(currentCategory) && !item.isAudio) continue;
            filtered.add(item);
        }
        adapter.setItems(filtered);
        binding.rvOfflineBooks.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
        binding.layoutEmptyOffline.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private static Integer parseBookIdFromFilename(String name) {
        if (name == null || !name.startsWith("book_") || !name.endsWith(".epub")) {
            return null;
        }
        try {
            String mid = name.substring(5, name.length() - 5);
            return Integer.parseInt(mid);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long folderSize(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        if (dir.isFile()) return dir.length();
        File[] children = dir.listFiles();
        if (children == null) return 0L;
        long total = 0L;
        for (File child : children) {
            total += folderSize(child);
        }
        return total;
    }

    private static void deleteChildrenRecursively(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                deleteChildrenRecursively(child);
            }
            child.delete();
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private static String buildStorageText(Context loc, long offlineBytes, long cacheBytes, long freeBytes, long totalBytes) {
        StringBuilder sb = new StringBuilder();
        sb.append(loc.getString(R.string.offline_storage_summary, formatSize(offlineBytes), formatSize(cacheBytes)));
        if (totalBytes > 0) {
            sb.append(loc.getString(R.string.offline_storage_free, formatSize(freeBytes), formatSize(totalBytes)));
        }
        return sb.toString();
    }

    private static String formatBookProgress(Context loc, ReadingProgress progress) {
        if (progress != null && (progress.getChapterIndex() > 0 || progress.getParagraphIndex() > 0)) {
            return loc.getString(R.string.offline_progress_chapter, progress.getChapterIndex() + 1);
        }
        return loc.getString(R.string.offline_progress_unread);
    }

    private static String formatAudioProgress(Context loc, long posMs, long durMs) {
        if (durMs > 0 && posMs > 0) {
            int pct = (int) Math.min(100L, (posMs * 100L) / durMs);
            return loc.getString(R.string.offline_progress_audio, pct);
        }
        return loc.getString(R.string.offline_progress_unlistened);
    }

    private static String nonEmpty(String s, String fallback) {
        return (s != null && !s.trim().isEmpty()) ? s.trim() : fallback;
    }
}
