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
import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.databinding.ActivityAiDictionaryBinding;
import com.example.group12.translate.AiAnalysis;
import com.example.group12.translate.DictionaryEntry;
import com.example.group12.translate.TranslatorRepository;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Locale;

public class AiDictionaryActivity extends AppCompatActivity {

    private static final String STATE_FROM_LANG = "state_from_lang";
    private static final String STATE_TO_LANG = "state_to_lang";
    private static final String STATE_SELECTED_TEXT = "state_selected_text";
    private static final String STATE_TRANSLATED_TEXT = "state_translated_text";

    private static final String[] LANG_CODES = {"en", "vi", "ja", "ko", "zh", "fr", "de", "es", "th", "id"};
    private static final String[] LANG_NAMES = {"Anh", "Việt", "Nhật", "Hàn", "Trung", "Pháp", "Đức", "Tây Ban Nha", "Thái", "Indonesia"};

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
            toLang = savedInstanceState.getString(STATE_TO_LANG, "vi");
            selectedText = savedInstanceState.getString(STATE_SELECTED_TEXT, "");
            translatedText = savedInstanceState.getString(STATE_TRANSLATED_TEXT, "");
        } else if (getIntent() != null && getIntent().hasExtra("selected_text")) {
            String t = getIntent().getStringExtra("selected_text");
            if (t != null && !t.trim().isEmpty()) selectedText = t;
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
                Toast.makeText(this, "Chưa có bản dịch để đọc", Toast.LENGTH_SHORT).show();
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
        binding.tvTranslated.setText("Đang phân tích…");
        binding.tvEngineBadge.setText("");
        translator.analyze(this, text, fromLang, toLang, new TranslatorRepository.AnalysisCallback() {
            @Override
            public void onSuccess(AiAnalysis a) {
                if (isFinishing() || isDestroyed()) return;
                translatedText = a.translation;
                binding.tvTranslated.setText(a.translation.isEmpty() ? "(không có bản dịch)" : a.translation);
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
                binding.tvTranslated.setText("Không dịch được: " + error);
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
            binding.tvDictCount.setText("0 từ");
            TextView hint = new TextView(this);
            hint.setText("Cần cấu hình OpenRouter API key (trong Cá nhân → Agents) để trích xuất từ vựng.");
            hint.setTextColor(0xFF9CA3AF);
            hint.setTextSize(12);
            hint.setPadding(0, 24, 0, 8);
            card.addView(hint, card.indexOfChild(saveBtn));
            return;
        }
        binding.tvDictCount.setText(entries.size() + " từ / cụm từ");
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
            ((TextView) child).setText(langName(fromLang) + " - " + langName(toLang) + " ∨");
        }
    }

    private void showLanguageDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_language, null);
        final Spinner spFrom = v.findViewById(R.id.spinnerFrom);
        final Spinner spTo = v.findViewById(R.id.spinnerTo);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, LANG_NAMES);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFrom.setAdapter(adapter);
        spTo.setAdapter(adapter);
        spFrom.setSelection(indexOf(fromLang));
        spTo.setSelection(indexOf(toLang));
        new MaterialAlertDialogBuilder(this)
                .setTitle("Chọn ngôn ngữ")
                .setView(v)
                .setPositiveButton("Dịch", (d, w) -> {
                    fromLang = LANG_CODES[spFrom.getSelectedItemPosition()];
                    toLang = LANG_CODES[spTo.getSelectedItemPosition()];
                    updateLanguageCard();
                    if (!selectedText.isEmpty()) analyzeText(selectedText);
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showApiKeyDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_ai_api_key, null);
        final EditText edt = v.findViewById(R.id.edtApiKey);
        edt.setText(translator.getApiKey(this));
        new MaterialAlertDialogBuilder(this)
                .setTitle("Gemini API key")
                .setView(v)
                .setPositiveButton("Lưu", (d, w) -> {
                    translator.setApiKey(this, edt.getText().toString());
                    Toast.makeText(this, "Đã lưu API key", Toast.LENGTH_SHORT).show();
                    if (!selectedText.isEmpty()) analyzeText(selectedText);
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private int indexOf(String code) {
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equalsIgnoreCase(code)) return i;
        }
        return 0;
    }

    private String langName(String code) {
        return LANG_NAMES[indexOf(code)];
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dict_read");
        } else {
            Toast.makeText(this, "Đang khởi tạo giọng đọc...", Toast.LENGTH_SHORT).show();
        }
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady && tts != null) {
                tts.setLanguage(Locale.forLanguageTag("vi-VN"));
            }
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