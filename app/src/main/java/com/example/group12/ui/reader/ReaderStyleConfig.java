package com.example.group12.ui.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

import java.util.Objects;

/**
 * Unified reader typography, theme, layout, and reading-behavior configuration
 * persisted in SharedPreferences ("reader_prefs").
 * Keeps full backward compatibility with ProfileActivity keys ("reader_theme", "reader_font_scale", "reader_font").
 */
public class ReaderStyleConfig {

    public static final String PREFS_NAME = "reader_prefs";
    public static final String KEY_THEME = "reader_theme";
    public static final String KEY_FONT_SCALE = "reader_font_scale";
    public static final String KEY_FONT = "reader_font";
    public static final String KEY_LINE_SPACING = "reader_line_spacing";
    public static final String KEY_MARGIN_DP = "reader_margin_dp";
    public static final String KEY_VERTICAL_MARGIN_DP = "reader_vertical_margin_dp";
    public static final String KEY_PARA_SPACING_DP = "reader_para_spacing_dp";
    public static final String KEY_FIRST_LINE_INDENT = "reader_first_line_indent";
    public static final String KEY_JUSTIFIED = "reader_justified";
    public static final String KEY_PAGINATED = "reader_paginated_mode";
    public static final String KEY_USE_SYSTEM_BRIGHTNESS = "reader_use_system_brightness";
    public static final String KEY_CUSTOM_BRIGHTNESS = "reader_custom_brightness";
    public static final String KEY_KEEP_SCREEN_ON = "reader_keep_screen_on";
    public static final String KEY_TAP_TO_TURN_PAGE = "reader_tap_to_turn_page";
    public static final String KEY_HIDE_SYSTEM_BARS = "reader_hide_system_bars";
    public static final String KEY_SHOW_BOTTOM_PROGRESS = "reader_show_bottom_progress";
    public static final String KEY_AUTO_SCROLL_SPEED = "reader_auto_scroll_speed";

    public String themeKey = "sepia";
    public float fontScale = 1.0f;
    public String fontKey = "serif";
    public float lineSpacingMultiplier = 1.6f;
    public int horizontalMarginDp = 20;
    public int verticalMarginDp = 16;
    public int paragraphSpacingDp = 10;
    public boolean firstLineIndent = true;
    public boolean justified = false;
    public boolean paginatedMode = false;
    public boolean useSystemBrightness = true;
    public float customBrightness = 0.65f;
    public boolean keepScreenOn = false;
    public boolean tapToTurnPage = true;
    public boolean hideSystemBars = true;
    public boolean showBottomProgress = true;
    public float autoScrollSpeed = 1.0f;

    public int textColor = Color.parseColor("#5F4B32");
    public int highlightBgColor = Color.parseColor("#FDE68A");
    public int bgColor = Color.parseColor("#FBF0D9");
    public int accentColor = Color.parseColor("#9A5B13");

    public static final class ThemePalette {
        public final String id;
        public final boolean isDark;
        public final int bgColor;
        public final int chromeBgColor;
        public final int chromeDividerColor;
        public final int cardBgColor;
        public final int cardStrokeColor;
        public final int primaryTextColor;
        public final int secondaryTextColor;
        public final int textColor;
        public final int accentColor;
        public final int highlightBgColor;
        public final int chipSelectedBgColor;
        public final int chipUnselectedBgColor;

        ThemePalette(
                String id,
                boolean isDark,
                int bgColor,
                int chromeBgColor,
                int chromeDividerColor,
                int cardBgColor,
                int cardStrokeColor,
                int primaryTextColor,
                int secondaryTextColor,
                int textColor,
                int accentColor,
                int highlightBgColor,
                int chipSelectedBgColor,
                int chipUnselectedBgColor
        ) {
            this.id = id;
            this.isDark = isDark;
            this.bgColor = bgColor;
            this.chromeBgColor = chromeBgColor;
            this.chromeDividerColor = chromeDividerColor;
            this.cardBgColor = cardBgColor;
            this.cardStrokeColor = cardStrokeColor;
            this.primaryTextColor = primaryTextColor;
            this.secondaryTextColor = secondaryTextColor;
            this.textColor = textColor;
            this.accentColor = accentColor;
            this.highlightBgColor = highlightBgColor;
            this.chipSelectedBgColor = chipSelectedBgColor;
            this.chipUnselectedBgColor = chipUnselectedBgColor;
        }
    }

