package com.example.group12.translate;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

// Engine dich ngoai (online) ho tro nhieu nha cung cap:
// - Google Gemini
// - OpenAI
// - OpenRouter (gw mo, tuong thich OpenAI, truy cap nhieu model)
// Cau hinh provider/model doc tu SharedPreferences("ai_settings").
public class ExternalGeminiEngine implements GenerativeEngine {

    private final Context ctx;

    public ExternalGeminiEngine(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    private String pref(String key, String def) {
        return ctx.getSharedPreferences("ai_settings", Context.MODE_PRIVATE).getString(key, def);
    }

    public static String defaultModel(String provider) {
        if ("openai".equalsIgnoreCase(provider)) return "gpt-4o-mini";
        if ("openrouter".equalsIgnoreCase(provider)) return "openai/gpt-4o-mini";
        return "gemini-2.0-flash";
    }

    @Override
    public String name() {
        return "AI API";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String prompt = "Bạn là trợ lý dịch. Dịch đoạn văn sau từ " + langName(from)
                + " sang " + langName(to) + ". Chỉ trả về bản dịch, không thêm giải thích:\n\n" + text;
        return generate(prompt, apiKey);
    }

    @Override
    public String ask(String prompt, String apiKey) throws Exception {
        return generate(prompt, apiKey);
    }

    private String generate(String prompt, String apiKey) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new Exception("Chua cau hinh API key");
        }
        String provider = pref("ai_provider", "gemini");
        String model = pref("ai_model", defaultModel(provider));
        if ("openai".equalsIgnoreCase(provider)) {
            return callOpenAiCompatible("https://api.openai.com/v1/chat/completions", prompt, apiKey.trim(), model, false);
        }
        if ("openrouter".equalsIgnoreCase(provider)) {
            return callOpenAiCompatible("https://openrouter.ai/api/v1/chat/completions", prompt, apiKey.trim(), model, true);
        }
        return callGemini(prompt, apiKey.trim(), model);
    }

    private String callGemini(String prompt, String apiKey, String model) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                + model + ":generateContent?key=" + enc(apiKey);
        JSONObject part = new JSONObject();
        part.put("text", prompt);
        JSONArray parts = new JSONArray();
        parts.put(part);
        JSONObject content = new JSONObject();
        content.put("parts", parts);
        JSONArray contents = new JSONArray();
        contents.put(content);
        JSONObject body = new JSONObject();
        body.put("contents", contents);

        String resp = httpPost(url, body.toString(), null, false);
        JSONObject root = new JSONObject(resp);
        JSONArray cands = root.getJSONArray("candidates");
        JSONObject c0 = cands.getJSONObject(0);
        JSONObject cContent = c0.getJSONObject("content");
        JSONArray cParts = cContent.getJSONArray("parts");
        return cParts.getJSONObject(0).getString("text").trim();
    }

    private String callOpenAiCompatible(String url, String prompt, String apiKey, String model, boolean openrouter) throws Exception {
        JSONObject msg = new JSONObject();
        msg.put("role", "user");
        msg.put("content", prompt);
        JSONArray msgs = new JSONArray();
        msgs.put(msg);
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", msgs);

        String resp = httpPost(url, body.toString(), "Bearer " + apiKey, openrouter);
        JSONObject root = new JSONObject(resp);
        JSONArray choices = root.getJSONArray("choices");
        JSONObject c0 = choices.getJSONObject(0);
        JSONObject message = c0.getJSONObject("message");
        return message.getString("content").trim();
    }

    private String httpPost(String url, String jsonBody, String authHeader, boolean openrouter) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        if (authHeader != null) conn.setRequestProperty("Authorization", authHeader);
        if (openrouter) {
            conn.setRequestProperty("HTTP-Referer", "https://tramdoc.app");
            conn.setRequestProperty("X-Title", "Tram Doc");
        }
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

    private String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }
}