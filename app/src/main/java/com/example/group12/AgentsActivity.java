package com.example.group12;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.databinding.ActivityAgentsBinding;
import com.example.group12.translate.ExternalGeminiEngine;
import com.example.group12.translate.TranslatorRepository;
import com.example.group12.util.WindowInsetsHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.mlkit.genai.common.DownloadStatus;
import com.google.mlkit.genai.common.FeatureStatus;
import com.google.mlkit.genai.prompt.Generation;
import com.google.mlkit.genai.prompt.GenerativeModel;

import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.jvm.functions.Function2;
import kotlinx.coroutines.BuildersKt;
import kotlinx.coroutines.CoroutineScope;
import kotlinx.coroutines.flow.FlowCollector;

public class AgentsActivity extends AppCompatActivity {

    private static final String[] PROVIDER_CODES = {"gemini", "openai", "openrouter"};
    private static final String[] PROVIDER_NAMES = {"Google Gemini", "OpenAI", "OpenRouter"};
    private static final String[] GEMINI_MODELS = {"gemini-2.0-flash", "gemini-2.5-flash", "gemini-1.5-flash", "gemini-1.5-pro"};
    private static final String[] OPENAI_MODELS = {"gpt-4o-mini", "gpt-4o", "gpt-3.5-turbo"};
    private static final String[] OPENROUTER_MODELS = {"openai/gpt-4o-mini", "anthropic/claude-3.5-sonnet", "google/gemini-2.0-flash-001", "meta-llama/llama-3.1-8b-instruct"};

    private ActivityAgentsBinding binding;
    private TranslatorRepository translator;
    private GenerativeModel nanoModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAgentsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.scrollView,
                null,
                true
        );

        translator = new TranslatorRepository(this);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnSetApiKey.setOnClickListener(v -> showApiKeyDialog());
        binding.btnDownloadNano.setOnClickListener(v -> downloadNano());
        binding.btnSaveAiConfig.setOnClickListener(v -> saveAiConfig());

        setupProviderModel();
        if (savedInstanceState != null) {
            int pos = savedInstanceState.getInt("state_provider_pos", -1);
            if (pos >= 0 && pos < PROVIDER_CODES.length) {
                binding.spinnerProvider.setSelection(pos);
            }
            String savedModel = savedInstanceState.getString("state_model");
            if (savedModel != null) {
                binding.edtModel.setText(savedModel);
            }
        }
        updateApiKeyStatus();
        checkNano();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("state_provider_pos", binding.spinnerProvider.getSelectedItemPosition());
        if (binding.edtModel.getText() != null) {
            outState.putString("state_model", binding.edtModel.getText().toString());
        }
    }

    private void setupProviderModel() {
        ArrayAdapter<String> providerAdapter = new ArrayAdapter<>(
                this, R.layout.item_spinner_provider, PROVIDER_NAMES);
        providerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerProvider.setAdapter(providerAdapter);
        int pIdx = indexOf(PROVIDER_CODES, translator.getProvider(this));
        binding.spinnerProvider.setSelection(pIdx);

        binding.edtModel.setText(translator.getModel(this));

        binding.spinnerProvider.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int position, long id) {
                refreshModelHint(PROVIDER_CODES[position]);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }

    private void refreshModelHint(String provider) {
        String hint;
        if ("openai".equalsIgnoreCase(provider)) hint = "vd: gpt-4o-mini";
        else if ("openrouter".equalsIgnoreCase(provider)) hint = "vd: openai/gpt-4o-mini";
        else hint = "vd: gemini-2.0-flash";
        binding.edtModel.setHint(hint);
    }

    private void saveAiConfig() {
        String provider = PROVIDER_CODES[binding.spinnerProvider.getSelectedItemPosition()];
        String model = binding.edtModel.getText().toString().trim(); if (model.isEmpty()) model = ExternalGeminiEngine.defaultModel(provider);
        translator.setProvider(this, provider);
        translator.setModel(this, model);
        Toast.makeText(this, "Đã lưu cấu hình AI", Toast.LENGTH_SHORT).show();
    }

    private void updateApiKeyStatus() {
        String key = translator.getApiKey(this);
        binding.tvApiKeyStatus.setText(key.isEmpty() ? "Chưa cấu hình API key" : "Đã cấu hình API key");
    }

    private void checkNano() {
        new Thread(() -> {
            try {
                nanoModel = Generation.INSTANCE.getClient();
                Integer status = (Integer) BuildersKt.runBlocking(
                        EmptyCoroutineContext.INSTANCE,
                        (Function2<CoroutineScope, Continuation<? super Integer>, Object>)
                                (scope, cont) -> nanoModel.checkStatus(cont));
                runOnUiThread(() -> bindNanoStatus(status));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    binding.tvNanoStatus.setText("Thiết bị không hỗ trợ Gemini Nano (hoặc AICore chưa sẵn sàng).");
                    binding.btnDownloadNano.setVisibility(View.GONE);
                });
            }
        }).start();
    }

    private void bindNanoStatus(int status) {
        if (status == FeatureStatus.AVAILABLE) {
            binding.tvNanoStatus.setText("Gemini Nano đã sẵn sàng.");
            binding.btnDownloadNano.setVisibility(View.GONE);
        } else if (status == FeatureStatus.DOWNLOADABLE) {
            binding.tvNanoStatus.setText("Gemini Nano có thể tải về.");
            binding.btnDownloadNano.setVisibility(View.VISIBLE);
        } else if (status == FeatureStatus.DOWNLOADING) {
            binding.tvNanoStatus.setText("Gemini Nano đang tải…");
            binding.btnDownloadNano.setVisibility(View.GONE);
        } else {
            binding.tvNanoStatus.setText("Thiết bị không hỗ trợ Gemini Nano.");
            binding.btnDownloadNano.setVisibility(View.GONE);
        }
    }

    private void downloadNano() {
        binding.btnDownloadNano.setEnabled(false);
        new Thread(() -> {
            try {
                BuildersKt.runBlocking(
                        EmptyCoroutineContext.INSTANCE,
                        (Function2<CoroutineScope, Continuation<? super Unit>, Object>) (scope, cont) -> {
                            nanoModel.download().collect(new FlowCollector<DownloadStatus>() {
                                @Override
                                public Object emit(DownloadStatus value, Continuation<? super Unit> c) {
                                    runOnUiThread(() -> binding.tvNanoStatus.setText("Đang tải Gemini Nano…"));
                                    return Unit.INSTANCE;
                                }
                            }, cont);
                            return Unit.INSTANCE;
                        });
                runOnUiThread(() -> {
                    binding.tvNanoStatus.setText("Đã tải Gemini Nano xong.");
                    checkNano();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    binding.tvNanoStatus.setText("Lỗi tải: " + e.getMessage());
                    binding.btnDownloadNano.setEnabled(true);
                });
            }
        }).start();
    }

    private void showApiKeyDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_ai_api_key, null);
        final EditText edt = v.findViewById(R.id.edtApiKey);
        edt.setText(translator.getApiKey(this));
        new MaterialAlertDialogBuilder(this)
                .setTitle("API key")
                .setView(v)
                .setPositiveButton("Lưu", (d, w) -> {
                    translator.setApiKey(this, edt.getText().toString());
                    updateApiKeyStatus();
                    Toast.makeText(this, "Đã lưu API key", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private int indexOf(String[] arr, String value) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i].equalsIgnoreCase(value)) return i;
        }
        return 0;
    }
}