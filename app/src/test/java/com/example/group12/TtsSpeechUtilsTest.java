package com.example.group12;

import com.example.group12.util.TtsSpeechUtils;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TtsSpeechUtilsTest {

    @Test
    public void buildAndParseUtteranceId_roundTripsGenerationAndChunk() {
        String id = TtsSpeechUtils.buildUtteranceId(3, 14, 5, 42L, 2);
        assertEquals("chap_3_para_14_sent_5_g_42_c_2", id);

        TtsSpeechUtils.UtteranceSpec spec = TtsSpeechUtils.parseUtteranceId(id);
        assertNotNull(spec);
        assertEquals(3, spec.chapterIndex);
        assertEquals(14, spec.paragraphIndex);
        assertEquals(5, spec.sentenceIndex);
        assertEquals(42L, spec.generation);
        assertEquals(2, spec.chunkIndex);
    }

    @Test
    public void parseUtteranceId_handlesLegacyAndMalformedIds() {
        TtsSpeechUtils.UtteranceSpec legacy = TtsSpeechUtils.parseUtteranceId("chap_1_para_2_sent_3");
        assertNotNull(legacy);
        assertEquals(1, legacy.chapterIndex);
        assertEquals(2, legacy.paragraphIndex);
        assertEquals(3, legacy.sentenceIndex);
        assertEquals(-1L, legacy.generation);
        assertEquals(0, legacy.chunkIndex);

        assertNull(TtsSpeechUtils.parseUtteranceId(null));
        assertNull(TtsSpeechUtils.parseUtteranceId("restore"));
        assertNull(TtsSpeechUtils.parseUtteranceId("chap_x_para_0_sent_0_g_1_c_0"));
    }

    @Test
    public void hasSpeakableContent_filtersWhitespaceAndPunctuationOnly() {
        assertFalse(TtsSpeechUtils.hasSpeakableContent(null));
        assertFalse(TtsSpeechUtils.hasSpeakableContent(""));
        assertFalse(TtsSpeechUtils.hasSpeakableContent("   \n\t "));
        assertFalse(TtsSpeechUtils.hasSpeakableContent("..."));
        assertFalse(TtsSpeechUtils.hasSpeakableContent("* * * — —"));

        assertTrue(TtsSpeechUtils.hasSpeakableContent("1."));
        assertTrue(TtsSpeechUtils.hasSpeakableContent("À!"));
        assertTrue(TtsSpeechUtils.hasSpeakableContent("Xin chào thế giới."));
    }

    @Test
    public void splitForMaxLength_preservesAllWordsWithinLimit() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            sb.append("Câu số ").append(i + 1).append(" có nội dung khá dài, ");
        }
        sb.append("và đây là phần kết thúc.");

        List<String> chunks = TtsSpeechUtils.splitForMaxLength(sb.toString(), 120);
        assertTrue(chunks.size() > 3);
        for (String chunk : chunks) {
            assertFalse(chunk.isEmpty());
            assertTrue("Chunk exceeded max length: " + chunk.length(), chunk.length() <= 120);
        }

        String rejoined = String.join(" ", chunks);
        assertTrue(rejoined.contains("Câu số 1"));
        assertTrue(rejoined.contains("Câu số 30"));
        assertTrue(rejoined.contains("phần kết thúc."));
    }
}
