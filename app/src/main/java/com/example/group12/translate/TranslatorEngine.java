package com.example.group12.translate;

// Interface chung cho cac engine dich
public interface TranslatorEngine {
    String name();

    // Dich thuong (tra ve ban dich)
    String translate(String text, String from, String to, String apiKey) throws Exception;

    // Sinh noi dung tu AI (tra ve raw text). Chi engine AI (Nano/Gemini) ho tro;
    // engine khac (Google) se throw.
    default String ask(String prompt, String apiKey) throws Exception {
        throw new Exception(name() + " không hỗ trợ sinh nội dung");
    }
}