package com.example.group12;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.group12.api.ReadingHistoryRequest;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.Paragraph;
import com.example.group12.repository.BookRepository;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReadingHistorySyncTest {

    private static BookContent buildSampleBook(int bookId, int... chapterParagraphCounts) {
        List<Chapter> chapters = new ArrayList<>();
        for (int c = 0; c < chapterParagraphCounts.length; c++) {
            int count = chapterParagraphCounts[c];
            List<Paragraph> paragraphs = new ArrayList<>();
            for (int p = 0; p < count; p++) {
                paragraphs.add(new Paragraph(
                        "chap_" + c + "_para_" + p,
                        p,
                        "Paragraph " + p,
                        Collections.emptyList()
                ));
            }
            chapters.add(new Chapter(c, "Chapter " + (c + 1), paragraphs));
        }
        return new BookContent(bookId, "Sample Title", "Sample Author", chapters);
    }

    @Test
    public void calculateReadingHistoryRequest_rejectsInvalidInputs() {
        BookContent validBook = buildSampleBook(10, 4, 6);

        assertNull(BookRepository.calculateReadingHistoryRequest(0, 0, 0, validBook));
        assertNull(BookRepository.calculateReadingHistoryRequest(-5, 0, 0, validBook));
        assertNull(BookRepository.calculateReadingHistoryRequest(10, 0, 0, null));
        assertNull(BookRepository.calculateReadingHistoryRequest(10, -1, 0, validBook));
        assertNull(BookRepository.calculateReadingHistoryRequest(10, 2, 0, validBook));

        BookContent emptyChapterBook = buildSampleBook(10, 3, 0);
        assertNull(BookRepository.calculateReadingHistoryRequest(10, 0, 0, emptyChapterBook));
    }

    @Test
    public void calculateReadingHistoryRequest_computesPositionAndPercent() {
        BookContent book = buildSampleBook(42, 4, 6); // 10 paragraphs total

        ReadingHistoryRequest start = BookRepository.calculateReadingHistoryRequest(42, 0, 0, book);
        assertNotNull(start);
        assertEquals(42, start.getBookID());
        assertEquals(0L, start.getLastReadPosition());
        assertEquals(0.0, start.getProgressPercent(), 0.001);

        ReadingHistoryRequest middle = BookRepository.calculateReadingHistoryRequest(42, 1, 2, book);
        assertNotNull(middle);
        assertEquals(6L, middle.getLastReadPosition()); // 4 from ch0 + 2
        assertEquals(60.0, middle.getProgressPercent(), 0.001);

        ReadingHistoryRequest clampedEnd = BookRepository.calculateReadingHistoryRequest(42, 1, 99, book);
        assertNotNull(clampedEnd);
        assertEquals(9L, clampedEnd.getLastReadPosition()); // 4 + min(99, 5)
        assertEquals(90.0, clampedEnd.getProgressPercent(), 0.001);
    }

    @Test
    public void readingHistoryRequest_serializesExpectedJsonKeys() {
        ReadingHistoryRequest request = new ReadingHistoryRequest(15, 27L, 33.33);
        String json = new Gson().toJson(request);
        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();

        assertEquals(15, obj.get("BookID").getAsInt());
        assertEquals(27L, obj.get("LastReadPosition").getAsLong());
        assertEquals(33.33, obj.get("ProgressPercent").getAsDouble(), 0.001);
    }
}
