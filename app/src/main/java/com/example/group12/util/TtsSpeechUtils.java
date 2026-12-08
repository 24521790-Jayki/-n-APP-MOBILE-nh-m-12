package com.example.group12.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java helpers for TTS utterance generation tracking, speakable-text validation,
 * and long-sentence chunking within TextToSpeech max speech input length.
 */
public final class TtsSpeechUtils {

    public static final class UtteranceSpec {
        public final int chapterIndex;
        public final int paragraphIndex;
        public final int sentenceIndex;
        public final long generation;
        public final int chunkIndex;

        public UtteranceSpec(
                int chapterIndex,
                int paragraphIndex,
                int sentenceIndex,
                long generation,
                int chunkIndex
        ) {
            this.chapterIndex = chapterIndex;
            this.paragraphIndex = paragraphIndex;
            this.sentenceIndex = sentenceIndex;
            this.generation = generation;
            this.chunkIndex = chunkIndex;
        }
    }

    private TtsSpeechUtils() {
    }

    public static String buildUtteranceId(
            int chapterIdx,
            int paraIdx,
            int sentIdx,
            long generation,
            int chunkIdx
    ) {
        return "chap_" + chapterIdx
                + "_para_" + paraIdx
                + "_sent_" + sentIdx
                + "_g_" + generation
                + "_c_" + chunkIdx;
    }

    public static UtteranceSpec parseUtteranceId(String utteranceId) {
        if (utteranceId == null || utteranceId.isEmpty()) return null;
        String[] parts = utteranceId.split("_");
        if (parts.length < 6) return null;
        if (!"chap".equals(parts[0]) || !"para".equals(parts[2]) || !"sent".equals(parts[4])) {
            return null;
        }
        try {
            int chap = Integer.parseInt(parts[1]);
            int para = Integer.parseInt(parts[3]);
            int sent = Integer.parseInt(parts[5]);
            long gen = -1L;
            int chunk = 0;
            if (parts.length >= 8 && "g".equals(parts[6])) {
                gen = Long.parseLong(parts[7]);
            }
            if (parts.length >= 10 && "c".equals(parts[8])) {
                chunk = Integer.parseInt(parts[9]);
            }
            return new UtteranceSpec(chap, para, sent, gen, chunk);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean hasSpeakableContent(String text) {
        if (text == null || text.isEmpty()) return false;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetterOrDigit(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    public static List<String> splitForMaxLength(String text, int maxLen) {
        if (text == null) return Collections.emptyList();
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return Collections.emptyList();

        int safeMax = Math.max(64, maxLen);
        if (trimmed.length() <= safeMax) {
            return Collections.singletonList(trimmed);
        }

        List<String> chunks = new ArrayList<>();
        int start = 0;
        int len = trimmed.length();

        while (start < len) {
            while (start < len && Character.isWhitespace(trimmed.charAt(start))) {
                start++;
            }
            if (start >= len) break;

            int remaining = len - start;
            if (remaining <= safeMax) {
                String tail = trimmed.substring(start).trim();
                if (!tail.isEmpty()) chunks.add(tail);
                break;
            }

            int limit = start + safeMax;
            int splitAt = findBestSplitPoint(trimmed, start, limit);
            if (splitAt <= start) {
                splitAt = limit;
            }
            String part = trimmed.substring(start, splitAt).trim();
            if (!part.isEmpty()) {
                chunks.add(part);
            }
            start = splitAt;
        }
        return chunks;
    }

    private static int findBestSplitPoint(String text, int start, int limit) {
        int minSearch = start + ((limit - start) / 3);
        for (int i = limit; i > minSearch; i--) {
            char c = text.charAt(i - 1);
            if (c == '.' || c == '!' || c == '?' || c == '…' || c == ';') {
                return i;
            }
        }
        for (int i = limit; i > minSearch; i--) {
            char c = text.charAt(i - 1);
            if (c == ',' || c == ':' || c == '—' || c == '–') {
                return i;
            }
        }
        for (int i = limit; i > start; i--) {
            if (Character.isWhitespace(text.charAt(i - 1))) {
                return i;
            }
        }
        return limit;
    }
}
