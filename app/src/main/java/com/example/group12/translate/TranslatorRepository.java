package com.example.group12.translate;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// Chon engine dich theo uu tien: Gemini Nano -> Gemini AI (API key) -> Google Translate
public class TranslatorRepository {

    public interface Callback {
        void onSuccess(String translatedText, String engineName);
        void onFailure(String error);
    }

    public interface AnalysisCallback {
        void onSuccess(AiAnalysis analysis);
        void onFailure(String error);
    }

    private static final String PREF = "ai_settings";
    private static final String KEY_API = "gemini_api_key";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<TranslatorEngine> engines = new ArrayList<>();

    public TranslatorRepository(Context ctx) {
        engines.add(new GeminiNanoEngine());
        engines.add(new ExternalGeminiEngine(ctx));
        engines.add(new GoogleTranslateEngine());
    }

    public TranslatorRepository(List<TranslatorEngine> injectedEngines) {
        if (injectedEngines != null) {
            engines.addAll(injectedEngines);
        }
    }

    public String getApiKey(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_API, "");
    }

    public void setApiKey(Context ctx, String key) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY_API, key != null ? key.trim() : "").apply();
    }

    public String getProvider(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("ai_provider", "gemini");
    }

    public void setProvider(Context ctx, String provider) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString("ai_provider", provider).apply();
    }

    public String getModel(Context ctx) {
        String provider = getProvider(ctx);
        String def = ExternalGeminiEngine.defaultModel(provider);
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("ai_model", def);
    }

    public void setModel(Context ctx, String model) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString("ai_model", model).apply();
    }

    public void translate(Context ctx, String text, String from, String to, Callback cb) {
        if (text == null || text.trim().isEmpty()) {
            cb.onFailure("Không có nội dung để dịch");
            return;
        }
        final String apiKey = getApiKey(ctx);
        executor.execute(() -> {
            for (TranslatorEngine e : engines) {
                try {
                    String r = e.translate(text, from, to, apiKey);
                    if (r != null && !r.trim().isEmpty()) {
                        final String result = r.trim();
                        mainHandler.post(() -> cb.onSuccess(result, e.name()));
                        return;
                    }
                } catch (Exception ex) {
                    Log.w("Translator", e.name() + " không khả dụng: " + ex.getMessage());
                }
            }
            mainHandler.post(() -> cb.onFailure("Không thể dịch nội dung (kiểm tra mạng / API key)"));
        });
    }

    // Phan tich AI: dich + tu vung + giai thich (chi engine AI). Fallback Google (chi dich).
    public void analyze(Context ctx, String text, String from, String to, AnalysisCallback cb) {
        if (text == null || text.trim().isEmpty()) {
            cb.onFailure("Không có nội dung để phân tích");
            return;
        }
        final String apiKey = getApiKey(ctx);
        executor.execute(() -> {
            String prompt = buildAnalysisPrompt(text, from, to);
            // 1) Thu engine AI (Nano/Gemini) de sinh JSON day du
            for (TranslatorEngine e : engines) {
                if (!(e instanceof GenerativeEngine)) continue;
                try {
                    String raw = ((GenerativeEngine) e).ask(prompt, apiKey);
                    AiAnalysis a = parseAnalysis(raw, e.name());
                    if (!a.translation.isEmpty() || !a.dictionary.isEmpty() || !a.explanation.isEmpty()) {
                        mainHandler.post(() -> cb.onSuccess(a));
                        return;
                    }
                } catch (Exception ex) {
                    Log.w("Translator", e.name() + " phân tích không khả dụng: " + ex.getMessage());
                }
            }
            // 2) Fallback: Google Translate (chi co ban dich)
            try {
                String t = new GoogleTranslateEngine().translate(text, from, to, apiKey);
                AiAnalysis a = new AiAnalysis();
                a.translation = t;
                a.engine = "Google Translate";
                mainHandler.post(() -> cb.onSuccess(a));
                return;
            } catch (Exception ex) {
                Log.w("Translator", "Google fallback lỗi: " + ex.getMessage());
            }
            mainHandler.post(() -> cb.onFailure("Không thể phân tích nội dung (kiểm tra mạng / API key)"));
        });
    }

    // Chat voi AI ve noi dung mot chuong. userMessage rong -> yeu cau tom tat.
    public void chat(Context ctx, String chapterText, String userMessage, Callback cb) {
        final String apiKey = getApiKey(ctx);
        executor.execute(() -> {
            String prompt;
            if (userMessage == null || userMessage.trim().isEmpty()) {
                prompt = "Tóm tắt ngắn gọn (3-5 câu) nội dung chương sách sau bằng tiếng Việt:\n\n" + chapterText;
            } else {
                prompt = "Dựa vào nội dung chương sách sau, trả lời câu hỏi của người dùng bằng tiếng Việt một cách ngắn gọn, hữu ích.\n\nNội dung chương:\n"
                        + chapterText + "\n\nCâu hỏi: " + userMessage;
            }
            for (TranslatorEngine e : engines) {
                if (!(e instanceof GenerativeEngine)) continue;
                try {
                    String r = ((GenerativeEngine) e).ask(prompt, apiKey);
                    if (r != null && !r.trim().isEmpty()) {
                        final String res = r.trim();
                        mainHandler.post(() -> cb.onSuccess(res, e.name()));
                        return;
                    }
                } catch (Exception ex) {
                    Log.w("Translator", e.name() + " chat không khả dụng: " + ex.getMessage());
                }
            }
            mainHandler.post(() -> cb.onFailure(
                    "Thiết bị chưa hỗ trợ AI. Vào Cá nhân → Agents để tải Gemini Nano hoặc cấu hình API key."));
        });
    }

    private String buildAnalysisPrompt(String text, String from, String to) {
        return "Bạn là trợ lý đọc hiểu sách. Phân tích đoạn văn sau (ngôn ngữ nguồn: " + from
                + ", ngôn ngữ đích: " + to + ").\n"
                + "Trả về DUY NHẤT một JSON hợp lệ (KHÔNG dùng markdown, không thêm bất kỳ chữ nào khác) theo mẫu:\n"
                + "{\"translation\":\"bản dịch sang " + to + "\","
                + "\"explanation\":\"giải thích ngữ cảnh ngắn gọn 1-2 câu bằng tiếng " + to + "\","
                + "\"dictionary\":[{\"word\":\"từ hoặc cụm\",\"phonetic\":\"phiên âm\",\"type\":\"loại từ\",\"meaning\":\"nghĩa tiếng " + to + "\"}]}\n"
                + "Chọn 3-5 từ/cụm quan trọng nhất cho dictionary.\n\nĐoạn văn:\n" + text;
    }

    private AiAnalysis parseAnalysis(String raw, String engine) throws Exception {
        String s = raw != null ? raw.trim() : "";
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start >= 0 && end > start) {
            s = s.substring(start, end + 1);
        }
        JSONObject root = new JSONObject(s);
        AiAnalysis a = new AiAnalysis();
        a.engine = engine;
        if (root.has("translation")) a.translation = root.optString("translation", "");
        if (root.has("explanation")) a.explanation = root.optString("explanation", "");
        if (root.has("dictionary")) {
            JSONArray arr = root.getJSONArray("dictionary");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                DictionaryEntry de = new DictionaryEntry();
                de.word = o.optString("word", "");
                de.phonetic = o.optString("phonetic", "");
                de.type = o.optString("type", "");
                de.meaning = o.optString("meaning", "");
                if (!de.word.isEmpty()) a.dictionary.add(de);
            }
        }
        return a;
    }
}