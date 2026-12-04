package com.example.group12.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Stores and applies user-defined TTS pronunciation replacement rules (plain word or regex).
 */
public final class TtsPronunciationStore {

    private static final String PREFS_NAME = "tts_pronunciation_prefs";
    private static final String KEY_RULES = "rules_json";

    public static class Rule {
        public String pattern;
        public String replacement;
        public boolean caseInsensitive;

        public Rule() {
        }

        public Rule(String pattern, String replacement, boolean caseInsensitive) {
            this.pattern = pattern;
            this.replacement = replacement;
            this.caseInsensitive = caseInsensitive;
        }
    }

    private TtsPronunciationStore() {
    }

    public static List<Rule> loadRules(Context context) {
        if (context == null) return new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_RULES, null);
        if (json == null || json.isEmpty()) return new ArrayList<>();
        try {
            Type type = new TypeToken<List<Rule>>() {}.getType();
            List<Rule> list = new Gson().fromJson(json, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static void saveRules(Context context, List<Rule> rules) {
        if (context == null) return;
        String json = new Gson().toJson(rules != null ? rules : new ArrayList<>());
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RULES, json)
                .apply();
    }

    public static void addRule(Context context, String pattern, String replacement) {
        if (pattern == null || pattern.trim().isEmpty()) return;
        List<Rule> rules = loadRules(context);
        rules.add(new Rule(pattern.trim(), replacement != null ? replacement.trim() : "", true));
        saveRules(context, rules);
    }

    public static void removeRuleAt(Context context, int index) {
        List<Rule> rules = loadRules(context);
        if (index >= 0 && index < rules.size()) {
            rules.remove(index);
            saveRules(context, rules);
        }
    }

    public static String applyRules(String text, List<Rule> rules) {
        if (text == null || text.isEmpty() || rules == null || rules.isEmpty()) {
            return text != null ? text : "";
        }
        String result = text;
        for (Rule rule : rules) {
            if (rule == null || rule.pattern == null || rule.pattern.isEmpty()) continue;
            String repl = rule.replacement != null ? rule.replacement : "";
            try {
                int flags = rule.caseInsensitive ? (Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE) : 0;
                Pattern p = Pattern.compile(Pattern.quote(rule.pattern), flags);
                result = p.matcher(result).replaceAll(java.util.regex.Matcher.quoteReplacement(repl));
            } catch (Exception ignored) {
            }
        }
        return result;
    }
}
