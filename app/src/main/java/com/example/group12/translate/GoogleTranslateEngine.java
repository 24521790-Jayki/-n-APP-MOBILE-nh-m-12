package com.example.group12.translate;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// Engine dich cuoi: Google Translate (online, khong can API key)
public class GoogleTranslateEngine implements TranslatorEngine {

    private static final String BATCH_DELIMITER = "\n|||8492|||\n";
    private static final int MAX_BATCH_RAW_CHARS = 1200;
    private static final long RETRY_429_DELAY_MS = 350L;
    private static final ExecutorService FALLBACK_POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "GoogleTranslateFallback");
        t.setDaemon(true);
        return t;
    });

    @Override
    public String name() {
        return "Google Translate";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String sourceLang = (from == null || from.trim().isEmpty()) ? "auto" : from.trim();
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                + enc(sourceLang) + "&tl=" + enc(to) + "&dt=t&q=" + enc(text);

        try {
            return executeTranslateRequest(url);
        } catch (Exception ex) {
            if (Thread.currentThread().isInterrupted() || ex instanceof InterruptedException) {
                throw ex;
            }
            String msg = ex.getMessage() != null ? ex.getMessage() : "";
            if (msg.contains("HTTP 429")) {
                Thread.sleep(RETRY_429_DELAY_MS);
                return executeTranslateRequest(url);
            }
            throw ex;
        }
    }

    private String executeTranslateRequest(String url) throws Exception {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Cancelled");
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            int code = conn.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);

            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedException("Cancelled");
                    }
                    sb.append(line);
                }
            }

            // Response dang [[["ban dich","nguyen ban",...], ...], ...]
            JSONArray root = new JSONArray(sb.toString());
            JSONArray first = root.getJSONArray(0);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < first.length(); i++) {
                JSONArray seg = first.getJSONArray(i);
                out.append(seg.getString(0));
            }
            return out.toString().trim();
        } finally {
            conn.disconnect();
        }
    }

    public List<String> translateBatch(List<String> texts, String from, String to, String apiKey) throws Exception {
        if (texts == null || texts.isEmpty()) {
            return Collections.emptyList();
        }
        if (texts.size() == 1) {
            return Collections.singletonList(translate(texts.get(0), from, to, apiKey));
        }

        // Split into safe URL-length sub-batches to avoid HTTP 414 / delimiter drops
        List<List<String>> subBatches = splitByCharBudget(texts);
        if (subBatches.size() == 1) {
            return translateSingleSubBatch(subBatches.get(0), from, to, apiKey);
        }

        List<String> allResults = new ArrayList<>(texts.size());
        for (List<String> subBatch : subBatches) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Cancelled");
            }
            allResults.addAll(translateSingleSubBatch(subBatch, from, to, apiKey));
        }
        return allResults;
    }

    private List<String> translateSingleSubBatch(
            List<String> texts,
            String from,
            String to,
            String apiKey
    ) throws Exception {
        if (texts.size() == 1) {
            return Collections.singletonList(translate(texts.get(0), from, to, apiKey));
        }

        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < texts.size(); i++) {
            if (i > 0) joined.append(BATCH_DELIMITER);
            joined.append(texts.get(i) != null ? texts.get(i) : "");
        }

        try {
            String combined = translate(joined.toString(), from, to, apiKey);
            return parseDelimitedBatch(combined, texts.size());
        } catch (Exception batchEx) {
            if (Thread.currentThread().isInterrupted() || batchEx instanceof InterruptedException) {
                throw batchEx;
            }
            String msg = batchEx.getMessage() != null ? batchEx.getMessage() : "";
            // Do not amplify rate limit or transport errors with parallel individual calls
            if (msg.contains("HTTP 429") || msg.contains("HTTP 403") || msg.contains("HTTP 5")) {
                throw batchEx;
            }
            return translateIndividuallyInParallel(texts, from, to, apiKey);
        }
    }

    private List<String> translateIndividuallyInParallel(
            List<String> texts,
            String from,
            String to,
            String apiKey
    ) throws Exception {
        List<Future<String>> futures = new ArrayList<>(texts.size());
        for (String item : texts) {
            final String safeItem = item != null ? item : "";
            futures.add(FALLBACK_POOL.submit(() -> translate(safeItem, from, to, apiKey)));
        }
        List<String> results = new ArrayList<>(texts.size());
        try {
            for (Future<String> future : futures) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("Cancelled");
                }
                results.add(future.get());
            }
            return results;
        } catch (ExecutionException ee) {
            cancelAll(futures);
            Throwable cause = ee.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new Exception(ee.getMessage(), ee);
        } catch (Exception ex) {
            cancelAll(futures);
            throw ex;
        }
    }

    private static void cancelAll(List<Future<String>> futures) {
        for (Future<String> f : futures) {
            f.cancel(true);
        }
    }

    private static List<List<String>> splitByCharBudget(List<String> texts) {
        List<List<String>> chunks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        int currentChars = 0;
        for (String item : texts) {
            String safe = item != null ? item : "";
            int addition = safe.length() + (current.isEmpty() ? 0 : BATCH_DELIMITER.length());
            if (!current.isEmpty() && currentChars + addition > MAX_BATCH_RAW_CHARS) {
                chunks.add(current);
                current = new ArrayList<>();
                currentChars = 0;
            }
            current.add(safe);
            currentChars += safe.length() + (current.size() > 1 ? BATCH_DELIMITER.length() : 0);
        }
        if (!current.isEmpty()) {
            chunks.add(current);
        }
        return chunks;
    }

    public static List<String> parseDelimitedBatch(String combined, int expectedSize) throws Exception {
        if (combined == null) {
            throw new Exception("Null batch response");
        }
        String[] parts = combined.split("\\n?\\s*\\|{2,3}\\s*8492\\s*\\|{2,3}\\s*\\n?", -1);
        if (parts.length != expectedSize) {
            throw new Exception("Delimited batch mismatch: expected " + expectedSize + ", got " + parts.length);
        }
        List<String> result = new ArrayList<>(expectedSize);
        for (String p : parts) {
            String trimmed = p.trim();
            if (trimmed.isEmpty()) {
                throw new Exception("Empty delimited batch segment");
            }
            result.add(trimmed);
        }
        return result;
    }

    private String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }
}