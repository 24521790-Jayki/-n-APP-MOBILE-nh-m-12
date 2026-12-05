package com.example.group12.util;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Lop co so cho cac Activity (Java + XML):
 * - Bat Edge-to-Edge thong nhat truoc super.onCreate().
 * - Cho phep Activity con chi dinh che do icon thanh trang thai neu can (header toi/xanh).
 * - Cung cap cac ham goi nhanh WindowInsetsCompat (systemBars + displayCutout + ime).
 */
public abstract class BaseActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        if (shouldEnableEdgeToEdgeOnCreate()) {
            WindowInsetsHelper.enableEdgeToEdge(
                    this,
                    isDarkStatusBarHeader(),
                    isDarkNavigationBar()
            );
        }
        super.onCreate(savedInstanceState);
    }

    protected boolean shouldEnableEdgeToEdgeOnCreate() {
        return true;
    }

    protected boolean isDarkStatusBarHeader() {
        return false;
    }

    protected boolean isDarkNavigationBar() {
        return false;
    }

    protected void applyRootInsets(View rootView, boolean includeIme) {
        WindowInsetsHelper.applyRootInsets(this, rootView, includeIme);
    }

    protected void applyStandardInsets(
            View rootView,
            View topHeaderView,
            View contentView,
            View bottomBarView,
            boolean includeIme
    ) {
        WindowInsetsHelper.applyStandardInsets(
                this,
                rootView,
                topHeaderView,
                contentView,
                bottomBarView,
                includeIme
        );
    }

    protected void applyStandardInsets(
            View rootView,
            View topHeaderView,
            View contentView,
            View emptyStateView,
            View bottomBarView,
            boolean includeIme
    ) {
        WindowInsetsHelper.applyStandardInsets(
                this,
                rootView,
                topHeaderView,
                contentView,
                emptyStateView,
                bottomBarView,
                includeIme
        );
    }

    protected void applyStatusBarScrim(View scrimView) {
        WindowInsetsHelper.applyStatusBarScrim(scrimView);
    }
}
