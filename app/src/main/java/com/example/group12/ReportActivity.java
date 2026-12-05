package com.example.group12;

import android.os.Bundle;
import android.widget.Toast;

import com.example.group12.databinding.ActivityReportBinding;
import com.example.group12.util.BaseActivity;

public class ReportActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityReportBinding binding = ActivityReportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.nestedScrollView,
                binding.bottomBarContainer,
                true
        );

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Nút Gửi Báo cáo
        binding.btnSubmitReport.setOnClickListener(v -> {
            Toast.makeText(this, getString(R.string.report_submitted_toast), Toast.LENGTH_SHORT).show();
            finish();
        });
    }
}
