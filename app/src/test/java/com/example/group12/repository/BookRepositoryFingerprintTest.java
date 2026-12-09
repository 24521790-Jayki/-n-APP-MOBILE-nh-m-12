package com.example.group12.repository;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BookRepositoryFingerprintTest {

    @Test
    public void buildServerEpubFingerprint_formatsPathAndSize() {
        assertEquals("uploads/abc.epub|270592",
                BookRepository.buildServerEpubFingerprint(" uploads/abc.epub ", 270592L));
        assertEquals("uploads/abc.epub|",
                BookRepository.buildServerEpubFingerprint("uploads/abc.epub", null));
        assertEquals("|460784",
                BookRepository.buildServerEpubFingerprint(null, 460784L));
        assertEquals("",
                BookRepository.buildServerEpubFingerprint("   ", 0L));
    }

    @Test
    public void isServerEpubCacheStale_detectsLocalSizeMismatchWithoutPriorFingerprint() {
        assertTrue(BookRepository.isServerEpubCacheStale(
                212282L,
                true,
                "",
                "uploads/c534.epub",
                460784L
        ));
    }

    @Test
    public void isServerEpubCacheStale_detectsPathOrSizeChangeInStoredFingerprint() {
        assertTrue(BookRepository.isServerEpubCacheStale(
                270592L,
                true,
                "uploads/old-uuid.epub|270592",
                "uploads/new-uuid.epub",
                270592L
        ));
        assertTrue(BookRepository.isServerEpubCacheStale(
                0L,
                false,
                "uploads/old-uuid.epub|270592",
                "uploads/new-uuid.epub",
                300000L
        ));
    }

    @Test
    public void isServerEpubCacheStale_returnsFalseWhenMatchingOrPartialInfo() {
        assertFalse(BookRepository.isServerEpubCacheStale(
                270592L,
                true,
                "uploads/abc.epub|270592",
                "uploads/abc.epub",
                270592L
        ));
        assertFalse(BookRepository.isServerEpubCacheStale(
                270592L,
                true,
                "uploads/abc.epub|270592",
                "uploads/abc.epub",
                null
        ));
        assertFalse(BookRepository.isServerEpubCacheStale(
                270592L,
                true,
                "",
                null,
                null
        ));
    }
}
