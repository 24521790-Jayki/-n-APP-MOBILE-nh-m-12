package com.example.group12.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;

import com.example.group12.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// Tro giup chon engine TTS, ngon ngu doc, giong yeu thich va nhan hien thi
public class TtsEngineHelper {

    private static final String TAG = "TtsEngineHelper";
    private static final String GOOGLE_TTS_PACKAGE = "com.google.android.tts";
    private static final String PREFS_TTS = "tts_voice_prefs";
    private static final String KEY_FAVORITE_VOICES = "favorite_voices";
    private static final String KEY_SELECTED_VOICE = "selected_voice_name";
    private static final String KEY_SELECTED_ENGINE = "selected_engine_pkg";
    private static final String KEY_TTS_SPEED = "tts_speed";
    private static final String KEY_TTS_PITCH = "tts_pitch";

    public static String getBestEnginePackage(TextToSpeech tts) {
        if (tts == null) return GOOGLE_TTS_PACKAGE;
        List<TextToSpeech.EngineInfo> engines = tts.getEngines();
        if (engines == null || engines.isEmpty()) {
            return tts.getDefaultEngine();
        }

        for (TextToSpeech.EngineInfo engine : engines) {
            if (GOOGLE_TTS_PACKAGE.equals(engine.name)) {
                return GOOGLE_TTS_PACKAGE;
            }
        }
        return tts.getDefaultEngine();
    }

    // Lay danh sach giong doc tieng Viet (vi-VN), uu tien giong yeu thich va offline len dau
    public static List<Voice> getVietnameseVoices(TextToSpeech tts) {
        return getVietnameseVoices(null, tts);
    }

    public static List<Voice> getVietnameseVoices(Context context, TextToSpeech tts) {
        List<Voice> vietnameseVoices = new ArrayList<>();
        if (tts == null) return vietnameseVoices;

        Set<Voice> allVoices;
        try {
            allVoices = tts.getVoices();
        } catch (Exception e) {
            Log.w(TAG, "Khong the doc danh sach giong TTS: " + e.getMessage());
            return vietnameseVoices;
        }
        if (allVoices == null) return vietnameseVoices;

        for (Voice voice : allVoices) {
            if (voice == null) continue;
            Locale locale = voice.getLocale();
            if (locale != null && "vi".equalsIgnoreCase(locale.getLanguage())) {
                vietnameseVoices.add(voice);
            }
        }

        Set<String> favs = context != null ? getFavoriteVoices(context) : Collections.emptySet();
        vietnameseVoices.sort((a, b) -> {
            boolean aFav = favs.contains(a.getName());
            boolean bFav = favs.contains(b.getName());
            if (aFav != bFav) return aFav ? -1 : 1;
            boolean aOff = !a.isNetworkConnectionRequired();
            boolean bOff = !b.isNetworkConnectionRequired();
            if (aOff != bOff) return aOff ? -1 : 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });

        return vietnameseVoices;
    }

    public static String formatVoiceDisplayName(Context context, Voice voice, int index) {
        Context loc = context != null ? LanguageManager.getLocalizedContext(context) : null;
        if (voice == null) {
            return loc != null ? loc.getString(R.string.tts_helper_default_voice) : "Default voice";
        }
        boolean isFav = context != null && isVoiceFavorite(context, voice.getName());
        String star = isFav ? "★ " : "";
        String mode = voice.isNetworkConnectionRequired() ? "Online" : "Offline";
        String raw = voice.getName() != null ? voice.getName() : "";
        String shortCode = raw;
        int lastDash = raw.lastIndexOf('-');
        if (lastDash >= 0 && lastDash < raw.length() - 1) {
            shortCode = raw.substring(lastDash + 1).toUpperCase(Locale.ROOT);
        }
        if (raw.toLowerCase(Locale.ROOT).contains("vi")) {
            return loc != null
                    ? loc.getString(R.string.tts_helper_vi_voice_format, star, index + 1, shortCode, mode)
                    : star + "Vietnamese #" + (index + 1) + " (" + shortCode + " · " + mode + ")";
        }
        return loc != null
                ? loc.getString(R.string.tts_helper_generic_voice_format, star, index + 1, raw, mode)
                : star + "Voice #" + (index + 1) + " (" + raw + " · " + mode + ")";
    }

    public static Set<String> getFavoriteVoices(Context context) {
        if (context == null) return new HashSet<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE);
        Set<String> set = prefs.getStringSet(KEY_FAVORITE_VOICES, null);
        return set != null ? new HashSet<>(set) : new HashSet<>();
    }

    public static boolean isVoiceFavorite(Context context, String voiceName) {
        if (context == null || voiceName == null) return false;
        return getFavoriteVoices(context).contains(voiceName);
    }

    public static boolean toggleFavoriteVoice(Context context, String voiceName) {
        if (context == null || voiceName == null) return false;
        Set<String> favs = getFavoriteVoices(context);
        boolean next;
        if (favs.contains(voiceName)) {
            favs.remove(voiceName);
            next = false;
        } else {
            favs.add(voiceName);
            next = true;
        }
        context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_FAVORITE_VOICES, favs).apply();
        return next;
    }

    public static void saveSelectedVoice(Context context, String voiceName) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .edit().putString(KEY_SELECTED_VOICE, voiceName).apply();
    }

    public static String getSavedVoice(Context context) {
        if (context == null) return null;
        return context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_VOICE, null);
    }

    public static void saveSelectedEngine(Context context, String pkg) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .edit().putString(KEY_SELECTED_ENGINE, pkg).apply();
    }

    public static String getSavedEngine(Context context) {
        if (context == null) return null;
        return context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_ENGINE, null);
    }

    public static void saveSpeedAndPitch(Context context, float speed, float pitch) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .edit()
                .putFloat(KEY_TTS_SPEED, speed)
                .putFloat(KEY_TTS_PITCH, pitch)
                .apply();
    }

    public static float getSavedSpeed(Context context) {
        if (context == null) return 1.0f;
        return context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .getFloat(KEY_TTS_SPEED, 1.0f);
    }

    public static float getSavedPitch(Context context) {
        if (context == null) return 1.0f;
        return context.getSharedPreferences(PREFS_TTS, Context.MODE_PRIVATE)
                .getFloat(KEY_TTS_PITCH, 1.0f);
    }

    public static boolean isVietnameseSupported(TextToSpeech tts) {
        if (tts == null) return false;
        Locale vietnamese = Locale.forLanguageTag("vi-VN");
        int result = tts.isLanguageAvailable(vietnamese);
        return result >= TextToSpeech.LANG_AVAILABLE;
    }

    public static boolean setVietnameseLanguage(TextToSpeech tts) {
        if (tts == null) return false;

        Locale vietnamese = Locale.forLanguageTag("vi-VN");
        int result = tts.setLanguage(vietnamese);

        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            result = tts.setLanguage(Locale.forLanguageTag("vi"));
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
                return false;
            }
        }
        return true;
    }

    public static List<TextToSpeech.EngineInfo> getAvailableEngines(TextToSpeech tts) {
        if (tts == null) return new ArrayList<>();
        try {
            List<TextToSpeech.EngineInfo> list = tts.getEngines();
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
