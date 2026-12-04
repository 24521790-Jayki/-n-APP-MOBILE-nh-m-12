package com.example.group12.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.group12.db.entity.BookmarkEntity;
import com.example.group12.db.entity.HighlightEntity;

import java.util.List;

@Dao
public interface AnnotationDao {

    // === Bookmarks ===

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertBookmark(BookmarkEntity bookmark);

    @Query("DELETE FROM bookmarks WHERE id = :id")
    void deleteBookmarkById(long id);

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND paragraphIndex = :paragraphIndex")
    void deleteBookmarkAt(int bookId, int chapterIndex, int paragraphIndex);

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, paragraphIndex ASC")
    LiveData<List<BookmarkEntity>> getBookmarksForBookLive(int bookId);

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, paragraphIndex ASC")
    List<BookmarkEntity> getBookmarksForBookSync(int bookId);

    @Query("SELECT COUNT(*) FROM bookmarks WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND paragraphIndex = :paragraphIndex")
    int countBookmarkAtSync(int bookId, int chapterIndex, int paragraphIndex);

    // === Highlights & Notes ===

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertHighlight(HighlightEntity highlight);

    @Query("UPDATE highlights SET note = :note WHERE id = :id")
    void updateHighlightNote(long id, String note);

    @Query("UPDATE highlights SET colorHex = :colorHex WHERE id = :id")
    void updateHighlightColor(long id, String colorHex);

    @Query("DELETE FROM highlights WHERE id = :id")
    void deleteHighlightById(long id);

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapterIndex ASC, paragraphIndex ASC, charStart ASC")
    LiveData<List<HighlightEntity>> getHighlightsForBookLive(int bookId);

    @Query("SELECT * FROM highlights WHERE bookId = :bookId AND chapterIndex = :chapterIndex ORDER BY paragraphIndex ASC, charStart ASC")
    LiveData<List<HighlightEntity>> getHighlightsForChapterLive(int bookId, int chapterIndex);

    @Query("SELECT * FROM highlights WHERE bookId = :bookId AND chapterIndex = :chapterIndex ORDER BY paragraphIndex ASC, charStart ASC")
    List<HighlightEntity> getHighlightsForChapterSync(int bookId, int chapterIndex);
}
