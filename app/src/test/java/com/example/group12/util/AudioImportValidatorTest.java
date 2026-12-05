package com.example.group12.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AudioImportValidatorTest {

    @Test
    public void isSupportedAudioCandidate_acceptsValidAudioFormats() {
        assertTrue(AudioImportValidator.isSupportedAudioCandidate("audio/mpeg", "chapter1.mp3"));
        assertTrue(AudioImportValidator.isSupportedAudioCandidate("application/ogg", "book.ogg"));
        assertTrue(AudioImportValidator.isSupportedAudioCandidate("application/octet-stream", "book.m4b"));
        assertTrue(AudioImportValidator.isSupportedAudioCandidate(null, "novel.FLAC"));
    }

    @Test
    public void isSupportedAudioCandidate_rejectsNonAudioFiles() {
        assertFalse(AudioImportValidator.isSupportedAudioCandidate("application/pdf", "document.pdf"));
        assertFalse(AudioImportValidator.isSupportedAudioCandidate("image/png", "cover.png"));
        assertFalse(AudioImportValidator.isSupportedAudioCandidate("application/octet-stream", "archive.zip"));
        assertFalse(AudioImportValidator.isSupportedAudioCandidate("", "unknown"));
    }

    @Test
    public void isValidAudioMetadata_requiresPositiveDurationAndAudioTrack() {
        assertTrue(AudioImportValidator.isValidAudioMetadata("yes", 180_000L));
        assertTrue(AudioImportValidator.isValidAudioMetadata(null, 45_000L));
        assertFalse(AudioImportValidator.isValidAudioMetadata("yes", 0L));
        assertFalse(AudioImportValidator.isValidAudioMetadata("yes", -100L));
        assertFalse(AudioImportValidator.isValidAudioMetadata("no", 180_000L));
    }

    @Test
    public void isShortAudioTrack_detectsTracksUnderFiveMinutes() {
        assertTrue(AudioImportValidator.isShortAudioTrack(215_000L));
        assertFalse(AudioImportValidator.isShortAudioTrack(5L * 60_000L));
        assertFalse(AudioImportValidator.isShortAudioTrack(30L * 60_000L));
        assertFalse(AudioImportValidator.isShortAudioTrack(0L));
    }

    @Test
    public void formatShortTime_formatsMinutesAndHours() {
        assertEquals("03:35", AudioImportValidator.formatShortTime(215_000L));
        assertEquals("1:05:09", AudioImportValidator.formatShortTime(3_909_000L));
    }
}
