package com.example.group12;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

public class AiDictionaryActivity extends BaseActivity {

    private static final String STATE_FROM_LANG = "state_from_lang";
    private static final String STATE_TO_LANG = "state_to_lang";
    private static final String STATE_SELECTED_TEXT = "state_selected_text";
    private static final String STATE_TRANSLATED_TEXT = "state_translated_text";
    private static final String STATE_DETECTED_SOURCE_LANG = "state_detected_source_lang";

    private static final String VOCAB_PREFS = "saved_vocab_prefs";
    private static final String KEY_SAVED_VOCAB = "saved_vocab_items";
    private static final int MAX_SAVED_VOCAB = 100;

    private static final String[] FROM_LANG_CODES = {"auto", "en", "vi", "ja", "ko", "zh", "fr", "de", "es", "th", "id"};
    private static final String[] TO_LANG_CODES = {"en", "vi", "ja", "ko", "zh", "fr", "de", "es", "th", "id"};

    private ActivityAiDictionaryBinding binding;
    private TranslatorRepository translator;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String translatedText = "";
    private String selectedText = "";
    private String detectedSourceLang = "";
    private final List<DictionaryEntry> currentEntries = new ArrayList<>();
    private final AtomicInteger lookupSeq = new AtomicInteger(0);

    private String fromLang = "auto";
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
            fromLang = savedInstanceState.getString(STATE_FROM_LANG, "auto");
            toLang = savedInstanceState.getString(STATE_TO_LANG, LanguageManager.getCurrentLanguage(this));
            selectedText = savedInstanceState.getString(STATE_SELECTED_TEXT, "");
            translatedText = savedInstanceState.getString(STATE_TRANSLATED_TEXT, "");
            detectedSourceLang = savedInstanceState.getString(STATE_DETECTED_SOURCE_LANG, "");
        } else {
            toLang = LanguageManager.getCurrentLanguage(this);
            fromLang = "auto";
            if (getIntent() != null && getIntent().hasExtra("selected_text")) {
                String t = getIntent().getStringExtra("selected_text");
                if (t != null && !t.trim().isEmpty()) {
                    selectedText = t.trim();
                }
            }
        }

        updateLanguageCard();
        updateSavedVocabButton();

        if (!selectedText.isEmpty()) {
            binding.edtInputText.setText(selectedText);
            binding.edtInputText.setSelection(selectedText.length());
            analyzeText(selectedText);
        } else {
            resetResultsToEmpty();
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnClose.setOnClickListener(v -> finish());

        binding.btnLookup.setOnClickListener(v -> submitInputLookup());
        binding.edtInputText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                submitInputLookup();
                return true;
            }
            return false;
        });

        binding.btnClearInput.setOnClickListener(v -> {
            binding.edtInputText.setText("");
            selectedText = "";
            translatedText = "";
            detectedSourceLang = "";
            lookupSeq.incrementAndGet();
            resetResultsToEmpty();
            binding.edtInputText.requestFocus();
        });

        binding.btnCopySelected.setOnClickListener(v -> copyCurrentText());

        binding.btnSwapLang.setOnClickListener(v -> swapLanguages());

        binding.switchExplainContext.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding.cardExplainContext.getVisibility() == View.VISIBLE) {
                binding.tvExplain.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            }
        });

        binding.btnListenTrial.setOnClickListener(v -> {
            if (translatedText.isEmpty()) {
                Toast.makeText(this, R.string.dict_no_translation_to_read, Toast.LENGTH_SHORT).show();
                return;
            }
            speak(translatedText, toLang);
        });

        binding.btnSaveVocab.setOnClickListener(v -> saveCurrentVocabulary());
        binding.btnViewSavedVocab.setOnClickListener(v -> showSavedVocabularyDialog());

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
        String currentInput = binding.edtInputText.getText() != null
                ? binding.edtInputText.getText().toString().trim()
                : selectedText;
        outState.putString(STATE_SELECTED_TEXT, currentInput);
        outState.putString(STATE_TRANSLATED_TEXT, translatedText);
        outState.putString(STATE_DETECTED_SOURCE_LANG, detectedSourceLang);
    }

    private void submitInputLookup() {
        String raw = binding.edtInputText.getText() != null
                ? binding.edtInputText.getText().toString().trim()
                : "";
        if (raw.isEmpty()) {
            Toast.makeText(this, R.string.dict_empty_input, Toast.LENGTH_SHORT).show();
            return;
        }
        selectedText = raw;
        hideKeyboard();
        analyzeText(selectedText);
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        }
    }

    private void resetResultsToEmpty() {
        currentEntries.clear();
        binding.tvTranslated.setText(R.string.dict_empty_translation_placeholder);
        binding.tvEngineBadge.setText("");
        binding.cardExplainContext.setVisibility(View.GONE);
        binding.tvExplain.setText("");
        binding.tvDictCount.setText(R.string.dict_count_zero);
        binding.dictItemsContainer.removeAllViews();
    }

    private void copyCurrentText() {
        String text = binding.edtInputText.getText() != null
                ? binding.edtInputText.getText().toString().trim()
                : "";
        if (text.isEmpty()) {
            text = translatedText;
        }
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(this, R.string.dict_empty_input, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("dictionary_text", text));
            Toast.makeText(this, R.string.dict_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private void swapLanguages() {
        String effectiveFrom = !"auto".equalsIgnoreCase(fromLang)
                ? fromLang
                : detectedSourceLang;
        if (effectiveFrom == null || effectiveFrom.trim().isEmpty()
                || "auto".equalsIgnoreCase(effectiveFrom)) {
            Toast.makeText(this, R.string.dict_swap_auto_hint, Toast.LENGTH_SHORT).show();
            showLanguageDialog();
            return;
        }
        String oldTo = toLang;
        if (!effectiveFrom.equalsIgnoreCase(oldTo)
                && indexOf(TO_LANG_CODES, effectiveFrom) >= 0
                && indexOf(FROM_LANG_CODES, oldTo) >= 0) {
            fromLang = oldTo;
            toLang = effectiveFrom;
        }
        detectedSourceLang = "";
        updateLanguageCard();
        String currentInput = binding.edtInputText.getText() != null
                ? binding.edtInputText.getText().toString().trim()
                : selectedText;
        if (!currentInput.isEmpty()) {
            selectedText = currentInput;
            analyzeText(selectedText);
        }
    }

    private void analyzeText(String text) {
        final int reqId = lookupSeq.incrementAndGet();
        translatedText = "";
        detectedSourceLang = "";
        currentEntries.clear();
        binding.tvTranslated.setText(R.string.dict_analyzing);
        binding.tvEngineBadge.setText("");
        binding.cardExplainContext.setVisibility(View.GONE);
        binding.tvExplain.setText("");
        binding.dictItemsContainer.removeAllViews();
        binding.tvDictCount.setText(R.string.dict_count_zero);

        translator.analyze(this, text, fromLang, toLang, new TranslatorRepository.AnalysisCallback() {
            @Override
            public void onSuccess(AiAnalysis a) {
                if (isFinishing() || isDestroyed() || reqId != lookupSeq.get()) return;
                translatedText = a.translation != null ? a.translation.trim() : "";
                detectedSourceLang = a.detectedSourceLang != null ? a.detectedSourceLang.trim() : "";
                binding.tvTranslated.setText(translatedText.isEmpty()
                        ? getString(R.string.dict_no_translation) : translatedText);
                binding.tvEngineBadge.setText(a.engine != null ? a.engine : "");
                if (a.explanation != null && !a.explanation.trim().isEmpty()) {
                    binding.tvExplain.setText(a.explanation.trim());
                    binding.cardExplainContext.setVisibility(View.VISIBLE);
                    binding.tvExplain.setVisibility(
                            binding.switchExplainContext.isChecked() ? View.VISIBLE : View.GONE
                    );
                } else {
                    binding.cardExplainContext.setVisibility(View.GONE);
                }
                populateDictionary(a.dictionary);
            }

            @Override
            public void onFailure(String error) {
                if (isFinishing() || isDestroyed() || reqId != lookupSeq.get()) return;
                translatedText = "";
                binding.tvTranslated.setText(getString(R.string.dict_translate_error_prefix, error));
                binding.tvEngineBadge.setText("");
                binding.cardExplainContext.setVisibility(View.GONE);
                populateDictionary(null);
                Toast.makeText(AiDictionaryActivity.this, error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void populateDictionary(List<DictionaryEntry> entries) {
        currentEntries.clear();
        binding.dictItemsContainer.removeAllViews();

        if (entries == null || entries.isEmpty()) {
            binding.tvDictCount.setText(R.string.dict_count_zero);
            TextView hint = new TextView(this);
            hint.setText(R.string.dict_need_key_hint);
            hint.setTextColor(MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF64748B));
            hint.setTextSize(12);
            hint.setPadding(0, 16, 0, 4);
            binding.dictItemsContainer.addView(hint);
            return;
        }

        currentEntries.addAll(entries);
        binding.tvDictCount.setText(getString(R.string.dict_count_format, entries.size()));
        String wordSpeechLang = resolveSourceSpeechLang();

        int dividerColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOutlineVariant, 0xFFE2E8F0);
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < entries.size(); i++) {
            DictionaryEntry de = entries.get(i);
            if (i > 0) {
                View divider = new View(this);
                LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        Math.max(1, Math.round(density))
                );
                divider.setLayoutParams(divLp);
                divider.setBackgroundColor(dividerColor);
                binding.dictItemsContainer.addView(divider);
            }

            View item = getLayoutInflater().inflate(R.layout.item_dict_word, binding.dictItemsContainer, false);
            ((TextView) item.findViewById(R.id.tvDictWord)).setText(de.word);
            TextView tvPhonetic = item.findViewById(R.id.tvDictPhonetic);
            if (de.phonetic != null && !de.phonetic.trim().isEmpty()) {
                tvPhonetic.setVisibility(View.VISIBLE);
                tvPhonetic.setText(de.phonetic.trim());
            } else {
                tvPhonetic.setVisibility(View.GONE);
            }
            String meaning = (de.type != null && !de.type.isEmpty() ? de.type + " · " : "") + de.meaning;
            ((TextView) item.findViewById(R.id.tvDictMeaning)).setText(meaning);
            item.findViewById(R.id.cardDictSpeak).setOnClickListener(v -> speak(de.word, wordSpeechLang));
            binding.dictItemsContainer.addView(item);
        }
    }

    private String resolveSourceSpeechLang() {
        if (!"auto".equalsIgnoreCase(fromLang)) {
            return fromLang;
        }
        if (detectedSourceLang != null && !detectedSourceLang.trim().isEmpty()) {
            return detectedSourceLang.trim();
        }
        return "en";
    }

    private void saveCurrentVocabulary() {
        List<DictionaryEntry> toSave = new ArrayList<>();
        if (!currentEntries.isEmpty()) {
            toSave.addAll(currentEntries);
        } else if (!selectedText.isEmpty() && !translatedText.isEmpty()) {
            DictionaryEntry fallback = new DictionaryEntry();
            fallback.word = selectedText;
            fallback.meaning = translatedText;
            toSave.add(fallback);
        }

        if (toSave.isEmpty()) {
            Toast.makeText(this, R.string.dict_vocab_nothing_to_save, Toast.LENGTH_SHORT).show();
            return;
        }

        JSONArray arr = loadSavedVocabArray();
        int addedCount = 0;

        for (DictionaryEntry entry : toSave) {
            String word = entry.word != null ? entry.word.trim() : "";
            String meaning = entry.meaning != null ? entry.meaning.trim() : "";
            String type = entry.type != null ? entry.type.trim() : "";
            if (word.isEmpty() || meaning.isEmpty()) continue;

            boolean exists = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null
                        && word.equalsIgnoreCase(obj.optString("word", ""))
                        && type.equalsIgnoreCase(obj.optString("type", ""))
                        && meaning.equalsIgnoreCase(obj.optString("meaning", ""))) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("word", word);
                    obj.put("phonetic", entry.phonetic != null ? entry.phonetic.trim() : "");
                    obj.put("type", type);
                    obj.put("meaning", meaning);
                    obj.put("fromLang", resolveSourceSpeechLang());
                    obj.put("toLang", toLang);
                    // Prepend newest item
                    JSONArray updated = new JSONArray();
                    updated.put(obj);
                    for (int i = 0; i < arr.length() && updated.length() < MAX_SAVED_VOCAB; i++) {
                        updated.put(arr.get(i));
                    }
                    arr = updated;
                    addedCount++;
                } catch (Exception ignored) {
                }
            }
        }

        if (addedCount > 0) {
            saveVocabArray(arr);
            updateSavedVocabButton();
            Toast.makeText(this, getString(R.string.dict_vocab_saved, addedCount), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.dict_vocab_already_saved, Toast.LENGTH_SHORT).show();
        }
    }

    private void showSavedVocabularyDialog() {
        JSONArray arr = loadSavedVocabArray();
        if (arr.length() == 0) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.dict_vocab_dialog_title, 0))
                    .setMessage(R.string.dict_vocab_empty)
                    .setPositiveButton(R.string.btn_close, null)
                    .show();
            return;
        }

        List<JSONObject> items = new ArrayList<>();
        String[] labels = new String[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            items.add(o != null ? o : new JSONObject());
            String word = o != null ? o.optString("word", "") : "";
            String phonetic = o != null ? o.optString("phonetic", "") : "";
            String type = o != null ? o.optString("type", "") : "";
            String meaning = o != null ? o.optString("meaning", "") : "";
            StringBuilder line = new StringBuilder(word);
            if (!phonetic.isEmpty()) line.append(" ").append(phonetic);
            line.append("\n");
            if (!type.isEmpty()) line.append(type).append(" · ");
            line.append(meaning);
            labels[i] = line.toString();
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dict_vocab_dialog_title, items.size()))
                .setItems(labels, (dialog, which) -> {
                    if (which >= 0 && which < items.size()) {
                        JSONObject chosen = items.get(which);
                        String w = chosen.optString("word", "").trim();
                        if (!w.isEmpty()) {
                            String savedFrom = chosen.optString("fromLang", "");
                            String savedTo = chosen.optString("toLang", "");
                            if (!savedFrom.isEmpty() && indexOf(FROM_LANG_CODES, savedFrom) >= 0) {
                                fromLang = savedFrom;
                            }
                            if (!savedTo.isEmpty() && indexOf(TO_LANG_CODES, savedTo) >= 0) {
                                toLang = savedTo;
                            }
                            updateLanguageCard();
                            binding.edtInputText.setText(w);
                            binding.edtInputText.setSelection(w.length());
                            selectedText = w;
                            analyzeText(w);
                        }
                    }
                })
                .setNeutralButton(R.string.dict_vocab_clear_all, (d, w) -> {
                    saveVocabArray(new JSONArray());
                    updateSavedVocabButton();
                    Toast.makeText(this, R.string.dict_vocab_cleared, Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton(R.string.btn_close, null);

        androidx.appcompat.app.AlertDialog dialog = builder.create();
        if (dialog.getListView() != null) {
            dialog.getListView().setOnItemLongClickListener((parent, view, position, id) -> {
                if (position >= 0 && position < items.size()) {
                    String removedWord = items.get(position).optString("word", "");
                    JSONArray next = new JSONArray();
                    for (int i = 0; i < items.size(); i++) {
                        if (i != position) {
                            next.put(items.get(i));
                        }
                    }
                    saveVocabArray(next);
                    updateSavedVocabButton();
                    dialog.dismiss();
                    Toast.makeText(this, getString(R.string.dict_vocab_deleted, removedWord), Toast.LENGTH_SHORT).show();
                    if (next.length() > 0) {
                        showSavedVocabularyDialog();
                    }
                    return true;
                }
                return false;
            });
        }
        dialog.show();
    }

    private JSONArray loadSavedVocabArray() {
        SharedPreferences prefs = getSharedPreferences(VOCAB_PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_SAVED_VOCAB, "[]");
        try {
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void saveVocabArray(JSONArray arr) {
        getSharedPreferences(VOCAB_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SAVED_VOCAB, arr != null ? arr.toString() : "[]")
                .apply();
    }

    private void updateSavedVocabButton() {
        int count = loadSavedVocabArray().length();
        binding.btnViewSavedVocab.setText(getString(R.string.dict_vocab_view_btn, count));
    }

    private void updateLanguageCard() {
        View child = binding.cardLanguage.getChildAt(0);
        if (child instanceof TextView) {
            ((TextView) child).setText(getString(R.string.dict_lang_pair_format,
                    fromLangName(fromLang), toLangName(toLang)));
        }
    }

    private void showLanguageDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_language, null);
        final Spinner spFrom = v.findViewById(R.id.spinnerFrom);
        final Spinner spTo = v.findViewById(R.id.spinnerTo);

        String[] fromNames = getResources().getStringArray(R.array.dict_from_lang_names);
        ArrayAdapter<String> fromAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, fromNames);
        fromAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFrom.setAdapter(fromAdapter);
        spFrom.setSelection(Math.max(0, indexOf(FROM_LANG_CODES, fromLang)));

        String[] toNames = getResources().getStringArray(R.array.dict_lang_names);
        ArrayAdapter<String> toAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, toNames);
        toAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spTo.setAdapter(toAdapter);
        spTo.setSelection(Math.max(0, indexOf(TO_LANG_CODES, toLang)));

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dict_lang_picker_title)
                .setView(v)
                .setPositiveButton(R.string.dict_translate_action, (d, w) -> {
                    fromLang = FROM_LANG_CODES[spFrom.getSelectedItemPosition()];
                    toLang = TO_LANG_CODES[spTo.getSelectedItemPosition()];
                    updateLanguageCard();
                    String currentInput = binding.edtInputText.getText() != null
                            ? binding.edtInputText.getText().toString().trim()
                            : selectedText;
                    if (!currentInput.isEmpty()) {
                        selectedText = currentInput;
                        analyzeText(selectedText);
                    }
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
                    String currentInput = binding.edtInputText.getText() != null
                            ? binding.edtInputText.getText().toString().trim()
                            : selectedText;
                    if (!currentInput.isEmpty()) {
                        selectedText = currentInput;
                        analyzeText(selectedText);
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private int indexOf(String[] codes, String code) {
        if (code == null) return -1;
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equalsIgnoreCase(code)) return i;
        }
        return -1;
    }

    private String fromLangName(String code) {
        String[] names = getResources().getStringArray(R.array.dict_from_lang_names);
        int idx = indexOf(FROM_LANG_CODES, code);
        return idx >= 0 && idx < names.length ? names[idx] : code;
    }

    private String toLangName(String code) {
        String[] names = getResources().getStringArray(R.array.dict_lang_names);
        int idx = indexOf(TO_LANG_CODES, code);
        return idx >= 0 && idx < names.length ? names[idx] : code;
    }

    private void speak(String text, String langCode) {
        if (ttsReady && tts != null) {
            applyTtsLanguage(langCode);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dict_read");
        } else {
            Toast.makeText(this, R.string.dict_tts_initializing, Toast.LENGTH_SHORT).show();
        }
    }

    private void applyTtsLanguage(String langCode) {
        if (!ttsReady || tts == null) return;
        String tag;
        switch (langCode != null ? langCode.toLowerCase(Locale.ROOT) : "vi") {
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
            applyTtsLanguage(toLang);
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
