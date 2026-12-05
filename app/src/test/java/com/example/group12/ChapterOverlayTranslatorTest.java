package com.example.group12;

import com.example.group12.model.Paragraph;
import com.example.group12.translate.ChapterOverlayTranslator;
import com.example.group12.translate.ExternalGeminiEngine;
import com.example.group12.translate.GenerativeEngine;
import com.example.group12.translate.GoogleTranslateEngine;
import com.example.group12.translate.TranslatorEngine;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class ChapterOverlayTranslatorTest {

    @Test
    public void parseBatchResponse_parsesPlainAndMarkdownWrappedJsonArrays() throws Exception {
        List<String> plain = ExternalGeminiEngine.parseBatchResponse("[\"Hello\",\"World\"]", 2);
        assertEquals(Arrays.asList("Hello", "World"), plain);

        List<String> fenced = ExternalGeminiEngine.parseBatchResponse(
                "```json\n[\"First line\", \"Second line\"]\n```", 2);
        assertEquals(Arrays.asList("First line", "Second line"), fenced);
    }

    @Test(expected = Exception.class)
    public void parseBatchResponse_throwsOnSizeMismatch() throws Exception {
        ExternalGeminiEngine.parseBatchResponse("[\"Only one\"]", 2);
    }

    @Test
    public void parseDelimitedBatch_parsesExactAndSpaceTolerantDelimiters() throws Exception {
        List<String> exact = GoogleTranslateEngine.parseDelimitedBatch(
                "Alpha\n|||8492|||\nBeta\n|||8492|||\nGamma", 3);
        assertEquals(Arrays.asList("Alpha", "Beta", "Gamma"), exact);

        List<String> spaced = GoogleTranslateEngine.parseDelimitedBatch(
                "One || 8492 || Two", 2);
        assertEquals(Arrays.asList("One", "Two"), spaced);
    }

    @Test(expected = Exception.class)
    public void parseDelimitedBatch_throwsOnMismatch() throws Exception {
        GoogleTranslateEngine.parseDelimitedBatch("Single segment", 2);
    }

    @Test
    public void sha256_isDeterministicAndSensitiveToChanges() {
        String h1 = ChapterOverlayTranslator.sha256("Xin chào thế giới");
        String h2 = ChapterOverlayTranslator.sha256("Xin chào thế giới");
        String h3 = ChapterOverlayTranslator.sha256("Xin chào thế giới!");

        assertEquals(64, h1.length());
        assertEquals(h1, h2);
        assertNotEquals(h1, h3);
    }

    @Test
    public void translateChapter_prioritizesAiWhenApiKeyConfigured() throws Exception {
        AtomicInteger aiCalls = new AtomicInteger(0);
        AtomicInteger googleCalls = new AtomicInteger(0);
        AtomicReference<String> seenFrom = new AtomicReference<>();

        GenerativeEngine aiEngine = new GenerativeEngine() {
            @Override
            public String name() {
                return "OpenRouter";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) {
                aiCalls.incrementAndGet();
                seenFrom.set(from);
                return "[AI:" + to + "] " + text;
            }

            @Override
            public String ask(String prompt, String apiKey) {
                return "";
            }
        };

        TranslatorEngine fallbackEngine = new TranslatorEngine() {
            @Override
            public String name() {
                return "Google Translate";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) {
                googleCalls.incrementAndGet();
                return "[GG] " + text;
            }
        };

        ChapterOverlayTranslator translator = new ChapterOverlayTranslator(
                Arrays.asList(aiEngine, fallbackEngine), null, "sk-test-key");

        List<Paragraph> paras = Arrays.asList(
                new Paragraph("p0", 0, "First paragraph", Collections.emptyList()),
                new Paragraph("p1", 1, "https://example.com/cover.png", "cover"),
                new Paragraph("p2", 2, "Second paragraph", Collections.emptyList())
        );

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Map<Integer, String>> completedMap = new AtomicReference<>();
        AtomicReference<String> completedEngine = new AtomicReference<>();

        translator.translateChapter(1, 0, paras, "en", 0, new ChapterOverlayTranslator.Listener() {
            @Override
            public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
            }

            @Override
            public void onCompleted(Map<Integer, String> translations, String engineName) {
                completedMap.set(translations);
                completedEngine.set(engineName);
                latch.countDown();
            }

            @Override
            public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        translator.shutdown();

        assertEquals("OpenRouter", completedEngine.get());
        assertEquals(2, aiCalls.get());
        assertEquals(0, googleCalls.get());
        assertEquals("auto", seenFrom.get());
        assertEquals("[AI:en] First paragraph", completedMap.get().get(0));
        assertFalse(completedMap.get().containsKey(1));
        assertEquals("[AI:en] Second paragraph", completedMap.get().get(2));
    }

    @Test
    public void translateChapter_fallsBackToGoogleWhenAiFailsOrKeyBlank() throws Exception {
        AtomicInteger aiCalls = new AtomicInteger(0);
        AtomicInteger googleCalls = new AtomicInteger(0);

        GenerativeEngine failingAi = new GenerativeEngine() {
            @Override
            public String name() {
                return "OpenRouter";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) throws Exception {
                aiCalls.incrementAndGet();
                throw new Exception("HTTP 429");
            }

            @Override
            public String ask(String prompt, String apiKey) {
                return "";
            }
        };

        TranslatorEngine fallbackGoogle = new TranslatorEngine() {
            @Override
            public String name() {
                return "Google Translate";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) {
                googleCalls.incrementAndGet();
                return "[GG:" + to + "] " + text;
            }
        };

        // Case 1: AI configured with key, fails -> falls back to Google
        ChapterOverlayTranslator translatorWithKey = new ChapterOverlayTranslator(
                Arrays.asList(failingAi, fallbackGoogle), null, "sk-test");
        List<Paragraph> paras = Collections.singletonList(
                new Paragraph("p0", 0, "Bonjour", Collections.emptyList()));

        CountDownLatch latch1 = new CountDownLatch(1);
        AtomicReference<String> engine1 = new AtomicReference<>();
        AtomicReference<Map<Integer, String>> map1 = new AtomicReference<>();
        translatorWithKey.translateChapter(1, 0, paras, "vi", 0, new ChapterOverlayTranslator.Listener() {
            @Override
            public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
            }

            @Override
            public void onCompleted(Map<Integer, String> translations, String engineName) {
                engine1.set(engineName);
                map1.set(translations);
                latch1.countDown();
            }

            @Override
            public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                latch1.countDown();
            }
        });
        assertTrue(latch1.await(5, TimeUnit.SECONDS));
        translatorWithKey.shutdown();

        assertEquals(1, aiCalls.get());
        assertEquals(1, googleCalls.get());
        assertEquals("Google Translate", engine1.get());
        assertEquals("[GG:vi] Bonjour", map1.get().get(0));

        // Case 2: Blank API key -> skips AI directly
        aiCalls.set(0);
        googleCalls.set(0);
        ChapterOverlayTranslator translatorNoKey = new ChapterOverlayTranslator(
                Arrays.asList(failingAi, fallbackGoogle), null, "");
        CountDownLatch latch2 = new CountDownLatch(1);
        AtomicReference<String> engine2 = new AtomicReference<>();
        translatorNoKey.translateChapter(1, 0, paras, "en", 0, new ChapterOverlayTranslator.Listener() {
            @Override
            public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
            }

            @Override
            public void onCompleted(Map<Integer, String> translations, String engineName) {
                engine2.set(engineName);
                latch2.countDown();
            }

            @Override
            public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                latch2.countDown();
            }
        });
        assertTrue(latch2.await(5, TimeUnit.SECONDS));
        translatorNoKey.shutdown();

        assertEquals(0, aiCalls.get());
        assertEquals(1, googleCalls.get());
        assertEquals("Google Translate", engine2.get());
    }

    @Test
    public void translateChapter_prioritizesParagraphsOutwardFromAnchorAndSupportsCancel() throws Exception {
        List<String> translatedOrder = new CopyOnWriteArrayList<>();
        TranslatorEngine recordingEngine = new TranslatorEngine() {
            @Override
            public String name() {
                return "Google Translate";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) {
                translatedOrder.add(text);
                return "T:" + text;
            }
        };

        ChapterOverlayTranslator translator = new ChapterOverlayTranslator(
                Collections.singletonList(recordingEngine), null, "");

        List<Paragraph> paras = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            paras.add(new Paragraph("p" + i, i, "Para " + i, Collections.emptyList()));
        }

        CountDownLatch latch = new CountDownLatch(1);
        translator.translateChapter(1, 0, paras, "en", 5, new ChapterOverlayTranslator.Listener() {
            @Override
            public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
            }

            @Override
            public void onCompleted(Map<Integer, String> translations, String engineName) {
                latch.countDown();
            }

            @Override
            public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        // Anchor 5 should be translated first, followed by neighbors 4, 6, 3, 7...
        assertEquals("Para 5", translatedOrder.get(0));
        assertTrue(translatedOrder.subList(0, 6).containsAll(
                Arrays.asList("Para 5", "Para 4", "Para 6", "Para 3", "Para 7", "Para 2")));

        // Verify cancel() suppresses stale callbacks
        CountDownLatch slowStarted = new CountDownLatch(1);
        CountDownLatch releaseSlow = new CountDownLatch(1);
        AtomicBoolean staleCallbackInvoked = new AtomicBoolean(false);
        TranslatorEngine slowEngine = new TranslatorEngine() {
            @Override
            public String name() {
                return "Slow";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) throws Exception {
                slowStarted.countDown();
                releaseSlow.await(2, TimeUnit.SECONDS);
                return "Slow:" + text;
            }
        };
        ChapterOverlayTranslator cancelTester = new ChapterOverlayTranslator(
                Collections.singletonList(slowEngine), null, "");
        cancelTester.translateChapter(1, 0, Collections.singletonList(paras.get(0)), "en", 0,
                new ChapterOverlayTranslator.Listener() {
                    @Override
                    public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
                        staleCallbackInvoked.set(true);
                    }

                    @Override
                    public void onCompleted(Map<Integer, String> translations, String engineName) {
                        staleCallbackInvoked.set(true);
                    }

                    @Override
                    public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                        staleCallbackInvoked.set(true);
                    }
                });
        assertTrue(slowStarted.await(2, TimeUnit.SECONDS));
        cancelTester.cancel();
        releaseSlow.countDown();
        Thread.sleep(150);
        assertFalse(staleCallbackInvoked.get());

        translator.shutdown();
        cancelTester.shutdown();
    }

    @Test
    public void translateChapter_switchingLanguagePreemptsBlockedGenerationImmediately() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondCompleted = new CountDownLatch(1);
        AtomicReference<String> secondResult = new AtomicReference<>();

        TranslatorEngine mockEngine = new TranslatorEngine() {
            @Override
            public String name() {
                return "MockEngine";
            }

            @Override
            public String translate(String text, String from, String to, String apiKey) throws Exception {
                if ("en".equals(to)) {
                    firstStarted.countDown();
                    releaseFirst.await(10, TimeUnit.SECONDS);
                    return "EN:" + text;
                }
                return to.toUpperCase() + ":" + text;
            }
        };

        ChapterOverlayTranslator translator = new ChapterOverlayTranslator(
                Collections.singletonList(mockEngine), null, "");
        List<Paragraph> paras = Collections.singletonList(
                new Paragraph("p0", 0, "Xin chào", Collections.emptyList()));

        translator.translateChapter(1, 0, paras, "en", 0, null);
        assertTrue(firstStarted.await(2, TimeUnit.SECONDS));

        // Switch to "ja" while "en" is still blocked; must complete quickly without waiting 10s
        translator.translateChapter(1, 0, paras, "ja", 0, new ChapterOverlayTranslator.Listener() {
            @Override
            public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
            }

            @Override
            public void onCompleted(Map<Integer, String> translations, String engineName) {
                secondResult.set(translations.get(0));
                secondCompleted.countDown();
            }

            @Override
            public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                secondCompleted.countDown();
            }
        });

        assertTrue("New generation should not wait on blocked previous generation",
                secondCompleted.await(2, TimeUnit.SECONDS));
        assertEquals("JA:Xin chào", secondResult.get());

        releaseFirst.countDown();
        translator.shutdown();
    }
}
