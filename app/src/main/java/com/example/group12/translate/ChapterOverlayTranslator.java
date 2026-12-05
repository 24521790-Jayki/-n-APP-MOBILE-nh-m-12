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
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Orchestrates in-place chapter overlay translation:
 * - Auto-detects source language ("auto").
 * - Prioritizes AI API (ExternalGeminiEngine / GenerativeEngine when non-empty API key exists),
 *   with a circuit breaker cooldown on auth/quota/rate-limit/repeated failures,
 *   falling back automatically to GoogleTranslateEngine.
 * - Fails fast on repeated total failures instead of spinning through every remaining batch.
 * - Uses small initial batch (3) + dynamic viewport priority re-anchoring via updateAnchor()
 *   for fast first paint and responsive scrolling.
 */
public class ChapterOverlayTranslator {

    private static final String TAG = "ChapterOverlayTrans";
    public static final int FIRST_BATCH_SIZE = 3;
    public static final int BATCH_SIZE = 6;
    private static final int VIEWPORT_PREFETCH_RADIUS = 15;
    private static final long BACKGROUND_PACING_MS = 120L;
    private static final long AI_COOLDOWN_AUTH_MS = 5 * 60_000L;
    private static final long AI_COOLDOWN_TRANSIENT_MS = 3 * 60_000L;
    private static final int MAX_CONSECUTIVE_AI_FAILURES = 2;
    private static final int MAX_CONSECUTIVE_TOTAL_FAILURES = 2;

