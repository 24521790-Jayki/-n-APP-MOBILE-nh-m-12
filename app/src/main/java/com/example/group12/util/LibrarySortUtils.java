package com.example.group12.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.group12.adapter.BookAdapter;
import com.example.group12.adapter.BookGroup;
import com.example.group12.api.Book;
import com.example.group12.db.entity.ReadingProgress;

import java.text.Collator;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Pure-Java sorting helpers for Library books and series groups.
 */
public final class LibrarySortUtils {

    private static final String[] TIMESTAMP_PATTERNS = {
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
    };

    private LibrarySortUtils() {
    }

    public static void sortBooks(
            @NonNull List<Book> books,
            int sortType,
            @Nullable Map<Integer, ReadingProgress> progressMap,
            @Nullable Map<Integer, Long> lastReadMap
    ) {
        if (books.size() <= 1) {
            return;
        }
        Collator collator = createVietnameseCollator();
        books.sort((b1, b2) -> compareBooks(b1, b2, sortType, progressMap, lastReadMap, collator));
    }

    public static void sortGroups(
            @NonNull List<BookGroup> groups,
            int sortType,
            @Nullable Map<Integer, ReadingProgress> progressMap,
            @Nullable Map<Integer, Long> lastReadMap
    ) {
        if (groups.size() <= 1) {
            return;
        }
        Collator collator = createVietnameseCollator();
        groups.sort((g1, g2) -> compareGroups(g1, g2, sortType, progressMap, lastReadMap, collator));
    }

    private static Collator createVietnameseCollator() {
        Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
        collator.setStrength(Collator.PRIMARY);
        return collator;
    }

    static int compareBooks(
            @Nullable Book b1,
            @Nullable Book b2,
            int sortType,
            @Nullable Map<Integer, ReadingProgress> progressMap,
            @Nullable Map<Integer, Long> lastReadMap,
            @NonNull Collator collator
    ) {
        if (b1 == b2) return 0;
        if (b1 == null) return 1;
        if (b2 == null) return -1;

        String title1 = trimToEmpty(b1.getTitle());
        String title2 = trimToEmpty(b2.getTitle());
        String author1 = trimToEmpty(b1.getAuthor());
        String author2 = trimToEmpty(b2.getAuthor());
        int id1 = b1.getBookID();
        int id2 = b2.getBookID();
        long created1 = getBookCreatedTimestamp(b1);
        long created2 = getBookCreatedTimestamp(b2);

        switch (sortType) {
            case BookAdapter.SORT_OLDEST:
                return compareOldest(created1, id1, title1, created2, id2, title2, collator);
            case BookAdapter.SORT_TITLE_AZ: {
                int cmp = compareTextEmptyLast(title1, title2, collator);
                if (cmp != 0) return cmp;
                cmp = compareAuthorEmptyLast(author1, author2, collator);
                if (cmp != 0) return cmp;
                return compareBookIdsDescendingForNewest(id1, id2);
            }
            case BookAdapter.SORT_AUTHOR_AZ: {
                int cmp = compareAuthorEmptyLast(author1, author2, collator);
                if (cmp != 0) return cmp;
                cmp = compareTextEmptyLast(title1, title2, collator);
                if (cmp != 0) return cmp;
                return compareBookIdsDescendingForNewest(id1, id2);
            }
            case BookAdapter.SORT_RECENT_READ: {
                long read1 = getBookLastReadTimestamp(b1, progressMap, lastReadMap);
                long read2 = getBookLastReadTimestamp(b2, progressMap, lastReadMap);
                int cmp = Long.compare(read2, read1);
                if (cmp != 0) return cmp;
                return compareNewest(created1, id1, title1, created2, id2, title2, collator);
            }
            case BookAdapter.SORT_NEWEST:
            default:
                return compareNewest(created1, id1, title1, created2, id2, title2, collator);
        }
    }

