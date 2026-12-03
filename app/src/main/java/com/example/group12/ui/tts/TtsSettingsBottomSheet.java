package com.example.group12.ui.tts;

import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.group12.R;
import com.example.group12.service.TtsMediaSessionService;
import com.example.group12.util.TtsEngineHelper;
import com.example.group12.util.TtsPronunciationStore;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// BottomSheet cai dat nhanh TTS tren man hinh doc sach
// Cho phep chinh toc do, hen gio tat, sua phat am, chon giong theo engine, chuyen engine
public class TtsSettingsBottomSheet extends BottomSheetDialogFragment {

    public interface TtsSettingsListener {
        void onSpeedChanged(float speed);
        void onVoiceChanged(Voice voice);
        void onEngineChanged(String enginePackage);
    }

    private TtsSettingsListener listener;
    private TextToSpeech tts;
    private float currentSpeed = 1.0f;
    private List<Voice> currentViVoices = new ArrayList<>();
    private List<TextToSpeech.EngineInfo> availableEngines = new ArrayList<>();

    private boolean isInitialEngineSelection = true;
    private boolean isInitialVoiceSelection = true;

    public void setTts(TextToSpeech tts) {
        this.tts = tts;
    }

    public void setListener(TtsSettingsListener listener) {
        this.listener = listener;
    }

    public void setCurrentSpeed(float speed) {
        this.currentSpeed = speed;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_tts_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        TextView txtSpeedValue = view.findViewById(R.id.txtSpeedValue);
        SeekBar seekBarSpeed = view.findViewById(R.id.seekBarSpeed);
        TextView txtSleepTimerLabel = view.findViewById(R.id.txtSleepTimerLabel);
        View btnTimerOff = view.findViewById(R.id.btnTimerOff);
        View btnTimer15 = view.findViewById(R.id.btnTimer15);
        View btnTimer30 = view.findViewById(R.id.btnTimer30);
        View btnTimer60 = view.findViewById(R.id.btnTimer60);
        Spinner spinnerVoice = view.findViewById(R.id.spinnerVoice);
        Spinner spinnerEngine = view.findViewById(R.id.spinnerEngine);
        View btnPronunciationRules = view.findViewById(R.id.btnPronunciationRules);
        View btnOpenTtsSettings = view.findViewById(R.id.btnOpenTtsSettings);

        // === Toc do doc (0.5x - 2.0x) ===
        int initialProgress = Math.round(currentSpeed * 10) - 5;
        seekBarSpeed.setProgress(Math.max(0, Math.min(15, initialProgress)));
        txtSpeedValue.setText(String.format(Locale.US, "%.1fx", currentSpeed));

        seekBarSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float speed = (progress + 5) / 10.0f;
                txtSpeedValue.setText(String.format(Locale.US, "%.1fx", speed));
                if (fromUser && listener != null) {
                    listener.onSpeedChanged(speed);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        // === Hẹn giờ tắt TTS ===
        TtsMediaSessionService.getSleepTimerEndMsLive().observe(getViewLifecycleOwner(), endMs -> {
            if (endMs != null && endMs > System.currentTimeMillis()) {
                long minsLeft = Math.max(1, (endMs - System.currentTimeMillis() + 59_999L) / 60_000L);
                txtSleepTimerLabel.setText("Hẹn giờ tắt: còn ~" + minsLeft + " phút");
            } else {
                txtSleepTimerLabel.setText("Hẹn giờ tắt: Tắt");
            }
        });

        View.OnClickListener timerClick = v -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc == null) {
                Toast.makeText(requireContext(), "TTS chưa chạy", Toast.LENGTH_SHORT).show();
                return;
            }
            int id = v.getId();
            if (id == R.id.btnTimerOff) {
                svc.cancelSleepTimer();
                Toast.makeText(requireContext(), "Đã tắt hẹn giờ", Toast.LENGTH_SHORT).show();
            } else if (id == R.id.btnTimer15) {
                svc.setSleepTimerMinutes(15);
                Toast.makeText(requireContext(), "TTS sẽ tự dừng sau 15 phút", Toast.LENGTH_SHORT).show();
            } else if (id == R.id.btnTimer30) {
                svc.setSleepTimerMinutes(30);
                Toast.makeText(requireContext(), "TTS sẽ tự dừng sau 30 phút", Toast.LENGTH_SHORT).show();
            } else if (id == R.id.btnTimer60) {
                svc.setSleepTimerMinutes(60);
                Toast.makeText(requireContext(), "TTS sẽ tự dừng sau 60 phút", Toast.LENGTH_SHORT).show();
            }
        };
        btnTimerOff.setOnClickListener(timerClick);
        btnTimer15.setOnClickListener(timerClick);
        btnTimer30.setOnClickListener(timerClick);
        btnTimer60.setOnClickListener(timerClick);

        // === Quy tac sua phat am ===
        btnPronunciationRules.setOnClickListener(v -> showPronunciationRulesDialog());

