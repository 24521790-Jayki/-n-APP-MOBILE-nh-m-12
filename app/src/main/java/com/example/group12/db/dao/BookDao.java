package com.example.group12.db.dao;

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

    @Update
    void updateBook(BookEntity book);

    @Query("SELECT * FROM books WHERE bookId = :bookId")
    BookEntity getBookSync(int bookId);

    @Query("SELECT * FROM books WHERE sha256Hash = :hash LIMIT 1")
    BookEntity findBySha256Sync(String hash);

    @Query("SELECT * FROM books ORDER BY lastUpdated DESC")
    List<BookEntity> getAllBooksSync();

    @Query("DELETE FROM books WHERE bookId = :bookId")
    void deleteBook(int bookId);
}
