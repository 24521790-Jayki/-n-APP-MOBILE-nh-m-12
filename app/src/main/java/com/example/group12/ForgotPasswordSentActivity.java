package com.example.group12;

import android.content.Intent;
import android.os.Bundle;

import com.example.group12.databinding.ActivityForgotPasswordSentBinding;
import com.example.group12.util.BaseActivity;

public class ForgotPasswordSentActivity extends BaseActivity {

    private ActivityForgotPasswordSentBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordSentBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyRootInsets(binding.getRoot(), false);

        // Nút Gửi lại email -> Mở lại ForgotPasswordActivity
        binding.btnResendEmail.setOnClickListener(v -> {
            Intent intent = new Intent(ForgotPasswordSentActivity.this, ForgotPasswordActivity.class);
            startActivity(intent);
            finish();
        });

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnBackToLogin.setOnClickListener(v -> finish());
    }
}
