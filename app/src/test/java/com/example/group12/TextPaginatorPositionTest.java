package com.example.group12;

import com.example.group12.ui.reader.TextPaginator;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class TextPaginatorPositionTest {

    @Test
    public void findPageIndexForPosition_resolvesMultiPageParagraphBySentenceOffset() {
        // Paragraph 0 spans page 0 only (0..100)
        // Paragraph 1 is long and spans page 0 (0..50), page 1 (50..200), and page 2 (200..350)
        // Paragraph 2 is on page 2 (0..80)
        TextPaginator.PageItem page0 = new TextPaginator.PageItem(
                0, 0, 1,
                Arrays.asList(
                        new TextPaginator.PageSlice(0, "body", "p0", false, 0, 100, false),
                        new TextPaginator.PageSlice(1, "body", "p1_part1", false, 0, 50, false)
                )
        );
        TextPaginator.PageItem page1 = new TextPaginator.PageItem(
                1, 1, 1,
                Collections.singletonList(
                        new TextPaginator.PageSlice(1, "body", "p1_part2", true, 50, 200, false)
                )
        );
        TextPaginator.PageItem page2 = new TextPaginator.PageItem(
                2, 1, 2,
                Arrays.asList(
                        new TextPaginator.PageSlice(1, "body", "p1_part3", true, 200, 350, false),
                        new TextPaginator.PageSlice(2, "body", "p2", false, 0, 80, false)
                )
        );

        List<TextPaginator.PageItem> pages = Arrays.asList(page0, page1, page2);

        assertEquals(0, TextPaginator.findPageIndexForPosition(pages, 0, 10));
        assertEquals(0, TextPaginator.findPageIndexForPosition(pages, 1, 0));
        assertEquals(0, TextPaginator.findPageIndexForPosition(pages, 1, 49));
        assertEquals(1, TextPaginator.findPageIndexForPosition(pages, 1, 50));
        assertEquals(1, TextPaginator.findPageIndexForPosition(pages, 1, 150));
        assertEquals(2, TextPaginator.findPageIndexForPosition(pages, 1, 200));
        assertEquals(2, TextPaginator.findPageIndexForPosition(pages, 1, 320));
        assertEquals(2, TextPaginator.findPageIndexForPosition(pages, 2, 15));

        // Negative charStart resolves first page containing the paragraph
        assertEquals(0, TextPaginator.findPageIndexForPosition(pages, 1, -1));
    }

    @Test
    public void findPageIndexForPosition_handlesTranslatedOverrideAndMissingParagraph() {
        TextPaginator.PageItem page0 = new TextPaginator.PageItem(
                0, 0, 0,
                Collections.singletonList(
                        new TextPaginator.PageSlice(0, "body", "translated", false, 0, 10, true)
                )
        );
        TextPaginator.PageItem page1 = new TextPaginator.PageItem(
                1, 2, 2,
                Collections.singletonList(
                        new TextPaginator.PageSlice(2, "body", "p2", false, 0, 40, false)
                )
        );

        List<TextPaginator.PageItem> pages = Arrays.asList(page0, page1);

        // Translated slice returns first matching page regardless of original charStart
        assertEquals(0, TextPaginator.findPageIndexForPosition(pages, 0, 250));
        // Skipped/empty paragraph 1 falls back to next available page (page 1)
        assertEquals(1, TextPaginator.findPageIndexForPosition(pages, 1, 0));
        // Empty pages list returns 0 safely
        assertEquals(0, TextPaginator.findPageIndexForPosition(Collections.emptyList(), 3, 0));
    }
}