    static int compareGroups(
            @Nullable BookGroup g1,
            @Nullable BookGroup g2,
            int sortType,
            @Nullable Map<Integer, ReadingProgress> progressMap,
            @Nullable Map<Integer, Long> lastReadMap,
            @NonNull Collator collator
    ) {
        if (g1 == g2) return 0;
        if (g1 == null) return 1;
        if (g2 == null) return -1;

        String title1 = getGroupDisplayTitle(g1);
        String title2 = getGroupDisplayTitle(g2);
        String author1 = getGroupAuthor(g1);
        String author2 = getGroupAuthor(g2);
        int newestId1 = getGroupRepresentativeBookId(g1, true);
        int newestId2 = getGroupRepresentativeBookId(g2, true);
        int oldestId1 = getGroupRepresentativeBookId(g1, false);
        int oldestId2 = getGroupRepresentativeBookId(g2, false);
        long newestCreated1 = getGroupCreatedTimestamp(g1, true);
        long newestCreated2 = getGroupCreatedTimestamp(g2, true);
        long oldestCreated1 = getGroupCreatedTimestamp(g1, false);
        long oldestCreated2 = getGroupCreatedTimestamp(g2, false);

        switch (sortType) {
            case BookAdapter.SORT_OLDEST:
                return compareOldest(
                        oldestCreated1, oldestId1, title1,
                        oldestCreated2, oldestId2, title2,
                        collator
                );
            case BookAdapter.SORT_TITLE_AZ: {
                int cmp = compareTextEmptyLast(title1, title2, collator);
                if (cmp != 0) return cmp;
                cmp = compareAuthorEmptyLast(author1, author2, collator);
                if (cmp != 0) return cmp;
                return compareBookIdsDescendingForNewest(newestId1, newestId2);
            }
            case BookAdapter.SORT_AUTHOR_AZ: {
                int cmp = compareAuthorEmptyLast(author1, author2, collator);
                if (cmp != 0) return cmp;
                cmp = compareTextEmptyLast(title1, title2, collator);
                if (cmp != 0) return cmp;
                return compareBookIdsDescendingForNewest(newestId1, newestId2);
            }
            case BookAdapter.SORT_RECENT_READ: {
                long read1 = getGroupLastReadTimestamp(g1, progressMap, lastReadMap);
                long read2 = getGroupLastReadTimestamp(g2, progressMap, lastReadMap);
                int cmp = Long.compare(read2, read1);
                if (cmp != 0) return cmp;
                return compareNewest(
                        newestCreated1, newestId1, title1,
                        newestCreated2, newestId2, title2,
                        collator
                );
            }
            case BookAdapter.SORT_NEWEST:
            default:
                return compareNewest(
                        newestCreated1, newestId1, title1,
                        newestCreated2, newestId2, title2,
                        collator
                );
        }
    }

    private static int compareNewest(
            long created1, int id1, String title1,
            long created2, int id2, String title2,
            Collator collator
    ) {
        if (created1 > 0L && created2 > 0L) {
            int cmp = Long.compare(created2, created1);
            if (cmp != 0) return cmp;
        } else if (created1 != created2) {
            // Books with known timestamps rank ahead of books with missing timestamps in Newest
            return created1 > 0L ? -1 : 1;
        }
        int idCmp = compareBookIdsDescendingForNewest(id1, id2);
        if (idCmp != 0) return idCmp;
        return compareTextEmptyLast(title1, title2, collator);
    }

    private static int compareOldest(
            long created1, int id1, String title1,
            long created2, int id2, String title2,
            Collator collator
    ) {
        if (created1 > 0L && created2 > 0L) {
            int cmp = Long.compare(created1, created2);
            if (cmp != 0) return cmp;
        } else if (created1 != created2) {
            // Books without timestamps (older legacy rows) stay ahead of newly timestamped items in Oldest
            return created1 == 0L ? -1 : 1;
        }
        int idCmp = compareBookIdsAscendingForOldest(id1, id2);
        if (idCmp != 0) return idCmp;
        return compareTextEmptyLast(title1, title2, collator);
    }

    private static int compareBookIdsDescendingForNewest(int id1, int id2) {
        if (id1 < 0 && id2 < 0) {
            // LocalBookStorageManager creates negative IDs from -(currentTimeMillis % 1e8),
            // so a more negative ID was imported more recently when timestamps are absent.
            return Integer.compare(id1, id2);
        }
        return Integer.compare(id2, id1);
    }

    private static int compareBookIdsAscendingForOldest(int id1, int id2) {
        if (id1 < 0 && id2 < 0) {
            return Integer.compare(id2, id1);
        }
        return Integer.compare(id1, id2);
    }

    private static int compareTextEmptyLast(
            @NonNull String s1,
            @NonNull String s2,
            @NonNull Collator collator
    ) {
        boolean empty1 = s1.isEmpty();
        boolean empty2 = s2.isEmpty();
        if (empty1 != empty2) {
            return empty1 ? 1 : -1;
        }
        if (empty1) {
            return 0;
        }
        return collator.compare(s1, s2);
    }

    private static int compareAuthorEmptyLast(
            @NonNull String a1,
            @NonNull String a2,
            @NonNull Collator collator
    ) {
        boolean missing1 = isMissingAuthor(a1);
        boolean missing2 = isMissingAuthor(a2);
        if (missing1 != missing2) {
            return missing1 ? 1 : -1;
        }
        if (missing1) {
            return 0;
        }
        return collator.compare(a1, a2);
    }

