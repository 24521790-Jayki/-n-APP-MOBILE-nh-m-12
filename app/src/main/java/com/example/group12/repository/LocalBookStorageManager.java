package com.example.group12.repository;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import com.example.group12.R;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.BookDao;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.model.BookContent;
import com.example.group12.parser.EpubContentParser;
import com.example.group12.util.LanguageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Manages app-private storage and validation for locally imported EPUB files.
 * Ensures local books are stored safely, checksummed, validated against Zip-slip,
 * and isolated from server synchronization.
 */
public class LocalBookStorageManager {

    private static final String TAG = "LocalBookStorageManager";
    private final Context context;
    private final BookDao bookDao;

    public LocalBookStorageManager(Context context) {
        this.context = context.getApplicationContext();
        this.bookDao = AppDatabase.getInstance(this.context).bookDao();
    }

    public static class ImportResult {
        public boolean success;
        public boolean isDuplicate;
        public String errorMessage;
        public BookEntity bookEntity;

        public ImportResult(boolean success, boolean isDuplicate, String errorMessage, BookEntity bookEntity) {
            this.success = success;
            this.isDuplicate = isDuplicate;
            this.errorMessage = errorMessage;
            this.bookEntity = bookEntity;
        }
    }

    public ImportResult importEpubFromUri(Uri uri) {
        Context loc = LanguageManager.getLocalizedContext(this.context);
        ContentResolver resolver = context.getContentResolver();
        String originalFilename = getFileNameFromUri(uri);
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) {
                return new ImportResult(false, false, loc.getString(R.string.local_epub_open_stream_err), null);
            }
            return importEpubFromInputStream(is, originalFilename);
        } catch (Exception e) {
            Log.e(TAG, "Local EPUB import failed: " + e.getMessage(), e);
            return new ImportResult(false, false, loc.getString(R.string.local_epub_read_err, e.getMessage()), null);
        }
    }

    public ImportResult importEpubFromFile(File sourceFile, String originalFilename) {
        Context loc = LanguageManager.getLocalizedContext(this.context);
        if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0) {
            return new ImportResult(false, false, loc.getString(R.string.local_epub_invalid_file), null);
        }
        String name = (originalFilename != null && !originalFilename.trim().isEmpty())
                ? originalFilename.trim()
                : sourceFile.getName();
        try (InputStream is = new java.io.FileInputStream(sourceFile)) {
            return importEpubFromInputStream(is, name);
        } catch (Exception e) {
            Log.e(TAG, "File EPUB import failed: " + e.getMessage(), e);
            return new ImportResult(false, false, loc.getString(R.string.local_epub_import_err, e.getMessage()), null);
        }
    }

    private ImportResult importEpubFromInputStream(InputStream inputStream, String originalFilename) {
        Context loc = LanguageManager.getLocalizedContext(this.context);
        File tempFile = null;
        try {
            // 1. Stream copy into temporary file & compute SHA-256 hash
            tempFile = File.createTempFile("import_", ".epub", context.getCacheDir());
            MessageDigest md = MessageDigest.getInstance("SHA-256");

            try (DigestInputStream dis = new DigestInputStream(inputStream, md);
                 FileOutputStream fos = new FileOutputStream(tempFile)) {

                byte[] buffer = new byte[8192];
                int read;
                while ((read = dis.read(buffer)) != -1) {
                    fos.write(buffer, 0, read);
                }
            }

            byte[] digest = md.digest();
            StringBuilder hexString = new StringBuilder();
            for (byte b : digest) {
                hexString.append(String.format("%02x", b));
            }
            String sha256Hash = hexString.toString();

            // 2. Check for duplicate import by SHA-256
            BookEntity existingBook = bookDao.findBySha256Sync(sha256Hash);
            if (existingBook != null) {
                tempFile.delete();
                return new ImportResult(true, true, loc.getString(R.string.local_epub_duplicate), existingBook);
            }

            // 3. Validate EPUB Archive (ZIP integrity & Zip Slip security)
            validateEpubArchive(tempFile, loc);

            // 4. Generate internal unique Local Book ID (negative integer range)
            int localBookId = (int) -(System.currentTimeMillis() % 100000000L);

            // 5. Move temp file to permanent private storage: filesDir/books/<bookId>/source.epub
            File bookDir = new File(context.getFilesDir(), "books/" + localBookId);
            if (!bookDir.exists() && !bookDir.mkdirs()) {
                throw new IOException(loc.getString(R.string.local_epub_mkdir_err));
            }

            File targetFile = new File(bookDir, "source.epub");
            if (!tempFile.renameTo(targetFile)) {
                // Fallback copy if rename across filesystems fails
                copyFile(tempFile, targetFile);
                tempFile.delete();
            }

            // 6. Parse EPUB metadata, cover & content (extracting assets to private book directory)
            File assetsDir = new File(bookDir, "assets");
            BookContent parsedContent = EpubContentParser.parse(targetFile, localBookId, assetsDir);

            // 7. Create & Persist Local BookEntity
            BookEntity bookEntity = new BookEntity();
            bookEntity.setBookId(localBookId);
            String parsedTitle = parsedContent != null ? parsedContent.getTitle() : null;
            String fallbackName = originalFilename != null
                    ? originalFilename.replaceFirst("(?i)\\.epub$", "").trim()
                    : loc.getString(R.string.local_epub_default_title);
            if (!EpubContentParser.isUsableTitle(parsedTitle)) {
                parsedTitle = fallbackName;
            }
            bookEntity.setTitle(parsedTitle);
            String parsedAuthor = parsedContent != null ? parsedContent.getAuthor() : null;
            bookEntity.setAuthor(EpubContentParser.isUsableAuthor(parsedAuthor)
                    ? parsedAuthor.trim()
                    : loc.getString(R.string.local_epub_unknown_author));
            String joinedGenres = parsedContent != null ? parsedContent.getJoinedGenres() : "";
            if (!joinedGenres.isEmpty()) {
                bookEntity.setCategoryName(joinedGenres);
            }
            bookEntity.setSourceType(BookEntity.SOURCE_LOCAL);
            bookEntity.setSha256Hash(sha256Hash);
            bookEntity.setOriginalFilename(originalFilename);
            bookEntity.setEpubOriginalName(originalFilename);
            bookEntity.setEpubStoragePath(targetFile.getAbsolutePath());
            bookEntity.setEpubSizeBytes(targetFile.length());
            if (parsedContent != null && parsedContent.getCoverImagePath() != null && !parsedContent.getCoverImagePath().isEmpty()) {
                bookEntity.setCoverImagePath(parsedContent.getCoverImagePath());
            }
            bookEntity.setParsedStatus("PARSED");
            bookEntity.setLastUpdated(System.currentTimeMillis());

            bookDao.insertBook(bookEntity);

            Log.i(TAG, "Successfully imported local EPUB: " + bookEntity.getTitle() + " (ID: " + localBookId + ")");
            return new ImportResult(true, false, null, bookEntity);

        } catch (Exception e) {
            Log.e(TAG, "Local EPUB import failed: " + e.getMessage(), e);
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
            return new ImportResult(false, false, loc.getString(R.string.local_epub_read_err, e.getMessage()), null);
        }
    }

    public boolean deleteLocalBook(int bookId) {
        try {
            BookEntity book = bookDao.getBookSync(bookId);
            if (book != null && book.isLocal()) {
                // Delete app-owned files dir
                File bookDir = new File(context.getFilesDir(), "books/" + bookId);
                if (bookDir.exists()) {
                    deleteRecursively(bookDir);
                }
                bookDao.deleteBook(bookId);
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error deleting local book " + bookId + ": " + e.getMessage());
        }
        return false;
    }

    private void validateEpubArchive(File file, Context loc) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            boolean hasContainer = false;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();

                // Security check against Zip Slip path traversal
                if (name.contains("..")) {
                    throw new IOException(loc.getString(R.string.local_epub_zip_slip));
                }
                if ("META-INF/container.xml".equalsIgnoreCase(name)) {
                    hasContainer = true;
                }
            }

            if (!hasContainer) {
                throw new IOException(loc.getString(R.string.local_epub_no_container));
            }
        }
    }

    private String getFileNameFromUri(Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex >= 0) {
                        result = cursor.getString(nameIndex);
                    }
                }
            }
        }
        if (result == null) {
            result = uri.getPath();
            int cut = result.lastIndexOf('/');
            if (cut != -1) {
                result = result.substring(cut + 1);
            }
        }
        return result != null ? result : "imported_book.epub";
    }

    private void copyFile(File src, File dst) throws IOException {
        try (InputStream in = new java.io.FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
        }
    }

    private void deleteRecursively(File fileOrDirectory) {
        if (fileOrDirectory.isDirectory()) {
            File[] children = fileOrDirectory.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        fileOrDirectory.delete();
    }
}
