package com.example.group12;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Toast;

import com.example.group12.databinding.ActivityAgentsBinding;
import com.example.group12.translate.ExternalGeminiEngine;
import com.example.group12.translate.TranslatorRepository;
import com.example.group12.util.BaseActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class AgentsActivity extends BaseActivity {

    private static final String[] PROVIDER_CODES = {ExternalGeminiEngine.FIXED_PROVIDER};
    private static final String[] PROVIDER_NAMES = {"OpenRouter"};

    private ActivityAgentsBinding binding;
    private TranslatorRepository translator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAgentsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.scrollView,
                null,
                true
        );

        translator = new TranslatorRepository(this);
        translator.setProvider(this, ExternalGeminiEngine.FIXED_PROVIDER);
        translator.setModel(this, ExternalGeminiEngine.FIXED_MODEL);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnSetApiKey.setOnClickListener(v -> showApiKeyDialog());
        binding.btnSaveAiConfig.setOnClickListener(v -> saveAiConfig());

        setupProviderModel();
        updateApiKeyStatus();
    }

    private void setupProviderModel() {
        ArrayAdapter<String> providerAdapter = new ArrayAdapter<>(
                this, R.layout.item_spinner_provider, PROVIDER_NAMES);
        providerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerProvider.setAdapter(providerAdapter);
        binding.spinnerProvider.setSelection(0);
        binding.spinnerProvider.setEnabled(false);

        binding.edtModel.setText(ExternalGeminiEngine.FIXED_MODEL);
        binding.edtModel.setEnabled(false);
        binding.edtModel.setFocusable(false);
    }

    private void saveAiConfig() {
        translator.setProvider(this, PROVIDER_CODES[0]);
        translator.setModel(this, ExternalGeminiEngine.FIXED_MODEL);
        Toast.makeText(this, R.string.agents_openrouter_saved, Toast.LENGTH_SHORT).show();
    }

    private void updateApiKeyStatus() {
        String key = translator.getApiKey(this);
        binding.tvApiKeyStatus.setText(
                key.isEmpty() ? R.string.agents_key_not_configured : R.string.agents_key_configured);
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
                    updateApiKeyStatus();
                    Toast.makeText(this, R.string.ai_api_key_saved, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
}
