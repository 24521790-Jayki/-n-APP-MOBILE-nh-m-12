
package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.tts.Voice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import android.os.Handler;
import android.os.Looper;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.api.ApiClient;
import com.example.group12.databinding.ActivityReaderBinding;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.repository.BookRepository;
import com.example.group12.service.TtsMediaSessionService;
import com.example.group12.translate.TranslatorRepository;
import com.example.group12.ui.reader.ReaderParagraphAdapter;
import com.example.group12.ui.reader.ReaderViewModel;
import com.example.group12.ui.tts.TtsSettingsBottomSheet;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ReaderActivity extends AppCompatActivity
        implements TtsSettingsBottomSheet.TtsSettingsListener {

    private ActivityReaderBinding binding;
    private ReaderViewModel viewModel;
    private ReaderParagraphAdapter paragraphAdapter;

    private final String selectedText = "Có những bình yên chỉ tìm thấy khi ta thôi vội vã.";

    // Thong tin chuong va sach dang doc
    private final java.util.concurrent.ExecutorService readerExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int currentBookId = -1;
    private long readerOpenTime = 0L;
    private int currentChapterIndex = 0;
    private int totalChapters = 0;
    private BookContent currentBookContent;
    private String intentBookTitle = "";
    private ReadingProgress pendingProgress;
    private boolean hasRestoredProgress = false;

    // Trang thai hien thi Header & Footer va SeekBar
    private boolean isHeaderFooterVisible = true;
    private boolean isUserScrollingSeekBar = false;
    private boolean suppressAutoHide = false;
    // Thoi diem (ms) den khi het tat auto-scroll theo TTS (tranh giật khi nguoi dung vuot)
    private long suppressAutoScrollUntil = 0L;
    private String currentThemeKey = "sepia";
    private String currentFont = "serif";
    private TranslatorRepository aiRepository;
    private boolean aiSummaryRequested = false;
    private View aiLoadingView;

    // Real-time reading time tracking
    private BookRepository bookRepository;
    private Handler readingTimeHandler;
    private Runnable readingTimeRunnable;
    private long chapterStartTime = 0L;
    private long accumulatedReadingTime = 0L;
    private boolean isReadingActive = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        readerOpenTime = System.currentTimeMillis();
        binding = ActivityReaderBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Xu ly WindowInsets cho thanh trang thai (Status bar) & thanh dieu huong (Nav bar) de khong bi tran viend/chong len nhau
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());

            // Top bar (Header): Tăng padding-top bang voi chieu cao status bar
            binding.topBar.setPadding(
                    binding.topBar.getPaddingLeft(),
                    dp(12) + systemBars.top,
                    binding.topBar.getPaddingRight(),
                    dp(10)
            );

            // Bottom bar (Footer): Tăng padding-bottom bang voi chieu cao nav bar
            binding.bottomBar.setPadding(
                    binding.bottomBar.getPaddingLeft(),
                    dp(16),
                    binding.bottomBar.getPaddingRight(),
                    dp(16) + systemBars.bottom
            );

            // Scroll view noi dung: Đam bao noi dung khong bi che khuat khi hien/an thanh Header & Footer
            binding.nestedScrollView.setPadding(
                    binding.nestedScrollView.getPaddingLeft(),
                    dp(60) + systemBars.top,
                    binding.nestedScrollView.getPaddingRight(),
                    dp(90) + systemBars.bottom
            );

            return insets;
        });

        // Khoi tao ViewModel
        viewModel = new ViewModelProvider(this).get(ReaderViewModel.class);

        // Khoi tao RecyclerView va Adapter cho doan van EPUB
        setupRecyclerView();

        // Load theme va font size tu SharedPreferences (global cho tat ca sach)
        SharedPreferences readerPrefs = getSharedPreferences("reader_prefs", Context.MODE_PRIVATE);
        currentThemeKey = readerPrefs.getString("reader_theme", "sepia");
        float fontScale = readerPrefs.getFloat("reader_font_scale", 1.0f);
        String font = readerPrefs.getString("reader_font", "serif");
        this.currentFont = font;

        // Ap dung theme va font size
        applyTheme(currentThemeKey);
        paragraphAdapter.setFontScale(fontScale);
        paragraphAdapter.setFont(font);

        // Nhan bookId duoc truyen sang
        int bookId = getIntent().getIntExtra("bookId", getIntent().getIntExtra("book_id", -1));
        String incomingTitle = getIntent().getStringExtra("book_title");
        if (incomingTitle != null && !incomingTitle.trim().isEmpty()) intentBookTitle = incomingTitle;
        int targetChapter = getIntent().getIntExtra("chapter_number", 1);

        if (savedInstanceState != null) {
            currentBookId = savedInstanceState.getInt("saved_book_id", -1);
            currentChapterIndex = savedInstanceState.getInt("saved_chapter_idx", 0);
            totalChapters = savedInstanceState.getInt("saved_total_chapters", 0);
            currentThemeKey = savedInstanceState.getString("saved_theme_key", "sepia");
        } else if (bookId != -1) {
            currentBookId = bookId;
            currentChapterIndex = Math.max(0, targetChapter - 1);
        }

        if (currentBookId != -1) {
            // Tai va phan tich file EPUB tu local hoac download tu server
            viewModel.loadOrDownloadBook(currentBookId);
        } else {
            Toast.makeText(this, "Không tìm thấy thông tin sách!", Toast.LENGTH_SHORT).show();
        }

        // Initialize reading time tracking
        bookRepository = BookRepository.getInstance(this);
        initReadingTimeTracking();

        // Quan sat LiveData tu ViewModel
        setupViewModelObservers();

        // Quan sat LiveData vi tri doc va trang thai phat tu TTS Service
        setupTtsObservers();

        // Khoi tao giao diện doc mac dinh
        applyTheme(currentThemeKey);

        // An cac cua so noi mac dinh
        binding.cardFloatingToolbar.setVisibility(View.GONE);
        binding.cardThemeSettings.setVisibility(View.GONE);

        // Lang nghe cac nut bam, hanh vi cuon (scroll) va thanh tien trinh
        setupClickListeners();
    }

    private void setupRecyclerView() {
        paragraphAdapter = new ReaderParagraphAdapter();
        binding.recyclerViewParagraphs.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerViewParagraphs.setAdapter(paragraphAdapter);

        // Chon van ban (nhan giu tu chon nguyen doan) -> ActionMode: Dich hoac Bat TTS
        paragraphAdapter.setOnParagraphActionListener(new ReaderParagraphAdapter.OnParagraphActionListener() {
            @Override
            public void onTranslate(String text, int paragraphIndex) {
                Intent intent = new Intent(ReaderActivity.this, AiDictionaryActivity.class);
                intent.putExtra("selected_text", text);
                startActivity(intent);
            }

            @Override
            public void onStartTts(int paragraphIndex) {
                startTtsFrom(paragraphIndex);
            }
        });
    }

    // Hien hop thoai chon van ban cua mot doan (co the boi den de dich)
    private void showTextSelectionDialog(int paragraphIndex) {
        if (paragraphIndex < 0) return;
        String fullText = "";
        if (currentBookContent != null && currentChapterIndex < currentBookContent.getChapters().size()) {
            List<Paragraph> ps = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
            if (ps != null && paragraphIndex < ps.size()) {
                fullText = ps.get(paragraphIndex).getFullText();
            }
        }
        if (fullText.isEmpty()) return;
        final String paraText = fullText;

        com.google.android.material.dialog.MaterialAlertDialogBuilder builder =
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_text_selection, null);
        final TextView txtSelectable = dialogView.findViewById(R.id.txtSelectable);
        txtSelectable.setText(paraText);

        dialogView.findViewById(R.id.btnTranslateSelection).setOnClickListener(v -> {
            int s = txtSelectable.getSelectionStart();
            int e = txtSelectable.getSelectionEnd();
            String selected = paraText;
            if (s >= 0 && e > s) {
                selected = paraText.substring(s, e);
            }
            Intent intent = new Intent(this, AiDictionaryActivity.class);
            intent.putExtra("selected_text", selected);
            startActivity(intent);
        });
        dialogView.findViewById(R.id.btnTtsSelection).setOnClickListener(v -> startTtsFrom(paragraphIndex));

        builder.setView(dialogView);
        builder.show();
    }

    // Bat dau doc TTS tu mot doan van cu the (co the khoi tao service neu chua co)
    private void startTtsFrom(int paragraphIndex) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            if (currentBookContent != null) {
                ttsService.setBookContent(currentBookContent);
            }
            ttsService.seekTo(currentChapterIndex, paragraphIndex, 0);
            ttsService.startReading();
            Toast.makeText(this, "Đang phát TTS từ đoạn " + (paragraphIndex + 1), Toast.LENGTH_SHORT).show();
        } else {
            startService(new Intent(this, TtsMediaSessionService.class));
            Toast.makeText(this, "Đang khởi tạo TTS Service...", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupViewModelObservers() {
        // Quan sat noi dung sach EPUB parse duoc
        viewModel.getBookContentLive().observe(this, content -> {
            if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                this.currentBookContent = content;
                this.totalChapters = content.getTotalChapters();
                // Neu noi dung chi 1 chuong (fallback API) -> lay tong so chuong thuc tu API
                if (totalChapters <= 1 && currentBookId != -1) {
                    refreshTotalChapters(currentBookId);
                }

                String displayTitle = getDisplayBookTitle(content);
                binding.txtBookName.setText(displayTitle);
                binding.txtBookTitle.setText(displayTitle);

                // An webview HTML, hien thi RecyclerView doan van
                binding.webViewChapter.setVisibility(View.GONE);
                binding.recyclerViewParagraphs.setVisibility(View.VISIBLE);

                // Hien thi chuong hien tai
                displayChapter(currentChapterIndex);

                // Khoi phuc tien do doc da luu (chi 1 lan duy nhat)
                if (pendingProgress != null && !hasRestoredProgress) {
                    restoreReadingProgress(pendingProgress);
                    hasRestoredProgress = true;
                }

                // Truyen noi dung sach sang TTS Service
                TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
                if (ttsService != null) {
                    ttsService.setBookContent(content);
                }
            }
        });

        // Fallback neu tai hoac parse EPUB that bai -> dung API chapter html cu
        viewModel.getErrorMessage().observe(this, error -> {
            if (error != null && error.contains("chưa được tải xuống")) {
                // Hiển thị nút tải xuống
                binding.btnDownloadBook.setVisibility(View.VISIBLE);
            } else if (currentBookContent == null && currentBookId != -1) {
                loadBookChaptersFromApi(currentBookId);
            }
        });

        // Quan sat tien do doc da luu -> khoi phuc vi tri doc
        if (currentBookId != -1) {
            viewModel.getProgressLive(currentBookId).observe(this, progress -> {
                if (progress != null) {
                    pendingProgress = progress;
                    // Chi khoi phuc 1 lan duy nhat (tranh tu dong cuon theo moi lan luu tien do)
                    if (currentBookContent != null && !hasRestoredProgress) {
                        restoreReadingProgress(progress);
                        hasRestoredProgress = true;
                    }
                }
            });
        }
    }

    private void setupTtsObservers() {
        // Dong bo vi tri TTS -> UI Highlight va auto scroll + cap nhat thanh tien trinh
        TtsMediaSessionService.getCurrentPositionLive().observe(this, position -> {
            if (position != null && position.chapterIndex == currentChapterIndex) {
                paragraphAdapter.setHighlight(position.paragraphIndex, position.sentenceIndex);

                if (currentBookContent != null && currentChapterIndex < currentBookContent.getChapters().size()) {
                    List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
                    int totalParas = (paras != null && !paras.isEmpty()) ? paras.size() : 1;

                    if (totalParas > 1) {
                        int percent = Math.min(100, Math.max(0, Math.round(((float) position.paragraphIndex / (totalParas - 1)) * 100f)));
                        binding.seekBarProgress.setProgress(percent);
                    }
                    updateProgressText(position.paragraphIndex, totalParas);

                    // Khong tu dong cuon theo TTS nua (chi to dam dong dang doc).
                }

                // Luu tien do doc (per chapter)
                viewModel.saveProgress(currentBookId, currentChapterIndex, position.paragraphIndex, position.sentenceIndex, 1.0f);
            }
        });

        // Cap nhat trang thai nut Play Audio
        TtsMediaSessionService.getPlayingStateLive().observe(this, isPlaying -> {
            if (binding != null && binding.btnAudioIcon != null) {
                if (isPlaying) {
                    binding.btnAudioIcon.setImageResource(R.drawable.ic_pause);
                } else {
                    binding.btnAudioIcon.setImageResource(R.drawable.ic_play);
                }
            }
        });
    }

    private void displayChapter(int chapterIdx) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;
        List<Chapter> chapters = currentBookContent.getChapters();

        if (chapterIdx < 0 || chapterIdx >= chapters.size()) return;

        currentChapterIndex = chapterIdx;
        Chapter chapter = chapters.get(chapterIdx);

        binding.txtChapterNumber.setText("Chương " + (chapterIdx + 1) + ": " + chapter.getTitle());
        paragraphAdapter.setParagraphs(chapter.getParagraphs());

        int totalParas = chapter.getParagraphs() != null ? chapter.getParagraphs().size() : 1;
        binding.seekBarProgress.setMax(100);
        binding.seekBarProgress.setProgress(0);
        updateProgressText(0, totalParas);

        applyTheme(currentThemeKey);

        // Luu thoi gian doc gan nhat cho sap xep "Doc gan day"
        if (currentBookId != -1) {
            BookRepository repo = BookRepository.getInstance(this);
            repo.saveLastReadTime(currentBookId);
        }

        // Cuon len dau trang khi sang chuong moi
        binding.nestedScrollView.post(() -> binding.nestedScrollView.scrollTo(0, 0));
    }

    // Khôi phục tiến độ đọc: scroll đến đoạn, highlight đoạn, setup TTS position (KHÔNG auto-play)
    private void restoreReadingProgress(ReadingProgress progress) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;

        // Khong auto-hide header trong luc khoi phuc (scroll chuong trinh se ban scroll event)
        suppressAutoHide = true;

        int maxChapterIdx = currentBookContent.getChapters().size() - 1;
        int savedChapterIdx = Math.max(0, Math.min(progress.getChapterIndex(), maxChapterIdx));
        int savedParaIdx = progress.getParagraphIndex();
        int savedSentIdx = progress.getSentenceIndex();
        float savedSpeed = progress.getTtsSpeed();

        // Nếu chapter khác với chapter hiện tại -> chuyển chapter trước
        if (savedChapterIdx != currentChapterIndex) {
            currentChapterIndex = savedChapterIdx;
            displayChapter(savedChapterIdx);
        }

        // Scroll đến đoạn đã đọc
        if (savedParaIdx >= 0) {
            scrollToParagraphIndex(savedParaIdx);

            // Highlight đoạn đang đọc
            paragraphAdapter.setHighlight(savedParaIdx, Math.max(0, savedSentIdx - 1));

            // Cập nhật thanh tiến trình
            int totalParas = 1;
            if (currentChapterIndex >= 0 && currentChapterIndex < currentBookContent.getChapters().size()) {
                Chapter chap = currentBookContent.getChapters().get(currentChapterIndex);
                if (chap != null && chap.getParagraphs() != null && !chap.getParagraphs().isEmpty()) {
                    totalParas = chap.getParagraphs().size();
                }
            }
            updateProgressText(savedParaIdx, totalParas);
        }

        // Setup TTS position nhưng KHÔNG auto-play
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null && savedSentIdx > 0) {
            ttsService.seekTo(savedChapterIdx, savedParaIdx, savedSentIdx);
            ttsService.setSpeed(savedSpeed);
        }

        // Ket thuc khoi phuc: hien lai header & bat lai auto-hide sau 600ms
        showHeaderAndFooter();
        binding.nestedScrollView.postDelayed(() -> suppressAutoHide = false, 600);
    }

    private void scrollToParagraphIndex(int paragraphIndex) {
        if (paragraphIndex < 0) return;
        binding.nestedScrollView.post(() -> {
            RecyclerView recyclerView = binding.recyclerViewParagraphs;
            RecyclerView.LayoutManager layoutManager = recyclerView.getLayoutManager();
            if (layoutManager instanceof LinearLayoutManager) {
                View view = layoutManager.findViewByPosition(paragraphIndex);
                if (view != null) {
                    int[] viewLocation = new int[2];
                    view.getLocationOnScreen(viewLocation);
                    int[] recyclerLocation = new int[2];
                    recyclerView.getLocationOnScreen(recyclerLocation);
                    int scrollY = viewLocation[1] - recyclerLocation[1] + binding.nestedScrollView.getScrollY();
                    binding.nestedScrollView.smoothScrollTo(0, scrollY - binding.nestedScrollView.getHeight() / 3);
                } else {
                    // Item chưa render -> dùng smoothScrollToPosition
                    ((LinearLayoutManager) layoutManager).scrollToPositionWithOffset(paragraphIndex, binding.nestedScrollView.getHeight() / 3);
                }
            }
        });
    }

    private void updateProgressText(int currentParaIdx, int totalParas) {
        int totalChaps = (currentBookContent != null && currentBookContent.getChapters() != null && !currentBookContent.getChapters().isEmpty())
                ? currentBookContent.getChapters().size() : Math.max(1, totalChapters);
        int parasCount = Math.max(1, totalParas);
        int currentChapNum = currentChapterIndex + 1;

        float chapterProgressRatio = (float) (currentParaIdx + 1) / parasCount;
        float overallProgressFloat = ((currentChapterIndex + chapterProgressRatio) / totalChaps) * 100.0f;
        int overallPercent = Math.min(100, Math.max(0, Math.round(overallProgressFloat)));

        binding.txtPageProgress.setText("Chương " + currentChapNum + "/" + totalChaps + " (Đoạn " + (currentParaIdx + 1) + "/" + parasCount + ") - " + overallPercent + "%");
    }

    private void setupClickListeners() {
        binding.btnBack.setOnClickListener(v -> finish());

        // Click vao vung man hinh hoac doan van -> Bat/Tat Header va Progress bar
        binding.readerRootContainer.setOnClickListener(v -> toggleHeaderAndFooter());

        // Bat su kien cuon (scroll) tren NestedScrollView de tu dong an/hien va cap nhat tien do
        binding.nestedScrollView.setOnScrollChangeListener((View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) -> {
            int dy = scrollY - oldScrollY;

            // Vuot xuong -> An Header & Footer; Vuot len -> Hien Header & Footer
            // (Bo qua khi dang khoi phuc tien do doc de tranh tu dong an header)
            if (!suppressAutoHide) {
                if (dy > 12) {
                    hideHeaderAndFooter();
                } else if (dy < -12) {
                    showHeaderAndFooter();
                }
            }

            // Chi luu tien do khi nguoi dung VUOT (co cham man hinh).
            // Tranh ghi de tien do khi scroll chuong trinh (displayChapter/restore) lam mat lich su.
            if (!isUserScrollingSeekBar && System.currentTimeMillis() <= suppressAutoScrollUntil) {
                updateProgressFromScroll();
            }
        });

        // Khi nguoi dung cham/vuot -> tam tat auto-scroll theo TTS trong 2s de khong bi giat ve dong to dam
        View.OnTouchListener userTouchListener = (v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                suppressAutoScrollUntil = System.currentTimeMillis() + 2000L;
            }
            return false; // khong chan touch, van cuon binh thuong
        };
        binding.nestedScrollView.setOnTouchListener(userTouchListener);
        binding.recyclerViewParagraphs.setOnTouchListener(userTouchListener);

        // Nut audio: mac dinh phat TTS tu dau; neu co lich su doc -> hoi "Tu dau / Tiep tuc"
        binding.btnAudio.setOnClickListener(v -> {
            TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
            if (ttsService != null && ttsService.isCurrentlyPlaying()) {
                ttsService.pauseReading();
                Toast.makeText(this, "Đã tạm dừng TTS", Toast.LENGTH_SHORT).show();
                return;
            }

            // Co lich su doc (vi tri da luu khac dau) -> hien popup hoi
            boolean hasHistory = pendingProgress != null
                    && (pendingProgress.getParagraphIndex() > 0 || pendingProgress.getSentenceIndex() > 0);
            if (hasHistory) {
                final int savedPara = pendingProgress.getParagraphIndex();
                final int savedSent = pendingProgress.getSentenceIndex();
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setTitle("Phát TTS")
                        .setMessage("Bạn muốn bắt đầu đọc từ đầu hay tiếp tục từ vị trí hiện tại?")
                        .setPositiveButton("Tiếp tục", (d, w) -> {
                            TtsMediaSessionService s = TtsMediaSessionService.getInstance();
                            if (s == null) {
                                startService(new Intent(this, TtsMediaSessionService.class));
                                Toast.makeText(this, "Đang khởi tạo TTS, vui lòng chọn lại để tiếp tục", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            if (currentBookContent != null) {
                                s.setBookContent(currentBookContent);
                            }
                            s.seekTo(currentChapterIndex, savedPara, savedSent);
                            s.startReading();
                            Toast.makeText(this, "Tiếp tục đọc từ đoạn " + (savedPara + 1), Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Từ đầu", (d, w) -> startTtsFrom(0))
                        .setNeutralButton("Hủy", null)
                        .show();
            } else {
                // Khong co lich su -> phat tu dau
                startTtsFrom(0);
            }
        });

        binding.btnAudio.setOnLongClickListener(v -> {
            openTtsSettingsBottomSheet();
            return true;
        });

        // Nút tải xuống sách
        binding.btnDownloadBook.setOnClickListener(v -> {
            viewModel.downloadBook(currentBookId);
        });

        // Thanh trượt SeekBar tien trinh doc liên tục 0% -> 100%
        binding.seekBarProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    View child = binding.nestedScrollView.getChildAt(0);
                    if (child != null) {
                        int childHeight = child.getHeight();
                        int scrollViewHeight = binding.nestedScrollView.getHeight();
                        int maxScroll = Math.max(0, childHeight - scrollViewHeight);
                        int targetY = Math.round((progress / 100.0f) * maxScroll);

                        binding.nestedScrollView.scrollTo(0, targetY);

                        int totalParas = 1;
                        if (currentBookContent != null && currentChapterIndex < currentBookContent.getChapters().size()) {
                            List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
                            if (paras != null && !paras.isEmpty()) {
                                totalParas = paras.size();
                            }
                        }
                        int currentParaIdx = Math.min(totalParas - 1, Math.round((progress / 100.0f) * (totalParas - 1)));
                        updateProgressText(currentParaIdx, totalParas);
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserScrollingSeekBar = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserScrollingSeekBar = false;
                View child = binding.nestedScrollView.getChildAt(0);
                if (child != null) {
                    int childHeight = child.getHeight();
                    int scrollViewHeight = binding.nestedScrollView.getHeight();
                    int maxScroll = Math.max(0, childHeight - scrollViewHeight);
                    int targetY = Math.round((seekBar.getProgress() / 100.0f) * maxScroll);

                    binding.nestedScrollView.smoothScrollTo(0, targetY);

                    int totalParas = 1;
                    if (currentBookContent != null && currentChapterIndex < currentBookContent.getChapters().size()) {
                        List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
                        if (paras != null && !paras.isEmpty()) {
                            totalParas = paras.size();
                        }
                    }
                    int currentParaIdx = Math.min(totalParas - 1, Math.round((seekBar.getProgress() / 100.0f) * (totalParas - 1)));

                    TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
                    if (ttsService != null && ttsService.isCurrentlyPlaying()) {
                        ttsService.seekTo(currentChapterIndex, currentParaIdx, 0);
                        ttsService.startReading();
                    }
                }
            }
        });

        // Nut Aa - Mo bang cai dat giao dien
        aiRepository = new TranslatorRepository(this);

        // Nut AI - Mo cua so popup chat voi AI (tom tat chuong mac dinh)
        binding.btnAi.setOnClickListener(v -> {
            showHeaderAndFooter();
            if (binding.cardAiChat.getVisibility() == View.VISIBLE) {
                binding.cardAiChat.setVisibility(View.GONE);
            } else {
                binding.cardAiChat.setVisibility(View.VISIBLE);
                binding.cardAiChat.bringToFront();
                if (!aiSummaryRequested && binding.llAiMessages.getChildCount() == 0) {
                    aiSummaryRequested = true;
                    requestAiSummary();
                }
            }
        });
        binding.btnCloseAiChat.setOnClickListener(v -> binding.cardAiChat.setVisibility(View.GONE));
        binding.btnSendAi.setOnClickListener(v -> sendAiMessage());

        binding.btnAa.setOnClickListener(v -> {
            showHeaderAndFooter();
            if (binding.cardThemeSettings.getVisibility() == View.VISIBLE) {
                binding.cardThemeSettings.setVisibility(View.GONE);
            } else {
                binding.cardThemeSettings.setVisibility(View.VISIBLE);
                binding.cardThemeSettings.bringToFront();
            }
        });

        binding.cardThemeSettings.setOnClickListener(v -> {});
        binding.cardFloatingToolbar.setOnClickListener(v -> {});

        binding.btnCloseSettings.setOnClickListener(v -> binding.cardThemeSettings.setVisibility(View.GONE));

        View.OnClickListener lightListener = v -> {
            applyTheme("light");
            binding.cardThemeSettings.setVisibility(View.GONE);
            Toast.makeText(this, "Chuyển sang giao diện Sáng", Toast.LENGTH_SHORT).show();
        };
        binding.themeLight.setOnClickListener(lightListener);
        binding.cardLight.setOnClickListener(lightListener);

        View.OnClickListener darkListener = v -> {
            applyTheme("dark");
            binding.cardThemeSettings.setVisibility(View.GONE);
            Toast.makeText(this, "Chuyển sang giao diện Tối (Nền đen)", Toast.LENGTH_SHORT).show();
        };
        binding.themeDark.setOnClickListener(darkListener);
        binding.cardDark.setOnClickListener(darkListener);

        View.OnClickListener sepiaListener = v -> {
            applyTheme("sepia");
            binding.cardThemeSettings.setVisibility(View.GONE);
            Toast.makeText(this, "Chuyển sang giao diện Vàng Dịu (Bảo vệ mắt)", Toast.LENGTH_SHORT).show();
        };
        binding.themeSepia.setOnClickListener(sepiaListener);
        binding.cardSepia.setOnClickListener(sepiaListener);

        View.OnClickListener systemListener = v -> {
            applyTheme("system");
            binding.cardThemeSettings.setVisibility(View.GONE);
            Toast.makeText(this, "Chuyển sang giao diện Mặc định Hệ thống", Toast.LENGTH_SHORT).show();
        };
        binding.themeSystem.setOnClickListener(systemListener);
        binding.cardSystem.setOnClickListener(systemListener);

        // Chon font chu
        binding.fontSerif.setOnClickListener(v -> applyFont("serif"));
        binding.fontSans.setOnClickListener(v -> applyFont("sans-serif"));
        binding.fontMono.setOnClickListener(v -> applyFont("monospace"));
        binding.fontCursive.setOnClickListener(v -> applyFont("cursive"));
        applyFont(currentFont); // highlight lua chon hien tai

        binding.btnTranslate.setOnClickListener(v -> {
            Intent intent = new Intent(this, AiDictionaryActivity.class);
            intent.putExtra("selected_text", selectedText);
            startActivity(intent);
        });

        binding.btnQuote.setOnClickListener(v -> {
            Intent intent = new Intent(this, QuoteGeneratorActivity.class);
            intent.putExtra("selected_text", selectedText);
            startActivity(intent);
        });

        binding.btnAiChat.setOnClickListener(v -> {
            Intent intent = new Intent(this, AiChatActivity.class);
            intent.putExtra("selected_text", selectedText);
            startActivity(intent);
        });

        binding.btnBookmark.setOnClickListener(v ->
                Toast.makeText(this, "Đã đánh dấu đoạn văn!", Toast.LENGTH_SHORT).show()
        );

        binding.btnPrevPage.setOnClickListener(v -> changeChapter(-1));
        binding.btnNextPage.setOnClickListener(v -> changeChapter(1));
    }

    private void updateProgressFromScroll() {
        View child = binding.nestedScrollView.getChildAt(0);
        if (child == null) return;

        int childHeight = child.getHeight();
        int scrollViewHeight = binding.nestedScrollView.getHeight();
        int maxScroll = childHeight - scrollViewHeight;

        if (maxScroll <= 0) return;

        int scrollY = binding.nestedScrollView.getScrollY();
        float ratio = Math.max(0f, Math.min(1.0f, (float) scrollY / maxScroll));

        int totalParas = 1;
        if (currentBookContent != null && currentChapterIndex < currentBookContent.getChapters().size()) {
            List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
            if (paras != null && !paras.isEmpty()) {
                totalParas = paras.size();
            }
        }

        int currentParaIdx = Math.min(totalParas - 1, Math.round(ratio * (totalParas - 1)));

        int totalChaps = (currentBookContent != null && currentBookContent.getChapters() != null && !currentBookContent.getChapters().isEmpty())
                ? currentBookContent.getChapters().size() : Math.max(1, totalChapters);

        float chapterProgressRatio = (float) (currentParaIdx + 1) / totalParas;
        float overallProgressFloat = ((currentChapterIndex + chapterProgressRatio) / totalChaps) * 100.0f;
        int overallPercent = Math.min(100, Math.max(0, Math.round(overallProgressFloat)));

        binding.seekBarProgress.setMax(100);
        binding.seekBarProgress.setProgress(overallPercent);

        updateProgressText(currentParaIdx, totalParas);

        // Luu tien do doc khi nguoi dung vuot scroll (per chapter)
        viewModel.saveProgress(currentBookId, currentChapterIndex, currentParaIdx, 0, 1.0f);
    }

    private void hideHeaderAndFooter() {
        if (!isHeaderFooterVisible) return;
        isHeaderFooterVisible = false;

        binding.topBar.animate()
                .translationY(-binding.topBar.getHeight() - 20)
                .alpha(0f)
                .setDuration(250)
                .withEndAction(() -> binding.topBar.setVisibility(View.GONE))
                .start();

        binding.bottomBar.animate()
                .translationY(binding.bottomBar.getHeight() + 20)
                .alpha(0f)
                .setDuration(250)
                .withEndAction(() -> binding.bottomBar.setVisibility(View.GONE))
                .start();

        binding.cardFloatingToolbar.setVisibility(View.GONE);
        binding.cardThemeSettings.setVisibility(View.GONE);
    }

    private void showHeaderAndFooter() {
        if (isHeaderFooterVisible) return;
        isHeaderFooterVisible = true;

        binding.topBar.setVisibility(View.VISIBLE);
        binding.topBar.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(250)
                .start();

        binding.bottomBar.setVisibility(View.VISIBLE);
        binding.bottomBar.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(250)
                .start();
    }

    private void toggleHeaderAndFooter() {
        if (isHeaderFooterVisible) {
            hideHeaderAndFooter();
        } else {
            showHeaderAndFooter();
        }
    }

    private void openTtsSettingsBottomSheet() {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        TtsSettingsBottomSheet bottomSheet = new TtsSettingsBottomSheet();
        if (ttsService != null) {
            bottomSheet.setTts(ttsService.getTtsInstance());
            bottomSheet.setCurrentSpeed(ttsService.getCurrentSpeed());
        }
        bottomSheet.setListener(this);
        bottomSheet.show(getSupportFragmentManager(), "TtsSettings");
    }

    @Override
    public void onSpeedChanged(float speed) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            ttsService.setSpeed(speed);
        }
    }

    @Override
    public void onVoiceChanged(Voice voice) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            ttsService.setVoice(voice);
        }
    }

    @Override
    public void onEngineChanged(String enginePackage) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            ttsService.setEngine(enginePackage);
        }
        Toast.makeText(this, "Đã chuyển Engine TTS: " + enginePackage, Toast.LENGTH_SHORT).show();
    }

    private void changeChapter(int direction) {
        int contentSize = (currentBookContent != null && currentBookContent.getChapters() != null)
                ? currentBookContent.getChapters().size() : 0;
        int total = contentSize > 1 ? contentSize : Math.max(totalChapters, contentSize);
        int nextChapter = currentChapterIndex + direction;

        if (nextChapter < 0) {
            Toast.makeText(this, "Đây là chương đầu tiên!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (total > 0 && nextChapter >= total) {
            Toast.makeText(this, "Đây là chương cuối cùng!", Toast.LENGTH_SHORT).show();
            return;
        }

        currentChapterIndex = nextChapter;
        if (contentSize > 1 && currentChapterIndex < contentSize) {
            displayChapter(currentChapterIndex);
        } else {
            loadChapterContentFromApi(currentBookId, currentChapterIndex + 1);
        }

        readerExecutor.execute(() -> {
            viewModel.saveProgress(currentBookId, currentChapterIndex, 0, 0, 1.0f);
        });
    }

    // Chuan hoa href: giai ma URL, xoa fragment/anchor, chuan hoa duong dan tuong doi
    private String normalizeHref(String href) {
        if (href == null) return null;
        try {
            // Giai ma URL encoding (%20 -> space, etc.)
            String decoded = java.net.URLDecoder.decode(href, "UTF-8");
            // Xoa fragment/anchor (#...)
            int hashIdx = decoded.indexOf('#');
            if (hashIdx >= 0) {
                decoded = decoded.substring(0, hashIdx);
            }
            // Chuan hoa duong dan tuong doi (../ -> remove)
            // Jsoup se xu ly khi parse, nhung ta can giu lai de so sanh
            return decoded;
        } catch (Exception e) {
            return href;
        }
    }

    // Tiem CSS chuan hoa vao document de ghi de cac quy tac CSS cua EPUB/API goc
    private void injectNormalizeCss(org.jsoup.nodes.Document doc) {
        if (doc == null || doc.head() == null) return;
        org.jsoup.nodes.Element styleEl = doc.head().selectFirst("style[reader-normalize]");
        if (styleEl == null) {
            styleEl = new org.jsoup.nodes.Element("style");
            styleEl.attr("reader-normalize", "true");
            doc.head().appendChild(styleEl);
        }
        styleEl.html(CSS_NORMALIZE_READER);
    }

    // CSS Override cho Reader - uu tien cao de ghi de CSS tu EPUB/API
    private static final String CSS_NORMALIZE_READER = "" +
            "body { " +
            "   font-family: inherit !important; " +
            "   font-size: inherit !important; " +
            "   line-height: inherit !important; " +
            "   margin: 0 !important; " +
            "   padding: 0 !important; " +
            "} " +
            "p, div, h1, h2, h3, h4, h5, h6, li, blockquote { " +
            "   font-family: inherit !important; " +
            "   font-size: inherit !important; " +
            "   line-height: 1.7 !important; " +
            "   margin: 0 0 1.2em 0 !important; " +
            "   padding: 0 !important; " +
            "   text-align: justify !important; " +
            "   /* text-indent preserved from original EPUB */" +
            "} " +
            "br { " +
            "   display: block; " +
            "   margin: 0; " +
            "   content: \"\"; " +
            "} " +
            "img { " +
            "   max-width: 100% !important; " +
            "   height: auto !important; " +
            "   display: block; " +
            "   margin: 1em auto; " +
            "}";

    // Chon tieu de sach de hien thi: uu tien tieu de EPUB hop le, sau do tieu de API (intent)
    private String getDisplayBookTitle(BookContent content) {
        String t = content != null ? content.getTitle() : null;
        if (t != null && !t.trim().isEmpty() && !t.equalsIgnoreCase("Unknown") && !t.equalsIgnoreCase("null")) {
            return t;
        }
        if (intentBookTitle != null && !intentBookTitle.trim().isEmpty()) {
            return intentBookTitle;
        }
        return (t != null && !t.trim().isEmpty()) ? t : "Sách";
    }

    // === AI Chat ===
    private String currentChapterText() {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return "";
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) return "";
        List<Paragraph> ps = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
        if (ps == null || ps.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Paragraph p : ps) {
            if (p.getFullText() != null && !p.getFullText().isEmpty()) {
                sb.append(p.getFullText()).append('\n');
            }
        }
        return sb.toString();
    }

    private void requestAiSummary() {
        String chapter = currentChapterText();
        if (chapter.trim().isEmpty()) {
            addAiMessage("Không có nội dung chương để tóm tắt.", false);
            return;
        }
        aiLoadingView = addAiMessage("Đang tạo tóm tắt chương…", false);
        aiRepository.chat(this, chapter, "", new TranslatorRepository.Callback() {
            @Override
            public void onSuccess(String r, String e) {
                removeAiLoading();
                addAiMessage(r, true);
                scrollAiToBottom();
            }

            @Override
            public void onFailure(String err) {
                removeAiLoading();
                addAiMessage(err, false);
                scrollAiToBottom();
            }
        });
    }

    private void sendAiMessage() {
        String msg = binding.edtAiMessage.getText() != null ? binding.edtAiMessage.getText().toString().trim() : "";
        if (msg.isEmpty()) return;
        binding.edtAiMessage.setText("");
        addAiMessage(msg, false);
        aiLoadingView = addAiMessage("Đang trả lời…", false);
        scrollAiToBottom();
        String chapter = currentChapterText();
        aiRepository.chat(this, chapter, msg, new TranslatorRepository.Callback() {
            @Override
            public void onSuccess(String r, String e) {
                removeAiLoading();
                addAiMessage(r, true);
                scrollAiToBottom();
            }

            @Override
            public void onFailure(String err) {
                removeAiLoading();
                addAiMessage(err, false);
                scrollAiToBottom();
            }
        });
    }

    private void removeAiLoading() {
        if (aiLoadingView != null) {
            binding.llAiMessages.removeView(aiLoadingView);
            aiLoadingView = null;
        }
    }

    private View addAiMessage(String text, boolean isBot) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#111827"));
        tv.setTextSize(14);
        int padH = dp(12);
        int padV = dp(8);
        tv.setPadding(padH, padV, padH, padV);
        tv.setBackgroundResource(R.drawable.bg_home_indicator);
        tv.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(isBot ? "#F1F5F9" : "#DBEAFE")));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        tv.setLayoutParams(lp);
        binding.llAiMessages.addView(tv);
        return tv;
    }

    private void scrollAiToBottom() {
        binding.scrollAiChat.post(() -> binding.scrollAiChat.fullScroll(View.FOCUS_DOWN));
    }

    // Real-time reading time tracking
    private void initReadingTimeTracking() {
        readingTimeHandler = new Handler(Looper.getMainLooper());
        readingTimeRunnable = new Runnable() {
            @Override
            public void run() {
                if (isReadingActive && currentBookId != -1) {
                    long now = System.currentTimeMillis();
                    long elapsed = now - chapterStartTime;
                    accumulatedReadingTime += elapsed;
                    chapterStartTime = now;
                    
                    // Save every minute to database
                    saveAccumulatedReadingTime();
                    
                    // Schedule next run
                    readingTimeHandler.postDelayed(this, 60000); // 1 minute
                }
            }
        };
        
        // Start tracking
        startReadingTimeTracking();
    }
    
    private void startReadingTimeTracking() {
        if (currentBookId != -1) {
            isReadingActive = true;
            chapterStartTime = System.currentTimeMillis();
            accumulatedReadingTime = 0L;
            readingTimeHandler.post(readingTimeRunnable);
        }
    }
    
    private void pauseReadingTimeTracking() {
        isReadingActive = false;
        if (readingTimeHandler != null && readingTimeRunnable != null) {
            readingTimeHandler.removeCallbacks(readingTimeRunnable);
        }
        if (currentBookId != -1 && accumulatedReadingTime > 0) {
            long now = System.currentTimeMillis();
            accumulatedReadingTime += (now - chapterStartTime);
            saveAccumulatedReadingTime();
        }
    }
    
    private void resumeReadingTimeTracking() {
        if (currentBookId != -1) {
            isReadingActive = true;
            chapterStartTime = System.currentTimeMillis();
            readingTimeHandler.post(readingTimeRunnable);
        }
    }
    
    private void saveAccumulatedReadingTime() {
        if (currentBookId != -1 && accumulatedReadingTime > 0) {
            bookRepository.saveReadingSession(currentBookId, 0, 0, accumulatedReadingTime);
            accumulatedReadingTime = 0L;
            chapterStartTime = System.currentTimeMillis();
        }
    }

    @Override
    protected void onDestroy() {
        if (readerExecutor != null && !readerExecutor.isShutdown()) {
            readerExecutor.shutdown();
        }
        try {
            // Save any remaining accumulated reading time
            if (accumulatedReadingTime > 0 && currentBookId != -1) {
                long now = System.currentTimeMillis();
                accumulatedReadingTime += (now - chapterStartTime);
                saveAccumulatedReadingTime();
            }
            
            // Also save the session duration (original logic)
            long dur = readerOpenTime > 0L ? System.currentTimeMillis() - readerOpenTime : 0L;
            if (dur > 1000L && currentBookId != -1 && viewModel != null) {
                viewModel.saveReadingSession(currentBookId, 0, 0, dur);
            }
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        pauseReadingTimeTracking();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumeReadingTimeTracking();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    // Ap dung font chu: cap nhat adapter, luu prefs, highlight lua chon
    private void applyFont(String fontKey) {
        if (binding == null) return;
        this.currentFont = fontKey;
        if (paragraphAdapter != null) {
            paragraphAdapter.setFont(fontKey);
        }
        getSharedPreferences("reader_prefs", Context.MODE_PRIVATE).edit().putString("reader_font", fontKey).apply();

        int selectedBg = Color.parseColor("#DBEAFE");
        int normalBg = Color.TRANSPARENT;
        binding.fontSerif.setBackgroundColor(normalBg);
        binding.fontSans.setBackgroundColor(normalBg);
        binding.fontMono.setBackgroundColor(normalBg);
        binding.fontCursive.setBackgroundColor(normalBg);
        switch (fontKey) {
            case "sans-serif":
                binding.fontSans.setBackgroundColor(selectedBg);
                break;
            case "monospace":
                binding.fontMono.setBackgroundColor(selectedBg);
                break;
            case "cursive":
                binding.fontCursive.setBackgroundColor(selectedBg);
                break;
            case "serif":
            default:
                binding.fontSerif.setBackgroundColor(selectedBg);
                break;
        }
    }

    private void applyTheme(String themeKey) {
        if (binding == null) return;
        this.currentThemeKey = themeKey;
        // Dong bo theme sang SharedPreferences de Ca nhan cap nhat theo
        getSharedPreferences("reader_prefs", Context.MODE_PRIVATE).edit().putString("reader_theme", themeKey).apply();

        binding.cardLight.setStrokeColor(Color.parseColor("#E2E8F0"));
        binding.cardLight.setStrokeWidth(1);
        binding.checkLight.setVisibility(View.GONE);

        binding.cardDark.setStrokeColor(Color.parseColor("#E2E8F0"));
        binding.cardDark.setStrokeWidth(0);
        binding.checkDark.setVisibility(View.GONE);

        binding.cardSepia.setStrokeColor(Color.parseColor("#E2E8F0"));
        binding.cardSepia.setStrokeWidth(0);
        binding.checkSepia.setVisibility(View.GONE);

        binding.cardSystem.setStrokeColor(Color.parseColor("#E2E8F0"));
        binding.cardSystem.setStrokeWidth(1);
        binding.checkSystem.setVisibility(View.GONE);

        int bgColor;
        int topBottomBarColor;
        int primaryTextColor;
        int subtitleTextColor;
        int paragraphTextColor;
        int highlightBgColor;

        switch (themeKey) {
            case "light":
                bgColor = Color.parseColor("#FFFFFF");
                topBottomBarColor = Color.parseColor("#FFFFFF");
                primaryTextColor = Color.parseColor("#111827");
                subtitleTextColor = Color.parseColor("#6B7280");
                paragraphTextColor = Color.parseColor("#1F2937");
                highlightBgColor = Color.parseColor("#FDE68A");

                binding.cardLight.setStrokeColor(Color.parseColor("#2563EB"));
                binding.cardLight.setStrokeWidth(6);
                binding.checkLight.setVisibility(View.VISIBLE);
                break;
            case "dark":
                bgColor = Color.parseColor("#1F2937");
                topBottomBarColor = Color.parseColor("#111827");
                primaryTextColor = Color.parseColor("#F9FAFB");
                subtitleTextColor = Color.parseColor("#9CA3AF");
                paragraphTextColor = Color.parseColor("#E5E7EB");
                highlightBgColor = Color.parseColor("#B45309");

                binding.cardDark.setStrokeColor(Color.parseColor("#2563EB"));
                binding.cardDark.setStrokeWidth(6);
                binding.checkDark.setVisibility(View.VISIBLE);
                break;
            case "sepia":
                bgColor = Color.parseColor("#FDF6E2");
                topBottomBarColor = Color.parseColor("#F7EED2");
                primaryTextColor = Color.parseColor("#78350F");
                subtitleTextColor = Color.parseColor("#92400E");
                paragraphTextColor = Color.parseColor("#291D09");
                highlightBgColor = Color.parseColor("#FDE68A");

                binding.cardSepia.setStrokeColor(Color.parseColor("#2563EB"));
                binding.cardSepia.setStrokeWidth(6);
                binding.checkSepia.setVisibility(View.VISIBLE);
                break;
            case "cream":
                bgColor = Color.parseColor("#FFF8E7");
                topBottomBarColor = Color.parseColor("#FFF0D4");
                primaryTextColor = Color.parseColor("#7C6B00");
                subtitleTextColor = Color.parseColor("#9E8A00");
                paragraphTextColor = Color.parseColor("#292509");
                highlightBgColor = Color.parseColor("#FDE68A");

                binding.cardSepia.setStrokeColor(Color.parseColor("#2563EB"));
                binding.cardSepia.setStrokeWidth(6);
                binding.checkSepia.setVisibility(View.VISIBLE);
                break;
            case "midnight":
                bgColor = Color.parseColor("#0D1B2A");
                topBottomBarColor = Color.parseColor("#080F1A");
                primaryTextColor = Color.parseColor("#E0E7FF");
                subtitleTextColor = Color.parseColor("#93A3C0");
                paragraphTextColor = Color.parseColor("#C7D2FE");
                highlightBgColor = Color.parseColor("#818CF8");

                binding.cardDark.setStrokeColor(Color.parseColor("#2563EB"));
                binding.cardDark.setStrokeWidth(6);
                binding.checkDark.setVisibility(View.VISIBLE);
                break;
            case "system":
            default:
                bgColor = Color.parseColor("#F8FAFC");
                topBottomBarColor = Color.parseColor("#FFFFFF");
                primaryTextColor = Color.parseColor("#111827");
                subtitleTextColor = Color.parseColor("#6B7280");
                paragraphTextColor = Color.parseColor("#1F2937");
                highlightBgColor = Color.parseColor("#FDE68A");

                binding.cardSystem.setStrokeColor(Color.parseColor("#2563EB"));
                binding.cardSystem.setStrokeWidth(6);
                binding.checkSystem.setVisibility(View.VISIBLE);
                break;
        }

        binding.readerRootContainer.setBackgroundColor(bgColor);
        binding.topBar.setBackgroundColor(topBottomBarColor);
        binding.bottomBar.setBackgroundColor(topBottomBarColor);

        // Update back button tint based on theme
        int backButtonTint = (themeKey.equals("dark") || themeKey.equals("midnight")) ? Color.parseColor("#FFFFFF") : Color.parseColor("#111827");
        binding.btnBack.setImageTintList(ColorStateList.valueOf(backButtonTint));

        binding.txtBookName.setTextColor(primaryTextColor);
        binding.txtChapterNumber.setTextColor(primaryTextColor);
        binding.txtBookTitle.setTextColor(subtitleTextColor);
        binding.txtPageProgress.setTextColor(primaryTextColor);

        if (paragraphAdapter != null) {
            paragraphAdapter.setTheme(paragraphTextColor, highlightBgColor);
        }
    }

    // Fallback qua cu API neu sach khong co file EPUB
    // Cap nhat tong so chuong thuc tu API (dung cho che do fallback 1 chuong)
    private void refreshTotalChapters(int bookId) {
        ApiClient.getApiService().getBookChapters(bookId).enqueue(new Callback<BookChaptersResponse>() {
            @Override
            public void onResponse(Call<BookChaptersResponse> call, Response<BookChaptersResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getTotalChapters() > 0) {
                        totalChapters = data.getTotalChapters();
                    }
                }
            }

            @Override
            public void onFailure(Call<BookChaptersResponse> call, Throwable t) {
            }
        });
    }

    private void loadBookChaptersFromApi(int bookId) {
        ApiClient.getApiService().getBookChapters(bookId).enqueue(new Callback<BookChaptersResponse>() {
            @Override
            public void onResponse(Call<BookChaptersResponse> call, Response<BookChaptersResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getChapters() != null && !data.getChapters().isEmpty()) {
                        binding.txtBookName.setText(data.getBook().getTitle());
                        binding.txtBookTitle.setText(data.getBook().getTitle());
                        totalChapters = data.getTotalChapters();
                        loadChapterContentFromApi(bookId, currentChapterIndex + 1);
                    }
                }
            }

            @Override
            public void onFailure(Call<BookChaptersResponse> call, Throwable t) {
                Toast.makeText(ReaderActivity.this, "Lỗi kết nối API: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadChapterContentFromApi(int bookId, int chapterNumber) {
        boolean firstLoad = (currentBookContent == null);
        binding.webViewChapter.setVisibility(View.GONE);
        binding.recyclerViewParagraphs.setVisibility(View.VISIBLE);

        ApiClient.getApiService().getChapterContent(bookId, chapterNumber).enqueue(new Callback<ChapterContentResponse>() {
            @Override
            public void onResponse(Call<ChapterContentResponse> call, Response<ChapterContentResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    ChapterContentResponse.Data data = response.body().getData();
                    if (data != null) {
                        readerExecutor.execute(() -> {
                            BookContent content = buildBookContentFromApiChapter(data);
                            currentBookContent = content;
                            if (firstLoad) {
                                viewModel.cacheBookContent(bookId, content);
                            }
                            runOnUiThread(() -> {
                                displayChapter(0);
                                currentChapterIndex = chapterNumber - 1;
                                binding.txtChapterNumber.setText("Chương " + chapterNumber + ": " + (data.getTitle() != null ? data.getTitle() : ""));

                                TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
                                if (ttsService != null) {
                                    ttsService.setBookContent(content);
                                }
                            });
                        });
                    }
                }
            }

            @Override
            public void onFailure(Call<ChapterContentResponse> call, Throwable t) {
                Toast.makeText(ReaderActivity.this, "Lỗi load chương: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private BookContent buildBookContentFromApiChapter(ChapterContentResponse.Data data) {
        BookContent content = new BookContent();
        content.setBookId(currentBookId);
        content.setTitle(binding.txtBookName.getText().toString());

        Chapter chap = new Chapter();
        chap.setChapterIndex(currentChapterIndex);
        chap.setTitle("Chương " + data.getChapterNumber());

        List<Paragraph> paragraphs = new ArrayList<>();
        int paraIdx = 0;
        Document doc = null;
        if (data.getContent() != null && !data.getContent().isEmpty()) {
            doc = Jsoup.parse(data.getContent());

            // TIEM CSS CHUAN HOA (giong EpubContentParser)
            injectNormalizeCss(doc);

            // Duyet theo block elements de bao toan cau truc doan van (giong EpubContentParser)
            Elements blockElements = doc.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, div");
            if (blockElements.isEmpty()) {
                blockElements = doc.select("body");
            }

            for (Element el : blockElements) {
                // Bo qua div container neu co block element con ben trong
                if (!el.select("p, h1, h2, h3, h4, h5, h6, li, blockquote").isEmpty() && el.tagName().equalsIgnoreCase("div")) {
                    continue;
                }

                // Trich xuat theo DOM (bao toan inline whitespace, giu ranh gioi block & <br>).
                String rawText = getWholeTextFromElementHelper(el);
                if (rawText == null || rawText.trim().isEmpty()) continue;

                String[] lines = splitTextIntoLines(rawText);
                for (String line : lines) {
                    String cleanText = line.replaceAll("[ \\t\\u00A0]+", " ").trim();
                    if (cleanText.isEmpty()) continue;

                    // Khong chen 4 space thu le; viec thut dau dong duoc xu ly o tang trinh bay (Reader).
                    String formattedText = cleanText;

                    String paragraphId = "chap_" + currentChapterIndex + "_para_" + paraIdx;
                    List<Sentence> sentences = splitSentencesHelper(formattedText);

                    Paragraph para = new Paragraph(paragraphId, paraIdx, formattedText, "body", sentences);
                    paragraphs.add(para);
                    paraIdx++;
                }
            }
        }

        if (paragraphs.isEmpty()) {
            // Fallback neu van chua co doan van nao
            String fullText = getWholeTextFromElementHelper(doc.body() != null ? doc.body() : doc);
            if (!fullText.trim().isEmpty()) {
                String[] lines = splitTextIntoLines(fullText);
                for (String line : lines) {
                    String cleanText = line.replaceAll("[ \\t\\u00A0]+", " ").trim();
                    if (cleanText.isEmpty()) continue;

                    String formattedText = cleanText;
                    String paragraphId = "chap_" + currentChapterIndex + "_para_" + paraIdx;
                    List<Sentence> sentences = splitSentencesHelper(formattedText);

                    Paragraph para = new Paragraph(paragraphId, paraIdx, formattedText, "body", sentences);
                    paragraphs.add(para);
                    paraIdx++;
                }
            }
        }

        if (paragraphs.isEmpty()) {
            List<Sentence> sentences = new ArrayList<>();
            sentences.add(new Sentence(0, "Không có nội dung chương", 0, 20));
            paragraphs.add(new Paragraph("chap_" + currentChapterIndex + "_para_0", 0, "Không có nội dung chương", sentences));
        }

        chap.setParagraphs(paragraphs);
        List<Chapter> chapters = new ArrayList<>();
        chapters.add(chap);
        content.setChapters(chapters);

        return content;
    }

    private String getWholeTextFromElementHelper(org.jsoup.nodes.Node node) {
        StringBuilder sb = new StringBuilder();
        appendNodeTextHelper(node, sb);
        return sb.toString();
    }

    private void appendNodeTextHelper(org.jsoup.nodes.Node node, StringBuilder sb) {
        if (node instanceof org.jsoup.nodes.TextNode) {
            String text = ((org.jsoup.nodes.TextNode) node).getWholeText();
            sb.append(text);
        } else if (node instanceof Element) {
            Element element = (Element) node;
            String tagName = element.tagName().toLowerCase();

            if (tagName.equals("br")) {
                sb.append("\n");
                return;
            }

            boolean isBlock = element.isBlock() || tagName.equals("p") || tagName.equals("div")
                    || tagName.startsWith("h") || tagName.equals("li") || tagName.equals("blockquote");

            if (isBlock && sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append("\n");
            }

            for (org.jsoup.nodes.Node child : element.childNodes()) {
                appendNodeTextHelper(child, sb);
            }

            if (isBlock && sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append("\n");
            }
        }
    }

    // Tach van ban thanh cac doan; neu mot dong qua dai (>300 ky tu) -> chia theo cau, gom 3 cau/doan
    private String[] splitTextIntoLines(String rawText) {
        List<String> result = new ArrayList<>();
        String[] rawLines = rawText.split("\\r?\\n+");
        for (String raw : rawLines) {
            String clean = raw.replaceAll("[ \\t\\u00A0]+", " ").trim();
            if (clean.isEmpty()) continue;
            if (clean.length() <= 300) {
                result.add(clean);
                continue;
            }
            String[] sents = clean.split("(?<=[.!?…])\\s+");
            StringBuilder sb = new StringBuilder();
            int count = 0;
            for (String s : sents) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(s);
                count++;
                if (count >= 3) {
                    result.add(sb.toString());
                    sb.setLength(0);
                    count = 0;
                }
            }
            if (sb.length() > 0) result.add(sb.toString());
        }
        return result.toArray(new String[0]);
    }

    private List<Sentence> splitSentencesHelper(String text) {
        List<Sentence> sentences = new ArrayList<>();
        String[] rawSentences = text.split("(?<=[.!?…])\\s+");
        int sentIdx = 0;
        int charStart = 0;
        for (String raw : rawSentences) {
            if (raw.trim().isEmpty()) continue;
            int charEnd = charStart + raw.length();
            sentences.add(new Sentence(sentIdx++, raw.trim(), charStart, charEnd));
            charStart = charEnd + 1;
        }
        return sentences;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("saved_book_id", currentBookId);
        outState.putInt("saved_chapter_idx", currentChapterIndex);
        outState.putInt("saved_total_chapters", totalChapters);
        outState.putString("saved_theme_key", currentThemeKey);
    }
}





