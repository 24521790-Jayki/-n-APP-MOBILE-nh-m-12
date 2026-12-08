package com.example.group12.util;

import com.example.group12.adapter.BookAdapter;
import com.example.group12.adapter.BookGroup;
import com.example.group12.api.Book;
import com.example.group12.db.entity.ReadingProgress;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LibrarySortUtilsTest {

    private static Book book(int id, String title, String author, String createdAt) {
        Book b = new Book();
        b.setBookID(id);
        b.setTitle(title);
        b.setAuthor(author);
        b.setCreatedAt(createdAt);
        return b;
    }

    @Test
    public void sortGroups_newestAndOldest_respectCreatedAtAndNegativeLocalIds() {
        Book oldServer = book(5, "Old Server", "Author B", "2026-10-01T10:00:00Z");
        Book newServer = book(12, "New Server", "Author A", "2026-12-01T10:00:00Z");
        // Local book with negative ID imported most recently (epoch millis)
        Book newestLocal = book(-90001, "Newest Local", "Author C", "1796726400000");

        List<BookGroup> groups = new ArrayList<>(Arrays.asList(
                new BookGroup(oldServer),
                new BookGroup(newServer),
                new BookGroup(newestLocal)
        ));

        LibrarySortUtils.sortGroups(groups, BookAdapter.SORT_NEWEST, null, null);
        assertEquals(Arrays.asList(-90001, 12, 5), idsOfGroups(groups));

        LibrarySortUtils.sortGroups(groups, BookAdapter.SORT_OLDEST, null, null);
        assertEquals(Arrays.asList(5, 12, -90001), idsOfGroups(groups));
    }

    @Test
    public void sortGroups_newestWithoutTimestamps_fallsBackToBookIdProperly() {
        Book serverOld = book(2, "B", "A", null);
        Book serverNew = book(10, "A", "A", null);
        Book localOlder = book(-100, "C", "A", null);
        Book localNewer = book(-500, "D", "A", null);

        List<BookGroup> serverGroups = new ArrayList<>(Arrays.asList(
                new BookGroup(serverOld),
                new BookGroup(serverNew)
        ));
        LibrarySortUtils.sortGroups(serverGroups, BookAdapter.SORT_NEWEST, null, null);
        assertEquals(Arrays.asList(10, 2), idsOfGroups(serverGroups));

        LibrarySortUtils.sortGroups(serverGroups, BookAdapter.SORT_OLDEST, null, null);
        assertEquals(Arrays.asList(2, 10), idsOfGroups(serverGroups));

        List<BookGroup> localGroups = new ArrayList<>(Arrays.asList(
                new BookGroup(localOlder),
                new BookGroup(localNewer)
        ));
        LibrarySortUtils.sortGroups(localGroups, BookAdapter.SORT_NEWEST, null, null);
        assertEquals(Arrays.asList(-500, -100), idsOfGroups(localGroups));
    }

    @Test
    public void sortGroups_titleAZ_usesSeriesNameAndVietnameseCollation() {
        Book singleD = book(1, "Dế Mèn", "Tô Hoài", null);
        Book singleDd = book(2, "Đất Rừng Phương Nam", "Đoàn Giỏi", null);
        Book seriesVol = book(3, "Tập 1: Khởi đầu", "Honobu Yonezawa", null);
        seriesVol.setSeriesName("Ánh Sáng");
        BookGroup seriesGroup = new BookGroup("Ánh Sáng", seriesVol, Collections.singletonList(seriesVol));

        List<BookGroup> groups = new ArrayList<>(Arrays.asList(
                new BookGroup(singleDd),
                new BookGroup(singleD),
                seriesGroup
        ));

        LibrarySortUtils.sortGroups(groups, BookAdapter.SORT_TITLE_AZ, null, null);
        assertEquals(Arrays.asList(3, 1, 2), idsOfGroups(groups));
    }

    @Test
    public void sortGroups_authorAZ_sortsAlphabeticallyAndPlacesMissingAuthorsLast() {
        Book noAuthor = book(1, "Bí Ẩn", "", null);
        Book unknownAuthor = book(2, "Ẩn Danh", "Khuyết danh", null);
        Book authorB = book(3, "Sách 1", "Bình Nguyên", null);
        Book authorA = book(4, "Sách 2", "An Dương", null);

        List<BookGroup> groups = new ArrayList<>(Arrays.asList(
                new BookGroup(noAuthor),
                new BookGroup(authorB),
                new BookGroup(unknownAuthor),
                new BookGroup(authorA)
        ));

        LibrarySortUtils.sortGroups(groups, BookAdapter.SORT_AUTHOR_AZ, null, null);
        assertEquals(Arrays.asList(4, 3, 2, 1), idsOfGroups(groups));
    }

    @Test
    public void sortGroups_recentRead_usesProgressAndSessionTimestampsAcrossSeriesVolumes() {
        Book unreadNew = book(10, "Unread New", "Author A", "2026-12-08T10:00:00Z");
        Book unreadOld = book(2, "Unread Old", "Author B", "2026-11-01T10:00:00Z");
        Book singleRead = book(5, "Single Read", "Author C", "2026-10-01T10:00:00Z");

        Book vol1 = book(20, "Series Vol 1", "Author D", "2026-09-01T10:00:00Z");
        Book vol2 = book(21, "Series Vol 2", "Author D", "2026-09-02T10:00:00Z");
        vol1.setSeriesName("My Series");
        vol2.setSeriesName("My Series");
        BookGroup series = new BookGroup("My Series", vol1, Arrays.asList(vol1, vol2));

        Map<Integer, ReadingProgress> progressMap = new HashMap<>();
        ReadingProgress pSingle = new ReadingProgress();
        pSingle.setBookId(5);
        pSingle.setUpdatedAt(5_000L);
        progressMap.put(5, pSingle);

        Map<Integer, Long> lastReadMap = new HashMap<>();
        // Volume 2 of the series was read more recently than singleRead
        lastReadMap.put(21, 9_000L);

        List<BookGroup> groups = new ArrayList<>(Arrays.asList(
                new BookGroup(unreadOld),
                new BookGroup(singleRead),
                new BookGroup(unreadNew),
                series
        ));

        LibrarySortUtils.sortGroups(groups, BookAdapter.SORT_RECENT_READ, progressMap, lastReadMap);
        assertEquals(Arrays.asList(20, 5, 10, 2), idsOfGroups(groups));
    }

    @Test
    public void sortBooks_matchesAllSortModes() {
        Book a = book(1, "Alpha", "Zed", "2026-12-01T00:00:00Z");
        Book b = book(2, "Beta", "Amy", "2026-12-05T00:00:00Z");

        Map<Integer, Long> lastRead = new HashMap<>();
        lastRead.put(1, 100L);

        List<Book> list = new ArrayList<>(Arrays.asList(a, b));

        LibrarySortUtils.sortBooks(list, BookAdapter.SORT_NEWEST, null, lastRead);
        assertEquals(Arrays.asList(2, 1), idsOfBooks(list));

        LibrarySortUtils.sortBooks(list, BookAdapter.SORT_OLDEST, null, lastRead);
        assertEquals(Arrays.asList(1, 2), idsOfBooks(list));

        LibrarySortUtils.sortBooks(list, BookAdapter.SORT_TITLE_AZ, null, lastRead);
        assertEquals(Arrays.asList(1, 2), idsOfBooks(list));

        LibrarySortUtils.sortBooks(list, BookAdapter.SORT_AUTHOR_AZ, null, lastRead);
        assertEquals(Arrays.asList(2, 1), idsOfBooks(list));

        LibrarySortUtils.sortBooks(list, BookAdapter.SORT_RECENT_READ, null, lastRead);
        assertEquals(Arrays.asList(1, 2), idsOfBooks(list));
    }

    @Test
    public void parseTimestampMillis_parsesNumericAndIsoStrings() {
        assertEquals(1796726400000L, LibrarySortUtils.parseTimestampMillis("1796726400000"));
        long isoUtc = LibrarySortUtils.parseTimestampMillis("2026-12-08T10:00:00Z");
        long isoOffset = LibrarySortUtils.parseTimestampMillis("2026-12-08T17:00:00+07:00");
        assertTrue(isoUtc > 0L);
        assertEquals(isoUtc, isoOffset);
        assertEquals(0L, LibrarySortUtils.parseTimestampMillis(""));
        assertEquals(0L, LibrarySortUtils.parseTimestampMillis("not-a-date"));
    }

    private static List<Integer> idsOfGroups(List<BookGroup> groups) {
        List<Integer> ids = new ArrayList<>();
        for (BookGroup g : groups) {
            ids.add(g.representative.getBookID());
        }
        return ids;
    }

    private static List<Integer> idsOfBooks(List<Book> books) {
        List<Integer> ids = new ArrayList<>();
        for (Book b : books) {
            ids.add(b.getBookID());
        }
        return ids;
    }
}
