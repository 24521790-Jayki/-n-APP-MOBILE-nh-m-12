package com.example.group12.repository;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.lifecycle.LiveData;

import com.example.group12.R;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.CustomFontDao;
import com.example.group12.db.entity.CustomFontEntity;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.LanguageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages user-imported TTF/OTF reader fonts in app-private storage with Typeface caching.
 */
public class FontsRepository {

    public static final String CUSTOM_FONT_PREFIX = "custom:";

    private static volatile FontsRepository instance;
    private static final Map<String, Typeface> TYPEFACE_CACHE = new ConcurrentHashMap<>();

    private final Context context;
    private final CustomFontDao customFontDao;

    public interface ImportFontCallback {
        void onSuccess(CustomFontEntity font);
        void onError(String message);
    }

    private FontsRepository(Context context) {
        this.context = context.getApplicationContext();
        this.customFontDao = AppDatabase.getInstance(this.context).customFontDao();
    }

    public static FontsRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (FontsRepository.class) {
                if (instance == null) {
                    instance = new FontsRepository(context);
                }
            }
        }
        return instance;
    }

    public LiveData<List<CustomFontEntity>> getAllFontsLive() {
        return customFontDao.getAllFontsLive();
    }

    public void getAllFontsAsync(java.util.function.Consumer<List<CustomFontEntity>> callback) {
        AppExecutors.getInstance().io().execute(() -> {
            List<CustomFontEntity> list = customFontDao.getAllFontsSync();
            AppExecutors.getInstance().main().execute(() -> callback.accept(list));
        });
    }

    public void importFont(Uri uri, ImportFontCallback callback) {
        AppExecutors.getInstance().io().execute(() -> {
            Context loc = LanguageManager.getLocalizedContext(this.context);
            File targetFile = null;
            try {
                String originalName = resolveDisplayName(uri);
                String lower = originalName.toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                    postError(callback, loc.getString(R.string.repo_font_invalid_ext));
                    return;
                }

                File fontDir = new File(context.getFilesDir(), "custom_fonts");
                if (!fontDir.exists()) {
                    fontDir.mkdirs();
                }

                String safeFileName = System.currentTimeMillis() + "_" + originalName.replaceAll("[^A-Za-z0-9._-]", "_");
                targetFile = new File(fontDir, safeFileName);

                try (InputStream is = context.getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(targetFile)) {
                    if (is == null) {
                        postError(callback, loc.getString(R.string.repo_font_open_err));
                        return;
                    }
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = is.read(buffer)) != -1) {
                        fos.write(buffer, 0, read);
                    }
                }

                // Validate that Android can actually load this font file
                Typeface tf = Typeface.createFromFile(targetFile);
                if (tf == null) {
                    targetFile.delete();
                    postError(callback, loc.getString(R.string.repo_font_invalid_file));
                    return;
                }

                String cleanDisplayName = originalName;
                int dot = cleanDisplayName.lastIndexOf('.');
                if (dot > 0) {
                    cleanDisplayName = cleanDisplayName.substring(0, dot);
                }
                cleanDisplayName = cleanDisplayName.replace('_', ' ').replace('-', ' ').trim();

                CustomFontEntity entity = new CustomFontEntity(cleanDisplayName, targetFile.getAbsolutePath());
                long id = customFontDao.insertFont(entity);
                entity.setId(id);
                TYPEFACE_CACHE.put(targetFile.getAbsolutePath(), tf);

                AppExecutors.getInstance().main().execute(() -> {
                    if (callback != null) callback.onSuccess(entity);
                });
            } catch (Exception e) {
                if (targetFile != null && targetFile.exists()) {
                    targetFile.delete();
                }
                postError(callback, loc.getString(R.string.repo_font_import_err, e.getMessage()));
            }
        });
    }

    public void deleteFont(CustomFontEntity entity, Runnable onComplete) {
        if (entity == null) return;
        AppExecutors.getInstance().io().execute(() -> {
            if (entity.getFilePath() != null) {
                TYPEFACE_CACHE.remove(entity.getFilePath());
                File f = new File(entity.getFilePath());
                if (f.exists()) f.delete();
            }
            customFontDao.deleteFontById(entity.getId());
            if (onComplete != null) {
                AppExecutors.getInstance().main().execute(onComplete);
            }
        });
    }

    public static Typeface resolveTypeface(String fontKey) {
        if (fontKey == null || fontKey.isEmpty()) {
            return Typeface.SERIF;
        }
        if (fontKey.startsWith(CUSTOM_FONT_PREFIX)) {
            String path = fontKey.substring(CUSTOM_FONT_PREFIX.length());
            Typeface cached = TYPEFACE_CACHE.get(path);
            if (cached != null) return cached;
            File file = new File(path);
            if (file.exists()) {
                try {
                    Typeface loaded = Typeface.createFromFile(file);
                    if (loaded != null) {
                        TYPEFACE_CACHE.put(path, loaded);
                        return loaded;
                    }
                } catch (Exception ignored) {
                }
            }
            return Typeface.SERIF;
        }
        switch (fontKey) {
            case "sans-serif":
                return Typeface.SANS_SERIF;
            case "monospace":
                return Typeface.MONOSPACE;
            case "cursive":
                return Typeface.create("cursive", Typeface.NORMAL);
            case "serif":
            default:
                return Typeface.SERIF;
        }
    }

    private String resolveDisplayName(Uri uri) {
        String name = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) name = cursor.getString(idx);
                }
            } catch (Exception ignored) {
            }
        }
        if (name == null) {
            String path = uri.getPath();
            if (path != null) {
                int cut = path.lastIndexOf('/');
                name = cut >= 0 ? path.substring(cut + 1) : path;
            }
        }
        return name != null ? name : "custom_font.ttf";
    }

    private void postError(ImportFontCallback callback, String message) {
        AppExecutors.getInstance().main().execute(() -> {
            if (callback != null) callback.onError(message);
        });
    }
}
