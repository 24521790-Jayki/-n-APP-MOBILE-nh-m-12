package com.example.group12;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.Paragraph;
import com.example.group12.ui.reader.BookSearchBottomSheet;
import com.example.group12.util.SearchHistoryStore;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class BookSearchTest {

    @Test
    public void searchContent_findsMatchesWithAccurateSnippetIndices() {
        BookContent content = new BookContent();
        Chapter ch1 = new Chapter(0, "Chương 1", Arrays.asList(
                new Paragraph("c0_p0", 0, "Đây là đoạn mở đầu không có từ khóa.", Collections.emptyList()),
                new Paragraph("c0_p1", 1, "Nhân vật chính bước vào khu rừng bí ẩn dưới ánh trăng sáng.", Collections.emptyList())
        ));
        Chapter ch2 = new Chapter(1, "Chương 2", Collections.singletonList(
                new Paragraph("c1_p0", 0, "ÁNH TRĂNG chiếu rọi qua tán lá cổ thụ rất đẹp.", Collections.emptyList())
        ));
        content.setChapters(Arrays.asList(ch1, ch2));

        List<BookSearchBottomSheet.SearchHit> hits = BookSearchBottomSheet.searchContent(content, "ánh trăng", 10);

        assertEquals(2, hits.size());

        BookSearchBottomSheet.SearchHit h1 = hits.get(0);
        assertEquals(0, h1.chapterIndex);
        assertEquals(1, h1.paragraphIndex);
        assertEquals("ánh trăng",
                h1.snippet.substring(h1.matchStartInSnippet, h1.matchStartInSnippet + h1.matchLength).toLowerCase());

        BookSearchBottomSheet.SearchHit h2 = hits.get(1);
        assertEquals(1, h2.chapterIndex);
        assertEquals(0, h2.paragraphIndex);
        assertEquals("ánh trăng",
                h2.snippet.substring(h2.matchStartInSnippet, h2.matchStartInSnippet + h2.matchLength).toLowerCase());
    }

    @Test
    public void searchContent_respectsMaxHitsLimit() {
        BookContent content = new BookContent();
        Chapter ch = new Chapter(0, "Ch 1", Arrays.asList(
                new Paragraph("c0_p0", 0, "hello world 1", Collections.emptyList()),
                new Paragraph("c0_p1", 1, "hello world 2", Collections.emptyList()),
                new Paragraph("c0_p2", 2, "hello world 3", Collections.emptyList())
        ));
        content.setChapters(Collections.singletonList(ch));

        List<BookSearchBottomSheet.SearchHit> hits = BookSearchBottomSheet.searchContent(content, "hello", 2);
        assertEquals(2, hits.size());
    }

    @Test
    public void searchHistoryStore_mergesDeduplicatesAndCapsItems() {
        List<String> initial = Arrays.asList("Hyouka", "1LDK", "Arifureta");
        List<String> updated = SearchHistoryStore.mergeQuery(initial, "  hyouka  ", 10);
        assertEquals(Arrays.asList("hyouka", "1LDK", "Arifureta"), updated);

        List<String> ignoredBlank = SearchHistoryStore.mergeQuery(updated, "   ", 10);
        assertEquals(Arrays.asList("hyouka", "1LDK", "Arifureta"), ignoredBlank);

        List<String> capped = SearchHistoryStore.mergeQuery(Arrays.asList("a", "b", "c"), "d", 3);
        assertEquals(Arrays.asList("d", "a", "b"), capped);

        String json = SearchHistoryStore.serialize(updated);
        assertEquals(updated, SearchHistoryStore.deserialize(json));
    }
}
