package com.example.group12;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.adapter.ReadingTimeAdapter;
import com.example.group12.databinding.ActivityReadingTimeBinding;
import com.example.group12.db.entity.ReadingTimePerDay;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.WindowInsetsHelper;

import java.util.List;

public class ReadingTimeActivity extends AppCompatActivity {

    private ActivityReadingTimeBinding binding;
    private ReadingTimeAdapter adapter;
    private BookRepository repository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReadingTimeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsHelper.applyStandardInsets(
                this,
                binding.getRoot(),
                binding.toolbar,
                binding.rvReadingTime,
                binding.scrollEmptyState,
                null,
                false
        );

        repository = BookRepository.getInstance(this);

        binding.btnBack.setOnClickListener(v -> finish());

        setupRecyclerView();
        loadReadingTimeData();
    }

    private void setupRecyclerView() {
        adapter = new ReadingTimeAdapter();
        binding.rvReadingTime.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReadingTime.setAdapter(adapter);
    }

    private void loadReadingTimeData() {
        LiveData<List<ReadingTimePerDay>> liveData = repository.getAllReadingTimePerDayLive();
        liveData.observe(this, new Observer<List<ReadingTimePerDay>>() {
            @Override
            public void onChanged(List<ReadingTimePerDay> items) {
                if (items == null || items.isEmpty()) {
                    binding.scrollEmptyState.setVisibility(View.VISIBLE);
                    binding.rvReadingTime.setVisibility(View.GONE);
                } else {
                    binding.scrollEmptyState.setVisibility(View.GONE);
                    binding.rvReadingTime.setVisibility(View.VISIBLE);
                    adapter.setItems(items);
                }
            }
        });
    }
}