    public static ThemePalette paletteFor(String rawKey, boolean systemNightMode) {
        String baseKey = Objects.requireNonNullElse(rawKey, "sepia");
        String key = "system".equals(baseKey) ? (systemNightMode ? "dark" : "light") : baseKey;
        switch (key) {
            case "light":
                return new ThemePalette(
                        "light", false,
                        Color.parseColor("#FFFFFF"),
                        Color.parseColor("#F7F7F9"),
                        Color.parseColor("#E5E7EB"),
                        Color.parseColor("#FFFFFF"),
                        Color.parseColor("#E2E8F0"),
                        Color.parseColor("#111827"),
                        Color.parseColor("#6B7280"),
                        Color.parseColor("#1F2937"),
                        Color.parseColor("#2563EB"),
                        Color.parseColor("#FDE68A"),
                        Color.parseColor("#DBEAFE"),
                        Color.parseColor("#EEF2F6")
                );
            case "cream":
                return new ThemePalette(
                        "cream", false,
                        Color.parseColor("#FFF8E7"),
                        Color.parseColor("#F7EDD2"),
                        Color.parseColor("#E5D5AE"),
                        Color.parseColor("#FFFDF6"),
                        Color.parseColor("#E5D5AE"),
                        Color.parseColor("#3B2F16"),
                        Color.parseColor("#7A6845"),
                        Color.parseColor("#2E2410"),
                        Color.parseColor("#B45309"),
                        Color.parseColor("#FDE68A"),
                        Color.parseColor("#FDE68A"),
                        Color.parseColor("#EFE3C4")
                );
            case "slate":
                return new ThemePalette(
                        "slate", true,
                        Color.parseColor("#2E3440"),
                        Color.parseColor("#252A34"),
                        Color.parseColor("#3B4252"),
                        Color.parseColor("#2B303B"),
                        Color.parseColor("#434C5E"),
                        Color.parseColor("#ECEFF4"),
                        Color.parseColor("#A3B1C6"),
                        Color.parseColor("#E5E9F0"),
                        Color.parseColor("#88C0D0"),
                        Color.parseColor("#4C566A"),
                        Color.parseColor("#3B4C5E"),
                        Color.parseColor("#343B48")
                );
            case "dark":
                return new ThemePalette(
                        "dark", true,
                        Color.parseColor("#141517"),
                        Color.parseColor("#1D1E22"),
                        Color.parseColor("#2E3036"),
                        Color.parseColor("#1E2024"),
                        Color.parseColor("#32353D"),
                        Color.parseColor("#F3F4F6"),
                        Color.parseColor("#9CA3AF"),
                        Color.parseColor("#E2E4E9"),
                        Color.parseColor("#60A5FA"),
                        Color.parseColor("#92400E"),
                        Color.parseColor("#1E3A5F"),
                        Color.parseColor("#292B31")
                );
            case "oled":
            case "midnight":
                return new ThemePalette(
                        key, true,
                        Color.parseColor("#000000"),
                        Color.parseColor("#0C0D10"),
                        Color.parseColor("#23252C"),
                        Color.parseColor("#101216"),
                        Color.parseColor("#262932"),
                        Color.parseColor("#E5E7EB"),
                        Color.parseColor("#8E95A2"),
                        Color.parseColor("#C7CBD4"),
                        Color.parseColor("#60A5FA"),
                        Color.parseColor("#1E40AF"),
                        Color.parseColor("#172554"),
                        Color.parseColor("#1A1D24")
                );
            case "sepia":
            default:
                return new ThemePalette(
                        "sepia", false,
                        Color.parseColor("#FBF0D9"),
                        Color.parseColor("#F3E5C8"),
                        Color.parseColor("#DECAA5"),
                        Color.parseColor("#FDF6E7"),
                        Color.parseColor("#DECAA5"),
                        Color.parseColor("#4A3720"),
                        Color.parseColor("#7D6443"),
                        Color.parseColor("#3B2B17"),
                        Color.parseColor("#9A5B13"),
                        Color.parseColor("#FDE68A"),
                        Color.parseColor("#F5D9A6"),
                        Color.parseColor("#EAD9B7")
                );
        }
    }

