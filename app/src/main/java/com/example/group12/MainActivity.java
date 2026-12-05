package com.example.group12;

import android.content.Intent;
import android.os.Bundle;

import com.example.group12.api.SessionManager;
import com.example.group12.databinding.ActivityMainBinding;
import com.example.group12.util.BaseActivity;

public class MainActivity extends BaseActivity {

    @Override
    protected boolean isDarkStatusBarHeader() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyRootInsets(binding.main, false);

        SessionManager sessionManager = new SessionManager(this);

        Intent intent;
        if (sessionManager.isLoggedIn()) {
            intent = new Intent(this, DashboardActivity.class);
        } else {
            intent = new Intent(this, LoginActivity.class);
        }

        startActivity(intent);
        finish();
    }
}
