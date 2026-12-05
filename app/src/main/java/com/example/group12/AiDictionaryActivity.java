package com.example.group12;

import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.group12.databinding.ActivityAiDictionaryBinding;
import com.example.group12.translate.AiAnalysis;
import com.example.group12.translate.DictionaryEntry;
import com.example.group12.translate.TranslatorRepository;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.LanguageManager;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Locale;

public class AiDictionaryActivity extends BaseActivity {

    private static final String STATE_FROM_LANG = "state_from_lang";
    private static final String STATE_TO_LANG = "state_to_lang";
    private static final String STATE_SELECTED_TEXT = "state_selected_text";
    private static final String STATE_TRANSLATED_TEXT = "state_translated_text";

    private static final String[] LANG_CODES = {"en", "vi", "ja", "ko", "zh", "fr", "de", "es", "th", "id"};

    private ActivityAiDictionaryBinding binding;
    private TranslatorRepository translator;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String translatedText = "";
    private String selectedText = "";

    private String fromLang = "en";
    private String toLang = "vi";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAiDictionaryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.nestedScrollView,
                binding.bottomBarContainer,
                true
        );

        translator = new TranslatorRepository(this);

        if (savedInstanceState != null) {
            fromLang = savedInstanceState.getString(STATE_FROM_LANG, "en");
            toLang = savedInstanceState.getString(STATE_TO_LANG, LanguageManager.getCurrentLanguage(this));
            selectedText = savedInstanceState.getString(STATE_SELECTED_TEXT, "");
            translatedText = savedInstanceState.getString(STATE_TRANSLATED_TEXT, "");
        } else {
            toLang = LanguageManager.getCurrentLanguage(this);
            fromLang = "en".equalsIgnoreCase(toLang) ? "vi" : "en";
            if (getIntent() != null && getIntent().hasExtra("selected_text")) {
                String t = getIntent().getStringExtra("selected_text");
                if (t != null && !t.trim().isEmpty()) selectedText = t;
            }
        }
        updateLanguageCard();
        if (!selectedText.isEmpty()) {
            binding.tvSelectedText.setText(selectedText);
            binding.tvNote.setVisibility(View.GONE);
            analyzeText(selectedText);
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnClose.setOnClickListener(v -> finish());

        binding.btnListenTrial.setOnClickListener(v -> {
            if (translatedText.isEmpty()) {
                Toast.makeText(this, R.string.dict_no_translation_to_read, Toast.LENGTH_SHORT).show();
                return;
            }
            speak(translatedText);
        });

        binding.cardLanguage.setOnClickListener(v -> showLanguageDialog());
        binding.cardLanguage.setOnLongClickListener(v -> {
            showApiKeyDialog();
            return true;
        });

        initTts();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_FROM_LANG, fromLang);
        outState.putString(STATE_TO_LANG, toLang);
        outState.putString(STATE_SELECTED_TEXT, selectedText);
        outState.putString(STATE_TRANSLATED_TEXT, translatedText);
    }

    private void analyzeText(String text) {
        binding.tvTranslated.setText(R.string.dict_analyzing);
        binding.tvEngineBadge.setText("");
        translator.analyze(this, text, fromLang, toLang, new TranslatorRepository.AnalysisCallback() {
            @Override
            public void onSuccess(AiAnalysis a) {
                if (isFinishing() || isDestroyed()) return;
                translatedText = a.translation;
                binding.tvTranslated.setText(a.translation.isEmpty()
                        ? getString(R.string.dict_no_translation) : a.translation);
                binding.tvEngineBadge.setText(a.engine);
                if (a.explanation != null && !a.explanation.isEmpty()) {
                    binding.tvExplain.setText(a.explanation);
                    binding.tvExplain.setVisibility(View.VISIBLE);
                } else {
                    binding.tvExplain.setVisibility(View.GONE);
                }
                populateDictionary(a.dictionary);
            }

            @Override
            public void onFailure(String error) {
                if (isFinishing() || isDestroyed()) return;
                binding.tvTranslated.setText(getString(R.string.dict_translate_error_prefix, error));
                binding.tvEngineBadge.setText("");
                populateDictionary(null);
                Toast.makeText(AiDictionaryActivity.this, error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void populateDictionary(List<DictionaryEntry> entries) {
        LinearLayout card = (LinearLayout) binding.tvDictCount.getParent().getParent();
        View saveBtn = binding.btnSaveVocab;
        View header = (View) binding.tvDictCount.getParent();
        for (int i = card.getChildCount() - 1; i >= 0; i--) {
            View ch = card.getChildAt(i);
            if (ch != header && ch != saveBtn) {
                card.removeViewAt(i);
            }
        }
        if (entries == null || entries.isEmpty()) {
            binding.tvDictCount.setText(R.string.dict_count_zero);
            TextView hint = new TextView(this);
            hint.setText(R.string.dict_need_key_hint);
            hint.setTextColor(MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF64748B));
            hint.setTextSize(12);
            hint.setPadding(0, 24, 0, 8);
            card.addView(hint, card.indexOfChild(saveBtn));
            return;
        }
        binding.tvDictCount.setText(getString(R.string.dict_count_format, entries.size()));
        for (DictionaryEntry de : entries) {
            View item = getLayoutInflater().inflate(R.layout.item_dict_word, card, false);
            ((TextView) item.findViewById(R.id.tvDictWord)).setText(de.word);
            ((TextView) item.findViewById(R.id.tvDictPhonetic)).setText(de.phonetic);
            String meaning = (de.type != null && !de.type.isEmpty() ? de.type + " · " : "") + de.meaning;
            ((TextView) item.findViewById(R.id.tvDictMeaning)).setText(meaning);
            item.findViewById(R.id.cardDictSpeak).setOnClickListener(v -> speak(de.word));
            card.addView(item, card.indexOfChild(saveBtn));
        }
    }

    private void updateLanguageCard() {
        View child = binding.cardLanguage.getChildAt(0);
        if (child instanceof TextView) {
            ((TextView) child).setText(getString(R.string.dict_lang_pair_format, langName(fromLang), langName(toLang)));
        }
    }

    private void showLanguageDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_language, null);
        final Spinner spFrom = v.findViewById(R.id.spinnerFrom);
        final Spinner spTo = v.findViewById(R.id.spinnerTo);
        String[] langNames = getResources().getStringArray(R.array.dict_lang_names);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, langNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFrom.setAdapter(adapter);
        spTo.setAdapter(adapter);
        spFrom.setSelection(indexOf(fromLang));
        spTo.setSelection(indexOf(toLang));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dict_lang_picker_title)
                .setView(v)
                .setPositiveButton(R.string.dict_translate_action, (d, w) -> {
                    fromLang = LANG_CODES[spFrom.getSelectedItemPosition()];
                    toLang = LANG_CODES[spTo.getSelectedItemPosition()];
                    updateLanguageCard();
                    updateTtsLanguage();
                    if (!selectedText.isEmpty()) analyzeText(selectedText);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void showApiKeyDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_ai_api_key, null);
        final EditText edt = v.findViewById(R.id.edtApiKey);
        edt.setText(translator.getApiKey(this));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.ai_api_key_dialog_title)
                .setView(v)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    translator.setApiKey(this, edt.getText().toString());
                    Toast.makeText(this, R.string.ai_api_key_saved, Toast.LENGTH_SHORT).show();
                    if (!selectedText.isEmpty()) analyzeText(selectedText);
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private int indexOf(String code) {
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equalsIgnoreCase(code)) return i;
        }
        return 0;
    }

    private String langName(String code) {
        String[] langNames = getResources().getStringArray(R.array.dict_lang_names);
        int idx = indexOf(code);
        return idx >= 0 && idx < langNames.length ? langNames[idx] : code;
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            updateTtsLanguage();
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dict_read");
        } else {
            Toast.makeText(this, R.string.dict_tts_initializing, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateTtsLanguage() {
        if (!ttsReady || tts == null) return;
        String tag;
        switch (toLang != null ? toLang.toLowerCase(Locale.ROOT) : "vi") {
            case "en": tag = "en-US"; break;
            case "ja": tag = "ja-JP"; break;
            case "ko": tag = "ko-KR"; break;
            case "zh": tag = "zh-CN"; break;
            case "fr": tag = "fr-FR"; break;
            case "de": tag = "de-DE"; break;
            case "es": tag = "es-ES"; break;
            case "th": tag = "th-TH"; break;
            case "id": tag = "id-ID"; break;
            default: tag = "vi-VN"; break;
        }
        tts.setLanguage(Locale.forLanguageTag(tag));
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            updateTtsLanguage();
        });
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}