    public static boolean isSystemNightMode(Context context) {
        if (context == null) return false;
        int nightFlags = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return nightFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    public void applyPaletteColors(Context context) {
        resolveThemePalette(context);
    }

    public ThemePalette resolveThemePalette(Context context) {
        ThemePalette p = paletteFor(themeKey, isSystemNightMode(context));
        this.bgColor = p.bgColor;
        this.textColor = p.textColor;
        this.accentColor = p.accentColor;
        this.highlightBgColor = p.highlightBgColor;
        return p;
    }

    public static ReaderStyleConfig load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        ReaderStyleConfig cfg = new ReaderStyleConfig();
        cfg.themeKey = prefs.getString(KEY_THEME, "sepia");
        cfg.fontScale = clamp(prefs.getFloat(KEY_FONT_SCALE, 1.0f), 0.75f, 2.0f);
        cfg.fontKey = prefs.getString(KEY_FONT, "serif");
        cfg.lineSpacingMultiplier = clamp(prefs.getFloat(KEY_LINE_SPACING, 1.6f), 1.2f, 2.2f);
        cfg.horizontalMarginDp = clampInt(prefs.getInt(KEY_MARGIN_DP, 20), 8, 40);
        cfg.verticalMarginDp = clampInt(prefs.getInt(KEY_VERTICAL_MARGIN_DP, 16), 4, 40);
        cfg.paragraphSpacingDp = clampInt(prefs.getInt(KEY_PARA_SPACING_DP, 10), 0, 28);
        cfg.firstLineIndent = prefs.getBoolean(KEY_FIRST_LINE_INDENT, true);
        cfg.justified = prefs.getBoolean(KEY_JUSTIFIED, false);
        cfg.paginatedMode = prefs.getBoolean(KEY_PAGINATED, false);
        cfg.useSystemBrightness = prefs.getBoolean(KEY_USE_SYSTEM_BRIGHTNESS, true);
        cfg.customBrightness = clamp(prefs.getFloat(KEY_CUSTOM_BRIGHTNESS, 0.65f), 0.05f, 1.0f);
        cfg.keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false);
        cfg.tapToTurnPage = prefs.getBoolean(KEY_TAP_TO_TURN_PAGE, true);
        cfg.hideSystemBars = prefs.getBoolean(KEY_HIDE_SYSTEM_BARS, true);
        cfg.showBottomProgress = prefs.getBoolean(KEY_SHOW_BOTTOM_PROGRESS, true);
        cfg.autoScrollSpeed = clamp(prefs.getFloat(KEY_AUTO_SCROLL_SPEED, 1.0f), 0.5f, 3.0f);
        cfg.applyPaletteColors(context);
        return cfg;
    }

    public void save(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_THEME, themeKey)
                .putFloat(KEY_FONT_SCALE, fontScale)
                .putString(KEY_FONT, fontKey)
                .putFloat(KEY_LINE_SPACING, lineSpacingMultiplier)
                .putInt(KEY_MARGIN_DP, horizontalMarginDp)
                .putInt(KEY_VERTICAL_MARGIN_DP, verticalMarginDp)
                .putInt(KEY_PARA_SPACING_DP, paragraphSpacingDp)
                .putBoolean(KEY_FIRST_LINE_INDENT, firstLineIndent)
                .putBoolean(KEY_JUSTIFIED, justified)
                .putBoolean(KEY_PAGINATED, paginatedMode)
                .putBoolean(KEY_USE_SYSTEM_BRIGHTNESS, useSystemBrightness)
                .putFloat(KEY_CUSTOM_BRIGHTNESS, customBrightness)
                .putBoolean(KEY_KEEP_SCREEN_ON, keepScreenOn)
                .putBoolean(KEY_TAP_TO_TURN_PAGE, tapToTurnPage)
                .putBoolean(KEY_HIDE_SYSTEM_BARS, hideSystemBars)
                .putBoolean(KEY_SHOW_BOTTOM_PROGRESS, showBottomProgress)
                .putFloat(KEY_AUTO_SCROLL_SPEED, autoScrollSpeed)
                .apply();
    }

    public void resetTypographyDefaults() {
        fontScale = 1.0f;
        fontKey = "serif";
        lineSpacingMultiplier = 1.6f;
        horizontalMarginDp = 20;
        verticalMarginDp = 16;
        paragraphSpacingDp = 10;
        firstLineIndent = true;
        justified = false;
    }

    public ReaderStyleConfig copy() {
        ReaderStyleConfig c = new ReaderStyleConfig();
        c.themeKey = this.themeKey;
        c.fontScale = this.fontScale;
        c.fontKey = this.fontKey;
        c.lineSpacingMultiplier = this.lineSpacingMultiplier;
        c.horizontalMarginDp = this.horizontalMarginDp;
        c.verticalMarginDp = this.verticalMarginDp;
        c.paragraphSpacingDp = this.paragraphSpacingDp;
        c.firstLineIndent = this.firstLineIndent;
        c.justified = this.justified;
        c.paginatedMode = this.paginatedMode;
        c.useSystemBrightness = this.useSystemBrightness;
        c.customBrightness = this.customBrightness;
        c.keepScreenOn = this.keepScreenOn;
        c.tapToTurnPage = this.tapToTurnPage;
        c.hideSystemBars = this.hideSystemBars;
        c.showBottomProgress = this.showBottomProgress;
        c.autoScrollSpeed = this.autoScrollSpeed;
        c.textColor = this.textColor;
        c.highlightBgColor = this.highlightBgColor;
        c.bgColor = this.bgColor;
        c.accentColor = this.accentColor;
        return c;
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }

    private static int clampInt(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }
}
