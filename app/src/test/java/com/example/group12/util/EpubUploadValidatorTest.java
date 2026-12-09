package com.example.group12.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EpubUploadValidatorTest {

    @Test
    public void isAdminRole_acceptsAdminCaseInsensitiveWithWhitespace() {
        assertTrue(EpubUploadValidator.isAdminRole("admin"));
        assertTrue(EpubUploadValidator.isAdminRole("ADMIN"));
        assertTrue(EpubUploadValidator.isAdminRole("  Admin  "));
    }

    @Test
    public void isAdminRole_rejectsNonAdminAndEmpty() {
        assertFalse(EpubUploadValidator.isAdminRole("user"));
        assertFalse(EpubUploadValidator.isAdminRole("reader"));
        assertFalse(EpubUploadValidator.isAdminRole(""));
        assertFalse(EpubUploadValidator.isAdminRole("   "));
        assertFalse(EpubUploadValidator.isAdminRole(null));
    }

    @Test
    public void isValidEpubFilename_checksExtensionAndNonEmptyBaseName() {
        assertTrue(EpubUploadValidator.isValidEpubFilename("story.epub"));
        assertTrue(EpubUploadValidator.isValidEpubFilename("  My Novel.EPUB  "));
        assertFalse(EpubUploadValidator.isValidEpubFilename(".epub"));
        assertFalse(EpubUploadValidator.isValidEpubFilename("story.pdf"));
        assertFalse(EpubUploadValidator.isValidEpubFilename(""));
        assertFalse(EpubUploadValidator.isValidEpubFilename(null));
    }

    @Test
    public void isValidEpubSize_enforcesPositiveAnd900KbLimit() {
        assertFalse(EpubUploadValidator.isValidEpubSize(0L));
        assertFalse(EpubUploadValidator.isValidEpubSize(-10L));
        assertTrue(EpubUploadValidator.isValidEpubSize(1L));
        assertTrue(EpubUploadValidator.isValidEpubSize(EpubUploadValidator.MAX_EPUB_SIZE_BYTES));
        assertFalse(EpubUploadValidator.isValidEpubSize(EpubUploadValidator.MAX_EPUB_SIZE_BYTES + 1L));
    }

    @Test
    public void isZipMagicHeader_checksPkSignature() {
        assertTrue(EpubUploadValidator.isZipMagicHeader(new byte[]{0x50, 0x4B, 0x03, 0x04}, 4));
        assertFalse(EpubUploadValidator.isZipMagicHeader(new byte[]{0x50, 0x4B, 0x03}, 3));
        assertFalse(EpubUploadValidator.isZipMagicHeader(new byte[]{0x25, 0x50, 0x44, 0x46}, 4));
        assertFalse(EpubUploadValidator.isZipMagicHeader(null, 4));
    }

    @Test
    public void stripEpubExtension_removesLastExtensionSafely() {
        assertEquals("Truyen Kieu", EpubUploadValidator.stripEpubExtension("  Truyen Kieu.epub  "));
        assertEquals("a.b", EpubUploadValidator.stripEpubExtension("a.b.epub"));
        assertEquals("plain", EpubUploadValidator.stripEpubExtension("plain"));
        assertEquals("", EpubUploadValidator.stripEpubExtension(null));
    }

    @Test
    public void sanitizeFilename_replacesIllegalCharsAndEnsuresEpubExtension() {
        assertEquals("book.epub", EpubUploadValidator.sanitizeFilename(null));
        assertEquals("book.epub", EpubUploadValidator.sanitizeFilename("   "));
        assertEquals("my_story_v1.epub", EpubUploadValidator.sanitizeFilename("my/story:v1"));
        assertEquals("novel.epub", EpubUploadValidator.sanitizeFilename("novel.EPUB"));
    }

    @Test
    public void formatSizeKb_formatsReadableKb() {
        assertEquals("0 KB", EpubUploadValidator.formatSizeKb(0L));
        assertEquals("1 KB", EpubUploadValidator.formatSizeKb(120L));
        assertEquals("900 KB", EpubUploadValidator.formatSizeKb(EpubUploadValidator.MAX_EPUB_SIZE_BYTES));
    }

    @Test
    public void extractServerErrorMessage_parsesJsonMessageSafely() {
        assertEquals("File EPUB qua lon",
                EpubUploadValidator.extractServerErrorMessage("{\"success\":false,\"message\":\"File EPUB qua lon\"}"));
        assertNull(EpubUploadValidator.extractServerErrorMessage("{\"success\":false}"));
        assertNull(EpubUploadValidator.extractServerErrorMessage("not-json"));
        assertNull(EpubUploadValidator.extractServerErrorMessage("   "));
        assertNull(EpubUploadValidator.extractServerErrorMessage(null));
    }
}
