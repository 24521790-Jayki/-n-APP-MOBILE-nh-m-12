package com.example.group12;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import com.example.group12.databinding.ActivitySignUpBinding;
import com.example.group12.util.BaseActivity;

public class SignUpActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivitySignUpBinding binding = ActivitySignUpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyRootInsets(binding.getRoot(), true);

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Link Đăng nhập
        binding.tvNavLogin.setOnClickListener(v -> finish());

        // Nút Đăng ký -> Kiểm tra thông tin & Chuyển về LoginActivity
        binding.btnSignUp.setOnClickListener(v -> {
            String fullName = binding.edtFullName.getText() != null ? binding.edtFullName.getText().toString().trim() : "";
            String email = binding.edtEmail.getText() != null ? binding.edtEmail.getText().toString().trim() : "";

            binding.tilFullName.setError(null);
            binding.tilEmail.setError(null);

            boolean valid = true;
            if (fullName.isEmpty()) {
                binding.tilFullName.setError(getString(R.string.signup_err_fullname));
                valid = false;
            }
            if (email.isEmpty()) {
                binding.tilEmail.setError(getString(R.string.signup_err_email));
                valid = false;
            }
            if (!binding.cbTerms.isChecked()) {
                Toast.makeText(this, getString(R.string.signup_err_terms), Toast.LENGTH_SHORT).show();
                valid = false;
            }

            if (valid) {
                Toast.makeText(this, getString(R.string.signup_success), Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(SignUpActivity.this, LoginActivity.class);
                startActivity(intent);
                finishAffinity();
            }
        });
    }
}
