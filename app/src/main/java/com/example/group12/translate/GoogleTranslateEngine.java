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

// Engine dich cuoi: Google Translate (online, khong can API key)
public class GoogleTranslateEngine implements TranslatorEngine {

    private static final String BATCH_DELIMITER = "\n|||8492|||\n";

    @Override
    public String name() {
        return "Google Translate";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String sourceLang = (from == null || from.trim().isEmpty()) ? "auto" : from.trim();
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                + enc(sourceLang) + "&tl=" + enc(to) + "&dt=t&q=" + enc(text);

        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        int code = conn.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);

        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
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
    }

    public List<String> translateBatch(List<String> texts, String from, String to, String apiKey) throws Exception {
        if (texts == null || texts.isEmpty()) {
            return Collections.emptyList();
        }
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
            // Fallback to sequential per-paragraph translation if Google alters delimiter
            List<String> individual = new ArrayList<>(texts.size());
            for (String item : texts) {
                individual.add(translate(item != null ? item : "", from, to, apiKey));
            }
            return individual;
        }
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