package com.example.group12.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class LanguageManagerTest {

    @Test
    public void normalizeLanguageCode_defaultsToVietnamese() {
        assertEquals(LanguageManager.LANG_VI, LanguageManager.normalizeLanguageCode(null));
        assertEquals(LanguageManager.LANG_VI, LanguageManager.normalizeLanguageCode(""));
        assertEquals(LanguageManager.LANG_VI, LanguageManager.normalizeLanguageCode("vi"));
        assertEquals(LanguageManager.LANG_VI, LanguageManager.normalizeLanguageCode("vi-VN"));
        assertEquals(LanguageManager.LANG_VI, LanguageManager.normalizeLanguageCode("fr"));
    }

    @Test
    public void normalizeLanguageCode_recognizesEnglishTags() {
        assertEquals(LanguageManager.LANG_EN, LanguageManager.normalizeLanguageCode("en"));
        assertEquals(LanguageManager.LANG_EN, LanguageManager.normalizeLanguageCode("EN"));
        assertEquals(LanguageManager.LANG_EN, LanguageManager.normalizeLanguageCode("en-US"));
        assertEquals(LanguageManager.LANG_EN, LanguageManager.normalizeLanguageCode("en_GB"));
    }

    @Test
    public void getDisplayName_returnsExpectedLabels() {
        assertEquals("Tiếng Việt", LanguageManager.getDisplayName(LanguageManager.LANG_VI));
        assertEquals("English", LanguageManager.getDisplayName(LanguageManager.LANG_EN));
        assertEquals("English", LanguageManager.getDisplayName("en-US"));
        assertEquals("Tiếng Việt", LanguageManager.getDisplayName(null));
    }
}
