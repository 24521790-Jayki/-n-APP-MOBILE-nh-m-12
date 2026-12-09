package com.example.group12.translate;

import android.content.Context;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

// Engine AI truc tuyen co dinh:
// - Nha cung cap: OpenRouter (openrouter.ai)
// - Model co dinh: nvidia/nemotron-3-ultra-550b-a55b:free
public class ExternalGeminiEngine implements GenerativeEngine {

    public static final String FIXED_PROVIDER = "openrouter";
    public static final String FIXED_MODEL = "nvidia/nemotron-3-ultra-550b-a55b:free";
    private static final String OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions";

    public ExternalGeminiEngine(Context ctx) {
        // Giu constructor tuong thich voi TranslatorRepository
    }

    @Override
    public String name() {
        return "OpenRouter";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String sourceDesc = (from == null || from.trim().isEmpty() || "auto".equalsIgnoreCase(from.trim()))
                ? "ngôn ngữ gốc (tự phát hiện)"
                : langName(from);
        String prompt = "Bạn là trợ lý dịch sách văn học. Hãy tự phát hiện ngôn ngữ nguồn nếu cần và dịch đoạn văn sau từ "
                + sourceDesc + " sang " + langName(to)
                + " một cách tự nhiên, sát nghĩa, giữ nguyên sắc thái văn phong. Chỉ trả về bản dịch, không thêm giải thích:\n\n"
                + text;
        return generate(null, prompt, apiKey);
    }

    public List<String> translateBatch(List<String> texts, String from, String to, String apiKey) throws Exception {
        if (texts == null || texts.isEmpty()) {
            return Collections.emptyList();
        }
        if (texts.size() == 1) {
            String single = translate(texts.get(0), from, to, apiKey);
            return Collections.singletonList(single);
        }

        JsonArray inputArr = new JsonArray();
        for (String t : texts) {
            inputArr.add(t != null ? t : "");
        }

        String sourceDesc = (from == null || from.trim().isEmpty() || "auto".equalsIgnoreCase(from.trim()))
                ? "tự phát hiện ngôn ngữ nguồn"
                : langName(from);
        String prompt = "Bạn là trợ lý dịch sách văn học chuyên nghiệp. "
                + "Hãy dịch từng phần tử trong mảng JSON sau (" + sourceDesc + ") sang " + langName(to) + ".\n"
                + "QUY TẮC BẮT BUỘC:\n"
                + "- Trả về DUY NHẤT một mảng JSON gồm đúng " + texts.size() + " chuỗi theo đúng thứ tự.\n"
                + "- Không thêm markdown, không giải thích, không gộp hay tách phần tử.\n"
                + "- Giữ nguyên tên riêng hợp lý và văn phong tự nhiên.\n\n"
                + inputArr.toString();

        String raw = generate(null, prompt, apiKey);
        return parseBatchResponse(raw, texts.size());
    }

    public static List<String> parseBatchResponse(String raw, int expectedSize) throws Exception {
        if (raw == null || raw.trim().isEmpty()) {
            throw new Exception("Empty AI batch response");
        }
        String trimmed = raw.trim();
        int start = trimmed.indexOf('[');
        int end = trimmed.lastIndexOf(']');
        if (start < 0 || end <= start) {
            throw new Exception("AI batch response is not a JSON array");
        }
        String jsonSlice = trimmed.substring(start, end + 1);
        JsonElement parsed = JsonParser.parseString(jsonSlice);
        if (!parsed.isJsonArray()) {
            throw new Exception("AI batch response is not a JSON array");
        }
        JsonArray arr = parsed.getAsJsonArray();
        if (arr.size() != expectedSize) {
            throw new Exception("Batch size mismatch: expected " + expectedSize + ", got " + arr.size());
        }
        List<String> result = new ArrayList<>(expectedSize);
        for (int i = 0; i < expectedSize; i++) {
            JsonElement elem = arr.get(i);
            String item = (elem != null && !elem.isJsonNull()) ? elem.getAsString() : "";
            if (item == null || item.trim().isEmpty()) {
                throw new Exception("Empty translated item at index " + i);
            }
            result.add(item.trim());
        }
        return result;
    }

    @Override
    public String ask(String prompt, String apiKey) throws Exception {
        return generate(null, prompt, apiKey);
    }

    @Override
    public String askWithSystem(String systemPrompt, String userPrompt, String apiKey) throws Exception {
        return generate(systemPrompt, userPrompt, apiKey);
    }

    private String generate(String systemPrompt, String userPrompt, String apiKey) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new Exception("Chua cau hinh API key");
        }
        return callOpenRouter(systemPrompt, userPrompt, apiKey.trim());
    }

    private String callOpenRouter(String systemPrompt, String userPrompt, String apiKey) throws Exception {
        JSONArray msgs = new JSONArray();
        if (systemPrompt != null && !systemPrompt.trim().isEmpty()) {
            JSONObject sysMsg = new JSONObject();
            sysMsg.put("role", "system");
            sysMsg.put("content", systemPrompt.trim());
            msgs.put(sysMsg);
        }
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", userPrompt);
        msgs.put(userMsg);

        JSONObject body = new JSONObject();
        body.put("model", FIXED_MODEL);
        body.put("messages", msgs);

        String resp = httpPost(OPENROUTER_URL, body.toString(), "Bearer " + apiKey);
        JSONObject root = new JSONObject(resp);
        JSONArray choices = root.getJSONArray("choices");
        JSONObject c0 = choices.getJSONObject(0);
        JSONObject message = c0.getJSONObject("message");
        return message.getString("content").trim();
    }

    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 15000;

    private String httpPost(String url, String jsonBody, String authHeader) throws Exception {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Cancelled");
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            if (authHeader != null) conn.setRequestProperty("Authorization", authHeader);
            conn.setRequestProperty("HTTP-Referer", "https://tramdoc.app");
            conn.setRequestProperty("X-Title", "Tram Doc");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Cancelled");
            }
            int code = conn.getResponseCode();
            if (code != 200) {
                String errSnippet = readErrorSnippet(conn);
                throw new Exception(errSnippet.isEmpty() ? ("HTTP " + code) : ("HTTP " + code + ": " + errSnippet));
            }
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

    private String readErrorSnippet(HttpURLConnection conn) {
        try {
            if (conn.getErrorStream() == null) return "";
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && sb.length() < 200) {
                    sb.append(line).append(' ');
                }
            }
            String res = sb.toString().trim();
            return res.length() > 200 ? res.substring(0, 200) : res;
        } catch (Exception ignored) {
            return "";
        }
    }

    private String langName(String code) {
        if (code == null) return "auto";
        switch (code.trim().toLowerCase(Locale.ROOT)) {
            case "auto":
                return "tự phát hiện";
            case "vi":
                return "tiếng Việt";
            case "en":
                return "tiếng Anh";
            case "ja":
                return "tiếng Nhật";
            case "ko":
                return "tiếng Hàn";
            case "zh":
                return "tiếng Trung";
            case "fr":
                return "tiếng Pháp";
            case "de":
                return "tiếng Đức";
            case "es":
                return "tiếng Tây Ban Nha";
            case "th":
                return "tiếng Thái";
            case "id":
                return "tiếng Indonesia";
            default:
                return code;
        }
    }
}
