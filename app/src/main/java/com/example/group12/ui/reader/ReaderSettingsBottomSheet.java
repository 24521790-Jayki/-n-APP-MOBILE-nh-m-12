package com.example.group12.ui.reader;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.example.group12.R;
import com.example.group12.db.entity.CustomFontEntity;
import com.example.group12.repository.FontsRepository;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bang cai dat trinh doc 3 tab (Giao dien / Chu & Bo cuc / Doc & Hien thi)
 * cap nhat giao dien doc ngay lap tuc (live preview) va tu dong luu cau hinh.
 */
public class ReaderSettingsBottomSheet extends BottomSheetDialogFragment {

    public static final int TAB_APPEARANCE = 0;
    public static final int TAB_TYPOGRAPHY = 1;
    public static final int TAB_READING = 2;

    public interface Listener {
        void onStyleChanged(
                ReaderStyleConfig updatedConfig,
                boolean themeChanged,
                boolean fontChanged,
                boolean paginationNeeded,
                boolean windowBehaviorChanged
        );
        void onReadingModeChanged(boolean paginated);
        void onImportFontRequested();
        void onDeleteCustomFontRequested(CustomFontEntity font);
        void onToggleAutoScrollRequested();
        void onOpenTtsSettingsRequested();
    }

    private ReaderStyleConfig styleConfig;
    private List<CustomFontEntity> customFonts = new ArrayList<>();
    private int currentTab = TAB_APPEARANCE;
    private Listener listener;
    private boolean bindingControls = false;

    private View rootView;

    // Header & Tabs
    private LinearLayout sheetSettingsRoot;
    private View sheetDragHandle;
    private TextView txtSettingsTitle;
    private MaterialButton btnResetTypography;
    private ImageButton btnCloseSettingsSheet;
    private LinearLayout layoutSettingsTabContainer;
    private TextView tabAppearance;
    private TextView tabTypography;
    private TextView tabReading;
    private LinearLayout containerAppearance;
    private LinearLayout containerTypography;
    private LinearLayout containerReading;

    // Tab 1: Appearance
    private MaterialCardView cardLivePreview;
    private TextView txtPreviewTitle;
    private TextView txtPreviewBody;
    private TextView lblThemePresets;
    private MaterialCardView swatchLight, swatchSepia, swatchCream, swatchSlate, swatchDark, swatchOled, swatchSystem;
    private TextView lblLight, lblSepia, lblCream, lblSlate, lblDark, lblOled, lblSystem;
    private TextView lblBrightnessSection;
    private MaterialCardView cardBrightnessBox;
    private ImageView iconBrightness;
    private TextView txtSysBrightTitle, txtSysBrightSub;
    private MaterialSwitch switchSystemBrightness;
    private LinearLayout layoutManualBrightness;
    private SeekBar seekBrightness;
    private TextView txtBrightnessValue;

    // Tab 2: Typography
    private TextView lblFontSection, btnImportFontSheet;
    private LinearLayout btnFontSerif, btnFontSans, btnFontMono, btnFontCursive;
    private TextView txtFontSerifSample, txtFontSerifLabel;
    private TextView txtFontSansSample, txtFontSansLabel;
    private TextView txtFontMonoSample, txtFontMonoLabel;
    private TextView txtFontCursiveSample, txtFontCursiveLabel;
    private HorizontalScrollView scrollCustomFontsSheet;
    private LinearLayout llCustomFontsSheet;
    private TextView lblAlignmentSection;
    private LinearLayout layoutAlignContainer, btnAlignLeftSheet, btnAlignJustifySheet;
    private ImageView iconAlignLeftSheet, iconAlignJustifySheet;
    private TextView txtAlignLeftSheet, txtAlignJustifySheet;
    private MaterialCardView cardIndentBox;
    private TextView txtIndentTitle, txtIndentSub;
    private MaterialSwitch switchFirstLineIndent;
    private TextView lblSpacingSection;
    private MaterialCardView cardFontSizeBox, cardLineHeightBox, cardParaSpacingBox, cardHorizMarginBox, cardVertMarginBox;
    private TextView lblFontSizeTitle, txtFontSizeSheetValue;
    private TextView lblLineHeightTitle, txtLineHeightSheetValue;
    private TextView lblParaSpacingTitle, txtParaSpacingSheetValue;
    private TextView lblHorizMarginTitle, txtHorizMarginSheetValue;
    private TextView lblVertMarginTitle, txtVertMarginSheetValue;
    private ImageButton btnFontMinus, btnFontPlus, btnLineMinus, btnLinePlus, btnParaMinus, btnParaPlus;
    private ImageButton btnHorizMinus, btnHorizPlus, btnVertMinus, btnVertPlus;
    private SeekBar seekFontSizeSheet, seekLineHeightSheet, seekParaSpacingSheet, seekHorizMarginSheet, seekVertMarginSheet;

    // Tab 3: Reading & Display
    private TextView lblReadingModeSection, lblBehaviorSection, lblToolsSection;
    private MaterialCardView btnModeScrollSheet, btnModePaginatedSheet, cardBehaviorBox;
    private TextView txtModeScrollTitle, txtModeScrollSub, txtModePaginatedTitle, txtModePaginatedSub;
    private TextView txtTapToTurnTitle, txtTapToTurnSub;
    private TextView txtKeepScreenTitle, txtKeepScreenSub;
    private TextView txtHideSysTitle, txtHideSysSub;
    private TextView txtBottomInfoTitle, txtBottomInfoSub;
    private View divBehavior1, divBehavior2, divBehavior3;
    private MaterialSwitch switchTapToTurn, switchKeepScreenOn, switchHideSystemBars, switchShowBottomProgress;
    private MaterialButton btnSheetAutoScroll, btnSheetTtsSettings;

