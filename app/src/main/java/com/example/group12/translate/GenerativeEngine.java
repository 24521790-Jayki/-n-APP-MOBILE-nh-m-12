package com.example.group12.translate;

/**
 * Sub-interface for translation engines that support generative AI capabilities (ask / analysis).
 * Adheres to Interface Segregation Principle (ISP) and Liskov Substitution Principle (LSP)
 * by separating generative capabilities from pure translation engines.
 */
public interface GenerativeEngine extends TranslatorEngine {
    String ask(String prompt, String apiKey) throws Exception;

    default String askWithSystem(String systemPrompt, String userPrompt, String apiKey) throws Exception {
        if (systemPrompt == null || systemPrompt.trim().isEmpty()) {
            return ask(userPrompt, apiKey);
        }
        return ask(systemPrompt.trim() + "\n\n" + userPrompt, apiKey);
    }
}
