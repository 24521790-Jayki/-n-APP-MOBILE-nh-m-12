package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "translated_paragraphs",
        indices = {
                @Index(
                        value = {"bookId", "chapterIndex", "targetLang", "paragraphIndex"},
                        unique = true
                )
        }
)
public class TranslatedParagraphEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public int bookId;
    public int chapterIndex;
    public int paragraphIndex;
    public String targetLang;
    public String sourceHash;
    public String translatedText;
    public String engineName;
    public long updatedAt;

    public TranslatedParagraphEntity() {
    }

    @Ignore
    public TranslatedParagraphEntity(
            int bookId,
            int chapterIndex,
            int paragraphIndex,
            String targetLang,
            String sourceHash,
            String translatedText,
            String engineName,
            long updatedAt
    ) {
        this.bookId = bookId;
        this.chapterIndex = chapterIndex;
        this.paragraphIndex = paragraphIndex;
        this.targetLang = targetLang;
        this.sourceHash = sourceHash;
        this.translatedText = translatedText;
        this.engineName = engineName;
        this.updatedAt = updatedAt;
    }
}
