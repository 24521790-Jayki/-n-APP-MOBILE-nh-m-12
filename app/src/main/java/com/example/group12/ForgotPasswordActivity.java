package com.example.group12;

import android.content.Intent;
import android.os.Bundle;

import com.example.group12.databinding.ActivityForgotPasswordBinding;
import com.example.group12.util.BaseActivity;

public class ForgotPasswordActivity extends BaseActivity {

    private ActivityForgotPasswordBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyRootInsets(binding.getRoot(), true);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnBackToLogin.setOnClickListener(v -> finish());

        binding.btnSendReset.setOnClickListener(v -> {
            Intent intent = new Intent(ForgotPasswordActivity.this, ForgotPasswordSentActivity.class);
            startActivity(intent);
            finish();
        });
    }
}
