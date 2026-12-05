package com.example.group12.db.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.group12.db.entity.TranslatedParagraphEntity;

import java.util.List;

@Dao
public interface TranslatedParagraphDao {

    @Query("SELECT * FROM translated_paragraphs " +
            "WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND targetLang = :targetLang " +
            "ORDER BY paragraphIndex ASC")
    List<TranslatedParagraphEntity> getChapterTranslationsSync(
            int bookId,
            int chapterIndex,
            String targetLang
    );

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(TranslatedParagraphEntity entity);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertAll(List<TranslatedParagraphEntity> entities);

    @Query("DELETE FROM translated_paragraphs " +
            "WHERE bookId = :bookId AND chapterIndex = :chapterIndex " +
            "AND targetLang = :targetLang AND paragraphIndex = :paragraphIndex")
    void deleteParagraph(int bookId, int chapterIndex, int paragraphIndex, String targetLang);

    @Query("DELETE FROM translated_paragraphs " +
            "WHERE bookId = :bookId AND chapterIndex = :chapterIndex AND targetLang = :targetLang")
    void clearChapter(int bookId, int chapterIndex, String targetLang);
}
