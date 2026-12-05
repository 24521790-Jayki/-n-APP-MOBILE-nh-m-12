package com.example.group12.translate;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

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

    public static String defaultModel(String provider) {
        return FIXED_MODEL;
    }

    @Override
    public String name() {
        return "OpenRouter";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String prompt = "Bạn là trợ lý dịch. Dịch đoạn văn sau từ " + langName(from)
                + " sang " + langName(to) + ". Chỉ trả về bản dịch, không thêm giải thích:\n\n" + text;
        return generate(null, prompt, apiKey);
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

    private String httpPost(String url, String jsonBody, String authHeader) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        if (authHeader != null) conn.setRequestProperty("Authorization", authHeader);
        conn.setRequestProperty("HTTP-Referer", "https://tramdoc.app");
        conn.setRequestProperty("X-Title", "Tram Doc");
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    private String langName(String code) {
        if ("vi".equalsIgnoreCase(code)) return "tiếng Việt";
        if ("en".equalsIgnoreCase(code)) return "tiếng Anh";
        return code;
    }
}
