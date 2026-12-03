package com.example.group12.util;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

// Helper lay file tu Uri (Storage Access Framework)
public class FileUtil {

    public static File fromUri(Context context, Uri uri) {
        if (uri == null) return null;

        // Neu la file:// URI, lay truc tiep path
        if ("file".equals(uri.getScheme())) {
            return new File(uri.getPath());
        }

        // Storage Access Framework - content://
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                String displayName = null;
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex >= 0) {
                        displayName = cursor.getString(nameIndex);
                    }
                }

                if (displayName == null || displayName.trim().isEmpty()) {
                    displayName = "imported_book.epub";
                }
                String safeName = new File(displayName).getName().replaceAll("[^a-zA-Z0-9._-]", "_");
                if (safeName.isEmpty() || ".".equals(safeName) || "..".equals(safeName)) {
                    safeName = "imported_book.epub";
                }

                // Copy sang cache dir
                File cacheFile = new File(context.getCacheDir(), safeName);
                try (InputStream is = context.getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(cacheFile)) {

                    byte[] buffer = new byte[8192];
                    int len;
                    while ((len = is.read(buffer)) > 0) {
                        fos.write(buffer, 0, len);
                    }
                    return cacheFile;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        return null;
    }
}