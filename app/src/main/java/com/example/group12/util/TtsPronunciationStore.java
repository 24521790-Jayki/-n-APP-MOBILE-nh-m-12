package com.example.group12.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stores and applies user-defined TTS pronunciation replacement rules
 * (global or per-book, plain match or whole-word boundary).
 */
public final class TtsPronunciationStore {

    private static final String PREFS_NAME = "tts_pronunciation_prefs";
    private static final String KEY_RULES = "rules_json";

    public static class Rule {
        public String pattern;
        public String replacement;
        public boolean caseInsensitive;
        public boolean wholeWord;
        public int bookId; // 0 = global, != 0 = book-specific

        public Rule() {
        }

        public Rule(String pattern, String replacement, boolean caseInsensitive) {
            this(pattern, replacement, caseInsensitive, false, 0);
        }

        public Rule(String pattern, String replacement, boolean caseInsensitive, boolean wholeWord, int bookId) {
            this.pattern = pattern;
            this.replacement = replacement;
            this.caseInsensitive = caseInsensitive;
            this.wholeWord = wholeWord;
            this.bookId = bookId;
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

    public static List<Rule> loadRulesForBook(Context context, int bookId) {
        List<Rule> all = loadRules(context);
        List<Rule> bookSpecific = new ArrayList<>();
        List<Rule> global = new ArrayList<>();
        for (Rule r : all) {
            if (r == null) continue;
            if (bookId != 0 && r.bookId == bookId) {
                bookSpecific.add(r);
            } else if (r.bookId == 0) {
                global.add(r);
            }
        }
        // Book-specific rules run before global rules
        List<Rule> combined = new ArrayList<>(bookSpecific.size() + global.size());
        combined.addAll(bookSpecific);
        combined.addAll(global);
        return combined;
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
        addRule(context, pattern, replacement, true, false, 0);
    }

    public static void addRule(
            Context context,
            String pattern,
            String replacement,
            boolean caseInsensitive,
            boolean wholeWord,
            int bookId
    ) {
        if (pattern == null || pattern.trim().isEmpty()) return;
        List<Rule> rules = loadRules(context);
        rules.add(new Rule(
                pattern.trim(),
                replacement != null ? replacement.trim() : "",
                caseInsensitive,
                wholeWord,
                bookId
        ));
        saveRules(context, rules);
    }

    public static void removeRuleAt(Context context, int index) {
        List<Rule> rules = loadRules(context);
        if (index >= 0 && index < rules.size()) {
            rules.remove(index);
            saveRules(context, rules);
        }
    }

    public static void removeRule(Context context, Rule target) {
        if (context == null || target == null) return;
        List<Rule> rules = loadRules(context);
        for (int i = 0; i < rules.size(); i++) {
            Rule r = rules.get(i);
            if (r != null
                    && r.bookId == target.bookId
                    && r.caseInsensitive == target.caseInsensitive
                    && r.wholeWord == target.wholeWord
                    && equalsNullable(r.pattern, target.pattern)
                    && equalsNullable(r.replacement, target.replacement)) {
                rules.remove(i);
                break;
            }
        }
        saveRules(context, rules);
    }

    private static boolean equalsNullable(String a, String b) {
        if (a == null) return b == null;
        return a.equals(b);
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
                String quoted = Pattern.quote(rule.pattern);
                String regex = rule.wholeWord
                        ? "(?<![\\p{L}\\p{N}_])" + quoted + "(?![\\p{L}\\p{N}_])"
                        : quoted;
                Pattern p = Pattern.compile(regex, flags);
                result = p.matcher(result).replaceAll(Matcher.quoteReplacement(repl));
            } catch (Exception ignored) {
            }
        }
        return result;
    }
}
