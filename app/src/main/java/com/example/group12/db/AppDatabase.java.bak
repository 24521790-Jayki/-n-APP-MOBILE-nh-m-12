package com.example.group12.db;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.group12.db.dao.ReadingProgressDao;
import com.example.group12.db.dao.ReadingSessionDao;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.db.entity.ReadingSession;

// Room database chinh cua ung dung - luu tien do doc va du lieu offline
@Database(entities = {ReadingProgress.class, ReadingSession.class}, version = 2, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase INSTANCE;

    public abstract ReadingProgressDao readingProgressDao();
    public abstract ReadingSessionDao readingSessionDao();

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
            // Them unique index con thieu cho bang reading_progress (entity moi khai bao @Index(unique=true) tren bookId)
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_progress_bookId` ON `reading_progress` (`bookId`)");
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
                            .addMigrations(MIGRATION_1_2)
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
