package com.example.group12.translate;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.TranslatedParagraphDao;
import com.example.group12.db.entity.TranslatedParagraphEntity;
import com.example.group12.model.Paragraph;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Orchestrates in-place chapter overlay translation:
 * - Auto-detects source language ("auto").
 * - Prioritizes AI API (ExternalGeminiEngine / GenerativeEngine when non-empty API key exists),
 *   falling back automatically to GoogleTranslateEngine.
 * - Loads/saves paragraph translations in Room keyed by (bookId, chapterIndex, targetLang, paragraphIndex)
 *   and validates content with SHA-256 so stale cache is automatically refreshed.
 * - Translates outward from anchorParagraphIndex in chunks of 6 for immediate viewport responsiveness.
 */
public class ChapterOverlayTranslator {

    private static final String TAG = "ChapterOverlayTrans";
    private static final int BATCH_SIZE = 6;

    public interface Listener {
        void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName);
        void onCompleted(Map<Integer, String> translations, String engineName);
        void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error);
    }

    public interface SingleParagraphCallback {
        void onSuccess(String translatedText, String engineName);
        void onFailure(String error);
    }

    private static final class BatchResult {
        final List<String> translations;
        final String engineName;

        BatchResult(List<String> translations, String engineName) {
            this.translations = translations;
            this.engineName = engineName;
        }
    }

    private final List<TranslatorEngine> engines = new ArrayList<>();
    @Nullable
    private final TranslatedParagraphDao dao;
    private final Supplier<String> apiKeySupplier;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ChapterOverlayTrans");
        t.setDaemon(true);
        return t;
    });
    private final Executor callbackExecutor;
    private final AtomicInteger generation = new AtomicInteger(0);
    @Nullable
    private volatile Future<?> activeChapterFuture;

    public ChapterOverlayTranslator(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        this.dao = AppDatabase.getInstance(appCtx).translatedParagraphDao();
        TranslatorRepository repo = new TranslatorRepository(appCtx);
        this.engines.add(new ExternalGeminiEngine(appCtx));
        this.engines.add(new GoogleTranslateEngine());
        this.apiKeySupplier = () -> repo.getApiKey(appCtx);
        Handler mainHandler = new Handler(Looper.getMainLooper());
        this.callbackExecutor = mainHandler::post;
    }

    public ChapterOverlayTranslator(
            List<TranslatorEngine> injectedEngines,
            @Nullable TranslatedParagraphDao injectedDao
    ) {
        this(injectedEngines, injectedDao, "");
    }

    public ChapterOverlayTranslator(
            List<TranslatorEngine> injectedEngines,
            @Nullable TranslatedParagraphDao injectedDao,
            @Nullable String apiKey
    ) {
        if (injectedEngines != null) {
            this.engines.addAll(injectedEngines);
        }
        this.dao = injectedDao;
        final String key = apiKey != null ? apiKey : "";
        this.apiKeySupplier = () -> key;
        this.callbackExecutor = Runnable::run;
    }

    public void cancel() {
        generation.incrementAndGet();
        Future<?> prev = activeChapterFuture;
        if (prev != null) {
            prev.cancel(true);
            activeChapterFuture = null;
        }
    }

    public void shutdown() {
        cancel();
        executor.shutdownNow();
    }

    public void translateChapter(
            int bookId,
            int chapterIndex,
            List<Paragraph> paragraphs,
            String targetLang,
            int anchorParagraphIndex,
            @Nullable Listener listener
    ) {
        final int gen = generation.incrementAndGet();
        Future<?> prev = activeChapterFuture;
        if (prev != null) {
            prev.cancel(true);
        }
        final String resolvedTarget = (targetLang == null || targetLang.trim().isEmpty()) ? "en" : targetLang.trim();
        final List<Paragraph> safeParas = paragraphs != null ? new ArrayList<>(paragraphs) : Collections.emptyList();

        activeChapterFuture = executor.submit(() -> {
            if (generation.get() != gen) return;

            List<Integer> translatableIndices = new ArrayList<>();
            for (int i = 0; i < safeParas.size(); i++) {
                Paragraph p = safeParas.get(i);
                if (isTranslatable(p)) {
                    translatableIndices.add(i);
                }
            }

            final int totalTranslatable = translatableIndices.size();
            if (totalTranslatable == 0) {
                postCallback(() -> {
                    if (generation.get() == gen && listener != null) {
                        listener.onCompleted(Collections.emptyMap(), "");
                    }
                });
                return;
            }

            Map<Integer, String> resultMap = new LinkedHashMap<>();
            String primaryEngine = "";

            // 1. Load valid cached translations from Room
            if (dao != null && bookId != -1) {
                try {
                    List<TranslatedParagraphEntity> cached =
                            dao.getChapterTranslationsSync(bookId, chapterIndex, resolvedTarget);
                    if (cached != null) {
                        Map<Integer, TranslatedParagraphEntity> byIdx = new HashMap<>();
                        for (TranslatedParagraphEntity entity : cached) {
                            byIdx.put(entity.paragraphIndex, entity);
                        }
                        for (int idx : translatableIndices) {
                            TranslatedParagraphEntity entry = byIdx.get(idx);
                            if (entry == null || entry.translatedText == null || entry.translatedText.trim().isEmpty()) {
                                continue;
                            }
                            String srcText = safeParas.get(idx).getFullText();
                            if (sha256(srcText).equals(entry.sourceHash)) {
                                resultMap.put(idx, entry.translatedText);
                                if (primaryEngine.isEmpty() && entry.engineName != null) {
                                    primaryEngine = entry.engineName;
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    logWarn("Cache read failed: " + e.getMessage());
                }
            }

            if (generation.get() != gen) return;

            List<Integer> missingIndices = new ArrayList<>();
            for (int idx : translatableIndices) {
                if (!resultMap.containsKey(idx)) {
                    missingIndices.add(idx);
                }
            }

            // Sort outward from currently visible / anchor paragraph
            final int anchor = Math.max(0, anchorParagraphIndex);
            missingIndices.sort(
                    Comparator.comparingInt((Integer idx) -> Math.abs(idx - anchor))
                            .thenComparingInt(idx -> idx)
            );

            final String cachedEngineSnapshot = primaryEngine;
            if (!resultMap.isEmpty()) {
                final Map<Integer, String> initialSnapshot = new HashMap<>(resultMap);
                final int initialCount = initialSnapshot.size();
                postCallback(() -> {
                    if (generation.get() == gen && listener != null) {
                        listener.onProgress(initialCount, totalTranslatable, initialSnapshot, cachedEngineSnapshot);
                    }
                });
            }

            if (missingIndices.isEmpty()) {
                final Map<Integer, String> doneMap = new HashMap<>(resultMap);
                postCallback(() -> {
                    if (generation.get() == gen && listener != null) {
                        listener.onCompleted(doneMap, cachedEngineSnapshot);
                    }
                });
                return;
            }

            // 2. Translate missing paragraphs in outward chunks
            String apiKey = apiKeySupplier.get();
            String lastError = null;
            String latestEngine = primaryEngine;

            for (int offset = 0; offset < missingIndices.size(); offset += BATCH_SIZE) {
                if (generation.get() != gen) return;

                int end = Math.min(offset + BATCH_SIZE, missingIndices.size());
                List<Integer> batchIndices = missingIndices.subList(offset, end);
                List<String> batchTexts = new ArrayList<>(batchIndices.size());
                for (int idx : batchIndices) {
                    batchTexts.add(safeParas.get(idx).getFullText());
                }

                try {
                    BatchResult batchResult = translateChunkWithPriority(batchTexts, resolvedTarget, apiKey);
                    if (generation.get() != gen || Thread.currentThread().isInterrupted()) return;

                    latestEngine = batchResult.engineName;
                    List<TranslatedParagraphEntity> toPersist = new ArrayList<>(batchIndices.size());
                    long now = System.currentTimeMillis();

                    for (int j = 0; j < batchIndices.size(); j++) {
                        int paraIdx = batchIndices.get(j);
                        String translated = batchResult.translations.get(j);
                        resultMap.put(paraIdx, translated);
                        if (dao != null && bookId != -1) {
                            String srcHash = sha256(batchTexts.get(j));
                            toPersist.add(new TranslatedParagraphEntity(
                                    bookId, chapterIndex, paraIdx, resolvedTarget,
                                    srcHash, translated, batchResult.engineName, now
                            ));
                        }
                    }

                    if (dao != null && bookId != -1 && !toPersist.isEmpty()) {
                        try {
                            dao.upsertAll(toPersist);
                        } catch (Exception dbEx) {
                            logWarn("Cache upsertAll failed: " + dbEx.getMessage());
                        }
                    }

                    final Map<Integer, String> snapshot = new HashMap<>(resultMap);
                    final int doneCount = snapshot.size();
                    final String engineForCb = latestEngine;
                    postCallback(() -> {
                        if (generation.get() == gen && listener != null) {
                            listener.onProgress(doneCount, totalTranslatable, snapshot, engineForCb);
                        }
                    });
                } catch (Exception ex) {
                    if (generation.get() != gen || Thread.currentThread().isInterrupted()) return;
                    logWarn("Batch translation failed: " + ex.getMessage());
                    lastError = ex.getMessage() != null ? ex.getMessage() : "Translation failed";
                }
            }

            if (generation.get() != gen) return;

            final Map<Integer, String> finalMap = new HashMap<>(resultMap);
            final int finalDone = finalMap.size();
            final String finalEngine = latestEngine;
            final String finalErr = lastError;

            postCallback(() -> {
                if (generation.get() != gen || listener == null) return;
                if (finalErr != null && finalDone < totalTranslatable) {
                    listener.onPartialOrError(finalDone, totalTranslatable, finalMap, finalErr);
                } else {
                    listener.onCompleted(finalMap, finalEngine);
                }
            });
        });
    }

    public void retranslateParagraph(
            int bookId,
            int chapterIndex,
            int paragraphIndex,
            String sourceText,
            String targetLang,
            @Nullable SingleParagraphCallback callback
    ) {
        if (sourceText == null || sourceText.trim().isEmpty()) {
            postCallback(() -> {
                if (callback != null) callback.onFailure("Empty paragraph");
            });
            return;
        }
        final String resolvedTarget = (targetLang == null || targetLang.trim().isEmpty()) ? "en" : targetLang.trim();
        executor.execute(() -> {
            try {
                String apiKey = apiKeySupplier.get();
                BatchResult res = translateChunkWithPriority(
                        Collections.singletonList(sourceText), resolvedTarget, apiKey);
                String translated = res.translations.get(0);
                if (dao != null && bookId != -1) {
                    try {
                        dao.upsert(new TranslatedParagraphEntity(
                                bookId, chapterIndex, paragraphIndex, resolvedTarget,
                                sha256(sourceText), translated, res.engineName, System.currentTimeMillis()
                        ));
                    } catch (Exception dbEx) {
                        logWarn("Single cache upsert failed: " + dbEx.getMessage());
                    }
                }
                postCallback(() -> {
                    if (callback != null) callback.onSuccess(translated, res.engineName);
                });
            } catch (Exception e) {
                String err = e.getMessage() != null ? e.getMessage() : "Translation failed";
                postCallback(() -> {
                    if (callback != null) callback.onFailure(err);
                });
            }
        });
    }

    private BatchResult translateChunkWithPriority(List<String> texts, String targetLang, String apiKey) throws Exception {
        boolean hasApiKey = apiKey != null && !apiKey.trim().isEmpty();
        Exception lastEx = null;

        // 1. Prioritize AI API engines first when API key is configured
        if (hasApiKey) {
            for (TranslatorEngine engine : engines) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("Translation cancelled");
                }
                if (!(engine instanceof GenerativeEngine)) continue;
                try {
                    List<String> out = invokeEngineBatch(engine, texts, "auto", targetLang, apiKey.trim());
                    if (out.size() == texts.size()) {
                        return new BatchResult(out, engine.name());
                    }
                } catch (Exception ex) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw ex;
                    }
                    lastEx = ex;
                    logWarn(engine.name() + " batch failed, falling back: " + ex.getMessage());
                }
            }
        }

        // 2. Fallback to non-AI engines (GoogleTranslateEngine)
        for (TranslatorEngine engine : engines) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Translation cancelled");
            }
            if (engine instanceof GenerativeEngine) continue;
            try {
                List<String> out = invokeEngineBatch(engine, texts, "auto", targetLang, apiKey);
                if (out.size() == texts.size()) {
                    return new BatchResult(out, engine.name());
                }
            } catch (Exception ex) {
                if (Thread.currentThread().isInterrupted()) {
                    throw ex;
                }
                lastEx = ex;
                logWarn(engine.name() + " fallback batch failed: " + ex.getMessage());
            }
        }

        if (lastEx != null) {
            throw lastEx;
        }
        throw new Exception("No translation engine available");
    }

    private List<String> invokeEngineBatch(
            TranslatorEngine engine,
            List<String> texts,
            String from,
            String to,
            String apiKey
    ) throws Exception {
        if (engine instanceof ExternalGeminiEngine) {
            return ((ExternalGeminiEngine) engine).translateBatch(texts, from, to, apiKey);
        }
        if (engine instanceof GoogleTranslateEngine) {
            return ((GoogleTranslateEngine) engine).translateBatch(texts, from, to, apiKey);
        }
        List<String> out = new ArrayList<>(texts.size());
        for (String text : texts) {
            String translated = engine.translate(text, from, to, apiKey);
            if (translated == null || translated.trim().isEmpty()) {
                throw new Exception("Empty translation from " + engine.name());
            }
            out.add(translated.trim());
        }
        return out;
    }

    private static boolean isTranslatable(@Nullable Paragraph p) {
        if (p == null) return false;
        String type = p.getParagraphType();
        if ("image".equals(type) || "divider".equals(type)) return false;
        String text = p.getFullText();
        return text != null && !text.trim().isEmpty();
    }

    private void postCallback(Runnable r) {
        callbackExecutor.execute(r);
    }

    private static void logWarn(String message) {
        try {
            Log.w(TAG, message);
        } catch (Throwable ignored) {
            // Safe no-op in pure JVM unit tests
        }
    }

    @NonNull
    public static String sha256(@Nullable String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest((input != null ? input : "").getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input != null ? input.hashCode() : 0);
        }
    }
}
