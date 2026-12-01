package com.example.group12.translate;

import android.os.Build;

import com.google.mlkit.genai.prompt.GenerateContentRequest;
import com.google.mlkit.genai.prompt.GenerateContentResponse;
import com.google.mlkit.genai.prompt.Generation;
import com.google.mlkit.genai.prompt.GenerativeModel;
import com.google.mlkit.genai.prompt.TextPart;

import kotlin.coroutines.Continuation;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.jvm.functions.Function2;
import kotlinx.coroutines.BuildersKt;
import kotlinx.coroutines.CoroutineScope;

// Engine dich thu 1: Gemini Nano tren thiet bi (ML Kit GenAI Prompt API, khong can mang)
// Chi hoat dong tren may ho tro AICore + Gemini Nano (vd Pixel 8+, Galaxy S24+, Android 16).
// generateContent() la ham suspend (Kotlin) -> goi tu Java qua runBlocking.
public class GeminiNanoEngine implements TranslatorEngine {

    @Override
    public String name() {
        return "Gemini Nano";
    }

    @Override
    public String translate(String text, String from, String to, String apiKey) throws Exception {
        String prompt = "Bạn là trợ lý dịch. Dịch đoạn văn sau từ " + langName(from)
                + " sang " + langName(to) + ". Chỉ trả về bản dịch:\n\n" + text;
        return generate(prompt);
    }

    @Override
    public String ask(String prompt, String apiKey) throws Exception {
        return generate(prompt);
    }

    private String generate(String prompt) throws Exception {
        if (Build.VERSION.SDK_INT < 26) {
            throw new Exception("Can Android 8.0+");
        }

        GenerativeModel model = Generation.INSTANCE.getClient();
        GenerateContentRequest request =
                new GenerateContentRequest.Builder(new TextPart(prompt)).build();

        @SuppressWarnings("unchecked")
        Function2<CoroutineScope, Continuation<? super GenerateContentResponse>, Object> block =
                (scope, cont) -> model.generateContent(request, cont);

        GenerateContentResponse response = (GenerateContentResponse) BuildersKt.runBlocking(
                EmptyCoroutineContext.INSTANCE, block);
        String result = response.getCandidates().get(0).getText();
        return result != null ? result.trim() : "";
    }

    private String langName(String code) {
        if ("vi".equalsIgnoreCase(code)) return "tiếng Việt";
        if ("en".equalsIgnoreCase(code)) return "tiếng Anh";
        return code;
    }
}