package com.example.group12.translate;

// Interface chung cho cac engine dich (ISP & LSP compliant)
public interface TranslatorEngine {
    String name();

    // Dich thuong (tra ve ban dich)
    String translate(String text, String from, String to, String apiKey) throws Exception;
}
