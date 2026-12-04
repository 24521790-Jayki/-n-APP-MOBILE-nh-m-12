package com.example.group12.ui.tts;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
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
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// BottomSheet cai dat nhanh TTS (toc do, cao do, hen gio tuy chinh, chon & nghe thu giong, tu dien phat am)
public class TtsSettingsBottomSheet extends BottomSheetDialogFragment {

    public interface TtsSettingsListener {
        void onSpeedChanged(float speed);
        void onVoiceChanged(Voice voice);
        void onEngineChanged(String enginePackage);
        default void onPitchChanged(float pitch) {}
    }

    private TtsSettingsListener listener;
    private TextToSpeech tts;
    private float currentSpeed = 1.0f;
    private float currentPitch = 1.0f;
    private int currentBookId = 0;

    private List<Voice> currentViVoices = new ArrayList<>();
    private List<TextToSpeech.EngineInfo> availableEngines = new ArrayList<>();
    private Voice selectedVoice;

    private boolean isInitialEngineSelection = true;

    private final Handler countdownHandler = new Handler(Looper.getMainLooper());
    private long latestSleepEndMs = 0L;
    private TextView txtSleepTimerLabelRef;

    private final Runnable countdownRunnable = new Runnable() {
        @Override
        public void run() {
            updateCountdownText();
            if (latestSleepEndMs > System.currentTimeMillis()) {
                countdownHandler.postDelayed(this, 1000L);
            }
        }
    };

    public void setTts(TextToSpeech tts) {
        this.tts = tts;
    }

    public void setListener(TtsSettingsListener listener) {
        this.listener = listener;
    }

    public void setCurrentSpeed(float speed) {
        this.currentSpeed = speed;
    }

    public void setCurrentPitch(float pitch) {
        this.currentPitch = pitch;
    }

    public void setBookId(int bookId) {
        this.currentBookId = bookId;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> {
            if (d instanceof BottomSheetDialog) {
                FrameLayout sheet = ((BottomSheetDialog) d)
                        .findViewById(com.google.android.material.R.id.design_bottom_sheet);
                if (sheet != null) {
                    BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
                    behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                    behavior.setSkipCollapsed(true);
                }
            }
        });
        return dialog;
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
        TextView txtPitchValue = view.findViewById(R.id.txtPitchValue);
        SeekBar seekBarPitch = view.findViewById(R.id.seekBarPitch);
        txtSleepTimerLabelRef = view.findViewById(R.id.txtSleepTimerLabel);
        View btnTimerOff = view.findViewById(R.id.btnTimerOff);
        View btnTimer15 = view.findViewById(R.id.btnTimer15);
        View btnTimer30 = view.findViewById(R.id.btnTimer30);
        View btnTimer60 = view.findViewById(R.id.btnTimer60);
        View btnTimerCustom = view.findViewById(R.id.btnTimerCustom);
        View btnSampleVoice = view.findViewById(R.id.btnSampleVoice);
        View cardVoicePicker = view.findViewById(R.id.cardVoicePicker);
        TextView tvSelectedVoiceName = view.findViewById(R.id.tvSelectedVoiceName);
        TextView tvSelectedVoiceMeta = view.findViewById(R.id.tvSelectedVoiceMeta);
        ImageButton btnFavoriteVoice = view.findViewById(R.id.btnFavoriteVoice);
        Spinner spinnerEngine = view.findViewById(R.id.spinnerEngine);
        View btnPronunciationRules = view.findViewById(R.id.btnPronunciationRules);
        View btnOpenTtsSettings = view.findViewById(R.id.btnOpenTtsSettings);

        TtsMediaSessionService activeSvc = TtsMediaSessionService.getInstance();
        if (activeSvc != null && currentPitch == 1.0f) {
            currentPitch = activeSvc.getCurrentPitch();
        }

        // === Toc do doc (0.5x - 2.5x) ===
        int initialSpeedProg = Math.round(currentSpeed * 10) - 5;
        seekBarSpeed.setProgress(Math.max(0, Math.min(20, initialSpeedProg)));
        txtSpeedValue.setText(String.format(Locale.US, "%.1fx", currentSpeed));

        seekBarSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentSpeed = (progress + 5) / 10.0f;
                txtSpeedValue.setText(String.format(Locale.US, "%.1fx", currentSpeed));
                if (fromUser && listener != null) {
                    listener.onSpeedChanged(currentSpeed);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        // === Cao do giong / Pitch (0.5x - 2.0x) ===
        int initialPitchProg = Math.round(currentPitch * 10) - 5;
        seekBarPitch.setProgress(Math.max(0, Math.min(15, initialPitchProg)));
        txtPitchValue.setText(String.format(Locale.US, "%.1fx", currentPitch));

        seekBarPitch.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentPitch = (progress + 5) / 10.0f;
                txtPitchValue.setText(String.format(Locale.US, "%.1fx", currentPitch));
                if (fromUser) {
                    TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                    if (svc != null) {
                        svc.setPitch(currentPitch);
                    }
                    if (listener != null) {
                        listener.onPitchChanged(currentPitch);
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        // === Nghe thu giong ===
        btnSampleVoice.setOnClickListener(v -> speakVoiceSample());

        // === Hen gio tat TTS (live countdown) ===
        TtsMediaSessionService.getSleepTimerEndMsLive().observe(getViewLifecycleOwner(), endMs -> {
            latestSleepEndMs = endMs != null ? endMs : 0L;
            countdownHandler.removeCallbacks(countdownRunnable);
            updateCountdownText();
            if (latestSleepEndMs > System.currentTimeMillis()) {
                countdownHandler.postDelayed(countdownRunnable, 1000L);
            }
        });

        View.OnClickListener timerClick = v -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc == null) {
                Toast.makeText(requireContext(), "TTS chưa sẵn sàng", Toast.LENGTH_SHORT).show();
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
            } else if (id == R.id.btnTimerCustom) {
                showCustomTimerDialog(svc);
            }
        };
        btnTimerOff.setOnClickListener(timerClick);
        btnTimer15.setOnClickListener(timerClick);
        btnTimer30.setOnClickListener(timerClick);
        btnTimer60.setOnClickListener(timerClick);
        btnTimerCustom.setOnClickListener(timerClick);

        // === Quy tac sua phat am ===
        btnPronunciationRules.setOnClickListener(v -> showPronunciationRulesDialog());

        // === Thiet lap Giong doc va Engine ===
        refreshVoicesList(tvSelectedVoiceName, tvSelectedVoiceMeta, btnFavoriteVoice);

        cardVoicePicker.setOnClickListener(v -> showVoicePickerDialog(tvSelectedVoiceName, tvSelectedVoiceMeta, btnFavoriteVoice));
        btnFavoriteVoice.setOnClickListener(v -> {
            if (selectedVoice == null) {
                Toast.makeText(requireContext(), "Chưa có giọng cụ thể để gắn sao", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean fav = TtsEngineHelper.toggleFavoriteVoice(requireContext(), selectedVoice.getName());
            refreshVoicesList(tvSelectedVoiceName, tvSelectedVoiceMeta, btnFavoriteVoice);
            Toast.makeText(requireContext(), fav ? "Đã gắn ★ giọng yêu thích" : "Đã bỏ ★ giọng yêu thích", Toast.LENGTH_SHORT).show();
        });

        if (tts != null) {
            availableEngines = TtsEngineHelper.getAvailableEngines(tts);
            List<String> engineNames = new ArrayList<>();
            int selectedEngineIdx = 0;

            String currentDefaultEngine = tts.getDefaultEngine();
            String savedEngine = TtsEngineHelper.getSavedEngine(requireContext());
            String targetEngine = savedEngine != null ? savedEngine : currentDefaultEngine;

            for (int i = 0; i < availableEngines.size(); i++) {
                TextToSpeech.EngineInfo engine = availableEngines.get(i);
                engineNames.add(engine.label);
                if (engine.name.equals(targetEngine)) {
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
                        view.postDelayed(() -> {
                            if (isAdded()) {
                                TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                                if (svc != null) tts = svc.getTtsInstance();
                                refreshVoicesList(tvSelectedVoiceName, tvSelectedVoiceMeta, btnFavoriteVoice);
                            }
                        }, 500L);
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
        }

        btnOpenTtsSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
            } catch (Exception e) {
                Toast.makeText(requireContext(), "Không thể mở cài đặt TTS hệ thống", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateCountdownText() {
        if (txtSleepTimerLabelRef == null) return;
        long remainingMs = latestSleepEndMs - System.currentTimeMillis();
        if (remainingMs > 0) {
            long totalSec = remainingMs / 1000L;
            long mins = totalSec / 60L;
            long secs = totalSec % 60L;
            txtSleepTimerLabelRef.setText(String.format(Locale.US, "Hẹn giờ tắt: còn %02d:%02d", mins, secs));
        } else {
            txtSleepTimerLabelRef.setText("Hẹn giờ tắt: Tắt");
        }
    }

    private void showCustomTimerDialog(TtsMediaSessionService svc) {
        EditText edtMinutes = new EditText(requireContext());
        edtMinutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        edtMinutes.setHint("Nhập số phút (ví dụ: 25)");
        int pad = Math.round(18 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(requireContext());
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(edtMinutes, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Hẹn giờ tắt tùy chỉnh")
                .setView(box)
                .setPositiveButton("Bắt đầu", (d, w) -> {
                    String raw = edtMinutes.getText().toString().trim();
                    try {
                        int mins = Integer.parseInt(raw);
                        if (mins > 0 && mins <= 480) {
                            svc.setSleepTimerMinutes(mins);
                            Toast.makeText(requireContext(), "Đã đặt hẹn giờ " + mins + " phút", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(requireContext(), "Vui lòng nhập từ 1 đến 480 phút", Toast.LENGTH_SHORT).show();
                        }
                    } catch (NumberFormatException e) {
                        Toast.makeText(requireContext(), "Số phút không hợp lệ", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void speakVoiceSample() {
        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        TextToSpeech activeTts = (tts != null) ? tts : (svc != null ? svc.getTtsInstance() : null);
        if (activeTts == null) {
            Toast.makeText(requireContext(), "TTS chưa sẵn sàng để nghe thử", Toast.LENGTH_SHORT).show();
            return;
        }
        if (svc != null && svc.isCurrentlyPlaying()) {
            svc.pauseReading();
        }
        try {
            activeTts.setSpeechRate(currentSpeed);
            activeTts.setPitch(currentPitch);
            if (selectedVoice != null) {
                activeTts.setVoice(selectedVoice);
            }
            activeTts.speak(
                    "Xin chào, đây là giọng đọc thử của Trạm đọc thông minh.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "tts_voice_sample"
            );
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Không thể phát mẫu giọng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshVoicesList(TextView tvName, TextView tvMeta, ImageButton btnFav) {
        if (tts == null) {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc != null) tts = svc.getTtsInstance();
        }
        if (tts == null) return;

        currentViVoices = TtsEngineHelper.getVietnameseVoices(requireContext(), tts);
        Voice activeVoice = null;
        try {
            activeVoice = tts.getVoice();
        } catch (Exception ignored) {}

        selectedVoice = null;
        int selectedIdx = 0;
        for (int i = 0; i < currentViVoices.size(); i++) {
            Voice v = currentViVoices.get(i);
            if (activeVoice != null && activeVoice.getName().equals(v.getName())) {
                selectedVoice = v;
                selectedIdx = i;
                break;
            }
        }
        if (selectedVoice == null && !currentViVoices.isEmpty()) {
            selectedVoice = currentViVoices.get(0);
        }

        if (selectedVoice != null) {
            tvName.setText(TtsEngineHelper.formatVoiceDisplayName(requireContext(), selectedVoice, selectedIdx));
            String mode = selectedVoice.isNetworkConnectionRequired() ? "Cần mạng (Online)" : "Ngoại tuyến (Offline)";
            tvMeta.setText(mode + " · " + currentViVoices.size() + " giọng tiếng Việt");
            boolean fav = TtsEngineHelper.isVoiceFavorite(requireContext(), selectedVoice.getName());
            btnFav.setImageResource(fav ? R.drawable.ic_star : R.drawable.ic_star_outline);
        } else {
            tvName.setText("Giọng tiếng Việt mặc định");
            tvMeta.setText("Sử dụng cấu hình mặc định của thiết bị");
            btnFav.setImageResource(R.drawable.ic_star_outline);
        }
    }

    private void showVoicePickerDialog(TextView tvName, TextView tvMeta, ImageButton btnFav) {
        refreshVoicesList(tvName, tvMeta, btnFav);
        if (currentViVoices.isEmpty()) {
            Toast.makeText(requireContext(), "Không tìm thấy thêm giọng tiếng Việt trên máy", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[currentViVoices.size()];
        int checkedIdx = 0;
        for (int i = 0; i < currentViVoices.size(); i++) {
            Voice v = currentViVoices.get(i);
            labels[i] = TtsEngineHelper.formatVoiceDisplayName(requireContext(), v, i);
            if (selectedVoice != null && selectedVoice.getName().equals(v.getName())) {
                checkedIdx = i;
            }
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Chọn giọng đọc tiếng Việt (" + currentViVoices.size() + ")")
                .setSingleChoiceItems(labels, checkedIdx, (dialog, which) -> {
                    Voice chosen = currentViVoices.get(which);
                    selectedVoice = chosen;
                    if (listener != null) {
                        listener.onVoiceChanged(chosen);
                    }
                    TtsEngineHelper.saveSelectedVoice(requireContext(), chosen.getName());
                    refreshVoicesList(tvName, tvMeta, btnFav);
                    dialog.dismiss();
                })
                .setNeutralButton("Nghe thử", (d, w) -> speakVoiceSample())
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showPronunciationRulesDialog() {
        List<TtsPronunciationStore.Rule> rules = TtsPronunciationStore.loadRulesForBook(requireContext(), currentBookId);
        String[] items = new String[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            TtsPronunciationStore.Rule r = rules.get(i);
            String scope = r.bookId != 0 ? "[Sách này] " : "[Toàn app] ";
            String wordTag = r.wholeWord ? " (nguyên từ)" : "";
            items[i] = scope + r.pattern + "  →  " + r.replacement + wordTag;
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Từ điển sửa phát âm (" + rules.size() + ")")
                .setPositiveButton("+ Thêm quy tắc", (d, w) -> showAddRuleDialog())
                .setNegativeButton("Đóng", null);

        if (items.length > 0) {
            builder.setItems(items, (d, which) -> {
                TtsPronunciationStore.Rule chosen = rules.get(which);
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Xóa quy tắc")
                        .setMessage("Xóa quy tắc “" + items[which] + "”?")
                        .setPositiveButton("Xóa", (d2, w2) -> {
                            TtsPronunciationStore.removeRule(requireContext(), chosen);
                            Toast.makeText(requireContext(), "Đã xóa quy tắc", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Hủy", null)
                        .show();
            });
        } else {
            builder.setMessage("Chưa có quy tắc nào.\nVí dụ: thay “Hyouka” → “Hi ô ka” để giọng đọc tự nhiên hơn.");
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

        CheckBox cbWholeWord = new CheckBox(requireContext());
        cbWholeWord.setText("Chỉ khớp nguyên từ (không dính từ khác)");
        cbWholeWord.setChecked(true);

        CheckBox cbCaseInsensitive = new CheckBox(requireContext());
        cbCaseInsensitive.setText("Không phân biệt chữ hoa/thường");
        cbCaseInsensitive.setChecked(true);

        CheckBox cbBookOnly = new CheckBox(requireContext());
        cbBookOnly.setText("Chỉ áp dụng cho sách hiện tại");
        cbBookOnly.setChecked(currentBookId != 0);
        cbBookOnly.setVisibility(currentBookId != 0 ? View.VISIBLE : View.GONE);

        layout.addView(edtSource);
        layout.addView(edtTarget);
        layout.addView(cbWholeWord);
        layout.addView(cbCaseInsensitive);
        layout.addView(cbBookOnly);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Thêm quy tắc phát âm")
                .setView(layout)
                .setPositiveButton("Lưu", (d, w) -> {
                    String src = edtSource.getText().toString().trim();
                    String dst = edtTarget.getText().toString().trim();
                    if (!src.isEmpty()) {
                        int scopeBookId = cbBookOnly.isChecked() ? currentBookId : 0;
                        TtsPronunciationStore.addRule(
                                requireContext(),
                                src,
                                dst,
                                cbCaseInsensitive.isChecked(),
                                cbWholeWord.isChecked(),
                                scopeBookId
                        );
                        Toast.makeText(requireContext(), "Đã thêm: " + src + " → " + dst, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        countdownHandler.removeCallbacks(countdownRunnable);
        txtSleepTimerLabelRef = null;
        super.onDestroyView();
    }
}
