package com.example.group12.translate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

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

        String rawJson = executeGetWithRetry(url);
        JSONArray root = new JSONArray(rawJson);
        JSONArray first = root.getJSONArray(0);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < first.length(); i++) {
            JSONArray seg = first.getJSONArray(i);
            if (!seg.isNull(0)) {
                out.append(seg.getString(0));
            }
        }
        return out.toString().trim();
    }

    public AiAnalysis analyzeDetailed(String text, String from, String to) throws Exception {
        String trimmed = text != null ? text.trim() : "";
        String sourceLang = (from == null || from.trim().isEmpty()) ? "auto" : from.trim();
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                + enc(sourceLang) + "&tl=" + enc(to)
                + "&dt=t&dt=bd&dt=md&dt=rm&q=" + enc(trimmed);

        String rawJson = executeGetWithRetry(url);
        AiAnalysis analysis = parseGoogleDictionaryJson(rawJson, trimmed);

        String effectiveSource = !analysis.detectedSourceLang.isEmpty()
                ? analysis.detectedSourceLang
                : sourceLang;
        if ("en".equalsIgnoreCase(effectiveSource) && isSingleEnglishLookupWord(trimmed)) {
            try {
                String dictUrl = "https://api.dictionaryapi.dev/api/v2/entries/en/" + enc(trimmed.toLowerCase(java.util.Locale.ROOT));
                String freeDictJson = executeGetJson(dictUrl, 4000, 5000);
                enrichFromFreeDictionaryJson(analysis, freeDictJson);
            } catch (Exception ignored) {
                // Best-effort enrichment only; Google Translate analysis remains valid.
            }
        }
        return analysis;
    }

    static boolean isSingleEnglishLookupWord(String text) {
        if (text == null) return false;
        String trimmed = text.trim();
        if (trimmed.isEmpty() || trimmed.length() > 40) return false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (!(Character.isLetter(c) || c == '-' || c == '\'')) {
                return false;
            }
        }
        return true;
    }

    public static AiAnalysis parseGoogleDictionaryJson(String rawJson, String originalQuery) {
        JsonElement rootEl = JsonParser.parseString(rawJson);
        if (!rootEl.isJsonArray()) {
            throw new IllegalArgumentException("Unexpected Google Translate JSON payload");
        }
        JsonArray root = rootEl.getAsJsonArray();
        AiAnalysis analysis = new AiAnalysis();
        analysis.engine = "Google Translate";

        StringBuilder out = new StringBuilder();
        String phonetic = "";
        JsonArray sentences = asJsonArray(root, 0);
        if (sentences != null) {
            for (int i = 0; i < sentences.size(); i++) {
                JsonArray seg = asJsonArray(sentences, i);
                if (seg == null) continue;
                String segText = asJsonString(seg, 0);
                if (!segText.isEmpty()) {
                    out.append(segText);
                }
                if (phonetic.isEmpty() && seg.size() > 3) {
                    String candidatePhonetic = asJsonString(seg, 3);
                    if (!candidatePhonetic.isEmpty() && !candidatePhonetic.equalsIgnoreCase(originalQuery)) {
                        phonetic = candidatePhonetic;
                    }
                }
            }
        }
        analysis.translation = out.toString().trim();
        if (root.size() > 2) {
            analysis.detectedSourceLang = asJsonString(root, 2);
        }

        // root[1]: Bilingual dictionary grouped by part of speech
        String queryWord = originalQuery != null ? originalQuery.trim() : "";
        JsonArray dictGroups = asJsonArray(root, 1);
        if (dictGroups != null && !queryWord.isEmpty()) {
            for (int i = 0; i < dictGroups.size(); i++) {
                JsonArray group = asJsonArray(dictGroups, i);
                if (group == null) continue;
                String pos = asJsonString(group, 0);
                JsonArray terms = asJsonArray(group, 1);
                if (terms == null || terms.isEmpty()) continue;
                List<String> meanings = new ArrayList<>();
                for (int j = 0; j < terms.size() && meanings.size() < 5; j++) {
                    String term = asJsonString(terms, j);
                    if (!term.isEmpty()) meanings.add(term);
                }
                if (!meanings.isEmpty()) {
                    DictionaryEntry entry = new DictionaryEntry();
                    entry.word = queryWord;
                    entry.phonetic = phonetic;
                    entry.type = pos;
                    entry.meaning = String.join(", ", meanings);
                    analysis.dictionary.add(entry);
                }
            }
        }

        // root[12]: Source-language definitions (when available for single words)
        JsonArray defGroups = asJsonArray(root, 12);
        if (defGroups != null) {
            List<String> defLines = new ArrayList<>();
            for (int i = 0; i < defGroups.size() && defLines.size() < 3; i++) {
                JsonArray group = asJsonArray(defGroups, i);
                if (group == null) continue;
                String pos = asJsonString(group, 0);
                JsonArray defs = asJsonArray(group, 1);
                if (defs == null || defs.isEmpty()) continue;
                JsonArray firstDef = asJsonArray(defs, 0);
                if (firstDef == null) continue;
                String defText = asJsonString(firstDef, 0);
                if (!defText.isEmpty()) {
                    defLines.add(pos.isEmpty() ? defText : ("(" + pos + ") " + defText));
                }
            }
            if (!defLines.isEmpty()) {
                analysis.explanation = String.join("\n", defLines);
            }
        }

        return analysis;
    }

    public static void enrichFromFreeDictionaryJson(AiAnalysis analysis, String rawJson) {
        if (analysis == null || rawJson == null || rawJson.trim().isEmpty()) return;
        try {
            JsonElement rootEl = JsonParser.parseString(rawJson);
            if (!rootEl.isJsonArray()) return;
            JsonArray root = rootEl.getAsJsonArray();
            if (root.isEmpty() || !root.get(0).isJsonObject()) return;
            JsonObject first = root.get(0).getAsJsonObject();

            String ipa = asObjString(first, "phonetic");
            if (ipa.isEmpty() && first.has("phonetics") && first.get("phonetics").isJsonArray()) {
                JsonArray phonetics = first.getAsJsonArray("phonetics");
                for (int i = 0; i < phonetics.size(); i++) {
                    JsonElement pEl = phonetics.get(i);
                    if (pEl.isJsonObject()) {
                        String txt = asObjString(pEl.getAsJsonObject(), "text");
                        if (!txt.isEmpty()) {
                            ipa = txt;
                            break;
                        }
                    }
                }
            }

            if (!ipa.isEmpty()) {
                for (DictionaryEntry entry : analysis.dictionary) {
                    if (entry.phonetic == null || !entry.phonetic.startsWith("/")) {
                        entry.phonetic = ipa;
                    }
                }
            }

            if (first.has("meanings") && first.get("meanings").isJsonArray()) {
                JsonArray meanings = first.getAsJsonArray("meanings");
                List<String> lines = new ArrayList<>();
                for (int i = 0; i < meanings.size() && lines.size() < 3; i++) {
                    JsonElement mEl = meanings.get(i);
                    if (!mEl.isJsonObject()) continue;
                    JsonObject m = mEl.getAsJsonObject();
                    String pos = asObjString(m, "partOfSpeech");
                    if (!m.has("definitions") || !m.get("definitions").isJsonArray()) continue;
                    JsonArray defs = m.getAsJsonArray("definitions");
                    if (defs.isEmpty() || !defs.get(0).isJsonObject()) continue;
                    JsonObject d0 = defs.get(0).getAsJsonObject();
                    String defText = asObjString(d0, "definition");
                    String example = asObjString(d0, "example");
                    if (!defText.isEmpty()) {
                        StringBuilder line = new StringBuilder();
                        if (!pos.isEmpty()) line.append('(').append(pos).append(") ");
                        line.append(defText);
                        if (!example.isEmpty()) line.append("\n  e.g. \"").append(example).append('"');
                        lines.add(line.toString());
                    }
                }
                if (!lines.isEmpty()) {
                    analysis.explanation = String.join("\n", lines);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static JsonArray asJsonArray(JsonArray arr, int idx) {
        if (arr == null || idx < 0 || idx >= arr.size()) return null;
        JsonElement el = arr.get(idx);
        return el != null && el.isJsonArray() ? el.getAsJsonArray() : null;
    }

    private static String asJsonString(JsonArray arr, int idx) {
        if (arr == null || idx < 0 || idx >= arr.size()) return "";
        JsonElement el = arr.get(idx);
        return el != null && el.isJsonPrimitive() ? el.getAsString().trim() : "";
    }

    private static String asObjString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
        JsonElement el = obj.get(key);
        return el.isJsonPrimitive() ? el.getAsString().trim() : "";
    }

    private String executeGetWithRetry(String url) throws Exception {
        try {
            return executeGetJson(url, 8000, 8000);
        } catch (Exception ex) {
            if (Thread.currentThread().isInterrupted() || ex instanceof InterruptedException) {
                throw ex;
            }
            String msg = ex.getMessage() != null ? ex.getMessage() : "";
            if (msg.contains("HTTP 429")) {
                Thread.sleep(RETRY_429_DELAY_MS);
                return executeGetJson(url, 8000, 8000);
            }
            throw ex;
        }
    }

    private String executeGetJson(String url, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Cancelled");
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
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
            return sb.toString();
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