    private static boolean isMissingAuthor(@NonNull String author) {
        return author.isEmpty()
                || "Khuyết danh".equalsIgnoreCase(author)
                || "Unknown author".equalsIgnoreCase(author)
                || "Unknown".equalsIgnoreCase(author);
    }

    @NonNull
    public static String getGroupDisplayTitle(@NonNull BookGroup group) {
        if (group.isSeries && group.seriesName != null && !group.seriesName.trim().isEmpty()) {
            return group.seriesName.trim();
        }
        if (group.representative != null && group.representative.getTitle() != null) {
            return group.representative.getTitle().trim();
        }
        return "";
    }

    @NonNull
    public static String getGroupAuthor(@NonNull BookGroup group) {
        if (group.representative != null && group.representative.getAuthor() != null) {
            return group.representative.getAuthor().trim();
        }
        for (Book volume : group.volumes) {
            if (volume != null && volume.getAuthor() != null && !volume.getAuthor().trim().isEmpty()) {
                return volume.getAuthor().trim();
            }
        }
        return "";
    }

    public static long getBookCreatedTimestamp(@Nullable Book book) {
        if (book == null) {
            return 0L;
        }
        long created = parseTimestampMillis(book.getCreatedAt());
        if (created > 0L) {
            return created;
        }
        return parseTimestampMillis(book.getUpdatedAt());
    }

    public static long getGroupCreatedTimestamp(@NonNull BookGroup group, boolean newest) {
        long best = 0L;
        if (!group.volumes.isEmpty()) {
            for (Book vol : group.volumes) {
                long ts = getBookCreatedTimestamp(vol);
                if (ts <= 0L) continue;
                if (best == 0L || (newest ? ts > best : ts < best)) {
                    best = ts;
                }
            }
        }
        if (best == 0L && group.representative != null) {
            best = getBookCreatedTimestamp(group.representative);
        }
        return best;
    }

    private static int getGroupRepresentativeBookId(@NonNull BookGroup group, boolean newest) {
        if (!group.volumes.isEmpty()) {
            int best = group.volumes.get(0).getBookID();
            for (int i = 1; i < group.volumes.size(); i++) {
                int candidate = group.volumes.get(i).getBookID();
                int cmp = newest
                        ? compareBookIdsDescendingForNewest(candidate, best)
                        : compareBookIdsAscendingForOldest(candidate, best);
                if (cmp < 0) {
                    best = candidate;
                }
            }
            return best;
        }
        return group.representative != null ? group.representative.getBookID() : 0;
    }

    public static long getBookLastReadTimestamp(
            @Nullable Book book,
            @Nullable Map<Integer, ReadingProgress> progressMap,
            @Nullable Map<Integer, Long> lastReadMap
    ) {
        if (book == null) {
            return 0L;
        }
        int bookId = book.getBookID();
        long best = 0L;
        if (lastReadMap != null) {
            Long sessionTs = lastReadMap.get(bookId);
            if (sessionTs != null && sessionTs > best) {
                best = sessionTs;
            }
        }
        if (progressMap != null) {
            ReadingProgress progress = progressMap.get(bookId);
            if (progress != null && progress.getUpdatedAt() > best) {
                best = progress.getUpdatedAt();
            }
        }
        return best;
    }

    public static long getGroupLastReadTimestamp(
            @NonNull BookGroup group,
            @Nullable Map<Integer, ReadingProgress> progressMap,
            @Nullable Map<Integer, Long> lastReadMap
    ) {
        long best = 0L;
        if (!group.volumes.isEmpty()) {
            for (Book vol : group.volumes) {
                long ts = getBookLastReadTimestamp(vol, progressMap, lastReadMap);
                if (ts > best) {
                    best = ts;
                }
            }
        }
        long repTs = getBookLastReadTimestamp(group.representative, progressMap, lastReadMap);
        return Math.max(best, repTs);
    }

    public static long parseTimestampMillis(@Nullable String raw) {
        if (raw == null) {
            return 0L;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return 0L;
        }
        if (trimmed.matches("\\d+")) {
            try {
                return Long.parseLong(trimmed);
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        try {
            return Instant.parse(trimmed).toEpochMilli();
        } catch (Exception ignored) {
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli();
        } catch (Exception ignored) {
        }
        for (String pattern : TIMESTAMP_PATTERNS) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.US);
                if (pattern.endsWith("'Z'")) {
                    sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                }
                Date parsed = sdf.parse(trimmed);
                if (parsed != null) {
                    return parsed.getTime();
                }
            } catch (ParseException ignored) {
            }
        }
        return 0L;
    }

    @NonNull
    private static String trimToEmpty(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