    public void setInitialData(
            ReaderStyleConfig config,
            List<CustomFontEntity> fonts,
            int initialTab,
            Listener listener
    ) {
        this.styleConfig = config != null ? config.copy() : new ReaderStyleConfig();
        this.customFonts = fonts != null ? new ArrayList<>(fonts) : new ArrayList<>();
        this.currentTab = Math.max(TAB_APPEARANCE, Math.min(TAB_READING, initialTab));
        this.listener = listener;
    }

    public void refreshCustomFonts(List<CustomFontEntity> fonts, String activeFontKey) {
        this.customFonts = fonts != null ? new ArrayList<>(fonts) : new ArrayList<>();
        if (styleConfig != null && activeFontKey != null) {
            styleConfig.fontKey = activeFontKey;
        }
        if (rootView != null && isAdded()) {
            renderCustomFontChips();
            updateFontSelectionUi();
            updateLivePreview();
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> {
            FrameLayout bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_reader_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        this.rootView = view;
        if (styleConfig == null) {
            styleConfig = ReaderStyleConfig.load(requireContext());
        }

        bindViews(view);
        setupListeners();
        syncControlsFromConfig();
        selectTab(currentTab);
        applySheetPalette();
    }

    private void bindViews(View v) {
        sheetSettingsRoot = v.findViewById(R.id.sheetSettingsRoot);
        sheetDragHandle = v.findViewById(R.id.sheetDragHandle);
        txtSettingsTitle = v.findViewById(R.id.txtSettingsTitle);
        btnResetTypography = v.findViewById(R.id.btnResetTypography);
        btnCloseSettingsSheet = v.findViewById(R.id.btnCloseSettingsSheet);
        layoutSettingsTabContainer = v.findViewById(R.id.layoutSettingsTabContainer);
        tabAppearance = v.findViewById(R.id.tabAppearance);
        tabTypography = v.findViewById(R.id.tabTypography);
        tabReading = v.findViewById(R.id.tabReading);
        containerAppearance = v.findViewById(R.id.containerAppearance);
        containerTypography = v.findViewById(R.id.containerTypography);
        containerReading = v.findViewById(R.id.containerReading);

        // Tab 1
        cardLivePreview = v.findViewById(R.id.cardLivePreview);
        txtPreviewTitle = v.findViewById(R.id.txtPreviewTitle);
        txtPreviewBody = v.findViewById(R.id.txtPreviewBody);
        lblThemePresets = v.findViewById(R.id.lblThemePresets);
        swatchLight = v.findViewById(R.id.swatchLight);
        swatchSepia = v.findViewById(R.id.swatchSepia);
        swatchCream = v.findViewById(R.id.swatchCream);
        swatchSlate = v.findViewById(R.id.swatchSlate);
        swatchDark = v.findViewById(R.id.swatchDark);
        swatchOled = v.findViewById(R.id.swatchOled);
        swatchSystem = v.findViewById(R.id.swatchSystem);
        lblLight = v.findViewById(R.id.lblLight);
        lblSepia = v.findViewById(R.id.lblSepia);
        lblCream = v.findViewById(R.id.lblCream);
        lblSlate = v.findViewById(R.id.lblSlate);
        lblDark = v.findViewById(R.id.lblDark);
        lblOled = v.findViewById(R.id.lblOled);
        lblSystem = v.findViewById(R.id.lblSystem);
        lblBrightnessSection = v.findViewById(R.id.lblBrightnessSection);
        cardBrightnessBox = v.findViewById(R.id.cardBrightnessBox);
        iconBrightness = v.findViewById(R.id.iconBrightness);
        txtSysBrightTitle = v.findViewById(R.id.txtSysBrightTitle);
        txtSysBrightSub = v.findViewById(R.id.txtSysBrightSub);
        switchSystemBrightness = v.findViewById(R.id.switchSystemBrightness);
        layoutManualBrightness = v.findViewById(R.id.layoutManualBrightness);
        seekBrightness = v.findViewById(R.id.seekBrightness);
        txtBrightnessValue = v.findViewById(R.id.txtBrightnessValue);

        // Tab 2
        lblFontSection = v.findViewById(R.id.lblFontSection);
        btnImportFontSheet = v.findViewById(R.id.btnImportFontSheet);
        btnFontSerif = v.findViewById(R.id.btnFontSerif);
        btnFontSans = v.findViewById(R.id.btnFontSans);
        btnFontMono = v.findViewById(R.id.btnFontMono);
        btnFontCursive = v.findViewById(R.id.btnFontCursive);
        txtFontSerifSample = v.findViewById(R.id.txtFontSerifSample);
        txtFontSerifLabel = v.findViewById(R.id.txtFontSerifLabel);
        txtFontSansSample = v.findViewById(R.id.txtFontSansSample);
        txtFontSansLabel = v.findViewById(R.id.txtFontSansLabel);
        txtFontMonoSample = v.findViewById(R.id.txtFontMonoSample);
        txtFontMonoLabel = v.findViewById(R.id.txtFontMonoLabel);
        txtFontCursiveSample = v.findViewById(R.id.txtFontCursiveSample);
        txtFontCursiveLabel = v.findViewById(R.id.txtFontCursiveLabel);
        scrollCustomFontsSheet = v.findViewById(R.id.scrollCustomFontsSheet);
        llCustomFontsSheet = v.findViewById(R.id.llCustomFontsSheet);
        lblAlignmentSection = v.findViewById(R.id.lblAlignmentSection);
        layoutAlignContainer = v.findViewById(R.id.layoutAlignContainer);
        btnAlignLeftSheet = v.findViewById(R.id.btnAlignLeftSheet);
        btnAlignJustifySheet = v.findViewById(R.id.btnAlignJustifySheet);
        iconAlignLeftSheet = v.findViewById(R.id.iconAlignLeftSheet);
        iconAlignJustifySheet = v.findViewById(R.id.iconAlignJustifySheet);
        txtAlignLeftSheet = v.findViewById(R.id.txtAlignLeftSheet);
        txtAlignJustifySheet = v.findViewById(R.id.txtAlignJustifySheet);
        cardIndentBox = v.findViewById(R.id.cardIndentBox);
        txtIndentTitle = v.findViewById(R.id.txtIndentTitle);
        txtIndentSub = v.findViewById(R.id.txtIndentSub);
        switchFirstLineIndent = v.findViewById(R.id.switchFirstLineIndent);
        lblSpacingSection = v.findViewById(R.id.lblSpacingSection);

        cardFontSizeBox = v.findViewById(R.id.cardFontSizeBox);
        cardLineHeightBox = v.findViewById(R.id.cardLineHeightBox);
        cardParaSpacingBox = v.findViewById(R.id.cardParaSpacingBox);
        cardHorizMarginBox = v.findViewById(R.id.cardHorizMarginBox);
        cardVertMarginBox = v.findViewById(R.id.cardVertMarginBox);

        lblFontSizeTitle = v.findViewById(R.id.lblFontSizeTitle);
        txtFontSizeSheetValue = v.findViewById(R.id.txtFontSizeSheetValue);
        lblLineHeightTitle = v.findViewById(R.id.lblLineHeightTitle);
        txtLineHeightSheetValue = v.findViewById(R.id.txtLineHeightSheetValue);
        lblParaSpacingTitle = v.findViewById(R.id.lblParaSpacingTitle);
        txtParaSpacingSheetValue = v.findViewById(R.id.txtParaSpacingSheetValue);
        lblHorizMarginTitle = v.findViewById(R.id.lblHorizMarginTitle);
        txtHorizMarginSheetValue = v.findViewById(R.id.txtHorizMarginSheetValue);
        lblVertMarginTitle = v.findViewById(R.id.lblVertMarginTitle);
        txtVertMarginSheetValue = v.findViewById(R.id.txtVertMarginSheetValue);

        btnFontMinus = v.findViewById(R.id.btnFontMinus);
        btnFontPlus = v.findViewById(R.id.btnFontPlus);
        btnLineMinus = v.findViewById(R.id.btnLineMinus);
        btnLinePlus = v.findViewById(R.id.btnLinePlus);
        btnParaMinus = v.findViewById(R.id.btnParaMinus);
        btnParaPlus = v.findViewById(R.id.btnParaPlus);
        btnHorizMinus = v.findViewById(R.id.btnHorizMinus);
        btnHorizPlus = v.findViewById(R.id.btnHorizPlus);
        btnVertMinus = v.findViewById(R.id.btnVertMinus);
        btnVertPlus = v.findViewById(R.id.btnVertPlus);

        seekFontSizeSheet = v.findViewById(R.id.seekFontSizeSheet);
        seekLineHeightSheet = v.findViewById(R.id.seekLineHeightSheet);
        seekParaSpacingSheet = v.findViewById(R.id.seekParaSpacingSheet);
        seekHorizMarginSheet = v.findViewById(R.id.seekHorizMarginSheet);
        seekVertMarginSheet = v.findViewById(R.id.seekVertMarginSheet);

        // Tab 3
        lblReadingModeSection = v.findViewById(R.id.lblReadingModeSection);
        lblBehaviorSection = v.findViewById(R.id.lblBehaviorSection);
        lblToolsSection = v.findViewById(R.id.lblToolsSection);
        btnModeScrollSheet = v.findViewById(R.id.btnModeScrollSheet);
        btnModePaginatedSheet = v.findViewById(R.id.btnModePaginatedSheet);
        cardBehaviorBox = v.findViewById(R.id.cardBehaviorBox);
        txtModeScrollTitle = v.findViewById(R.id.txtModeScrollTitle);
        txtModeScrollSub = v.findViewById(R.id.txtModeScrollSub);
        txtModePaginatedTitle = v.findViewById(R.id.txtModePaginatedTitle);
        txtModePaginatedSub = v.findViewById(R.id.txtModePaginatedSub);
        txtTapToTurnTitle = v.findViewById(R.id.txtTapToTurnTitle);
        txtTapToTurnSub = v.findViewById(R.id.txtTapToTurnSub);
        txtKeepScreenTitle = v.findViewById(R.id.txtKeepScreenTitle);
        txtKeepScreenSub = v.findViewById(R.id.txtKeepScreenSub);
        txtHideSysTitle = v.findViewById(R.id.txtHideSysTitle);
        txtHideSysSub = v.findViewById(R.id.txtHideSysSub);
        txtBottomInfoTitle = v.findViewById(R.id.txtBottomInfoTitle);
        txtBottomInfoSub = v.findViewById(R.id.txtBottomInfoSub);
        divBehavior1 = v.findViewById(R.id.divBehavior1);
        divBehavior2 = v.findViewById(R.id.divBehavior2);
        divBehavior3 = v.findViewById(R.id.divBehavior3);
        switchTapToTurn = v.findViewById(R.id.switchTapToTurn);
        switchKeepScreenOn = v.findViewById(R.id.switchKeepScreenOn);
        switchHideSystemBars = v.findViewById(R.id.switchHideSystemBars);
        switchShowBottomProgress = v.findViewById(R.id.switchShowBottomProgress);
        btnSheetAutoScroll = v.findViewById(R.id.btnSheetAutoScroll);
        btnSheetTtsSettings = v.findViewById(R.id.btnSheetTtsSettings);
    }

    private void setupListeners() {
        btnCloseSettingsSheet.setOnClickListener(v -> dismiss());
        tabAppearance.setOnClickListener(v -> selectTab(TAB_APPEARANCE));
        tabTypography.setOnClickListener(v -> selectTab(TAB_TYPOGRAPHY));
        tabReading.setOnClickListener(v -> selectTab(TAB_READING));

        btnResetTypography.setOnClickListener(v -> {
            styleConfig.resetTypographyDefaults();
            syncControlsFromConfig();
            applySheetPalette();
            emitStyleChanged(false, true, true, false);
        });

        // Theme presets
        bindThemeClick(rootView.findViewById(R.id.themeCardLight), "light");
        bindThemeClick(rootView.findViewById(R.id.themeCardSepia), "sepia");
        bindThemeClick(rootView.findViewById(R.id.themeCardCream), "cream");
        bindThemeClick(rootView.findViewById(R.id.themeCardSlate), "slate");
        bindThemeClick(rootView.findViewById(R.id.themeCardDark), "dark");
        bindThemeClick(rootView.findViewById(R.id.themeCardOled), "oled");
        bindThemeClick(rootView.findViewById(R.id.themeCardSystem), "system");

        // Brightness
        switchSystemBrightness.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            styleConfig.useSystemBrightness = isChecked;
            layoutManualBrightness.setVisibility(isChecked ? View.GONE : View.VISIBLE);
            emitStyleChanged(false, false, false, true);
        });
        seekBrightness.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || bindingControls) return;
                styleConfig.customBrightness = (5 + progress) / 100f;
                txtBrightnessValue.setText(String.format(Locale.US, "%d%%", 5 + progress));
                emitStyleChanged(false, false, false, true);
            }
        });

        // Fonts
        btnFontSerif.setOnClickListener(v -> selectFont("serif"));
        btnFontSans.setOnClickListener(v -> selectFont("sans-serif"));
        btnFontMono.setOnClickListener(v -> selectFont("monospace"));
        btnFontCursive.setOnClickListener(v -> selectFont("cursive"));
        btnImportFontSheet.setOnClickListener(v -> {
            if (listener != null) listener.onImportFontRequested();
        });

        // Alignment & Indent
        btnAlignLeftSheet.setOnClickListener(v -> {
            styleConfig.justified = false;
            updateAlignmentUi();
            updateLivePreview();
            emitStyleChanged(false, false, true, false);
        });
        btnAlignJustifySheet.setOnClickListener(v -> {
            styleConfig.justified = true;
            updateAlignmentUi();
            updateLivePreview();
            emitStyleChanged(false, false, true, false);
        });
        switchFirstLineIndent.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            styleConfig.firstLineIndent = isChecked;
            updateLivePreview();
            emitStyleChanged(false, false, true, false);
        });

        // 1. Font size: 0.75..2.00 (step 0.05 -> max 25)
        seekFontSizeSheet.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || bindingControls) return;
                styleConfig.fontScale = 0.75f + progress * 0.05f;
                txtFontSizeSheetValue.setText(String.format(Locale.US, "%d%%", Math.round(styleConfig.fontScale * 100)));
                updateLivePreview();
                emitStyleChanged(false, false, true, false);
            }
        });
        btnFontMinus.setOnClickListener(v -> stepSeekBar(seekFontSizeSheet, -1));
        btnFontPlus.setOnClickListener(v -> stepSeekBar(seekFontSizeSheet, 1));

        // 2. Line height: 1.2..2.2 (step 0.1 -> max 10)
        seekLineHeightSheet.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || bindingControls) return;
                styleConfig.lineSpacingMultiplier = 1.2f + progress * 0.1f;
                txtLineHeightSheetValue.setText(String.format(Locale.US, "%.1fx", styleConfig.lineSpacingMultiplier));
                updateLivePreview();
                emitStyleChanged(false, false, true, false);
            }
        });
        btnLineMinus.setOnClickListener(v -> stepSeekBar(seekLineHeightSheet, -1));
        btnLinePlus.setOnClickListener(v -> stepSeekBar(seekLineHeightSheet, 1));

        // 3. Paragraph spacing: 0..28dp (step 2dp -> max 14)
        seekParaSpacingSheet.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || bindingControls) return;
                styleConfig.paragraphSpacingDp = progress * 2;
                txtParaSpacingSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.paragraphSpacingDp));
                emitStyleChanged(false, false, true, false);
            }
        });
        btnParaMinus.setOnClickListener(v -> stepSeekBar(seekParaSpacingSheet, -1));
        btnParaPlus.setOnClickListener(v -> stepSeekBar(seekParaSpacingSheet, 1));

        // 4. Horizontal margin: 8..40dp (step 2dp -> max 16)
        seekHorizMarginSheet.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || bindingControls) return;
                styleConfig.horizontalMarginDp = 8 + progress * 2;
                txtHorizMarginSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.horizontalMarginDp));
                emitStyleChanged(false, false, true, false);
            }
        });
        btnHorizMinus.setOnClickListener(v -> stepSeekBar(seekHorizMarginSheet, -1));
        btnHorizPlus.setOnClickListener(v -> stepSeekBar(seekHorizMarginSheet, 1));

        // 5. Vertical margin: 4..40dp (step 2dp -> max 18)
        seekVertMarginSheet.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || bindingControls) return;
                styleConfig.verticalMarginDp = 4 + progress * 2;
                txtVertMarginSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.verticalMarginDp));
                emitStyleChanged(false, false, true, true);
            }
        });
        btnVertMinus.setOnClickListener(v -> stepSeekBar(seekVertMarginSheet, -1));
        btnVertPlus.setOnClickListener(v -> stepSeekBar(seekVertMarginSheet, 1));

        // Tab 3: Reading mode
        btnModeScrollSheet.setOnClickListener(v -> {
            if (!styleConfig.paginatedMode) return;
            styleConfig.paginatedMode = false;
            styleConfig.save(requireContext());
            updateReadingModeUi();
            if (listener != null) listener.onReadingModeChanged(false);
        });
        btnModePaginatedSheet.setOnClickListener(v -> {
            if (styleConfig.paginatedMode) return;
            styleConfig.paginatedMode = true;
            styleConfig.save(requireContext());
            updateReadingModeUi();
            if (listener != null) listener.onReadingModeChanged(true);
        });

        switchTapToTurn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            styleConfig.tapToTurnPage = isChecked;
            emitStyleChanged(false, false, false, false);
        });
        switchKeepScreenOn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            styleConfig.keepScreenOn = isChecked;
            emitStyleChanged(false, false, false, true);
        });
        switchHideSystemBars.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            styleConfig.hideSystemBars = isChecked;
            emitStyleChanged(false, false, false, true);
        });
        switchShowBottomProgress.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            styleConfig.showBottomProgress = isChecked;
            emitStyleChanged(false, false, false, true);
        });

        btnSheetAutoScroll.setOnClickListener(v -> {
            dismiss();
            if (listener != null) listener.onToggleAutoScrollRequested();
        });
        btnSheetTtsSettings.setOnClickListener(v -> {
            dismiss();
            if (listener != null) listener.onOpenTtsSettingsRequested();
        });
    }

    private void bindThemeClick(View view, String themeKey) {
        if (view == null) return;
        view.setOnClickListener(v -> {
            styleConfig.themeKey = themeKey;
            applySheetPalette();
            emitStyleChanged(true, false, false, true);
        });
    }

    private void selectFont(String fontKey) {
        styleConfig.fontKey = fontKey;
        updateFontSelectionUi();
        renderCustomFontChips();
        updateLivePreview();
        emitStyleChanged(false, true, true, false);
    }

    private void stepSeekBar(SeekBar seekBar, int delta) {
        int next = Math.max(0, Math.min(seekBar.getMax(), seekBar.getProgress() + delta));
        if (next == seekBar.getProgress()) return;
        seekBar.setProgress(next);
        if (seekBar == seekFontSizeSheet) {
            styleConfig.fontScale = 0.75f + next * 0.05f;
            txtFontSizeSheetValue.setText(String.format(Locale.US, "%d%%", Math.round(styleConfig.fontScale * 100)));
            updateLivePreview();
            emitStyleChanged(false, false, true, false);
        } else if (seekBar == seekLineHeightSheet) {
            styleConfig.lineSpacingMultiplier = 1.2f + next * 0.1f;
            txtLineHeightSheetValue.setText(String.format(Locale.US, "%.1fx", styleConfig.lineSpacingMultiplier));
            updateLivePreview();
            emitStyleChanged(false, false, true, false);
        } else if (seekBar == seekParaSpacingSheet) {
            styleConfig.paragraphSpacingDp = next * 2;
            txtParaSpacingSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.paragraphSpacingDp));
            emitStyleChanged(false, false, true, false);
        } else if (seekBar == seekHorizMarginSheet) {
            styleConfig.horizontalMarginDp = 8 + next * 2;
            txtHorizMarginSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.horizontalMarginDp));
            emitStyleChanged(false, false, true, false);
        } else if (seekBar == seekVertMarginSheet) {
            styleConfig.verticalMarginDp = 4 + next * 2;
            txtVertMarginSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.verticalMarginDp));
            emitStyleChanged(false, false, true, true);
        }
    }

    private void emitStyleChanged(
            boolean themeChanged,
            boolean fontChanged,
            boolean paginationNeeded,
            boolean windowBehaviorChanged
    ) {
        if (!isAdded()) return;
        styleConfig.save(requireContext());
        if (listener != null) {
            listener.onStyleChanged(
                    styleConfig.copy(),
                    themeChanged,
                    fontChanged,
                    paginationNeeded,
                    windowBehaviorChanged
            );
        }
    }

    private void selectTab(int tab) {
        currentTab = tab;
        containerAppearance.setVisibility(tab == TAB_APPEARANCE ? View.VISIBLE : View.GONE);
        containerTypography.setVisibility(tab == TAB_TYPOGRAPHY ? View.VISIBLE : View.GONE);
        containerReading.setVisibility(tab == TAB_READING ? View.VISIBLE : View.GONE);
        updateTabPillsUi();
    }

    private void syncControlsFromConfig() {
        bindingControls = true;

        switchSystemBrightness.setChecked(styleConfig.useSystemBrightness);
        layoutManualBrightness.setVisibility(styleConfig.useSystemBrightness ? View.GONE : View.VISIBLE);
        int brightPct = Math.max(5, Math.min(100, Math.round(styleConfig.customBrightness * 100)));
        seekBrightness.setProgress(brightPct - 5);
        txtBrightnessValue.setText(String.format(Locale.US, "%d%%", brightPct));

        switchFirstLineIndent.setChecked(styleConfig.firstLineIndent);

        int fontProgress = Math.round((styleConfig.fontScale - 0.75f) / 0.05f);
        seekFontSizeSheet.setProgress(Math.max(0, Math.min(25, fontProgress)));
        txtFontSizeSheetValue.setText(String.format(Locale.US, "%d%%", Math.round(styleConfig.fontScale * 100)));

        int lineProgress = Math.round((styleConfig.lineSpacingMultiplier - 1.2f) / 0.1f);
        seekLineHeightSheet.setProgress(Math.max(0, Math.min(10, lineProgress)));
        txtLineHeightSheetValue.setText(String.format(Locale.US, "%.1fx", styleConfig.lineSpacingMultiplier));

        int paraProgress = styleConfig.paragraphSpacingDp / 2;
        seekParaSpacingSheet.setProgress(Math.max(0, Math.min(14, paraProgress)));
        txtParaSpacingSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.paragraphSpacingDp));

        int horizProgress = (styleConfig.horizontalMarginDp - 8) / 2;
        seekHorizMarginSheet.setProgress(Math.max(0, Math.min(16, horizProgress)));
        txtHorizMarginSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.horizontalMarginDp));

        int vertProgress = (styleConfig.verticalMarginDp - 4) / 2;
        seekVertMarginSheet.setProgress(Math.max(0, Math.min(18, vertProgress)));
        txtVertMarginSheetValue.setText(String.format(Locale.US, "%ddp", styleConfig.verticalMarginDp));

        switchTapToTurn.setChecked(styleConfig.tapToTurnPage);
        switchKeepScreenOn.setChecked(styleConfig.keepScreenOn);
        switchHideSystemBars.setChecked(styleConfig.hideSystemBars);
        switchShowBottomProgress.setChecked(styleConfig.showBottomProgress);

        bindingControls = false;
        renderCustomFontChips();
    }

    private void applySheetPalette() {
        if (!isAdded()) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());

        ViewCompat.setBackgroundTintList(sheetSettingsRoot, ColorStateList.valueOf(p.chromeBgColor));
        sheetDragHandle.setBackgroundColor(p.chromeDividerColor);
        txtSettingsTitle.setTextColor(p.primaryTextColor);
        btnResetTypography.setTextColor(p.accentColor);
        btnCloseSettingsSheet.setImageTintList(ColorStateList.valueOf(p.secondaryTextColor));

        // Section labels
        lblThemePresets.setTextColor(p.accentColor);
        lblBrightnessSection.setTextColor(p.accentColor);
        lblFontSection.setTextColor(p.accentColor);
        btnImportFontSheet.setTextColor(p.accentColor);
        lblAlignmentSection.setTextColor(p.accentColor);
        lblSpacingSection.setTextColor(p.accentColor);
        lblReadingModeSection.setTextColor(p.accentColor);
        lblBehaviorSection.setTextColor(p.accentColor);
        lblToolsSection.setTextColor(p.accentColor);

        // Card surfaces
        MaterialCardView[] cards = new MaterialCardView[]{
                cardBrightnessBox, cardIndentBox, cardFontSizeBox, cardLineHeightBox,
                cardParaSpacingBox, cardHorizMarginBox, cardVertMarginBox, cardBehaviorBox
        };
        for (MaterialCardView card : cards) {
            card.setCardBackgroundColor(p.cardBgColor);
            card.setStrokeColor(p.cardStrokeColor);
        }

        // Primary & Secondary labels
        TextView[] primaryLabels = new TextView[]{
                txtSysBrightTitle, txtIndentTitle, lblFontSizeTitle, lblLineHeightTitle,
                lblParaSpacingTitle, lblHorizMarginTitle, lblVertMarginTitle,
                txtTapToTurnTitle, txtKeepScreenTitle, txtHideSysTitle, txtBottomInfoTitle
        };
        for (TextView tv : primaryLabels) {
            tv.setTextColor(p.primaryTextColor);
        }

        TextView[] secondaryLabels = new TextView[]{
                txtSysBrightSub, txtIndentSub, txtTapToTurnSub,
                txtKeepScreenSub, txtHideSysSub, txtBottomInfoSub
        };
        for (TextView tv : secondaryLabels) {
            tv.setTextColor(p.secondaryTextColor);
        }

        // Accent value badges & step buttons
        TextView[] accentValues = new TextView[]{
                txtBrightnessValue, txtFontSizeSheetValue, txtLineHeightSheetValue,
                txtParaSpacingSheetValue, txtHorizMarginSheetValue, txtVertMarginSheetValue
        };
        for (TextView tv : accentValues) {
            tv.setTextColor(p.accentColor);
        }

        ColorStateList accentTint = ColorStateList.valueOf(p.accentColor);
        iconBrightness.setImageTintList(accentTint);
        ImageButton[] stepButtons = new ImageButton[]{
                btnFontMinus, btnFontPlus, btnLineMinus, btnLinePlus,
                btnParaMinus, btnParaPlus, btnHorizMinus, btnHorizPlus, btnVertMinus, btnVertPlus
        };
        for (ImageButton btn : stepButtons) {
            btn.setImageTintList(accentTint);
        }

        SeekBar[] seekBars = new SeekBar[]{
                seekBrightness, seekFontSizeSheet, seekLineHeightSheet,
                seekParaSpacingSheet, seekHorizMarginSheet, seekVertMarginSheet
        };
        for (SeekBar sb : seekBars) {
            sb.setProgressTintList(accentTint);
            sb.setThumbTintList(accentTint);
        }

        divBehavior1.setBackgroundColor(p.chromeDividerColor);
        divBehavior2.setBackgroundColor(p.chromeDividerColor);
        divBehavior3.setBackgroundColor(p.chromeDividerColor);

        btnSheetAutoScroll.setTextColor(p.accentColor);
        btnSheetAutoScroll.setStrokeColor(ColorStateList.valueOf(p.cardStrokeColor));
        btnSheetTtsSettings.setTextColor(p.accentColor);
        btnSheetTtsSettings.setStrokeColor(ColorStateList.valueOf(p.cardStrokeColor));

        updateTabPillsUi();
        updateThemeSwatchesUi(p);
        updateFontSelectionUi();
        updateAlignmentUi();
        updateReadingModeUi();
        updateLivePreview();
        renderCustomFontChips();
    }

    private void updateTabPillsUi() {
        if (!isAdded()) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());
        ViewCompat.setBackgroundTintList(layoutSettingsTabContainer, ColorStateList.valueOf(p.chipUnselectedBgColor));

        applyTabPillStyle(tabAppearance, currentTab == TAB_APPEARANCE, p);
        applyTabPillStyle(tabTypography, currentTab == TAB_TYPOGRAPHY, p);
        applyTabPillStyle(tabReading, currentTab == TAB_READING, p);
    }

    private void applyTabPillStyle(TextView tab, boolean active, ReaderStyleConfig.ThemePalette p) {
        ViewCompat.setBackgroundTintList(tab, ColorStateList.valueOf(
                active ? p.cardBgColor : Color.TRANSPARENT));
        tab.setTextColor(active ? p.accentColor : p.secondaryTextColor);
        tab.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void updateThemeSwatchesUi(ReaderStyleConfig.ThemePalette p) {
        String key = styleConfig.themeKey != null ? styleConfig.themeKey : "sepia";
        int strokeSelected = dp(3);
        int strokeNormal = dp(1);

        updateSingleSwatch(swatchLight, lblLight, "light".equals(key), p, strokeSelected, strokeNormal);
        updateSingleSwatch(swatchSepia, lblSepia, "sepia".equals(key), p, strokeSelected, strokeNormal);
        updateSingleSwatch(swatchCream, lblCream, "cream".equals(key), p, strokeSelected, strokeNormal);
        updateSingleSwatch(swatchSlate, lblSlate, "slate".equals(key), p, strokeSelected, strokeNormal);
        updateSingleSwatch(swatchDark, lblDark, "dark".equals(key), p, strokeSelected, strokeNormal);
        updateSingleSwatch(swatchOled, lblOled, "oled".equals(key) || "midnight".equals(key), p, strokeSelected, strokeNormal);
        updateSingleSwatch(swatchSystem, lblSystem, "system".equals(key), p, strokeSelected, strokeNormal);
    }

    private void updateSingleSwatch(
            MaterialCardView swatch,
            TextView label,
            boolean selected,
            ReaderStyleConfig.ThemePalette p,
            int strokeSelected,
            int strokeNormal
    ) {
        swatch.setStrokeColor(selected ? p.accentColor : p.chromeDividerColor);
        swatch.setStrokeWidth(selected ? strokeSelected : strokeNormal);
        label.setTextColor(selected ? p.accentColor : p.secondaryTextColor);
        label.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void updateFontSelectionUi() {
        if (!isAdded()) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());
        String key = styleConfig.fontKey != null ? styleConfig.fontKey : "serif";

        updateFontCardUi(btnFontSerif, txtFontSerifSample, txtFontSerifLabel, "serif".equals(key), p);
        updateFontCardUi(btnFontSans, txtFontSansSample, txtFontSansLabel, "sans-serif".equals(key), p);
        updateFontCardUi(btnFontMono, txtFontMonoSample, txtFontMonoLabel, "monospace".equals(key), p);
        updateFontCardUi(btnFontCursive, txtFontCursiveSample, txtFontCursiveLabel, "cursive".equals(key), p);
    }

    private void updateFontCardUi(
            LinearLayout card,
            TextView sample,
            TextView label,
            boolean selected,
            ReaderStyleConfig.ThemePalette p
    ) {
        ViewCompat.setBackgroundTintList(card, ColorStateList.valueOf(
                selected ? p.chipSelectedBgColor : p.chipUnselectedBgColor));
        sample.setTextColor(selected ? p.accentColor : p.primaryTextColor);
        label.setTextColor(selected ? p.accentColor : p.secondaryTextColor);
        label.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void updateAlignmentUi() {
        if (!isAdded()) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());
        ViewCompat.setBackgroundTintList(layoutAlignContainer, ColorStateList.valueOf(p.chipUnselectedBgColor));

        boolean justify = styleConfig.justified;
        ViewCompat.setBackgroundTintList(btnAlignLeftSheet, ColorStateList.valueOf(
                !justify ? p.cardBgColor : Color.TRANSPARENT));
        iconAlignLeftSheet.setImageTintList(ColorStateList.valueOf(!justify ? p.accentColor : p.secondaryTextColor));
        txtAlignLeftSheet.setTextColor(!justify ? p.accentColor : p.secondaryTextColor);
        txtAlignLeftSheet.setTypeface(null, !justify ? Typeface.BOLD : Typeface.NORMAL);

        ViewCompat.setBackgroundTintList(btnAlignJustifySheet, ColorStateList.valueOf(
                justify ? p.cardBgColor : Color.TRANSPARENT));
        iconAlignJustifySheet.setImageTintList(ColorStateList.valueOf(justify ? p.accentColor : p.secondaryTextColor));
        txtAlignJustifySheet.setTextColor(justify ? p.accentColor : p.secondaryTextColor);
        txtAlignJustifySheet.setTypeface(null, justify ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void updateReadingModeUi() {
        if (!isAdded()) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());
        boolean paginated = styleConfig.paginatedMode;

        btnModeScrollSheet.setCardBackgroundColor(!paginated ? p.chipSelectedBgColor : p.cardBgColor);
        btnModeScrollSheet.setStrokeColor(!paginated ? p.accentColor : p.cardStrokeColor);
        btnModeScrollSheet.setStrokeWidth(!paginated ? dp(2) : dp(1));
        txtModeScrollTitle.setTextColor(!paginated ? p.accentColor : p.primaryTextColor);
        txtModeScrollSub.setTextColor(p.secondaryTextColor);

        btnModePaginatedSheet.setCardBackgroundColor(paginated ? p.chipSelectedBgColor : p.cardBgColor);
        btnModePaginatedSheet.setStrokeColor(paginated ? p.accentColor : p.cardStrokeColor);
        btnModePaginatedSheet.setStrokeWidth(paginated ? dp(2) : dp(1));
        txtModePaginatedTitle.setTextColor(paginated ? p.accentColor : p.primaryTextColor);
        txtModePaginatedSub.setTextColor(p.secondaryTextColor);
    }

    @SuppressLint("WrongConstant")
    private void updateLivePreview() {
        if (!isAdded()) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());
        cardLivePreview.setCardBackgroundColor(p.bgColor);
        cardLivePreview.setStrokeColor(p.chromeDividerColor);

        Typeface tf = FontsRepository.resolveTypeface(styleConfig.fontKey);
        txtPreviewTitle.setTextColor(p.primaryTextColor);
        txtPreviewTitle.setTypeface(tf, Typeface.BOLD);

        txtPreviewBody.setTextColor(p.textColor);
        txtPreviewBody.setTypeface(tf, Typeface.NORMAL);
        txtPreviewBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.min(20f, 13.5f * styleConfig.fontScale));
        txtPreviewBody.setLineSpacing(0f, styleConfig.lineSpacingMultiplier);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            txtPreviewBody.setJustificationMode(styleConfig.justified
                    ? android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD
                    : android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE);
        } else {
            txtPreviewBody.setJustificationMode(styleConfig.justified
                    ? Layout.JUSTIFICATION_MODE_INTER_WORD
                    : Layout.JUSTIFICATION_MODE_NONE);
        }

        String sample = getString(R.string.reader_settings_preview_body);
        if (styleConfig.firstLineIndent) {
            SpannableStringBuilder ssb = new SpannableStringBuilder(sample);
            ssb.setSpan(new LeadingMarginSpan.Standard(dp(18), 0), 0, ssb.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            txtPreviewBody.setText(ssb);
        } else {
            txtPreviewBody.setText(sample);
        }
    }

    private void renderCustomFontChips() {
        if (llCustomFontsSheet == null || !isAdded()) return;
        llCustomFontsSheet.removeAllViews();
        if (customFonts.isEmpty()) {
            scrollCustomFontsSheet.setVisibility(View.GONE);
            return;
        }
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(requireContext());
        scrollCustomFontsSheet.setVisibility(View.VISIBLE);
        for (CustomFontEntity font : customFonts) {
            String key = FontsRepository.CUSTOM_FONT_PREFIX + font.getFilePath();
            boolean selected = key.equals(styleConfig.fontKey);

            TextView chip = new TextView(requireContext());
            chip.setText(font.getDisplayName());
            chip.setTextSize(12f);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            chip.setBackgroundResource(R.drawable.bg_reader_pill);
            ViewCompat.setBackgroundTintList(chip, ColorStateList.valueOf(
                    selected ? p.chipSelectedBgColor : p.chipUnselectedBgColor));
            chip.setTextColor(selected ? p.accentColor : p.primaryTextColor);
            chip.setTypeface(FontsRepository.resolveTypeface(key), selected ? Typeface.BOLD : Typeface.NORMAL);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(6));
            chip.setLayoutParams(lp);

            chip.setOnClickListener(v -> selectFont(key));
            chip.setOnLongClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.reader_settings_delete_font_title)
                        .setMessage(getString(R.string.reader_settings_delete_font_msg, font.getDisplayName()))
                        .setPositiveButton(R.string.btn_delete, (d, w) -> {
                            if (key.equals(styleConfig.fontKey)) {
                                selectFont("serif");
                            }
                            if (listener != null) listener.onDeleteCustomFontRequested(font);
                        })
                        .setNegativeButton(R.string.btn_cancel, null)
                        .show();
                return true;
            });
            llCustomFontsSheet.addView(chip);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private abstract static class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }
}