    public static final String ERR_KIND_AUTH = "auth";
    public static final String ERR_KIND_RATE_LIMIT = "rate_limit";
    public static final String ERR_KIND_TIMEOUT = "timeout";
    public static final String ERR_KIND_NETWORK = "network";
    public static final String ERR_KIND_OTHER = "other";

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
    private final LongSupplier timeMillisSupplier;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ChapterOverlayTrans");
        t.setDaemon(true);
        return t;
    });
    private final Executor callbackExecutor;
    private final AtomicInteger generation = new AtomicInteger(0);
    private final AtomicInteger dynamicAnchor = new AtomicInteger(0);
    private final AtomicLong aiCooldownUntilMs = new AtomicLong(0L);
    private final AtomicInteger consecutiveAiFailures = new AtomicInteger(0);
    @Nullable
    private volatile Future<?> activeChapterFuture;

    public ChapterOverlayTranslator(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        this.dao = AppDatabase.getInstance(appCtx).translatedParagraphDao();
        TranslatorRepository repo = new TranslatorRepository(appCtx);
        this.engines.add(new ExternalGeminiEngine(appCtx));
        this.engines.add(new GoogleTranslateEngine());
        this.apiKeySupplier = () -> repo.getApiKey(appCtx);
        this.timeMillisSupplier = System::currentTimeMillis;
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
        this(injectedEngines, injectedDao, apiKey, System::currentTimeMillis);
    }

    public ChapterOverlayTranslator(
            List<TranslatorEngine> injectedEngines,
            @Nullable TranslatedParagraphDao injectedDao,
            @Nullable String apiKey,
            @NonNull LongSupplier timeMillisSupplier
    ) {
        if (injectedEngines != null) {
            this.engines.addAll(injectedEngines);
        }
        this.dao = injectedDao;
        final String key = apiKey != null ? apiKey : "";
        this.apiKeySupplier = () -> key;
        this.timeMillisSupplier = timeMillisSupplier;
        this.callbackExecutor = Runnable::run;
    }

    public void updateAnchor(int paragraphIndex) {
        dynamicAnchor.set(Math.max(0, paragraphIndex));
    }

    public boolean isAiInCooldown() {
        return timeMillisSupplier.getAsLong() < aiCooldownUntilMs.get();
    }

    public void resetAiCircuitBreaker() {
        aiCooldownUntilMs.set(0L);
        consecutiveAiFailures.set(0);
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
        dynamicAnchor.set(Math.max(0, anchorParagraphIndex));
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

            List<Integer> remaining = new ArrayList<>();
            for (int idx : translatableIndices) {
                if (!resultMap.containsKey(idx)) {
                    remaining.add(idx);
                }
            }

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

            if (remaining.isEmpty()) {
                final Map<Integer, String> doneMap = new HashMap<>(resultMap);
                postCallback(() -> {
                    if (generation.get() == gen && listener != null) {
                        listener.onCompleted(doneMap, cachedEngineSnapshot);
                    }
                });
                return;
            }

            // 2. Translate missing paragraphs dynamically outward from current viewport anchor
            String apiKey = apiKeySupplier.get();
            String lastError = null;
            String latestEngine = primaryEngine;
            boolean isFirstBatch = true;
            int consecutiveTotalFailures = 0;

            while (!remaining.isEmpty()) {
                if (generation.get() != gen || Thread.currentThread().isInterrupted()) return;

                final int currentAnchor = dynamicAnchor.get();
                remaining.sort(
                        Comparator.comparingInt((Integer idx) -> Math.abs(idx - currentAnchor))
                                .thenComparingInt(idx -> idx)
                );

                int targetBatchSize = isFirstBatch ? FIRST_BATCH_SIZE : BATCH_SIZE;
                int count = Math.min(targetBatchSize, remaining.size());
                List<Integer> batchIndices = new ArrayList<>(remaining.subList(0, count));
                remaining.subList(0, count).clear();

                // Light pacing on distant background prefetch batches to avoid HTTP 429
                boolean isDistantPrefetch = !isFirstBatch
                        && Math.abs(batchIndices.get(0) - currentAnchor) > VIEWPORT_PREFETCH_RADIUS;
                isFirstBatch = false;
                if (isDistantPrefetch) {
                    try {
                        Thread.sleep(BACKGROUND_PACING_MS);
                    } catch (InterruptedException ie) {
                        return;
                    }
                    if (generation.get() != gen) return;
                }

                List<String> batchTexts = new ArrayList<>(batchIndices.size());
                for (int idx : batchIndices) {
                    batchTexts.add(safeParas.get(idx).getFullText());
                }

                try {
                    BatchResult batchResult = translateChunkWithPriority(batchTexts, resolvedTarget, apiKey);
                    if (generation.get() != gen || Thread.currentThread().isInterrupted()) return;

                    consecutiveTotalFailures = 0;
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
                    if (generation.get() != gen || Thread.currentThread().isInterrupted()
                            || ex instanceof InterruptedException) {
                        return;
                    }
                    logWarn("Batch translation failed: " + ex.getMessage());
                    lastError = ex.getMessage() != null ? ex.getMessage() : "Translation failed";
                    consecutiveTotalFailures++;
                    if (consecutiveTotalFailures >= MAX_CONSECUTIVE_TOTAL_FAILURES) {
                        logWarn("Stopping chapter translation early after " + consecutiveTotalFailures + " consecutive failures");
                        break;
                    }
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
        long now = timeMillisSupplier.getAsLong();

        // 1. Prioritize AI API engines first when API key is configured and circuit breaker is closed
        if (hasApiKey && now >= aiCooldownUntilMs.get()) {
            for (TranslatorEngine engine : engines) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("Translation cancelled");
                }
                if (!(engine instanceof GenerativeEngine)) continue;
                try {
                    List<String> out = invokeEngineBatch(engine, texts, "auto", targetLang, apiKey.trim());
                    if (out.size() == texts.size()) {
                        consecutiveAiFailures.set(0);
                        aiCooldownUntilMs.set(0L);
                        return new BatchResult(out, engine.name());
                    }
                } catch (Exception ex) {
                    if (Thread.currentThread().isInterrupted() || ex instanceof InterruptedException) {
                        throw ex;
                    }
                    lastEx = ex;
                    recordAiFailure(ex.getMessage(), now);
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
                if (Thread.currentThread().isInterrupted() || ex instanceof InterruptedException) {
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

    private void recordAiFailure(@Nullable String message, long now) {
        String kind = classifyErrorKind(message);
        if (ERR_KIND_AUTH.equals(kind)) {
            aiCooldownUntilMs.set(now + AI_COOLDOWN_AUTH_MS);
            consecutiveAiFailures.set(MAX_CONSECUTIVE_AI_FAILURES);
        } else if (ERR_KIND_RATE_LIMIT.equals(kind) || ERR_KIND_TIMEOUT.equals(kind)) {
            aiCooldownUntilMs.set(now + AI_COOLDOWN_TRANSIENT_MS);
            consecutiveAiFailures.set(MAX_CONSECUTIVE_AI_FAILURES);
        } else {
            int count = consecutiveAiFailures.incrementAndGet();
            if (count >= MAX_CONSECUTIVE_AI_FAILURES) {
                aiCooldownUntilMs.set(now + AI_COOLDOWN_TRANSIENT_MS);
            }
        }
    }

    @NonNull
    public static String classifyErrorKind(@Nullable String errorMessage) {
        if (errorMessage == null || errorMessage.trim().isEmpty()) {
            return ERR_KIND_OTHER;
        }
        String lower = errorMessage.toLowerCase(Locale.ROOT);
        if (lower.contains("401") || lower.contains("402") || lower.contains("403")
                || lower.contains("api key") || lower.contains("unauthorized")
                || lower.contains("forbidden") || lower.contains("insufficient")) {
            return ERR_KIND_AUTH;
        }
        if (lower.contains("429") || lower.contains("rate limit") || lower.contains("too many requests")) {
            return ERR_KIND_RATE_LIMIT;
        }
        if (lower.contains("timeout") || lower.contains("timed out")) {
            return ERR_KIND_TIMEOUT;
        }
        if (lower.contains("unknownhost") || lower.contains("connect")
                || lower.contains("network") || lower.contains("socket") || lower.contains("ssl")) {
            return ERR_KIND_NETWORK;
        }
        return ERR_KIND_OTHER;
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
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Translation cancelled");
            }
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
