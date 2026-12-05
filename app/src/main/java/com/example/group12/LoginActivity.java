
package com.example.group12;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Log;
import android.util.Patterns;
import android.widget.Toast;

import com.example.group12.api.ApiClient;
import com.example.group12.api.AuthApi;
import com.example.group12.api.LoginRequest;
import com.example.group12.api.LoginResponse;
import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityLoginBinding;
import com.example.group12.util.BaseActivity;

import org.json.JSONObject;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends BaseActivity {

private ActivityLoginBinding binding;
    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyRootInsets(binding.getRoot(), true);

        sessionManager = new SessionManager(this);

        // Xu ly nut hien/an mat khau (giu nguyen kha nang nhap lieu)
        binding.tilPassword.setEndIconOnClickListener(v -> {
            boolean isVisible =
                    binding.edtPassword.getTransformationMethod()
                            instanceof HideReturnsTransformationMethod;

            binding.edtPassword.setTransformationMethod(
                    isVisible
                            ? PasswordTransformationMethod.getInstance()
                            : HideReturnsTransformationMethod.getInstance()
            );

            if (binding.edtPassword.getText() != null) {
                binding.edtPassword.setSelection(
                        binding.edtPassword.getText().length()
                );
            }
        });

        // Đăng nhập bằng Backend API
        binding.btnLogin.setOnClickListener(v -> login());

        // Google: chưa tích hợp OAuth
        binding.btnGoogle.setOnClickListener(v ->
                Toast.makeText(
                        this,
                        getString(R.string.login_google_unimplemented),
                        Toast.LENGTH_SHORT
                ).show()
        );

        // Facebook: chưa tích hợp OAuth
        binding.btnFacebook.setOnClickListener(v ->
                Toast.makeText(
                        this,
                        getString(R.string.login_facebook_unimplemented),
                        Toast.LENGTH_SHORT
                ).show()
        );

        // Quên mật khẩu
        binding.tvForgotPassword.setOnClickListener(v -> {
            Intent intent = new Intent(
                    LoginActivity.this,
                    ForgotPasswordActivity.class
            );
            startActivity(intent);
        });

        // Đăng ký
        binding.tvSignUp.setOnClickListener(v -> {
            Intent intent = new Intent(
                    LoginActivity.this,
                    SignUpActivity.class
            );
            startActivity(intent);
        });
    }

    private void login() {

        String email = binding.edtUsername.getText().toString().trim();
        String password = binding.edtPassword.getText().toString();

        // Kiểm tra email
        if (TextUtils.isEmpty(email)) {
            binding.edtUsername.setError(getString(R.string.login_err_empty_email));
            binding.edtUsername.requestFocus();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.edtUsername.setError(getString(R.string.login_err_invalid_email));
            binding.edtUsername.requestFocus();
            return;
        }

        // Kiểm tra mật khẩu
        if (TextUtils.isEmpty(password)) {
            binding.edtPassword.setError(getString(R.string.login_err_empty_password));
            binding.edtPassword.requestFocus();
            return;
        }

        // Khóa nút trong khi gửi request
        binding.btnLogin.setEnabled(false);

        AuthApi authApi = ApiClient.getClient().create(AuthApi.class);

        LoginRequest request = new LoginRequest(email, password);

        authApi.login(request).enqueue(new Callback<LoginResponse>() {

            @Override
            public void onResponse(
                    Call<LoginResponse> call,
                    Response<LoginResponse> response
            ) {

                binding.btnLogin.setEnabled(true);

                if (response.isSuccessful() && response.body() != null) {

                    LoginResponse result = response.body();

                    Log.d("TEST_API", "Login success! Token: " + result.getToken());

                    if (result.getToken() != null && result.getUser() != null) {

                        LoginResponse.User user = result.getUser();

                        // Lưu thông tin phiên đăng nhập
                        sessionManager.saveSession(
                                result.getToken(),
                                user.getUserID(),
                                user.getFullName(),
                                user.getEmail(),
                                user.getRole()
                        );

                        Toast.makeText(
                                LoginActivity.this,
                                getString(R.string.login_success),
                                Toast.LENGTH_SHORT
                        ).show();

                        // Chuyển sang Dashboard
                        Intent intent = new Intent(
                                LoginActivity.this,
                                DashboardActivity.class
                        );

                        startActivity(intent);
                        finish();

                    } else {
                        Toast.makeText(
                                LoginActivity.this,
                                getString(R.string.login_invalid_data),
                                Toast.LENGTH_LONG
                        ).show();
                    }

                } else {

                    String errorMessage = getString(R.string.login_failed);

                    try {
                        if (response.errorBody() != null) {
                            String errorJson = response.errorBody().string();

                            JSONObject jsonObject = new JSONObject(errorJson);

                            errorMessage = jsonObject.optString(
                                    "message",
                                    errorMessage
                            );
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                    Toast.makeText(
                            LoginActivity.this,
                            errorMessage,
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(
                    Call<LoginResponse> call,
                    Throwable t
            ) {

                binding.btnLogin.setEnabled(true);

                Toast.makeText(
                        LoginActivity.this,
                        getString(R.string.login_connect_err, t.getMessage()),
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }
}

