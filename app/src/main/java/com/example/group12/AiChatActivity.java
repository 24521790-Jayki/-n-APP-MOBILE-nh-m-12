package com.example.group12;

import android.os.Bundle;
import android.widget.Toast;

import com.example.group12.databinding.ActivityAiChatBinding;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.WindowInsetsHelper;

public class AiChatActivity extends BaseActivity {

    private ActivityAiChatBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAiChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.topBar,
                binding.nestedScrollView,
                binding.bottomInputContainer,
                true
        );

        // Nút Quay lại
        binding.btnBack.setOnClickListener(v -> finish());

        // Nút Gửi tin nhắn AI
        binding.btnSend.setOnClickListener(v -> {
            String msg = binding.edtMessage.getText() != null ? binding.edtMessage.getText().toString().trim() : "";
            if (!msg.isEmpty()) {
                binding.edtMessage.setText("");
                Toast.makeText(this, R.string.ai_chat_thinking_toast, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
