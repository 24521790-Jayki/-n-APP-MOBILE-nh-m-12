package com.example.group12;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.group12.databinding.ActivityQuoteGeneratorBinding;
import com.example.group12.util.WindowInsetsHelper;

public class QuoteGeneratorActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityQuoteGeneratorBinding binding = ActivityQuoteGeneratorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                null,
                binding.bottomPanel,
                false
        );

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Tạm thời vô hiệu hóa - chỉ hiển thị thông báo VIP
        Toast.makeText(this, "Vui lòng nạp VIP để tiếp tục", Toast.LENGTH_LONG).show();
        finish();
    }
}