        // === Thiet lap Engine va Giong doc ===
        if (tts != null) {
            availableEngines = TtsEngineHelper.getAvailableEngines(tts);
            List<String> engineNames = new ArrayList<>();
            int selectedEngineIdx = 0;

            String currentDefaultEngine = tts.getDefaultEngine();

            for (int i = 0; i < availableEngines.size(); i++) {
                TextToSpeech.EngineInfo engine = availableEngines.get(i);
                engineNames.add(engine.label);
                if (engine.name.equals(currentDefaultEngine)) {
                    selectedEngineIdx = i;
                }
            }

            if (engineNames.isEmpty()) {
                engineNames.add("Engine mặc định thiết bị");
            }

            ArrayAdapter<String> engineAdapter = new ArrayAdapter<>(
                    requireContext(),
                    android.R.layout.simple_spinner_item,
                    engineNames);
            engineAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinnerEngine.setAdapter(engineAdapter);
            spinnerEngine.setSelection(selectedEngineIdx);

            updateVoicesForCurrentEngine(spinnerVoice);

            spinnerEngine.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                    if (isInitialEngineSelection) {
                        isInitialEngineSelection = false;
                        return;
                    }
                    if (position >= 0 && position < availableEngines.size()) {
                        TextToSpeech.EngineInfo selectedEngine = availableEngines.get(position);
                        if (listener != null) {
                            listener.onEngineChanged(selectedEngine.name);
                        }
                        isInitialVoiceSelection = true;
                        updateVoicesForCurrentEngine(spinnerVoice);
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });

            spinnerVoice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                    if (isInitialVoiceSelection) {
                        isInitialVoiceSelection = false;
                        return;
                    }
                    if (position >= 0 && position < currentViVoices.size()) {
                        Voice selectedVoice = currentViVoices.get(position);
                        if (listener != null) {
                            listener.onVoiceChanged(selectedVoice);
                        }
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
        }

        btnOpenTtsSettings.setOnClickListener(v -> {
            Intent intent = new Intent("com.android.settings.TTS_SETTINGS");
            startActivity(intent);
        });
    }

    private void showPronunciationRulesDialog() {
        List<TtsPronunciationStore.Rule> rules = TtsPronunciationStore.loadRules(requireContext());
        String[] items = new String[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            TtsPronunciationStore.Rule r = rules.get(i);
            items[i] = r.pattern + "  →  " + r.replacement;
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sửa phát âm TTS (" + rules.size() + ")")
                .setPositiveButton("+ Thêm quy tắc", (d, w) -> showAddRuleDialog())
                .setNegativeButton("Đóng", null);

        if (items.length > 0) {
            builder.setItems(items, (d, which) -> new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Xóa quy tắc")
                    .setMessage("Xóa quy tắc “" + items[which] + "”?")
                    .setPositiveButton("Xóa", (d2, w2) -> {
                        TtsPronunciationStore.removeRuleAt(requireContext(), which);
                        Toast.makeText(requireContext(), "Đã xóa quy tắc", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Hủy", null)
                    .show());
        } else {
            builder.setMessage("Chưa có quy tắc nào.\nVí dụ: thay “Hyouka” → “Hi-ô-ka” để giọng đọc tự nhiên hơn.");
        }
        builder.show();
    }

    private void showAddRuleDialog() {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        EditText edtSource = new EditText(requireContext());
        edtSource.setHint("Từ gốc (ví dụ: Hyouka)");
        EditText edtTarget = new EditText(requireContext());
        edtTarget.setHint("Đọc thành (ví dụ: Hi ô ka)");
        layout.addView(edtSource);
        layout.addView(edtTarget);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Thêm quy tắc phát âm")
                .setView(layout)
                .setPositiveButton("Lưu", (d, w) -> {
                    String src = edtSource.getText().toString().trim();
                    String dst = edtTarget.getText().toString().trim();
                    if (!src.isEmpty()) {
                        TtsPronunciationStore.addRule(requireContext(), src, dst);
                        Toast.makeText(requireContext(), "Đã thêm: " + src + " → " + dst, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void updateVoicesForCurrentEngine(Spinner spinnerVoice) {
        if (tts == null) return;

        currentViVoices = TtsEngineHelper.getVietnameseVoices(tts);
        List<String> voiceDisplayNames = new ArrayList<>();
        int selectedVoiceIdx = 0;

        Voice activeVoice = null;
        try {
            activeVoice = tts.getVoice();
        } catch (Exception ignored) {}

        for (int i = 0; i < currentViVoices.size(); i++) {
            Voice v = currentViVoices.get(i);
            String name = v.getName();

            if (activeVoice != null && activeVoice.getName().equals(name)) {
                selectedVoiceIdx = i;
            }

            if (name.contains("vi-vn") || name.contains("vietnam")) {
                voiceDisplayNames.add("Giọng tiếng Việt #" + (i + 1) + " (" + (v.isNetworkConnectionRequired() ? "Online" : "Offline") + ")");
            } else {
                voiceDisplayNames.add("Giọng #" + (i + 1) + ": " + name);
            }
        }

        if (voiceDisplayNames.isEmpty()) {
            voiceDisplayNames.add("Giọng tiếng Việt mặc định");
        }

        ArrayAdapter<String> voiceAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                voiceDisplayNames);
        voiceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerVoice.setAdapter(voiceAdapter);
        spinnerVoice.setSelection(selectedVoiceIdx);
    }
}
