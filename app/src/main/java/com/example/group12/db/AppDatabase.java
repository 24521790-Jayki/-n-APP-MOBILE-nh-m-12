package com.example.group12.db;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.group12.db.dao.AnnotationDao;
import com.example.group12.db.dao.AudiobookDao;
import com.example.group12.db.dao.BookDao;
import com.example.group12.db.dao.CustomFontDao;
import com.example.group12.db.dao.ReadingProgressDao;
import com.example.group12.db.dao.ReadingSessionDao;
import com.example.group12.db.dao.TranslatedParagraphDao;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.BookmarkEntity;
import com.example.group12.db.entity.CustomFontEntity;
import com.example.group12.db.entity.HighlightEntity;
import com.example.group12.db.entity.LocalAudiobookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.db.entity.ReadingSession;
import com.example.group12.db.entity.TranslatedParagraphEntity;

// Room database chinh cua ung dung - luu tien do doc, bookmark, highlight, custom font, sach offline, sach noi va ban dich de
@Database(
        entities = {
                ReadingProgress.class,
                ReadingSession.class,
                BookEntity.class,
                BookmarkEntity.class,
                HighlightEntity.class,
                CustomFontEntity.class,
                LocalAudiobookEntity.class,
                TranslatedParagraphEntity.class
        },
        version = 7,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;

    public abstract ReadingProgressDao readingProgressDao();
    public abstract ReadingSessionDao readingSessionDao();
    public abstract BookDao bookDao();
    public abstract AnnotationDao annotationDao();
    public abstract CustomFontDao customFontDao();
    public abstract AudiobookDao audiobookDao();
    public abstract TranslatedParagraphDao translatedParagraphDao();

    // Migration tu version 1 -> 2 (them bang reading_sessions)
    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `reading_sessions` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`date` INTEGER NOT NULL, " +
                    "`bookId` INTEGER NOT NULL, " +
                    "`chapterCount` INTEGER NOT NULL, " +
                    "`paragraphCount` INTEGER NOT NULL, " +
                    "`durationMs` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_sessions_date` ON `reading_sessions` (`date`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_sessions_bookId` ON `reading_sessions` (`bookId`)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_progress_bookId` ON `reading_progress` (`bookId`)");
        }
    };

    // Migration tu version 2 -> 3 (them bang books voi series support)
    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `books` (" +
                    "`bookId` INTEGER PRIMARY KEY NOT NULL, " +
                    "`title` TEXT, " +
                    "`author` TEXT, " +
                    "`description` TEXT, " +
                    "`categoryId` INTEGER NOT NULL DEFAULT 0, " +
                    "`categoryName` TEXT, " +
                    "`language` TEXT, " +
                    "`epubStoragePath` TEXT, " +
                    "`epubOriginalName` TEXT, " +
                    "`epubSizeBytes` INTEGER, " +
                    "`coverImagePath` TEXT, " +
                    "`createdAt` TEXT, " +
                    "`updatedAt` TEXT, " +
                    "`seriesName` TEXT, " +
                    "`seriesIndex` INTEGER, " +
                    "`lastUpdated` INTEGER NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_books_seriesName` ON `books` (`seriesName`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_books_seriesName_seriesIndex` ON `books` (`seriesName`, `seriesIndex`)");
        }
    };

    // Migration tu version 3 -> 4 (them cac truong Local Import & Source Separation)
    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `books` ADD COLUMN `sourceType` TEXT DEFAULT 'SERVER'");
            database.execSQL("ALTER TABLE `books` ADD COLUMN `sha256Hash` TEXT");
            database.execSQL("ALTER TABLE `books` ADD COLUMN `originalFilename` TEXT");
            database.execSQL("ALTER TABLE `books` ADD COLUMN `parsedStatus` TEXT DEFAULT 'PARSED'");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_books_sha256Hash` ON `books` (`sha256Hash`)");
        }
    };

    // Migration tu version 4 -> 5 (them bang bookmarks, highlights, custom_fonts)
    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`bookId` INTEGER NOT NULL, " +
                    "`chapterIndex` INTEGER NOT NULL, " +
                    "`paragraphIndex` INTEGER NOT NULL, " +
                    "`chapterTitle` TEXT, " +
                    "`snippet` TEXT, " +
                    "`createdAt` INTEGER NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId_chapterIndex_paragraphIndex` ON `bookmarks` (`bookId`, `chapterIndex`, `paragraphIndex`)");

            database.execSQL("CREATE TABLE IF NOT EXISTS `highlights` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`bookId` INTEGER NOT NULL, " +
                    "`chapterIndex` INTEGER NOT NULL, " +
                    "`paragraphIndex` INTEGER NOT NULL, " +
                    "`charStart` INTEGER NOT NULL, " +
                    "`charEnd` INTEGER NOT NULL, " +
                    "`selectedText` TEXT, " +
                    "`colorHex` TEXT, " +
                    "`note` TEXT, " +
                    "`createdAt` INTEGER NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_highlights_bookId` ON `highlights` (`bookId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_highlights_bookId_chapterIndex` ON `highlights` (`bookId`, `chapterIndex`)");

            database.execSQL("CREATE TABLE IF NOT EXISTS `custom_fonts` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`displayName` TEXT, " +
                    "`filePath` TEXT, " +
                    "`addedAt` INTEGER NOT NULL)");
        }
    };

    // Migration tu version 5 -> 6 (them bang audiobooks cho file audio that va ttsPitch cho reading_progress)
    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `reading_progress` ADD COLUMN `ttsPitch` REAL NOT NULL DEFAULT 1.0");
            database.execSQL("CREATE TABLE IF NOT EXISTS `audiobooks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT, " +
                    "`author` TEXT, " +
                    "`uriString` TEXT, " +
                    "`filePath` TEXT, " +
                    "`format` TEXT, " +
                    "`durationMs` INTEGER NOT NULL, " +
                    "`positionMs` INTEGER NOT NULL, " +
                    "`playbackSpeed` REAL NOT NULL, " +
                    "`coverPath` TEXT, " +
                    "`addedAt` INTEGER NOT NULL, " +
                    "`lastListenedAt` INTEGER NOT NULL, " +
                    "`isFavorite` INTEGER NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobooks_uriString` ON `audiobooks` (`uriString`)");
        }
    };

    // Migration tu version 6 -> 7 (them bang translated_paragraphs cho dich de tai cho)
    static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `translated_paragraphs` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`bookId` INTEGER NOT NULL, " +
                    "`chapterIndex` INTEGER NOT NULL, " +
                    "`paragraphIndex` INTEGER NOT NULL, " +
                    "`targetLang` TEXT, " +
                    "`sourceHash` TEXT, " +
                    "`translatedText` TEXT, " +
                    "`engineName` TEXT, " +
                    "`updatedAt` INTEGER NOT NULL)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_translated_paragraphs_bookId_chapterIndex_targetLang_paragraphIndex` " +
                    "ON `translated_paragraphs` (`bookId`, `chapterIndex`, `targetLang`, `paragraphIndex`)");
        }
    };

    // Singleton pattern - dam bao chi co 1 instance duy nhat
    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                            context.getApplicationContext(),
                            AppDatabase.class,
                            "group12_reader_db")
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
