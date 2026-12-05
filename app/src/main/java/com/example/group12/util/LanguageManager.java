package com.example.group12.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

public final class LanguageManager {

    public static final String LANG_VI = "vi";
    public static final String LANG_EN = "en";
    public static final String PREFS_NAME = "app_language_prefs";
    public static final String KEY_LANGUAGE = "selected_language";

    private LanguageManager() {
    }

    @NonNull
    public static String normalizeLanguageCode(@Nullable String code) {
        if (code == null) {
            return LANG_VI;
        }
        String trimmed = code.trim().toLowerCase(Locale.ROOT);
        if (trimmed.equals(LANG_EN) || trimmed.startsWith("en-") || trimmed.startsWith("en_")) {
            return LANG_EN;
        }
        return LANG_VI;
    }

    @NonNull
    public static String getDisplayName(@Nullable String code) {
        return LANG_EN.equals(normalizeLanguageCode(code)) ? "English" : "Tiếng Việt";
    }

    @NonNull
    public static String getSavedLanguage(@NonNull Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeLanguageCode(prefs.getString(KEY_LANGUAGE, LANG_VI));
    }

    @NonNull
    public static String getCurrentLanguage(@NonNull Context context) {
        LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
        Locale first = locales.isEmpty() ? null : locales.get(0);
        if (first != null) {
            return normalizeLanguageCode(first.getLanguage());
        }
        return getSavedLanguage(context);
    }

    public static void applySavedLanguage(@NonNull Context context) {
        String saved = getSavedLanguage(context);
        LocaleListCompat current = AppCompatDelegate.getApplicationLocales();
        Locale first = current.isEmpty() ? null : current.get(0);
        String currentTag = first != null ? normalizeLanguageCode(first.getLanguage()) : null;
        if (!saved.equals(currentTag)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(saved));
        }
    }

    public static boolean setLanguage(@NonNull Context context, @Nullable String languageCode) {
        String normalized = normalizeLanguageCode(languageCode);
        String previous = getCurrentLanguage(context);
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, normalized)
                .apply();
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(normalized));
        return !normalized.equals(previous);
    }

    public static boolean isEnglish(@NonNull Context context) {
        return LANG_EN.equals(getCurrentLanguage(context));
    }

    @NonNull
    public static Context getLocalizedContext(@NonNull Context context) {
        String lang = getCurrentLanguage(context);
        Locale locale = Locale.forLanguageTag(lang);
        android.content.res.Configuration config = new android.content.res.Configuration(
                context.getResources().getConfiguration());
        config.setLocale(locale);
        return context.createConfigurationContext(config);
    }
}
