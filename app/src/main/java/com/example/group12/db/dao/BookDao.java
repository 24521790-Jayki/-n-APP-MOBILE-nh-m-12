package com.example.group12.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.group12.db.entity.BookEntity;

import java.util.List;

// DAO truy van thong tin sach local va server (metadata, series info, local import)
@Dao
public interface BookDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertBook(BookEntity book);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertBooks(List<BookEntity> books);

    @Update
    void updateBook(BookEntity book);

    @Query("SELECT * FROM books WHERE bookId = :bookId")
    LiveData<BookEntity> getBookLive(int bookId);

    @Query("SELECT * FROM books WHERE bookId = :bookId")
    BookEntity getBookSync(int bookId);

    @Query("SELECT * FROM books WHERE sha256Hash = :hash LIMIT 1")
    BookEntity findBySha256Sync(String hash);

    @Query("SELECT * FROM books WHERE sourceType = :sourceType ORDER BY lastUpdated DESC")
    LiveData<List<BookEntity>> getBooksBySourceTypeLive(String sourceType);

    @Query("SELECT * FROM books WHERE sourceType = :sourceType ORDER BY lastUpdated DESC")
    List<BookEntity> getBooksBySourceTypeSync(String sourceType);

    @Query("SELECT * FROM books WHERE seriesName = :seriesName ORDER BY seriesIndex ASC")
    LiveData<List<BookEntity>> getBooksInSeriesLive(String seriesName);

    @Query("SELECT * FROM books WHERE seriesName = :seriesName ORDER BY seriesIndex ASC")
    List<BookEntity> getBooksInSeriesSync(String seriesName);

    @Query("SELECT DISTINCT seriesName FROM books WHERE seriesName IS NOT NULL AND seriesName != ''")
    LiveData<List<String>> getAllSeriesNamesLive();

    @Query("SELECT DISTINCT seriesName FROM books WHERE seriesName IS NOT NULL AND seriesName != ''")
    List<String> getAllSeriesNamesSync();

    @Query("SELECT * FROM books ORDER BY lastUpdated DESC")
    LiveData<List<BookEntity>> getAllBooksLive();

    @Query("SELECT * FROM books ORDER BY lastUpdated DESC")
    List<BookEntity> getAllBooksSync();

    @Query("DELETE FROM books WHERE bookId = :bookId")
    void deleteBook(int bookId);
}
