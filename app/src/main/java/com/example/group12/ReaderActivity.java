package com.example.group12;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.Voice;
import android.text.Layout;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.example.group12.api.ApiClient;
import com.example.group12.databinding.ActivityReaderBinding;
import com.example.group12.databinding.LayoutReaderAiChatBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.dao.AnnotationDao;
import com.example.group12.db.entity.BookmarkEntity;
import com.example.group12.db.entity.CustomFontEntity;
import com.example.group12.db.entity.HighlightEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.parser.ApiChapterParser;
import com.example.group12.parser.EpubLinkResolver;
import com.example.group12.repository.BookRepository;
import com.example.group12.repository.FontsRepository;
import com.example.group12.service.TtsMediaSessionService;
import com.example.group12.translate.ChapterOverlayTranslator;
import com.example.group12.translate.TranslatorRepository;
import com.example.group12.ui.reader.BookSearchBottomSheet;
import com.example.group12.ui.reader.ReaderPageAdapter;
import com.example.group12.ui.reader.ReaderParagraphAdapter;
import com.example.group12.ui.reader.ReaderSettingsBottomSheet;
import com.example.group12.ui.reader.ReaderStyleConfig;
import com.example.group12.ui.reader.ReaderViewModel;
import com.example.group12.ui.reader.TextPaginator;
import com.example.group12.ui.reader.TocAndAnnotationsBottomSheet;
import com.example.group12.ui.tts.TtsSettingsBottomSheet;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.LanguageManager;
import com.example.group12.util.MarkdownRenderer;
import com.example.group12.util.TtsEngineHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ReaderActivity extends BaseActivity
        implements TtsSettingsBottomSheet.TtsSettingsListener, ReaderSettingsBottomSheet.Listener {

    private ActivityReaderBinding binding;
    private LayoutReaderAiChatBinding aiChatBinding;
    private ReaderViewModel viewModel;
    private ReaderParagraphAdapter paragraphAdapter;
    private ReaderPageAdapter pageAdapter;
    private LinearLayoutManager linearLayoutManager;

    private String selectedText = "";

    // In-place Overlay Translation
    private static final String PREFS_OVERLAY = "reader_overlay_prefs";
    private static final String KEY_OVERLAY_ENABLED = "overlay_enabled";
    private static final String KEY_OVERLAY_TARGET_LANG = "overlay_target_lang";
    private static final String[] OVERLAY_LANG_CODES = {
            "app", "vi", "en", "ja", "zh", "ko", "fr", "de", "es"
    };
    private ChapterOverlayTranslator overlayTranslator;
    private boolean isOverlayEnabled = false;
    private boolean isOverlayShowingOriginal = false;
    private boolean isOverlayTranslating = false;
    private String overlayTargetPref = "app";
    private String lastOverlayEngine = "";
    private String lastOverlayError = null;
    private int overlayTranslatedCount = 0;
    private int overlayTotalCount = 0;
    private final Map<Integer, String> currentOverlayMap = new HashMap<>();

    private int currentBookId = -1;
    private int currentChapterIndex = 0;
    private int currentParagraphIndex = 0;
    private int currentSentenceIndex = 0;
    private int totalChapters = 0;
    private BookContent currentBookContent;
    private String intentBookTitle = "";
    private String intentEpubPath = "";
    private String lastDownloadError = null;
    private ReadingProgress pendingProgress;
    private boolean hasRestoredProgress = false;
    private boolean hasExplicitLocationFromIntent = false;
    private int intentTargetParagraphIndex = 0;
    private int intentTargetSentenceIndex = 0;

    // Vi tri quay lai khi nhay qua Muc luc / Tim kiem / Danh dau
    private int jumpBackChapterIndex = -1;
    private int jumpBackParagraphIndex = -1;

    // Trang thai thanh cong cu & insets
    private boolean isHeaderFooterVisible = true;
    private boolean isUserScrollingSeekBar = false;
    private boolean suppressAutoHide = false;
    private long suppressAutoScrollProgressUntil = 0L;
    private int rawLeftInsetPx = 0;
    private int rawRightInsetPx = 0;
    private int rawTopInsetPx = 0;
    private int rawBottomInsetPx = 0;
    private int rawImeBottomPx = 0;
    private int lastAppliedBarLeftPx = -1;
    private int lastAppliedBarRightPx = -1;
    private int lastAppliedBarTopPx = -1;
    private int lastAppliedBarBottomPx = -1;
    private int topInsetPx = 0;
    private int bottomInsetPx = 0;
    private long lastProgressSaveMs = 0L;

    // Cau hinh giao dien, font tuy chinh & chu thich
    private ReaderStyleConfig styleConfig;
    private AnnotationDao annotationDao;
    private FontsRepository fontsRepository;
    private LiveData<List<HighlightEntity>> currentChapterHighlightsLive;
    private List<HighlightEntity> currentChapterHighlights = new ArrayList<>();
    private List<CustomFontEntity> customFonts = new ArrayList<>();
    private final Set<String> bookmarkedKeys = new HashSet<>();
    private int paginationGeneration = 0;

    // Trang thai Tu dong cuon (Auto-Scroll)
    private boolean isAutoScrollPanelVisible = false;
    private boolean isAutoScrolling = false;
    private boolean isAutoScrollPausedByTouch = false;
    private float autoScrollResidualPx = 0f;
    private final Handler autoScrollHandler = new Handler(Looper.getMainLooper());
    private final Runnable autoScrollTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAutoScrolling || binding == null || styleConfig == null || styleConfig.paginatedMode) {
                return;
            }
            if (!isAutoScrollPausedByTouch) {
                if (!binding.recyclerViewParagraphs.canScrollVertically(1)) {
                    stopAutoScroll(false);
                    Toast.makeText(ReaderActivity.this, R.string.reader_autoscroll_end_toast, Toast.LENGTH_SHORT).show();
                    return;
                }
                float density = getResources().getDisplayMetrics().density;
                float pxPerTick = 0.85f * density * styleConfig.autoScrollSpeed;
                autoScrollResidualPx += pxPerTick;
                int dy = (int) autoScrollResidualPx;
                if (dy >= 1) {
                    autoScrollResidualPx -= dy;
                    suppressAutoHide = true;
                    binding.recyclerViewParagraphs.scrollBy(0, dy);
                    suppressAutoHide = false;
                    updateProgressFromRecyclerView();
                }
            }
            autoScrollHandler.postDelayed(this, 16L);
        }
    };
    private final Runnable resumeAutoScrollAfterTouchRunnable = () -> isAutoScrollPausedByTouch = false;

    // Trang thai TTS Mini Bar & tu dong chuyen trang
    private boolean ttsMiniBarActive = false;
    private boolean ttsCurrentlyPlaying = false;
    private int programmaticPageTarget = -1;

    // Trang thai vuot chuyen chuong (cho ca che do Cuon doc va Lat trang)
    private boolean pendingOpenAtChapterEnd = false;
    private boolean swipeTrackingActive = false;
    private float swipeStartX = 0f;
    private float swipeStartY = 0f;
    private long swipeStartTimeMs = 0L;
    private int swipeStartPage = 0;
    private boolean swipeWasAtTopOnDown = false;
    private boolean swipeWasAtBottomOnDown = false;
    private long lastSwipeChapterSwitchAtMs = 0L;

    // Dong ho nho o thanh thong tin day
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTickRunnable = new Runnable() {
        @Override
        public void run() {
            updatePageInfoClock();
            clockHandler.postDelayed(this, 30_000L);
        }
    };

    // Tro ly AI
    private TranslatorRepository aiRepository;
    private boolean aiSummaryRequested = false;
    private View aiLoadingView;

    // Theo doi thoi gian doc thuc te (nguong toi thieu 30 giay)
    private static final long MIN_READING_SESSION_MS = 30_000L;
    private static final long READING_TICK_INTERVAL_MS = 60_000L;
    private BookRepository bookRepository;
    private Handler readingTimeHandler;
    private Runnable readingTimeRunnable;
    private long chapterStartTime = 0L;
    private long accumulatedReadingTime = 0L;
    private long totalVisitReadingMs = 0L;
    private boolean hasSavedSessionInVisit = false;
    private boolean isReadingActive = false;

    // Trinh chon file font ngoai (.ttf / .otf)
    private final ActivityResultLauncher<String[]> fontPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                fontsRepository.importFont(uri, new FontsRepository.ImportFontCallback() {
                    @Override
                    public void onSuccess(CustomFontEntity font) {
                        Toast.makeText(ReaderActivity.this,
                                getString(R.string.reader_font_imported, font.getDisplayName()),
                                Toast.LENGTH_SHORT).show();
                        applyFont(FontsRepository.CUSTOM_FONT_PREFIX + font.getFilePath());
                    }

                    @Override
                    public void onError(String message) {
                        Toast.makeText(ReaderActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReaderBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        aiChatBinding = LayoutReaderAiChatBinding.bind(findViewById(R.id.cardAiChat));

        annotationDao = AppDatabase.getInstance(this).annotationDao();
        fontsRepository = FontsRepository.getInstance(this);
        styleConfig = ReaderStyleConfig.load(this);
        overlayTranslator = new ChapterOverlayTranslator(this);
        SharedPreferences overlayPrefs = getSharedPreferences(PREFS_OVERLAY, MODE_PRIVATE);
        if (savedInstanceState != null) {
            isOverlayEnabled = savedInstanceState.getBoolean("saved_overlay_enabled", false);
            isOverlayShowingOriginal = savedInstanceState.getBoolean("saved_overlay_showing_original", false);
        } else {
            // Không tự động dịch khi mở sách; người dùng chủ động bật khi cần
            isOverlayEnabled = false;
            isOverlayShowingOriginal = false;
            if (overlayPrefs.getBoolean(KEY_OVERLAY_ENABLED, false)) {
                overlayPrefs.edit().putBoolean(KEY_OVERLAY_ENABLED, false).apply();
            }
        }
        overlayTargetPref = overlayPrefs.getString(KEY_OVERLAY_TARGET_LANG, "app");

        setupWindowInsets();

        viewModel = new ViewModelProvider(this).get(ReaderViewModel.class);
        setupReadingViews();
        setupAutoScrollControls();
        setupTtsMiniBarControls();
        setupTranslateOverlayControls();

        int bookId = getIntent().getIntExtra("bookId", getIntent().getIntExtra("book_id", -1));
        String incomingTitle = getIntent().getStringExtra("book_title");
        if (incomingTitle != null && !incomingTitle.trim().isEmpty()) {
            intentBookTitle = incomingTitle;
            binding.txtBookTitle.setText(intentBookTitle);
        }
        String incomingEpubPath = getIntent().getStringExtra("book_epub_path");
        if (incomingEpubPath != null && !incomingEpubPath.trim().isEmpty()) {
            intentEpubPath = incomingEpubPath.trim();
        }
        int targetChapter = getIntent().getIntExtra("chapter_number", 1);
        int targetParagraph = getIntent().getIntExtra("paragraph_index", 0);
        int targetSentence = getIntent().getIntExtra("sentence_index", 0);
        hasExplicitLocationFromIntent = getIntent().hasExtra("paragraph_index")
                || getIntent().hasExtra("sentence_index")
                || (getIntent().hasExtra("chapter_number") && targetChapter > 1);

        if (savedInstanceState != null) {
            currentBookId = savedInstanceState.getInt("saved_book_id", -1);
            currentChapterIndex = savedInstanceState.getInt("saved_chapter_idx", 0);
            currentParagraphIndex = savedInstanceState.getInt("saved_para_idx", 0);
            currentSentenceIndex = savedInstanceState.getInt("saved_sent_idx", 0);
            hasExplicitLocationFromIntent = false;
            totalChapters = savedInstanceState.getInt("saved_total_chapters", 0);
            styleConfig.themeKey = savedInstanceState.getString("saved_theme_key", styleConfig.themeKey);
        } else if (bookId != -1) {
            currentBookId = bookId;
            currentChapterIndex = Math.max(0, targetChapter - 1);
            intentTargetParagraphIndex = Math.max(0, targetParagraph);
            intentTargetSentenceIndex = Math.max(0, targetSentence);
            currentParagraphIndex = intentTargetParagraphIndex;
            currentSentenceIndex = intentTargetSentenceIndex;
        }

        if (currentBookId != -1) {
            viewModel.loadOrDownloadBook(currentBookId, intentEpubPath);
        } else {
            showErrorState(
                    getString(R.string.book_loading_not_found_title),
                    getString(R.string.book_loading_not_found_msg)
            );
        }

        bookRepository = BookRepository.getInstance(this);
        initReadingTimeTracking();
        setupViewModelObservers();
        setupTtsObservers();
        observeCustomFonts();
        observeBookBookmarks();

        applyTheme(styleConfig.themeKey);
        applyReadingMode(styleConfig.paginatedMode, false);
        applyFont(styleConfig.fontKey);
        applyWindowBehavior();

        binding.cardFloatingToolbar.setVisibility(View.GONE);
        aiChatBinding.getRoot().setVisibility(View.GONE);

        setupClickListeners();
        updateTranslateOverlayUi();
        updatePageInfoBarVisibility();
        updatePageInfoClock();
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            rawLeftInsetPx = bars.left;
            rawRightInsetPx = bars.right;
            rawTopInsetPx = bars.top;
            rawBottomInsetPx = bars.bottom;
            rawImeBottomPx = ime.bottom;

            boolean barsChanged = bars.left != lastAppliedBarLeftPx
                    || bars.top != lastAppliedBarTopPx
                    || bars.right != lastAppliedBarRightPx
                    || bars.bottom != lastAppliedBarBottomPx;

            if (barsChanged) {
                lastAppliedBarLeftPx = bars.left;
                lastAppliedBarTopPx = bars.top;
                lastAppliedBarRightPx = bars.right;
                lastAppliedBarBottomPx = bars.bottom;

                binding.topBar.setPadding(rawLeftInsetPx, rawTopInsetPx, rawRightInsetPx, 0);
                binding.bottomBar.setPadding(rawLeftInsetPx, 0, rawRightInsetPx, rawBottomInsetPx);
                binding.layoutPageInfoBar.setPadding(
                        dp(20) + rawLeftInsetPx,
                        dp(6),
                        dp(20) + rawRightInsetPx,
                        dp(8) + rawBottomInsetPx
                );
                applyReaderContentPadding();
                if (styleConfig != null && styleConfig.paginatedMode) {
                    rebuildPagesForCurrentChapter(currentParagraphIndex);
                }
            }

            updateBottomStackInset();
            return insets;
        });
    }

    private void applyReaderContentPadding() {
        int vertMarginPx = styleConfig != null ? dp(styleConfig.verticalMarginDp) : dp(16);
        topInsetPx = dp(56) + rawTopInsetPx;
        bottomInsetPx = dp(104) + rawBottomInsetPx;
        binding.recyclerViewParagraphs.setPadding(
                rawLeftInsetPx,
                topInsetPx + vertMarginPx,
                rawRightInsetPx,
                bottomInsetPx + vertMarginPx
        );
        if (pageAdapter != null) {
            pageAdapter.setInsetPadding(topInsetPx, bottomInsetPx);
        }
    }

    private void updateBottomStackInset() {
        boolean bottomBarShown = binding.bottomBar.getVisibility() == View.VISIBLE;
        boolean pageInfoShown = binding.layoutPageInfoBar.getVisibility() == View.VISIBLE;
        int targetBottom = rawImeBottomPx > rawBottomInsetPx
                ? rawImeBottomPx
                : ((!bottomBarShown && !pageInfoShown) ? rawBottomInsetPx : 0);
        if (binding.bottomStackContainer.getPaddingBottom() != targetBottom) {
            binding.bottomStackContainer.setPadding(0, 0, 0, targetBottom);
        }
    }

    private void applyWindowBehavior() {
        if (styleConfig == null) return;
        ReaderStyleConfig.ThemePalette palette = styleConfig.resolveThemePalette(this);

        if (styleConfig.keepScreenOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = styleConfig.useSystemBrightness
                ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                : Math.max(0.05f, Math.min(1.0f, styleConfig.customBrightness));
        getWindow().setAttributes(lp);

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.setAppearanceLightStatusBars(!palette.isDark);
        controller.setAppearanceLightNavigationBars(!palette.isDark);
        if (styleConfig.hideSystemBars && !isHeaderFooterVisible) {
            controller.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars());
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupReadingViews() {
        // 1. Direct RecyclerView (che do cuon doc)
        paragraphAdapter = new ReaderParagraphAdapter();
        linearLayoutManager = new LinearLayoutManager(this);
        binding.recyclerViewParagraphs.setLayoutManager(linearLayoutManager);
        binding.recyclerViewParagraphs.setAdapter(paragraphAdapter);
        binding.recyclerViewParagraphs.setItemAnimator(null);

        paragraphAdapter.setOnParagraphClickListener(paragraphIndex -> toggleHeaderAndFooter());
        paragraphAdapter.setOnLinkClickListener(this::handleBookLinkClick);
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

            @Override
            public void onHighlight(String selected, int paragraphIndex, int charStart, int charEnd) {
                showCreateHighlightDialog(selected, paragraphIndex, charStart, charEnd);
            }

            @Override
            public void onBookmark(int paragraphIndex, String snippet) {
                toggleBookmarkAt(currentChapterIndex, paragraphIndex, snippet);
            }

            @Override
            public void onViewOriginalParagraph(int paragraphIndex) {
                showOriginalParagraphDialog(paragraphIndex);
            }

            @Override
            public void onRetranslateParagraph(int paragraphIndex) {
                retranslateSingleParagraph(paragraphIndex);
            }
        });

        binding.recyclerViewParagraphs.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (styleConfig.paginatedMode) return;
                if (!suppressAutoHide
                        && !isAutoScrolling
                        && aiChatBinding.getRoot().getVisibility() != View.VISIBLE
                        && rawImeBottomPx <= rawBottomInsetPx) {
                    if (dy > 14) {
                        hideHeaderAndFooter();
                    } else if (dy < -14) {
                        showHeaderAndFooter();
                    }
                }
                if (!isUserScrollingSeekBar && System.currentTimeMillis() <= suppressAutoScrollProgressUntil) {
                    updateProgressFromRecyclerView();
                }
            }
        });

        final GestureDetector emptySpaceTapDetector = new GestureDetector(
                this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                        if (binding.recyclerViewParagraphs.findChildViewUnder(e.getX(), e.getY()) == null) {
                            toggleHeaderAndFooter();
                            return true;
                        }
                        return false;
                    }
                }
        );

        binding.recyclerViewParagraphs.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                    suppressAutoScrollProgressUntil = System.currentTimeMillis() + 2000L;
                    if (isAutoScrolling) {
                        isAutoScrollPausedByTouch = true;
                        autoScrollHandler.removeCallbacks(resumeAutoScrollAfterTouchRunnable);
                    }
                } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && isAutoScrolling) {
                    autoScrollHandler.removeCallbacks(resumeAutoScrollAfterTouchRunnable);
                    autoScrollHandler.postDelayed(resumeAutoScrollAfterTouchRunnable, 1500L);
                }
                emptySpaceTapDetector.onTouchEvent(event);
                return false;
            }
        });

        // 2. ViewPager2 (che do lat trang ngang)
        pageAdapter = new ReaderPageAdapter();
        binding.viewPagerPages.setAdapter(pageAdapter);
        binding.viewPagerPages.setOffscreenPageLimit(1);
        if (binding.viewPagerPages.getChildCount() > 0
                && binding.viewPagerPages.getChildAt(0) instanceof RecyclerView) {
            ((RecyclerView) binding.viewPagerPages.getChildAt(0)).setItemAnimator(null);
        }
        pageAdapter.setOnPageTapListener(new ReaderPageAdapter.OnPageTapListener() {
            @Override
            public void onTapPrevious() {
                int cur = binding.viewPagerPages.getCurrentItem();
                if (cur > 0) {
                    binding.viewPagerPages.setCurrentItem(cur - 1, true);
                } else {
                    changeChapter(-1, true);
                }
            }

            @Override
            public void onTapNext() {
                int cur = binding.viewPagerPages.getCurrentItem();
                if (cur + 1 < pageAdapter.getItemCount()) {
                    binding.viewPagerPages.setCurrentItem(cur + 1, true);
                } else {
                    changeChapter(1, false);
                }
            }

            @Override
            public void onTapCenter() {
                toggleHeaderAndFooter();
            }
        });
        pageAdapter.setOnLinkClickListener(this::handleBookLinkClick);

        binding.viewPagerPages.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrollStateChanged(int state) {
                if (state == ViewPager2.SCROLL_STATE_DRAGGING) {
                    programmaticPageTarget = -1;
                }
            }

            @Override
            public void onPageSelected(int position) {
                if (!styleConfig.paginatedMode) return;
                boolean wasProgrammatic = (position == programmaticPageTarget);
                if (wasProgrammatic) {
                    programmaticPageTarget = -1;
                }
                int totalPages = Math.max(1, pageAdapter.getItemCount());
                updatePaginatedProgressUi(position, totalPages);
                TextPaginator.PageItem page = pageAdapter.getPage(position);
                if (page != null && !wasProgrammatic) {
                    currentParagraphIndex = Math.max(0, page.startParagraphIndex);
                    if (isOverlayEnabled && isOverlayTranslating && overlayTranslator != null) {
                        overlayTranslator.updateAnchor(currentParagraphIndex);
                    }
                    updateBookmarkTopIcon();
                    saveProgressThrottled(currentParagraphIndex, 0);
                }
            }
        });
    }

    private void setupAutoScrollControls() {
        int initProgress = Math.max(0, Math.min(25, Math.round((styleConfig.autoScrollSpeed - 0.5f) / 0.1f)));
        binding.seekAutoScrollSpeed.setProgress(initProgress);
        binding.txtAutoScrollSpeed.setText(String.format(Locale.US, "%.1fx", styleConfig.autoScrollSpeed));

        binding.btnAutoScrollPlayPause.setOnClickListener(v -> {
            if (isAutoScrolling) {
                pauseAutoScroll();
            } else {
                startAutoScroll();
            }
        });
        binding.btnAutoScrollSlower.setOnClickListener(v -> adjustAutoScrollSpeed(-0.1f));
        binding.btnAutoScrollFaster.setOnClickListener(v -> adjustAutoScrollSpeed(0.1f));
        binding.seekAutoScrollSpeed.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                styleConfig.autoScrollSpeed = 0.5f + progress * 0.1f;
                styleConfig.save(ReaderActivity.this);
                binding.txtAutoScrollSpeed.setText(String.format(Locale.US, "%.1fx", styleConfig.autoScrollSpeed));
            }
        });
        binding.btnAutoScrollClose.setOnClickListener(v -> stopAutoScroll(true));
    }

    private void adjustAutoScrollSpeed(float delta) {
        float next = Math.max(0.5f, Math.min(3.0f, Math.round((styleConfig.autoScrollSpeed + delta) * 10f) / 10f));
        styleConfig.autoScrollSpeed = next;
        styleConfig.save(this);
        int progress = Math.max(0, Math.min(25, Math.round((next - 0.5f) / 0.1f)));
        binding.seekAutoScrollSpeed.setProgress(progress);
        binding.txtAutoScrollSpeed.setText(String.format(Locale.US, "%.1fx", next));
    }

    private void toggleAutoScroll() {
        if (isAutoScrollPanelVisible) {
            stopAutoScroll(true);
        } else {
            if (styleConfig.paginatedMode) {
                applyReadingMode(false, true);
                Toast.makeText(this, R.string.reader_autoscroll_switched_toast, Toast.LENGTH_SHORT).show();
            }
            isAutoScrollPanelVisible = true;
            binding.cardAutoScroll.setVisibility(View.VISIBLE);
            startAutoScroll();
            refreshQuickActionsTint();
        }
    }

    private void startAutoScroll() {
        isAutoScrollPanelVisible = true;
        isAutoScrolling = true;
        isAutoScrollPausedByTouch = false;
        autoScrollResidualPx = 0f;
        binding.cardAutoScroll.setVisibility(View.VISIBLE);
        binding.btnAutoScrollPlayPause.setImageResource(R.drawable.ic_pause);
        autoScrollHandler.removeCallbacks(autoScrollTickRunnable);
        autoScrollHandler.post(autoScrollTickRunnable);
        refreshQuickActionsTint();
    }

    private void pauseAutoScroll() {
        isAutoScrolling = false;
        autoScrollHandler.removeCallbacks(autoScrollTickRunnable);
        binding.btnAutoScrollPlayPause.setImageResource(R.drawable.ic_play);
        refreshQuickActionsTint();
    }

    private void stopAutoScroll(boolean hidePanel) {
        isAutoScrolling = false;
        isAutoScrollPausedByTouch = false;
        autoScrollHandler.removeCallbacks(autoScrollTickRunnable);
        autoScrollHandler.removeCallbacks(resumeAutoScrollAfterTouchRunnable);
        binding.btnAutoScrollPlayPause.setImageResource(R.drawable.ic_play);
        if (hidePanel) {
            isAutoScrollPanelVisible = false;
            binding.cardAutoScroll.setVisibility(View.GONE);
        }
        refreshQuickActionsTint();
    }

    private void setupTtsMiniBarControls() {
        binding.btnTtsPrev.setOnClickListener(v -> {
            TtsMediaSessionService s = TtsMediaSessionService.getInstance();
            if (isTtsForCurrentBook(s)) s.skipParagraph(-1);
        });
        binding.btnTtsPlayPause.setOnClickListener(v -> {
            TtsMediaSessionService s = TtsMediaSessionService.getInstance();
            if (!isTtsForCurrentBook(s)) {
                startTtsFrom(currentParagraphIndex);
                return;
            }
            if (s.isCurrentlyPlaying()) {
                s.pauseReading();
            } else {
                s.resumeReading();
            }
        });
        binding.btnTtsNext.setOnClickListener(v -> {
            TtsMediaSessionService s = TtsMediaSessionService.getInstance();
            if (isTtsForCurrentBook(s)) s.skipParagraph(1);
        });
        binding.btnTtsSpeed.setOnClickListener(v -> openTtsSettingsBottomSheet());
        binding.btnTtsExpand.setOnClickListener(v -> openAudioPlayerFromReader());
        binding.txtTtsMiniStatus.setOnClickListener(v -> openAudioPlayerFromReader());
        binding.btnTtsStop.setOnClickListener(v -> {
            TtsMediaSessionService s = TtsMediaSessionService.getInstance();
            if (isTtsForCurrentBook(s)) s.pauseReading();
            ttsMiniBarActive = false;
            binding.cardTtsMiniBar.setVisibility(View.GONE);
        });
    }

    private void setupTranslateOverlayControls() {
        binding.btnTranslateOverlay.setOnClickListener(v -> toggleOverlayTranslation());
        binding.btnOverlayTargetLang.setOnClickListener(v -> showOverlayTargetLanguageDialog());
        binding.btnOverlayToggleMode.setOnClickListener(v -> {
            if (!isOverlayEnabled) return;
            isOverlayShowingOriginal = !isOverlayShowingOriginal;
            paragraphAdapter.setOverlayState(true, isOverlayShowingOriginal, currentOverlayMap);
            if (styleConfig.paginatedMode) {
                rebuildPagesForCurrentChapter(currentParagraphIndex);
            }
            updateTranslateOverlayUi();
        });
        binding.btnOverlayClose.setOnClickListener(v -> {
            isOverlayEnabled = false;
            isOverlayShowingOriginal = false;
            isOverlayTranslating = false;
            lastOverlayError = null;
            if (overlayTranslator != null) {
                overlayTranslator.cancel();
            }
            getSharedPreferences(PREFS_OVERLAY, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_OVERLAY_ENABLED, false)
                    .apply();
            paragraphAdapter.setOverlayState(false, false, null);
            if (styleConfig.paginatedMode) {
                rebuildPagesForCurrentChapter(currentParagraphIndex);
            }
            updateTranslateOverlayUi();
        });
        binding.txtOverlayStatus.setOnClickListener(v -> {
            if (isOverlayEnabled && lastOverlayError != null && !isOverlayTranslating) {
                startOverlayTranslationForCurrentChapter();
            }
        });
    }

    private void toggleOverlayTranslation() {
        isOverlayEnabled = !isOverlayEnabled;
        getSharedPreferences(PREFS_OVERLAY, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_OVERLAY_ENABLED, false)
                .apply();
        if (isOverlayEnabled) {
            isOverlayShowingOriginal = false;
            startOverlayTranslationForCurrentChapter();
        } else {
            isOverlayShowingOriginal = false;
            isOverlayTranslating = false;
            lastOverlayError = null;
            if (overlayTranslator != null) {
                overlayTranslator.cancel();
            }
            paragraphAdapter.setOverlayState(false, false, null);
            if (styleConfig.paginatedMode) {
                rebuildPagesForCurrentChapter(currentParagraphIndex);
            }
            updateTranslateOverlayUi();
        }
    }

    private String resolveEffectiveOverlayTargetLang() {
        if (overlayTargetPref == null || overlayTargetPref.trim().isEmpty() || "app".equals(overlayTargetPref)) {
            return LanguageManager.getCurrentLanguage(this);
        }
        return overlayTargetPref;
    }

    private String formatOverlayTargetBadge(String pref) {
        if (pref == null || pref.trim().isEmpty() || "app".equals(pref)) {
            return resolveEffectiveOverlayTargetLang().toUpperCase(Locale.ROOT);
        }
        return pref.toUpperCase(Locale.ROOT);
    }

    private void showOverlayTargetLanguageDialog() {
        String[] names = getResources().getStringArray(R.array.overlay_lang_names);
        int selectedIdx = 0;
        for (int i = 0; i < OVERLAY_LANG_CODES.length; i++) {
            if (OVERLAY_LANG_CODES[i].equals(overlayTargetPref)) {
                selectedIdx = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reader_overlay_pick_target_title)
                .setSingleChoiceItems(names, selectedIdx, (dialog, which) -> {
                    if (which >= 0 && which < OVERLAY_LANG_CODES.length) {
                        overlayTargetPref = OVERLAY_LANG_CODES[which];
                        getSharedPreferences(PREFS_OVERLAY, MODE_PRIVATE)
                                .edit()
                                .putString(KEY_OVERLAY_TARGET_LANG, overlayTargetPref)
                                .apply();
                        isOverlayEnabled = true;
                        getSharedPreferences(PREFS_OVERLAY, MODE_PRIVATE)
                                .edit()
                                .putBoolean(KEY_OVERLAY_ENABLED, false)
                                .apply();
                        isOverlayShowingOriginal = false;
                        currentOverlayMap.clear();
                        startOverlayTranslationForCurrentChapter();
                    }
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private boolean isTtsForCurrentBook(TtsMediaSessionService s) {
        return s != null
                && s.getCurrentBookContent() != null
                && s.getCurrentBookContent().getBookId() == currentBookId;
    }

    private void openAudioPlayerFromReader() {
        if (currentBookId == -1) return;
        saveProgressNow(currentChapterIndex, currentParagraphIndex, currentSentenceIndex);
        TtsMediaSessionService s = TtsMediaSessionService.getInstance();
        if (s != null) {
            if (currentBookContent != null && (!s.hasActiveSession() || isTtsForCurrentBook(s))) {
                s.setBookContent(currentBookContent);
            }
            if (isTtsForCurrentBook(s)) {
                s.setExternalSessionTracking(false);
            }
        }
        Intent intent = new Intent(this, AudioPlayerActivity.class);
        intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_ID, currentBookId);
        intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_TITLE, getDisplayBookTitle(currentBookContent));
        intent.putExtra(AudioPlayerActivity.EXTRA_CHAPTER_NUMBER, currentChapterIndex + 1);
        intent.putExtra(AudioPlayerActivity.EXTRA_PARAGRAPH_INDEX, currentParagraphIndex);
        intent.putExtra(AudioPlayerActivity.EXTRA_SENTENCE_INDEX, currentSentenceIndex);
        startActivity(intent);
    }

    private void updateTtsMiniBar() {
        if (binding == null) return;
        TtsMediaSessionService s = TtsMediaSessionService.getInstance();
        boolean forThisBook = isTtsForCurrentBook(s);
        boolean playing = forThisBook && (ttsCurrentlyPlaying || s.isCurrentlyPlaying());
        if ((!ttsMiniBarActive || !forThisBook) && !playing) {
            binding.cardTtsMiniBar.setVisibility(View.GONE);
            return;
        }
        binding.cardTtsMiniBar.setVisibility(View.VISIBLE);
        binding.btnTtsPlayPause.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        int totalParas = getCurrentChapterParagraphCount();
        String statusPrefix = getString(playing ? R.string.reader_tts_playing : R.string.reader_tts_paused);
        binding.txtTtsMiniStatus.setText(getString(
                R.string.reader_tts_status_format, statusPrefix, currentParagraphIndex + 1, totalParas));
        float speed = s.getCurrentSpeed();
        binding.btnTtsSpeed.setText(String.format(Locale.US, "%.1fx", speed));
    }

    private void applyReadingMode(boolean paginated, boolean persist) {
        styleConfig.paginatedMode = paginated;
        if (persist) {
            styleConfig.save(this);
        }
        if (paginated && isAutoScrollPanelVisible) {
            stopAutoScroll(true);
        }

        if (paginated) {
            binding.recyclerViewParagraphs.setVisibility(View.GONE);
            binding.viewPagerPages.setVisibility(View.VISIBLE);
            rebuildPagesForCurrentChapter(currentParagraphIndex);
        } else {
            binding.viewPagerPages.setVisibility(View.GONE);
            binding.recyclerViewParagraphs.setVisibility(View.VISIBLE);
            scrollToParagraphIndex(currentParagraphIndex);
        }
    }

    private void setViewPagerPageProgrammatically(int targetPage, boolean smoothScroll) {
        if (binding == null || pageAdapter == null) return;
        int count = pageAdapter.getItemCount();
        if (count <= 0) return;
        int safeTarget = Math.max(0, Math.min(targetPage, count - 1));
        if (binding.viewPagerPages.getCurrentItem() == safeTarget) {
            return;
        }
        programmaticPageTarget = safeTarget;
        binding.viewPagerPages.setCurrentItem(safeTarget, smoothScroll);
    }

    private void rebuildPagesForCurrentChapter(int targetParagraphIndex) {
        rebuildPagesForCurrentChapter(targetParagraphIndex, 0);
    }

    private void rebuildPagesForCurrentChapter(int targetParagraphIndex, int targetSentenceIndex) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) return;

        final int chapterSnapshot = currentChapterIndex;
        final List<Paragraph> paras = currentBookContent.getChapters().get(chapterSnapshot).getParagraphs();
        if (paras == null || paras.isEmpty()) return;

        binding.viewPagerPages.post(() -> {
            int width = binding.viewPagerPages.getWidth();
            int height = binding.viewPagerPages.getHeight();
            if (width <= 0 || height <= 0) {
                width = getResources().getDisplayMetrics().widthPixels;
                height = getResources().getDisplayMetrics().heightPixels;
            }
            int contentHeight = Math.max(240, height - topInsetPx - bottomInsetPx);
            final int w = width;
            final int h = contentHeight;
            final ReaderStyleConfig cfgCopy = styleConfig.copy();
            final Map<Integer, List<HighlightEntity>> hlMap = groupHighlightsByParagraph(currentChapterHighlights);
            final Map<Integer, String> overlaySnapshot =
                    (isOverlayEnabled && !isOverlayShowingOriginal && !currentOverlayMap.isEmpty())
                            ? new HashMap<>(currentOverlayMap)
                            : null;
            final int gen = ++paginationGeneration;

            AppExecutors.getInstance().cpu().execute(() -> {
                List<TextPaginator.PageItem> pages = TextPaginator.paginate(
                        getApplicationContext(), paras, w, h, cfgCopy, hlMap, overlaySnapshot
                );
                AppExecutors.getInstance().main().execute(() -> {
                    if (isFinishing() || isDestroyed() || gen != paginationGeneration
                            || chapterSnapshot != currentChapterIndex) return;
                    final int resolvedTarget = pendingOpenAtChapterEnd
                            ? Integer.MAX_VALUE : targetParagraphIndex;
                    if (resolvedTarget == Integer.MAX_VALUE) {
                        pendingOpenAtChapterEnd = false;
                    }
                    pageAdapter.setInsetPadding(topInsetPx, bottomInsetPx);
                    pageAdapter.setData(pages, cfgCopy);

                    int effectivePara = resolvedTarget;
                    int effectiveSent = targetSentenceIndex;
                    TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                    boolean ttsActiveHere = isTtsForCurrentBook(svc)
                            && (ttsCurrentlyPlaying || svc.isCurrentlyPlaying())
                            && svc.getCurrentChapterIdx() == chapterSnapshot;
                    if (resolvedTarget != Integer.MAX_VALUE && ttsActiveHere) {
                        effectivePara = svc.getCurrentParaIdx();
                        effectiveSent = svc.getCurrentSentIdx();
                        currentParagraphIndex = effectivePara;
                        currentSentenceIndex = effectiveSent;
                    }

                    int[] sentBounds = resolveSentenceCharBounds(chapterSnapshot, effectivePara, effectiveSent);
                    if (ttsActiveHere || (ttsMiniBarActive && isTtsForCurrentBook(svc) && svc.getCurrentChapterIdx() == chapterSnapshot)) {
                        pageAdapter.setTtsHighlight(effectivePara, sentBounds[0], sentBounds[1]);
                    } else {
                        pageAdapter.setTtsHighlight(-1, -1, -1);
                    }

                    int pageIdx = (resolvedTarget == Integer.MAX_VALUE)
                            ? Math.max(0, pages.size() - 1)
                            : pageAdapter.findPageIndexForPosition(effectivePara, sentBounds[0]);
                    setViewPagerPageProgrammatically(pageIdx, false);
                    if (resolvedTarget == Integer.MAX_VALUE) {
                        TextPaginator.PageItem lastPage = pageAdapter.getPage(pageIdx);
                        if (lastPage != null) {
                            currentParagraphIndex = Math.max(0, lastPage.startParagraphIndex);
                            updateBookmarkTopIcon();
                            saveProgressNow(currentChapterIndex, currentParagraphIndex, 0);
                        }
                    }
                    updatePaginatedProgressUi(pageIdx, Math.max(1, pages.size()));
                });
            });
        });
    }

    private Map<Integer, List<HighlightEntity>> groupHighlightsByParagraph(List<HighlightEntity> list) {
        Map<Integer, List<HighlightEntity>> map = new HashMap<>();
        if (list != null) {
            for (HighlightEntity hl : list) {
                map.computeIfAbsent(hl.getParagraphIndex(), k -> new ArrayList<>()).add(hl);
            }
        }
        return map;
    }

    private void startOverlayTranslationForCurrentChapter() {
        if (overlayTranslator == null || currentBookContent == null || currentBookContent.getChapters() == null) {
            return;
        }
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) {
            return;
        }
        List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
        if (paras == null || paras.isEmpty()) {
            return;
        }

        final int chapterIdxSnapshot = currentChapterIndex;
        final String targetLang = resolveEffectiveOverlayTargetLang();
        int translatableCount = 0;
        for (Paragraph p : paras) {
            if (p != null && !"image".equals(p.getParagraphType()) && !"divider".equals(p.getParagraphType())
                    && p.getFullText() != null && !p.getFullText().trim().isEmpty()) {
                translatableCount++;
            }
        }

        currentOverlayMap.clear();
        overlayTranslatedCount = 0;
        overlayTotalCount = translatableCount;
        lastOverlayError = null;
        lastOverlayEngine = "";
        isOverlayTranslating = translatableCount > 0;
        paragraphAdapter.setOverlayState(true, isOverlayShowingOriginal, currentOverlayMap);
        updateTranslateOverlayUi();

        overlayTranslator.translateChapter(
                currentBookId,
                chapterIdxSnapshot,
                paras,
                targetLang,
                currentParagraphIndex,
                new ChapterOverlayTranslator.Listener() {
                    @Override
                    public void onProgress(int completedCount, int totalCount, Map<Integer, String> translations, String engineName) {
                        if (!isOverlayEnabled || chapterIdxSnapshot != currentChapterIndex) return;
                        currentOverlayMap.clear();
                        if (translations != null) {
                            currentOverlayMap.putAll(translations);
                        }
                        overlayTranslatedCount = completedCount;
                        overlayTotalCount = totalCount;
                        lastOverlayEngine = engineName != null ? engineName : "";
                        lastOverlayError = null;
                        isOverlayTranslating = completedCount < totalCount;
                        paragraphAdapter.setOverlayState(true, isOverlayShowingOriginal, currentOverlayMap);
                        if (styleConfig.paginatedMode && !isOverlayShowingOriginal) {
                            rebuildPagesForCurrentChapter(currentParagraphIndex);
                        }
                        updateTranslateOverlayUi();
                    }

                    @Override
                    public void onCompleted(Map<Integer, String> translations, String engineName) {
                        if (!isOverlayEnabled || chapterIdxSnapshot != currentChapterIndex) return;
                        currentOverlayMap.clear();
                        if (translations != null) {
                            currentOverlayMap.putAll(translations);
                        }
                        overlayTranslatedCount = currentOverlayMap.size();
                        overlayTotalCount = Math.max(overlayTotalCount, overlayTranslatedCount);
                        lastOverlayEngine = engineName != null ? engineName : "";
                        lastOverlayError = null;
                        isOverlayTranslating = false;
                        paragraphAdapter.setOverlayState(true, isOverlayShowingOriginal, currentOverlayMap);
                        if (styleConfig.paginatedMode && !isOverlayShowingOriginal) {
                            rebuildPagesForCurrentChapter(currentParagraphIndex);
                        }
                        updateTranslateOverlayUi();
                    }

                    @Override
                    public void onPartialOrError(int completedCount, int totalCount, Map<Integer, String> translations, String error) {
                        if (!isOverlayEnabled || chapterIdxSnapshot != currentChapterIndex) return;
                        currentOverlayMap.clear();
                        if (translations != null) {
                            currentOverlayMap.putAll(translations);
                        }
                        overlayTranslatedCount = completedCount;
                        overlayTotalCount = totalCount;
                        lastOverlayError = error;
                        isOverlayTranslating = false;
                        paragraphAdapter.setOverlayState(true, isOverlayShowingOriginal, currentOverlayMap);
                        if (styleConfig.paginatedMode && !isOverlayShowingOriginal && !currentOverlayMap.isEmpty()) {
                            rebuildPagesForCurrentChapter(currentParagraphIndex);
                        }
                        updateTranslateOverlayUi();
                    }
                }
        );
    }

    private void updateTranslateOverlayUi() {
        if (binding == null || styleConfig == null) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(this);
        binding.btnTranslateOverlay.setImageTintList(ColorStateList.valueOf(
                isOverlayEnabled ? p.accentColor : p.primaryTextColor));
        binding.cardTranslateOverlayBar.setVisibility(isOverlayEnabled ? View.VISIBLE : View.GONE);
        if (!isOverlayEnabled) {
            binding.progressOverlayTranslate.setVisibility(View.GONE);
            return;
        }

        String resolvedTarget = resolveEffectiveOverlayTargetLang();
        String targetUpper = resolvedTarget.toUpperCase(Locale.ROOT);
        binding.btnOverlayTargetLang.setText(String.format(Locale.ROOT, "%s ▾", formatOverlayTargetBadge(overlayTargetPref)));
        binding.btnOverlayToggleMode.setText(getString(
                isOverlayShowingOriginal
                        ? R.string.reader_overlay_toggle_translated
                        : R.string.reader_overlay_toggle_original));
        binding.progressOverlayTranslate.setVisibility(isOverlayTranslating ? View.VISIBLE : View.GONE);

        if (isOverlayShowingOriginal) {
            binding.txtOverlayStatus.setText(getString(R.string.reader_overlay_original_mode, targetUpper));
        } else if (isOverlayTranslating) {
            binding.txtOverlayStatus.setText(getString(
                    R.string.reader_overlay_translating,
                    overlayTranslatedCount,
                    Math.max(1, overlayTotalCount)));
        } else if (lastOverlayError != null) {
            String reason = resolveOverlayErrorReason(lastOverlayError);
            if (overlayTranslatedCount > 0) {
                if (reason != null) {
                    binding.txtOverlayStatus.setText(getString(
                            R.string.reader_overlay_partial_error_reason,
                            overlayTranslatedCount,
                            Math.max(1, overlayTotalCount),
                            reason));
                } else {
                    binding.txtOverlayStatus.setText(getString(
                            R.string.reader_overlay_partial_error,
                            overlayTranslatedCount,
                            Math.max(1, overlayTotalCount)));
                }
            } else if (reason != null) {
                binding.txtOverlayStatus.setText(getString(R.string.reader_overlay_failed_reason, reason));
            } else {
                binding.txtOverlayStatus.setText(R.string.reader_overlay_failed);
            }
        } else {
            String engineDisplay = (lastOverlayEngine != null && !lastOverlayEngine.isEmpty())
                    ? lastOverlayEngine
                    : "Auto";
            binding.txtOverlayStatus.setText(getString(R.string.reader_overlay_done, engineDisplay, targetUpper));
        }
    }

    @Nullable
    private String resolveOverlayErrorReason(@Nullable String rawError) {
        String kind = ChapterOverlayTranslator.classifyErrorKind(rawError);
        switch (kind) {
            case ChapterOverlayTranslator.ERR_KIND_RATE_LIMIT:
                return getString(R.string.reader_overlay_reason_rate_limit);
            case ChapterOverlayTranslator.ERR_KIND_TIMEOUT:
                return getString(R.string.reader_overlay_reason_timeout);
            case ChapterOverlayTranslator.ERR_KIND_NETWORK:
                return getString(R.string.reader_overlay_reason_network);
            case ChapterOverlayTranslator.ERR_KIND_AUTH:
                return getString(R.string.reader_overlay_reason_auth);
            default:
                return null;
        }
    }

    private void showOriginalParagraphDialog(int paragraphIndex) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) return;
        List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
        if (paras == null || paragraphIndex < 0 || paragraphIndex >= paras.size()) return;
        String original = paras.get(paragraphIndex).getFullText();
        if (original == null) original = "";
        final String finalOriginal = original;
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.reader_overlay_original_dialog_title, paragraphIndex + 1))
                .setMessage(finalOriginal)
                .setPositiveButton(R.string.reader_overlay_copy, (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("original_paragraph", finalOriginal));
                        Toast.makeText(this, R.string.reader_overlay_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_close, null)
                .show();
    }

    private void retranslateSingleParagraph(int paragraphIndex) {
        if (overlayTranslator == null || currentBookContent == null || currentBookContent.getChapters() == null) return;
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) return;
        List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
        if (paras == null || paragraphIndex < 0 || paragraphIndex >= paras.size()) return;
        String sourceText = paras.get(paragraphIndex).getFullText();
        if (sourceText == null || sourceText.trim().isEmpty()) return;

        final int chapterSnapshot = currentChapterIndex;
        Toast.makeText(this, getString(R.string.reader_overlay_retranslating, paragraphIndex + 1), Toast.LENGTH_SHORT).show();
        overlayTranslator.retranslateParagraph(
                currentBookId,
                chapterSnapshot,
                paragraphIndex,
                sourceText,
                resolveEffectiveOverlayTargetLang(),
                new ChapterOverlayTranslator.SingleParagraphCallback() {
                    @Override
                    public void onSuccess(String translatedText, String engineName) {
                        if (isFinishing() || isDestroyed() || chapterSnapshot != currentChapterIndex) return;
                        currentOverlayMap.put(paragraphIndex, translatedText);
                        lastOverlayEngine = engineName != null ? engineName : lastOverlayEngine;
                        paragraphAdapter.updateSingleOverlayTranslation(paragraphIndex, translatedText);
                        if (styleConfig.paginatedMode && isOverlayEnabled && !isOverlayShowingOriginal) {
                            rebuildPagesForCurrentChapter(currentParagraphIndex);
                        }
                        updateTranslateOverlayUi();
                    }

                    @Override
                    public void onFailure(String error) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(ReaderActivity.this, R.string.reader_overlay_retranslate_failed, Toast.LENGTH_SHORT).show();
                    }
                }
        );
    }

    private void observeCustomFonts() {
        fontsRepository.getAllFontsLive().observe(this, fonts -> {
            customFonts = fonts != null ? fonts : new ArrayList<>();
            Fragment f = getSupportFragmentManager().findFragmentByTag("ReaderSettings");
            if (f instanceof ReaderSettingsBottomSheet) {
                ((ReaderSettingsBottomSheet) f).refreshCustomFonts(customFonts, styleConfig.fontKey);
            }
        });
    }

    private void observeBookBookmarks() {
        if (currentBookId == -1) return;
        annotationDao.getBookmarksForBookLive(currentBookId).observe(this, list -> {
            bookmarkedKeys.clear();
            if (list != null) {
                for (BookmarkEntity b : list) {
                    bookmarkedKeys.add(b.getChapterIndex() + "_" + b.getParagraphIndex());
                }
            }
            updateBookmarkTopIcon();
        });
    }

    private void updateBookmarkTopIcon() {
        if (binding == null || styleConfig == null) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(this);
        boolean bookmarked = bookmarkedKeys.contains(currentChapterIndex + "_" + currentParagraphIndex);
        binding.btnBookmarkTop.setImageResource(bookmarked ? R.drawable.ic_bookmark_filled : R.drawable.ic_bookmark);
        binding.btnBookmarkTop.setImageTintList(ColorStateList.valueOf(bookmarked ? p.accentColor : p.primaryTextColor));
    }

    private void observeHighlightsForCurrentChapter() {
        if (currentBookId == -1) return;
        if (currentChapterHighlightsLive != null) {
            currentChapterHighlightsLive.removeObservers(this);
        }
        currentChapterHighlightsLive = annotationDao.getHighlightsForChapterLive(currentBookId, currentChapterIndex);
        currentChapterHighlightsLive.observe(this, highlights -> {
            currentChapterHighlights = highlights != null ? highlights : new ArrayList<>();
            paragraphAdapter.setHighlights(currentChapterHighlights);
            if (styleConfig.paginatedMode) {
                rebuildPagesForCurrentChapter(currentParagraphIndex);
            }
        });
    }

    private void showCreateHighlightDialog(String selected, int paragraphIndex, int charStart, int charEnd) {
        if (currentBookId == -1) return;
        final String[] colorNames = new String[]{
                getString(R.string.reader_highlight_yellow),
                getString(R.string.reader_highlight_green),
                getString(R.string.reader_highlight_blue),
                getString(R.string.reader_highlight_pink)
        };
        final String[] colorHexes = new String[]{
                HighlightEntity.COLOR_YELLOW,
                HighlightEntity.COLOR_GREEN,
                HighlightEntity.COLOR_BLUE,
                HighlightEntity.COLOR_PINK
        };
        final int[] chosenColor = new int[]{0};

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        container.setPadding(pad, dp(8), pad, dp(8));

        TextView quotePreview = new TextView(this);
        quotePreview.setText(String.format(Locale.US, "“%s”",
                selected.length() > 140 ? selected.substring(0, 140) + "…" : selected));
        quotePreview.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.parseColor("#374151")));
        quotePreview.setTextSize(13f);
        container.addView(quotePreview);

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(12);
        colorRow.setLayoutParams(rowLp);

        final TextView[] colorBtns = new TextView[colorHexes.length];
        for (int i = 0; i < colorHexes.length; i++) {
            final int idx = i;
            TextView btn = new TextView(this);
            btn.setText(colorNames[i]);
            btn.setTextSize(12f);
            btn.setGravity(android.view.Gravity.CENTER);
            btn.setPadding(dp(8), dp(8), dp(8), dp(8));
            btn.setBackgroundResource(R.drawable.bg_reader_pill);
            btn.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.parseColor(colorHexes[i])));
            btn.setTextColor(android.graphics.Color.parseColor("#111827"));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < colorHexes.length - 1) bLp.setMarginEnd(dp(6));
            btn.setLayoutParams(bLp);
            btn.setOnClickListener(v -> {
                chosenColor[0] = idx;
                for (int j = 0; j < colorBtns.length; j++) {
                    colorBtns[j].setTypeface(null, j == idx ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                    colorBtns[j].setAlpha(j == idx ? 1.0f : 0.6f);
                }
            });
            colorBtns[i] = btn;
            colorRow.addView(btn);
        }
        colorBtns[0].performClick();
        container.addView(colorRow);

        EditText edtNote = new EditText(this);
        edtNote.setHint(R.string.reader_highlight_note_hint);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(12);
        edtNote.setLayoutParams(noteLp);
        container.addView(edtNote);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reader_highlight_save_title)
                .setView(container)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String note = edtNote.getText().toString().trim();
                    HighlightEntity entity = new HighlightEntity(
                            currentBookId, currentChapterIndex, paragraphIndex,
                            charStart, charEnd, selected, colorHexes[chosenColor[0]], note
                    );
                    AppExecutors.getInstance().io().execute(() -> {
                        annotationDao.insertHighlight(entity);
                        AppExecutors.getInstance().main().execute(() ->
                                Toast.makeText(this, R.string.reader_highlight_saved, Toast.LENGTH_SHORT).show());
                    });
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void toggleBookmarkAt(int chapterIndex, int paragraphIndex, String customSnippet) {
        if (currentBookId == -1) return;
        String chapterTitle = "";
        String snippet = customSnippet != null ? customSnippet.trim() : "";
        if (currentBookContent != null && chapterIndex >= 0 && chapterIndex < currentBookContent.getChapters().size()) {
            Chapter ch = currentBookContent.getChapters().get(chapterIndex);
            chapterTitle = ch.getTitle() != null ? ch.getTitle() : "";
            if (snippet.isEmpty() && ch.getParagraphs() != null && paragraphIndex >= 0 && paragraphIndex < ch.getParagraphs().size()) {
                String full = ch.getParagraphs().get(paragraphIndex).getFullText();
                if (full != null) {
                    snippet = full.length() > 100 ? full.substring(0, 100) + "…" : full;
                }
            }
        }
        final String finalTitle = chapterTitle;
        final String finalSnippet = snippet;

        AppExecutors.getInstance().io().execute(() -> {
            int count = annotationDao.countBookmarkAtSync(currentBookId, chapterIndex, paragraphIndex);
            if (count > 0) {
                annotationDao.deleteBookmarkAt(currentBookId, chapterIndex, paragraphIndex);
                AppExecutors.getInstance().main().execute(() ->
                        Toast.makeText(this,
                                getString(R.string.reader_bookmark_removed, paragraphIndex + 1),
                                Toast.LENGTH_SHORT).show());
            } else {
                BookmarkEntity bm = new BookmarkEntity(currentBookId, chapterIndex, paragraphIndex, finalTitle, finalSnippet);
                annotationDao.insertBookmark(bm);
                AppExecutors.getInstance().main().execute(() ->
                        Toast.makeText(this,
                                getString(R.string.reader_bookmark_added, chapterIndex + 1, paragraphIndex + 1),
                                Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void openTocAndAnnotationsSheet() {
        List<Chapter> chapters = (currentBookContent != null && currentBookContent.getChapters() != null)
                ? currentBookContent.getChapters() : new ArrayList<>();
        boolean canJumpBack = (jumpBackChapterIndex >= 0);

        TocAndAnnotationsBottomSheet sheet = new TocAndAnnotationsBottomSheet();
        sheet.setData(currentBookId, chapters, currentChapterIndex, canJumpBack, new TocAndAnnotationsBottomSheet.Listener() {
            @Override
            public void onChapterSelected(int chapterIndex) {
                pendingOpenAtChapterEnd = false;
                recordJumpBackOrigin();
                displayChapter(chapterIndex);
                saveProgressNow(chapterIndex, 0, 0);
            }

            @Override
            public void onBookmarkSelected(BookmarkEntity bookmark) {
                recordJumpBackOrigin();
                jumpToLocation(bookmark.getChapterIndex(), bookmark.getParagraphIndex());
            }

            @Override
            public void onHighlightSelected(HighlightEntity highlight) {
                recordJumpBackOrigin();
                jumpToLocation(highlight.getChapterIndex(), highlight.getParagraphIndex());
            }

            @Override
            public void onJumpBackRequested() {
                if (jumpBackChapterIndex >= 0) {
                    int targetChap = jumpBackChapterIndex;
                    int targetPara = Math.max(0, jumpBackParagraphIndex);
                    jumpBackChapterIndex = -1;
                    jumpBackParagraphIndex = -1;
                    jumpToLocation(targetChap, targetPara);
                }
            }
        });
        sheet.show(getSupportFragmentManager(), "TocAndAnnotations");
    }

    private void openBookSearchSheet() {
        if (currentBookContent == null) {
            Toast.makeText(this, R.string.reader_not_finished_loading, Toast.LENGTH_SHORT).show();
            return;
        }
        BookSearchBottomSheet sheet = new BookSearchBottomSheet();
        sheet.setData(currentBookContent, (chapterIndex, paragraphIndex) -> {
            recordJumpBackOrigin();
            jumpToLocation(chapterIndex, paragraphIndex);
        });
        sheet.show(getSupportFragmentManager(), "BookSearch");
    }

    private void openReaderSettingsSheet(int initialTab) {
        Fragment existing = getSupportFragmentManager().findFragmentByTag("ReaderSettings");
        if (existing instanceof ReaderSettingsBottomSheet) {
            ((ReaderSettingsBottomSheet) existing).dismissAllowingStateLoss();
        }
        ReaderSettingsBottomSheet sheet = new ReaderSettingsBottomSheet();
        sheet.setInitialData(styleConfig, customFonts, initialTab, this);
        sheet.show(getSupportFragmentManager(), "ReaderSettings");
    }

    @Override
    public void onStyleChanged(
            ReaderStyleConfig updatedConfig,
            boolean themeChanged,
            boolean fontChanged,
            boolean paginationNeeded,
            boolean windowBehaviorChanged
    ) {
        if (updatedConfig == null) return;
        this.styleConfig = updatedConfig.copy();
        if (themeChanged) {
            applyTheme(styleConfig.themeKey);
        }
        if (fontChanged && paragraphAdapter != null) {
            paragraphAdapter.applyStyleConfig(styleConfig);
        }
        if (!themeChanged && !fontChanged && paragraphAdapter != null) {
            paragraphAdapter.applyStyleConfig(styleConfig);
        }
        if (windowBehaviorChanged) {
            applyReaderContentPadding();
            applyWindowBehavior();
            updatePageInfoBarVisibility();
        }
        if (paginationNeeded && styleConfig.paginatedMode) {
            rebuildPagesForCurrentChapter(currentParagraphIndex);
        }
    }

    @Override
    public void onReadingModeChanged(boolean paginated) {
        applyReadingMode(paginated, true);
    }

    @Override
    public void onImportFontRequested() {
        fontPickerLauncher.launch(new String[]{
                "font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"
        });
    }

    @Override
    public void onDeleteCustomFontRequested(CustomFontEntity font) {
        fontsRepository.deleteFont(font, null);
    }

    @Override
    public void onToggleAutoScrollRequested() {
        toggleAutoScroll();
    }

    @Override
    public void onOpenTtsSettingsRequested() {
        openTtsSettingsBottomSheet();
    }

    private void recordJumpBackOrigin() {
        jumpBackChapterIndex = currentChapterIndex;
        jumpBackParagraphIndex = currentParagraphIndex;
    }

    private void jumpToLocation(int chapterIndex, int paragraphIndex) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;
        int maxChap = currentBookContent.getChapters().size() - 1;
        int safeChap = Math.max(0, Math.min(chapterIndex, maxChap));
        pendingOpenAtChapterEnd = false;
        if (safeChap != currentChapterIndex) {
            displayChapter(safeChap);
        }
        currentParagraphIndex = Math.max(0, paragraphIndex);
        scrollToParagraphIndex(currentParagraphIndex);
        updateBookmarkTopIcon();
        saveProgressNow(safeChap, currentParagraphIndex, 0);
    }

    private void handleBookLinkClick(String target) {
        if (target == null || target.trim().isEmpty()) return;
        String trimmed = target.trim();

        if (EpubLinkResolver.isExternalUrl(trimmed)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.reader_ext_link_title)
                    .setMessage(getString(R.string.reader_ext_link_msg, trimmed))
                    .setPositiveButton(R.string.reader_ext_link_open, (dialog, which) -> {
                        try {
                            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(trimmed));
                            startActivity(browserIntent);
                        } catch (Exception e) {
                            Toast.makeText(this, R.string.reader_ext_link_error, Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show();
            return;
        }

        if (currentBookContent == null || currentBookContent.getChapters() == null) {
            Toast.makeText(this, R.string.reader_not_finished_loading, Toast.LENGTH_SHORT).show();
            return;
        }

        EpubLinkResolver.LinkDestination dest =
                EpubLinkResolver.resolveInternalLink(currentBookContent, currentChapterIndex, trimmed);
        if (dest == null) {
            Toast.makeText(this, R.string.reader_link_not_found, Toast.LENGTH_SHORT).show();
            return;
        }

        recordJumpBackOrigin();
        jumpToLocation(dest.chapterIndex, dest.paragraphIndex);

        List<Chapter> chapters = currentBookContent.getChapters();
        String targetTitle = (dest.chapterIndex >= 0 && dest.chapterIndex < chapters.size()
                && chapters.get(dest.chapterIndex).getTitle() != null
                && !chapters.get(dest.chapterIndex).getTitle().trim().isEmpty())
                ? chapters.get(dest.chapterIndex).getTitle().trim()
                : getString(R.string.mini_bar_chapter_format, dest.chapterIndex + 1);
        Toast.makeText(this, getString(R.string.reader_link_jumped, targetTitle), Toast.LENGTH_SHORT).show();
    }

    private void startTtsFrom(int paragraphIndex) {
        startTtsAt(currentChapterIndex, paragraphIndex, 0);
    }

    private void startTtsAt(int chapterIdx, int paragraphIdx, int sentenceIdx) {
        ttsMiniBarActive = true;
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            if (currentBookContent != null) {
                ttsService.setBookContent(currentBookContent);
            }
            ttsService.setExternalSessionTracking(true);
            ttsService.seekTo(chapterIdx, paragraphIdx, sentenceIdx);
            ttsService.startReading();
            updateTtsMiniBar();
            Toast.makeText(this, getString(R.string.reader_tts_started_toast, paragraphIdx + 1), Toast.LENGTH_SHORT).show();
        } else {
            startService(new Intent(this, TtsMediaSessionService.class));
            updateTtsMiniBar();
            binding.getRoot().postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                TtsMediaSessionService s = TtsMediaSessionService.getInstance();
                if (s != null) {
                    if (currentBookContent != null) {
                        s.setBookContent(currentBookContent);
                    }
                    s.setExternalSessionTracking(true);
                    s.seekTo(chapterIdx, paragraphIdx, sentenceIdx);
                    s.startReading();
                    updateTtsMiniBar();
                }
            }, 350L);
        }
    }

    private void applyIntentOrPendingProgressIfReady() {
        if (hasRestoredProgress || currentBookContent == null || currentBookContent.getChapters() == null) {
            return;
        }
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) {
            return;
        }
        Chapter ch = currentBookContent.getChapters().get(currentChapterIndex);
        if (ch.getParagraphs() == null || ch.getParagraphs().isEmpty()) {
            return;
        }
        if (hasExplicitLocationFromIntent) {
            hasRestoredProgress = true;
            suppressAutoHide = true;
            int safePara = Math.max(0, Math.min(intentTargetParagraphIndex, ch.getParagraphs().size() - 1));
            int safeSent = Math.max(0, intentTargetSentenceIndex);
            currentParagraphIndex = safePara;
            currentSentenceIndex = safeSent;
            scrollToParagraphIndex(safePara);
            if (safeSent > 0 || safePara > 0) {
                paragraphAdapter.setHighlight(safePara, safeSent);
            }
            updateProgressText(safePara, ch.getParagraphs().size());
            updateBookmarkTopIcon();
            TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
            if (isTtsForCurrentBook(ttsService) && ttsService.isCurrentlyPlaying()) {
                ttsMiniBarActive = true;
                updateTtsMiniBar();
            }
            showHeaderAndFooter();
            binding.recyclerViewParagraphs.postDelayed(() -> suppressAutoHide = false, 600);
        } else if (pendingProgress != null) {
            restoreReadingProgress(pendingProgress);
            hasRestoredProgress = true;
        }
    }

    private void setupViewModelObservers() {
        viewModel.getIsLoading().observe(this, loading -> {
            if (Boolean.TRUE.equals(loading) && currentBookContent == null) {
                showLoadingState(getString(R.string.reader_loading_content));
            }
        });

        viewModel.getBookContentLive().observe(this, content -> {
            if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                this.currentBookContent = content;
                this.totalChapters = content.getTotalChapters();
                if (totalChapters <= 1 && currentBookId > 0) {
                    refreshTotalChapters(currentBookId);
                }

                String displayTitle = getDisplayBookTitle(content);
                binding.txtBookTitle.setText(displayTitle);
                hideReaderState();

                displayChapter(currentChapterIndex);
                applyIntentOrPendingProgressIfReady();

                TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
                if (ttsService != null && (!ttsService.hasActiveSession() || isTtsForCurrentBook(ttsService))) {
                    ttsService.setBookContent(content);
                }
            }
        });

        viewModel.getErrorMessage().observe(this, error -> {
            if (error == null || error.trim().isEmpty()) {
                return;
            }
            if (error.contains("chưa được tải xuống") || error.toLowerCase(Locale.ROOT).contains("not downloaded")) {
                binding.btnDownloadBook.setVisibility(View.VISIBLE);
            } else if (currentBookContent == null && currentBookId > 0) {
                lastDownloadError = error;
                loadBookChaptersFromApi(currentBookId);
            } else if (currentBookContent == null) {
                showErrorState(getString(R.string.reader_open_error), error);
            } else {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            }
        });

        if (currentBookId != -1) {
            viewModel.getProgressLive(currentBookId).observe(this, progress -> {
                if (progress != null) {
                    pendingProgress = progress;
                    applyIntentOrPendingProgressIfReady();
                }
            });
        }
    }

    private int[] resolveSentenceCharBounds(int chapterIdx, int paragraphIdx, int sentenceIdx) {
        int[] bounds = new int[]{0, 0};
        if (currentBookContent == null || currentBookContent.getChapters() == null) return bounds;
        List<Chapter> chapters = currentBookContent.getChapters();
        if (chapterIdx < 0 || chapterIdx >= chapters.size()) return bounds;
        List<Paragraph> paras = chapters.get(chapterIdx).getParagraphs();
        if (paras == null || paragraphIdx < 0 || paragraphIdx >= paras.size()) return bounds;
        Paragraph p = paras.get(paragraphIdx);
        if (p == null) return bounds;
        List<Sentence> sentences = p.getSentences();
        if (sentences != null && sentenceIdx >= 0 && sentenceIdx < sentences.size()) {
            Sentence s = sentences.get(sentenceIdx);
            if (s != null) {
                bounds[0] = Math.max(0, s.getCharStart());
                bounds[1] = Math.max(bounds[0], s.getCharEnd());
            }
        }
        return bounds;
    }

    private void scrollRecyclerViewToTtsSentence(int paragraphIndex, int sentCharStart) {
        if (binding == null || linearLayoutManager == null) return;
        int first = linearLayoutManager.findFirstVisibleItemPosition();
        int last = linearLayoutManager.findLastVisibleItemPosition();
        RecyclerView.ViewHolder vh = binding.recyclerViewParagraphs.findViewHolderForAdapterPosition(paragraphIndex);

        if (vh == null || paragraphIndex < first || paragraphIndex > last) {
            int offset = topInsetPx + Math.max(dp(16), binding.recyclerViewParagraphs.getHeight() / 5);
            linearLayoutManager.scrollToPositionWithOffset(paragraphIndex, offset);
            return;
        }

        TextView tv = vh.itemView.findViewById(R.id.txtParagraph);
        if (tv != null && tv.getVisibility() == View.VISIBLE && tv.getLayout() != null && tv.getText() != null) {
            Layout layout = tv.getLayout();
            int textLen = tv.getText().length();
            int clamped = Math.max(0, Math.min(sentCharStart, textLen));
            int line = layout.getLineForOffset(clamped);
            int lineTopInTv = layout.getLineTop(line) + tv.getTotalPaddingTop();
            int lineBottomInTv = layout.getLineBottom(line) + tv.getTotalPaddingTop();

            int[] tvLoc = new int[2];
            int[] rvLoc = new int[2];
            tv.getLocationInWindow(tvLoc);
            binding.recyclerViewParagraphs.getLocationInWindow(rvLoc);
            int tvTopInRv = tvLoc[1] - rvLoc[1];
            int lineTopInRv = tvTopInRv + lineTopInTv;
            int lineBottomInRv = tvTopInRv + lineBottomInTv;

            int visibleTop = topInsetPx + dp(12);
            int visibleBottom = binding.recyclerViewParagraphs.getHeight() - bottomInsetPx - dp(12);
            if (lineTopInRv < visibleTop || lineBottomInRv > visibleBottom) {
                int desiredTop = topInsetPx + Math.max(dp(24), binding.recyclerViewParagraphs.getHeight() / 5);
                int scrollDy = lineTopInRv - desiredTop;
                if (scrollDy != 0) {
                    suppressAutoHide = true;
                    binding.recyclerViewParagraphs.smoothScrollBy(0, scrollDy);
                    binding.recyclerViewParagraphs.postDelayed(() -> suppressAutoHide = false, 350L);
                }
            }
            return;
        }

        int visibleTop = topInsetPx + dp(8);
        int visibleBottom = binding.recyclerViewParagraphs.getHeight() - bottomInsetPx - dp(8);
        if (vh.itemView.getTop() < visibleTop || vh.itemView.getBottom() > visibleBottom) {
            int offset = topInsetPx + Math.max(dp(16), binding.recyclerViewParagraphs.getHeight() / 5);
            linearLayoutManager.scrollToPositionWithOffset(paragraphIndex, offset);
        }
    }

    private void setupTtsObservers() {
        TtsMediaSessionService.getCurrentPositionLive().observe(this, position -> {
            if (position == null) return;
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (position.bookId != 0 && position.bookId != currentBookId) return;
            if (position.bookId == 0 && !isTtsForCurrentBook(svc)) return;

            boolean isTtsPlayingNow = ttsCurrentlyPlaying || (svc != null && svc.isCurrentlyPlaying() && isTtsForCurrentBook(svc));

            if (position.chapterIndex != currentChapterIndex) {
                if (!isTtsPlayingNow) return;
                if (currentBookContent == null || currentBookContent.getChapters() == null
                        || position.chapterIndex < 0
                        || position.chapterIndex >= currentBookContent.getChapters().size()) {
                    return;
                }
                pendingOpenAtChapterEnd = false;
                displayChapterAt(position.chapterIndex, position.paragraphIndex, position.sentenceIndex);
            }

            if (position.chapterIndex != currentChapterIndex) return;

            currentParagraphIndex = position.paragraphIndex;
            currentSentenceIndex = position.sentenceIndex;
            int[] sentBounds = resolveSentenceCharBounds(currentChapterIndex, position.paragraphIndex, position.sentenceIndex);
            paragraphAdapter.setHighlight(position.paragraphIndex, position.sentenceIndex);
            pageAdapter.setTtsHighlight(position.paragraphIndex, sentBounds[0], sentBounds[1]);

            if (styleConfig.paginatedMode) {
                int totalPages = pageAdapter.getItemCount();
                if (totalPages > 0) {
                    int currentPage = binding.viewPagerPages.getCurrentItem();
                    int targetPage = isTtsPlayingNow
                            ? pageAdapter.findPageIndexForPosition(position.paragraphIndex, sentBounds[0])
                            : currentPage;
                    if (isTtsPlayingNow && targetPage != currentPage) {
                        boolean smooth = Math.abs(targetPage - currentPage) <= 2;
                        setViewPagerPageProgrammatically(targetPage, smooth);
                    }
                    updatePaginatedProgressUi(targetPage, totalPages);
                }
            } else {
                if (linearLayoutManager != null && isTtsPlayingNow) {
                    scrollRecyclerViewToTtsSentence(position.paragraphIndex, sentBounds[0]);
                }
                if (currentBookContent != null && currentChapterIndex < currentBookContent.getChapters().size()) {
                    List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
                    int totalParas = (paras != null && !paras.isEmpty()) ? paras.size() : 1;

                    if (totalParas > 1) {
                        int percent = Math.min(100, Math.max(0, Math.round(((float) position.paragraphIndex / (totalParas - 1)) * 100f)));
                        binding.seekBarProgress.setProgress(percent);
                    }
                    updateProgressText(position.paragraphIndex, totalParas);
                }
            }

            updateBookmarkTopIcon();
            updateTtsMiniBar();
            float spd = svc != null ? svc.getCurrentSpeed() : TtsEngineHelper.getSavedSpeed(this);
            float ptc = svc != null ? svc.getCurrentPitch() : TtsEngineHelper.getSavedPitch(this);
            viewModel.saveProgress(currentBookId, currentChapterIndex, position.paragraphIndex, position.sentenceIndex, spd, ptc);
        });

        TtsMediaSessionService.getPlayingStateLive().observe(this, isPlaying -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            boolean forThisBook = isTtsForCurrentBook(svc);
            ttsCurrentlyPlaying = Boolean.TRUE.equals(isPlaying) && forThisBook;
            if (ttsCurrentlyPlaying) {
                ttsMiniBarActive = true;
            }
            if (binding != null) {
                binding.btnAudioIcon.setImageResource(ttsCurrentlyPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
                binding.btnAudioLabel.setText(ttsCurrentlyPlaying ? R.string.reader_nav_pause : R.string.reader_nav_listen);
                updateTtsMiniBar();
                refreshQuickActionsTint();
            }
        });
    }

    private void displayChapter(int chapterIdx) {
        displayChapterAt(chapterIdx, 0, 0);
    }

    private void displayChapterAt(int chapterIdx, int initialParaIdx, int initialSentIdx) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;
        List<Chapter> chapters = currentBookContent.getChapters();
        if (chapterIdx < 0 || chapterIdx >= chapters.size()) return;

        currentChapterIndex = chapterIdx;
        currentParagraphIndex = Math.max(0, initialParaIdx);
        currentSentenceIndex = Math.max(0, initialSentIdx);
        if (overlayTranslator != null) {
            overlayTranslator.cancel();
        }
        currentOverlayMap.clear();
        isOverlayTranslating = false;
        lastOverlayError = null;
        Chapter chapter = chapters.get(chapterIdx);

        // Neu la sach doc qua API va chuong nay chua tai noi dung -> tai chuong tu server
        if ((chapter.getParagraphs() == null || chapter.getParagraphs().isEmpty()) && currentBookId > 0) {
            loadChapterContentFromApi(currentBookId, chapterIdx + 1);
            return;
        }

        hideReaderState();

        String chTitle = chapter.getTitle() != null ? chapter.getTitle().trim() : "";
        String headerTitle = chTitle.isEmpty() ? getString(R.string.mini_bar_chapter_format, chapterIdx + 1) : chTitle;
        binding.txtChapterNumber.setText(headerTitle);
        binding.txtPageInfoChapter.setText(headerTitle);

        paragraphAdapter.setParagraphs(chapter.getParagraphs());
        observeHighlightsForCurrentChapter();
        if (isOverlayEnabled) {
            startOverlayTranslationForCurrentChapter();
        } else {
            paragraphAdapter.setOverlayState(false, false, null);
            updateTranslateOverlayUi();
        }

        int totalParas = chapter.getParagraphs() != null ? chapter.getParagraphs().size() : 1;
        binding.seekBarProgress.setMax(100);
        int initPercent = totalParas > 1
                ? Math.min(100, Math.max(0, Math.round(((float) currentParagraphIndex / (totalParas - 1)) * 100f)))
                : 0;
        binding.seekBarProgress.setProgress(initPercent);
        updateProgressText(currentParagraphIndex, totalParas);
        updateBookmarkTopIcon();

        applyTheme(styleConfig.themeKey);

        if (currentBookId != -1) {
            BookRepository.getInstance(this).saveLastReadTime(currentBookId);
        }

        if (styleConfig.paginatedMode) {
            rebuildPagesForCurrentChapter(
                    pendingOpenAtChapterEnd ? Integer.MAX_VALUE : currentParagraphIndex,
                    currentSentenceIndex
            );
        } else {
            final int scrollTargetPara = currentParagraphIndex;
            binding.recyclerViewParagraphs.post(() -> {
                boolean openAtEnd = pendingOpenAtChapterEnd;
                pendingOpenAtChapterEnd = false;
                if (openAtEnd) {
                    int total = getCurrentChapterParagraphCount();
                    int lastIdx = Math.max(0, total - 1);
                    linearLayoutManager.scrollToPositionWithOffset(lastIdx, 0);
                    currentParagraphIndex = lastIdx;
                    updateProgressText(currentParagraphIndex, total);
                    updateBookmarkTopIcon();
                    saveProgressNow(currentChapterIndex, currentParagraphIndex, 0);
                } else {
                    int offset = scrollTargetPara > 0 ? Math.max(0, binding.recyclerViewParagraphs.getHeight() / 5) : 0;
                    linearLayoutManager.scrollToPositionWithOffset(scrollTargetPara, offset);
                }
            });
        }
    }

    private void restoreReadingProgress(ReadingProgress progress) {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return;

        pendingOpenAtChapterEnd = false;
        suppressAutoHide = true;

        int maxChapterIdx = currentBookContent.getChapters().size() - 1;
        int savedChapterIdx = Math.max(0, Math.min(progress.getChapterIndex(), maxChapterIdx));
        int savedParaIdx = Math.max(0, progress.getParagraphIndex());
        int savedSentIdx = progress.getSentenceIndex();
        float savedSpeed = progress.getTtsSpeed();

        if (savedChapterIdx != currentChapterIndex) {
            currentChapterIndex = savedChapterIdx;
            displayChapterAt(savedChapterIdx, savedParaIdx, savedSentIdx);
        }

        currentParagraphIndex = savedParaIdx;
        currentSentenceIndex = Math.max(0, savedSentIdx);
        scrollToParagraphIndex(savedParaIdx);

        paragraphAdapter.setHighlight(savedParaIdx, Math.max(0, savedSentIdx - 1));

        int totalParas = getCurrentChapterParagraphCount();
        updateProgressText(savedParaIdx, totalParas);
        updateBookmarkTopIcon();

        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (isTtsForCurrentBook(ttsService) && savedSentIdx > 0) {
            ttsService.seekTo(savedChapterIdx, savedParaIdx, savedSentIdx);
            ttsService.setSpeed(savedSpeed);
        }

        showHeaderAndFooter();
        binding.recyclerViewParagraphs.postDelayed(() -> suppressAutoHide = false, 600);
    }

    private void scrollToParagraphIndex(int paragraphIndex) {
        if (paragraphIndex < 0) return;
        currentParagraphIndex = paragraphIndex;
        if (styleConfig.paginatedMode) {
            if (pageAdapter.getItemCount() > 0) {
                int[] bounds = resolveSentenceCharBounds(currentChapterIndex, paragraphIndex, currentSentenceIndex);
                int pageIdx = pageAdapter.findPageIndexForPosition(paragraphIndex, bounds[0]);
                setViewPagerPageProgrammatically(pageIdx, false);
            } else {
                rebuildPagesForCurrentChapter(paragraphIndex, currentSentenceIndex);
            }
        } else {
            binding.recyclerViewParagraphs.post(() -> {
                int offset = Math.max(0, binding.recyclerViewParagraphs.getHeight() / 5);
                linearLayoutManager.scrollToPositionWithOffset(paragraphIndex, offset);
            });
        }
    }

    private int getCurrentChapterParagraphCount() {
        if (currentBookContent != null && currentChapterIndex >= 0
                && currentChapterIndex < currentBookContent.getChapters().size()) {
            List<Paragraph> paras = currentBookContent.getChapters().get(currentChapterIndex).getParagraphs();
            if (paras != null && !paras.isEmpty()) return paras.size();
        }
        return 1;
    }

    private void updateProgressText(int currentParaIdx, int totalParas) {
        int totalChaps = (currentBookContent != null && currentBookContent.getChapters() != null && !currentBookContent.getChapters().isEmpty())
                ? currentBookContent.getChapters().size() : Math.max(1, totalChapters);
        int parasCount = Math.max(1, totalParas);
        int currentChapNum = currentChapterIndex + 1;

        float chapterProgressRatio = (float) (currentParaIdx + 1) / parasCount;
        float overallProgressFloat = ((currentChapterIndex + chapterProgressRatio) / totalChaps) * 100.0f;
        int overallPercent = Math.min(100, Math.max(0, Math.round(overallProgressFloat)));

        binding.txtPageProgress.setText(getString(
                R.string.reader_progress_para_format, currentChapNum, totalChaps, currentParaIdx + 1, parasCount, overallPercent));
        binding.txtPageInfoMetrics.setText(getString(
                R.string.reader_info_para_format, currentParaIdx + 1, parasCount, overallPercent));
    }

    private void updatePaginatedProgressUi(int pageIdx, int totalPages) {
        int totalChaps = (currentBookContent != null && currentBookContent.getChapters() != null && !currentBookContent.getChapters().isEmpty())
                ? currentBookContent.getChapters().size() : Math.max(1, totalChapters);
        int currentChapNum = currentChapterIndex + 1;
        float chapterRatio = (float) (pageIdx + 1) / Math.max(1, totalPages);
        int overallPercent = Math.min(100, Math.max(0, Math.round(((currentChapterIndex + chapterRatio) / totalChaps) * 100f)));

        if (!isUserScrollingSeekBar) {
            binding.seekBarProgress.setMax(100);
            binding.seekBarProgress.setProgress(Math.round(((float) pageIdx / Math.max(1, totalPages - 1)) * 100f));
        }
        binding.txtPageProgress.setText(getString(
                R.string.reader_progress_page_format, currentChapNum, totalChaps, pageIdx + 1, totalPages, overallPercent));
        binding.txtPageInfoMetrics.setText(getString(
                R.string.reader_info_page_format, pageIdx + 1, totalPages, overallPercent));
    }

    private void updatePageInfoClock() {
        if (binding != null && binding.txtPageInfoClock != null) {
            binding.txtPageInfoClock.setText(clockFormat.format(new Date()));
        }
    }

    private void updatePageInfoBarVisibility() {
        if (binding == null || styleConfig == null) return;
        boolean shouldShow = !isHeaderFooterVisible && styleConfig.showBottomProgress;
        binding.layoutPageInfoBar.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
        if (shouldShow) {
            updatePageInfoClock();
        }
        updateBottomStackInset();
    }

    private void setupClickListeners() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnToc.setOnClickListener(v -> openTocAndAnnotationsSheet());
        binding.titleHeaderContainer.setOnClickListener(v -> openTocAndAnnotationsSheet());
        binding.btnSearchInBook.setOnClickListener(v -> openBookSearchSheet());
        binding.btnBookmarkTop.setOnClickListener(v -> toggleBookmarkAt(currentChapterIndex, currentParagraphIndex, ""));
        binding.btnMoreOptions.setOnClickListener(this::showMoreOptionsMenu);

        binding.btnQuickTheme.setOnClickListener(v -> openReaderSettingsSheet(ReaderSettingsBottomSheet.TAB_APPEARANCE));
        binding.btnAa.setOnClickListener(v -> openReaderSettingsSheet(ReaderSettingsBottomSheet.TAB_TYPOGRAPHY));
        binding.btnAutoScroll.setOnClickListener(v -> toggleAutoScroll());

        binding.readerRootContainer.setOnClickListener(v -> toggleHeaderAndFooter());

        // Nut Phat / Tam dung TTS
        binding.btnAudio.setOnClickListener(v -> {
            TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
            if (isTtsForCurrentBook(ttsService) && ttsService.isCurrentlyPlaying()) {
                ttsService.pauseReading();
                Toast.makeText(this, R.string.reader_tts_paused_toast, Toast.LENGTH_SHORT).show();
                return;
            }

            boolean hasHistory = pendingProgress != null
                    && (pendingProgress.getParagraphIndex() > 0 || pendingProgress.getSentenceIndex() > 0);
            if (hasHistory) {
                final int savedPara = pendingProgress.getParagraphIndex();
                final int savedSent = pendingProgress.getSentenceIndex();
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.reader_tts_prompt_title)
                        .setMessage(R.string.reader_tts_prompt_msg)
                        .setPositiveButton(R.string.reader_tts_continue, (d, w) -> startTtsAt(currentChapterIndex, savedPara, savedSent))
                        .setNegativeButton(R.string.reader_tts_from_start, (d, w) -> startTtsFrom(0))
                        .setNeutralButton(R.string.btn_cancel, null)
                        .show();
            } else {
                startTtsFrom(currentParagraphIndex);
            }
        });

        binding.btnAudio.setOnLongClickListener(v -> {
            openTtsSettingsBottomSheet();
            return true;
        });

        binding.btnDownloadBook.setOnClickListener(v -> viewModel.downloadBook(currentBookId));
        binding.btnErrorBack.setOnClickListener(v -> finish());
        binding.btnRetryLoad.setOnClickListener(v -> {
            lastDownloadError = null;
            if (currentBookId <= 0) {
                Toast.makeText(this, R.string.reader_missing_book_id_toast, Toast.LENGTH_SHORT).show();
                return;
            }
            if (currentBookContent == null) {
                viewModel.loadOrDownloadBook(currentBookId, intentEpubPath);
            } else {
                loadChapterContentFromApi(currentBookId, currentChapterIndex + 1);
            }
        });

        // SeekBar tien do (hoat dong ca Cuon doc & Lat trang)
        binding.seekBarProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                if (styleConfig.paginatedMode) {
                    int totalPages = Math.max(1, pageAdapter.getItemCount());
                    int targetPage = Math.min(totalPages - 1, Math.round((progress / 100.0f) * (totalPages - 1)));
                    binding.viewPagerPages.setCurrentItem(targetPage, false);
                    updatePaginatedProgressUi(targetPage, totalPages);
                } else {
                    int totalParas = getCurrentChapterParagraphCount();
                    int targetPara = Math.min(totalParas - 1, Math.round((progress / 100.0f) * (totalParas - 1)));
                    currentParagraphIndex = targetPara;
                    linearLayoutManager.scrollToPositionWithOffset(targetPara, 0);
                    updateProgressText(targetPara, totalParas);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserScrollingSeekBar = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserScrollingSeekBar = false;
                int totalParas = getCurrentChapterParagraphCount();
                int targetPara;
                if (styleConfig.paginatedMode) {
                    TextPaginator.PageItem page = pageAdapter.getPage(binding.viewPagerPages.getCurrentItem());
                    targetPara = page != null ? page.startParagraphIndex : 0;
                } else {
                    targetPara = Math.min(totalParas - 1, Math.round((seekBar.getProgress() / 100.0f) * (totalParas - 1)));
                    linearLayoutManager.scrollToPositionWithOffset(targetPara, 0);
                }
                currentParagraphIndex = targetPara;
                updateBookmarkTopIcon();
                saveProgressNow(currentChapterIndex, targetPara, 0);

                TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
                if (isTtsForCurrentBook(ttsService) && ttsService.isCurrentlyPlaying()) {
                    ttsService.seekTo(currentChapterIndex, targetPara, 0);
                    ttsService.startReading();
                }
            }
        });

        aiRepository = new TranslatorRepository(this);

        binding.btnAi.setOnClickListener(v -> {
            if (aiChatBinding.getRoot().getVisibility() == View.VISIBLE) {
                closeAiChat();
            } else {
                openAiChat();
            }
        });
        aiChatBinding.btnCloseAiChat.setOnClickListener(v -> closeAiChat());
        aiChatBinding.btnSendAi.setOnClickListener(v -> sendAiMessage());

        binding.cardFloatingToolbar.setOnClickListener(v -> {});

        binding.btnTranslate.setOnClickListener(v -> {
            Intent intent = new Intent(this, AiDictionaryActivity.class);
            intent.putExtra("selected_text", selectedText);
            startActivity(intent);
        });

        binding.btnAiChat.setOnClickListener(v -> {
            Intent intent = new Intent(this, AiChatActivity.class);
            intent.putExtra("selected_text", selectedText);
            startActivity(intent);
        });

        binding.btnBookmark.setOnClickListener(v -> toggleBookmarkAt(currentChapterIndex, currentParagraphIndex, ""));

        binding.btnPrevPage.setOnClickListener(v -> changeChapter(-1));
        binding.btnNextPage.setOnClickListener(v -> changeChapter(1));
    }

    private void showMoreOptionsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, getString(
                styleConfig.paginatedMode ? R.string.reader_menu_scroll_mode : R.string.reader_menu_paginated_mode));
        menu.getMenu().add(0, 2, 1, R.string.reader_menu_tts_settings);
        menu.getMenu().add(0, 3, 2, R.string.reader_menu_toc_annotations);
        menu.getMenu().add(0, 4, 3, R.string.reader_menu_search);
        menu.getMenu().add(0, 5, 4, R.string.reader_menu_reading_settings);
        menu.getMenu().add(0, 6, 5, R.string.reader_overlay_desc);
        menu.getMenu().add(0, 7, 6, R.string.reader_menu_dictionary);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                applyReadingMode(!styleConfig.paginatedMode, true);
                return true;
            } else if (id == 2) {
                openTtsSettingsBottomSheet();
                return true;
            } else if (id == 3) {
                openTocAndAnnotationsSheet();
                return true;
            } else if (id == 4) {
                openBookSearchSheet();
                return true;
            } else if (id == 5) {
                openReaderSettingsSheet(ReaderSettingsBottomSheet.TAB_READING);
                return true;
            } else if (id == 6) {
                toggleOverlayTranslation();
                return true;
            } else if (id == 7) {
                startActivity(new Intent(ReaderActivity.this, AiDictionaryActivity.class));
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void updateProgressFromRecyclerView() {
        int totalParas = getCurrentChapterParagraphCount();
        int firstVisible = linearLayoutManager.findFirstVisibleItemPosition();
        if (firstVisible == RecyclerView.NO_POSITION) return;

        currentParagraphIndex = Math.max(0, Math.min(firstVisible, totalParas - 1));
        if (isOverlayEnabled && isOverlayTranslating && overlayTranslator != null) {
            overlayTranslator.updateAnchor(currentParagraphIndex);
        }
        int chapterPercent = totalParas > 1
                ? Math.round(((float) currentParagraphIndex / (totalParas - 1)) * 100f)
                : 0;

        binding.seekBarProgress.setMax(100);
        binding.seekBarProgress.setProgress(chapterPercent);
        updateProgressText(currentParagraphIndex, totalParas);
        updateBookmarkTopIcon();
        saveProgressThrottled(currentParagraphIndex, 0);
    }

    private void saveProgressThrottled(int paraIdx, int sentIdx) {
        if (!hasReachedMinReadingThreshold()) return;
        long now = System.currentTimeMillis();
        if (now - lastProgressSaveMs < 1500L) return;
        lastProgressSaveMs = now;
        saveProgressNow(currentChapterIndex, paraIdx, sentIdx);
    }

    private void saveProgressNow(int chapIdx, int paraIdx, int sentIdx) {
        if (currentBookId == -1 || viewModel == null) return;
        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        float spd = svc != null ? svc.getCurrentSpeed() : TtsEngineHelper.getSavedSpeed(this);
        float ptc = svc != null ? svc.getCurrentPitch() : TtsEngineHelper.getSavedPitch(this);
        viewModel.saveProgress(currentBookId, chapIdx, paraIdx, sentIdx, spd, ptc);
    }

    private void hideHeaderAndFooter() {
        if (!isHeaderFooterVisible) return;
        isHeaderFooterVisible = false;

        binding.topBar.animate().cancel();
        binding.topBar.animate()
                .translationY(-binding.topBar.getHeight() - 20)
                .alpha(0f)
                .setDuration(200)
                .withEndAction(() -> {
                    if (!isHeaderFooterVisible) {
                        binding.topBar.setVisibility(View.GONE);
                    }
                })
                .start();

        binding.bottomBar.animate().cancel();
        binding.bottomBar.animate()
                .translationY(binding.bottomBar.getHeight() + 20)
                .alpha(0f)
                .setDuration(200)
                .withEndAction(() -> {
                    if (!isHeaderFooterVisible) {
                        binding.bottomBar.setVisibility(View.GONE);
                        updatePageInfoBarVisibility();
                    }
                })
                .start();

        binding.cardFloatingToolbar.setVisibility(View.GONE);
        closeAiChat();
        applyWindowBehavior();
    }

    private void openAiChat() {
        showHeaderAndFooter();
        binding.cardFloatingToolbar.setVisibility(View.GONE);
        if (isAutoScrollPanelVisible) {
            stopAutoScroll(true);
        }
        binding.recyclerViewParagraphs.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        binding.viewPagerPages.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        aiChatBinding.getRoot().setVisibility(View.VISIBLE);
        if (!aiSummaryRequested && aiChatBinding.llAiMessages.getChildCount() == 0) {
            aiSummaryRequested = true;
            requestAiSummary();
        }
        aiChatBinding.edtAiMessage.post(() -> {
            if (aiChatBinding.getRoot().getVisibility() == View.VISIBLE) {
                aiChatBinding.edtAiMessage.requestFocus();
            }
        });
    }

    private void closeAiChat() {
        aiChatBinding.getRoot().setVisibility(View.GONE);
        binding.recyclerViewParagraphs.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        binding.viewPagerPages.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (getCurrentFocus() == aiChatBinding.edtAiMessage) {
            aiChatBinding.edtAiMessage.clearFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(aiChatBinding.edtAiMessage.getWindowToken(), 0);
            }
        }
    }

    private void showHeaderAndFooter() {
        if (isHeaderFooterVisible) return;
        isHeaderFooterVisible = true;
        updatePageInfoBarVisibility();

        binding.topBar.animate().cancel();
        binding.topBar.setVisibility(View.VISIBLE);
        binding.topBar.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200)
                .start();

        binding.bottomBar.animate().cancel();
        binding.bottomBar.setVisibility(View.VISIBLE);
        binding.bottomBar.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200)
                .withEndAction(() -> {
                    if (isHeaderFooterVisible) {
                        updateBottomStackInset();
                    }
                })
                .start();

        applyWindowBehavior();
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
        bottomSheet.setBookId(currentBookId);
        if (ttsService != null) {
            bottomSheet.setTts(ttsService.getTtsInstance());
            bottomSheet.setCurrentSpeed(ttsService.getCurrentSpeed());
            bottomSheet.setCurrentPitch(ttsService.getCurrentPitch());
        } else {
            bottomSheet.setCurrentSpeed(TtsEngineHelper.getSavedSpeed(this));
            bottomSheet.setCurrentPitch(TtsEngineHelper.getSavedPitch(this));
        }
        bottomSheet.setListener(this);
        bottomSheet.show(getSupportFragmentManager(), "TtsSettings");
    }

    @Override
    public void onSpeedChanged(float speed) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) ttsService.setSpeed(speed);
        updateTtsMiniBar();
    }

    @Override
    public void onPitchChanged(float pitch) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) ttsService.setPitch(pitch);
    }

    @Override
    public void onVoiceChanged(Voice voice) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) ttsService.setVoice(voice);
    }

    @Override
    public void onEngineChanged(String enginePackage) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) ttsService.setEngine(enginePackage);
        Toast.makeText(this, getString(R.string.reader_tts_engine_switched, enginePackage), Toast.LENGTH_SHORT).show();
    }

    private void changeChapter(int direction) {
        changeChapter(direction, false);
    }

    private void changeChapter(int direction, boolean openAtEnd) {
        if (binding != null && binding.layoutReaderState.getVisibility() == View.VISIBLE) {
            return;
        }
        int contentSize = (currentBookContent != null && currentBookContent.getChapters() != null)
                ? currentBookContent.getChapters().size() : 0;
        int total = contentSize > 1 ? contentSize : Math.max(totalChapters, contentSize);
        int nextChapter = currentChapterIndex + direction;

        if (nextChapter < 0) {
            Toast.makeText(this, R.string.reader_first_chapter_toast, Toast.LENGTH_SHORT).show();
            return;
        }
        if (total > 0 && nextChapter >= total) {
            Toast.makeText(this, R.string.reader_last_chapter_toast, Toast.LENGTH_SHORT).show();
            return;
        }

        pendingOpenAtChapterEnd = (direction < 0 && openAtEnd);
        currentChapterIndex = nextChapter;
        if (contentSize > 1 && currentChapterIndex < contentSize) {
            displayChapter(currentChapterIndex);
        } else {
            loadChapterContentFromApi(currentBookId, currentChapterIndex + 1);
        }
        if (!pendingOpenAtChapterEnd) {
            saveProgressNow(currentChapterIndex, 0, 0);
        }
    }

    private String getDisplayBookTitle(BookContent content) {
        String t = content != null ? content.getTitle() : null;
        if (com.example.group12.parser.EpubContentParser.isUsableTitle(t)) {
            return t.trim();
        }
        if (com.example.group12.parser.EpubContentParser.isUsableTitle(intentBookTitle)) {
            return intentBookTitle.trim();
        }
        if (intentBookTitle != null && !intentBookTitle.trim().isEmpty()) {
            return intentBookTitle.trim();
        }
        return (t != null && !t.trim().isEmpty()) ? t.trim() : getString(R.string.reader_default_book_title);
    }

    // === AI Chat (CommonMark Markdown Rendering) ===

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

    private String currentChapterTitle() {
        if (currentBookContent == null || currentBookContent.getChapters() == null) return "";
        if (currentChapterIndex < 0 || currentChapterIndex >= currentBookContent.getChapters().size()) return "";
        String t = currentBookContent.getChapters().get(currentChapterIndex).getTitle();
        return t != null ? t : "";
    }

    private void requestAiSummary() {
        String chapter = currentChapterText();
        if (chapter.trim().isEmpty()) {
            addAiMessage(getString(R.string.reader_ai_no_chapter), false);
            return;
        }
        aiLoadingView = addAiMessage(getString(R.string.reader_ai_summarizing), false);
        aiRepository.chat(
                this,
                getDisplayBookTitle(currentBookContent),
                currentChapterTitle(),
                chapter,
                "",
                new TranslatorRepository.Callback() {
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
                }
        );
    }

    private void sendAiMessage() {
        String msg = aiChatBinding.edtAiMessage.getText() != null
                ? aiChatBinding.edtAiMessage.getText().toString().trim() : "";
        if (msg.isEmpty()) return;
        aiChatBinding.edtAiMessage.setText("");
        addAiMessage(msg, false);
        aiLoadingView = addAiMessage(getString(R.string.reader_ai_answering), false);
        scrollAiToBottom();
        String chapter = currentChapterText();
        aiRepository.chat(
                this,
                getDisplayBookTitle(currentBookContent),
                currentChapterTitle(),
                chapter,
                msg,
                new TranslatorRepository.Callback() {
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
                }
        );
    }

    private void removeAiLoading() {
        if (aiLoadingView != null) {
            aiChatBinding.llAiMessages.removeView(aiLoadingView);
            aiLoadingView = null;
        }
    }

    private View addAiMessage(String text, boolean isBot) {
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(this);
        TextView tv = new TextView(this);
        int codeBgColor = (p.primaryTextColor & 0x00FFFFFF) | 0x22000000;
        tv.setText(isBot ? MarkdownRenderer.render(text, p.accentColor, codeBgColor) : text);
        tv.setTextColor(p.primaryTextColor);
        tv.setTextSize(14);
        int padH = dp(12);
        int padV = dp(8);
        tv.setPadding(padH, padV, padH, padV);
        tv.setBackgroundResource(R.drawable.bg_reader_pill);
        tv.setBackgroundTintList(ColorStateList.valueOf(
                isBot ? p.chipUnselectedBgColor : p.chipSelectedBgColor));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        tv.setLayoutParams(lp);
        aiChatBinding.llAiMessages.addView(tv);
        return tv;
    }

    private void scrollAiToBottom() {
        aiChatBinding.scrollAiChat.post(() -> aiChatBinding.scrollAiChat.fullScroll(View.FOCUS_DOWN));
    }

    // === Theo doi thoi gian doc ===

    private void initReadingTimeTracking() {
        readingTimeHandler = new Handler(Looper.getMainLooper());
        readingTimeRunnable = new Runnable() {
            @Override
            public void run() {
                if (isReadingActive && currentBookId != -1) {
                    long now = System.currentTimeMillis();
                    long elapsed = Math.max(0L, now - chapterStartTime);
                    accumulatedReadingTime += elapsed;
                    totalVisitReadingMs += elapsed;
                    chapterStartTime = now;
                    saveAccumulatedReadingTimeIfEligible();
                    readingTimeHandler.postDelayed(this, READING_TICK_INTERVAL_MS);
                }
            }
        };
    }

    private boolean hasReachedMinReadingThreshold() {
        if (hasSavedSessionInVisit || totalVisitReadingMs >= MIN_READING_SESSION_MS) {
            return true;
        }
        if (isReadingActive && chapterStartTime > 0L) {
            long liveElapsed = Math.max(0L, System.currentTimeMillis() - chapterStartTime);
            return (totalVisitReadingMs + liveElapsed) >= MIN_READING_SESSION_MS;
        }
        return false;
    }

    private void pauseReadingTimeTracking() {
        boolean wasActive = isReadingActive;
        isReadingActive = false;
        if (readingTimeHandler != null && readingTimeRunnable != null) {
            readingTimeHandler.removeCallbacks(readingTimeRunnable);
        }
        if (wasActive && currentBookId != -1 && chapterStartTime > 0L) {
            long now = System.currentTimeMillis();
            long elapsed = Math.max(0L, now - chapterStartTime);
            accumulatedReadingTime += elapsed;
            totalVisitReadingMs += elapsed;
            chapterStartTime = now;
            saveAccumulatedReadingTimeIfEligible();
        }
    }

    private void resumeReadingTimeTracking() {
        if (currentBookId != -1 && !isReadingActive && readingTimeHandler != null && readingTimeRunnable != null) {
            isReadingActive = true;
            chapterStartTime = System.currentTimeMillis();
            readingTimeHandler.removeCallbacks(readingTimeRunnable);
            readingTimeHandler.postDelayed(readingTimeRunnable, READING_TICK_INTERVAL_MS);
        }
    }

    private void saveAccumulatedReadingTimeIfEligible() {
        if (currentBookId == -1 || accumulatedReadingTime <= 0L) {
            return;
        }
        if (accumulatedReadingTime >= MIN_READING_SESSION_MS || hasSavedSessionInVisit) {
            bookRepository.saveReadingSession(currentBookId, 0, 0, accumulatedReadingTime);
            hasSavedSessionInVisit = true;
            accumulatedReadingTime = 0L;
            chapterStartTime = System.currentTimeMillis();
        }
    }

    @Override
    protected void onDestroy() {
        stopAutoScroll(false);
        clockHandler.removeCallbacks(clockTickRunnable);
        if (overlayTranslator != null) {
            overlayTranslator.shutdown();
        }
        try {
            pauseReadingTimeTracking();
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        handleReaderBoundarySwipe(ev);
        return super.dispatchTouchEvent(ev);
    }

    private void handleReaderBoundarySwipe(MotionEvent ev) {
        if (binding == null || styleConfig == null || currentBookContent == null) return;
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            swipeTrackingActive = false;
            if (ev.getPointerCount() != 1
                    || binding.layoutReaderState.getVisibility() == View.VISIBLE
                    || binding.cardFloatingToolbar.getVisibility() == View.VISIBLE
                    || aiChatBinding.getRoot().getVisibility() == View.VISIBLE) {
                return;
            }
            View contentView = styleConfig.paginatedMode ? binding.viewPagerPages : binding.recyclerViewParagraphs;
            if (!isPointInsideView(ev.getRawX(), ev.getRawY(), contentView)) {
                return;
            }
            if ((binding.topBar.getVisibility() == View.VISIBLE && isPointInsideView(ev.getRawX(), ev.getRawY(), binding.topBar))
                    || (binding.bottomBar.getVisibility() == View.VISIBLE && isPointInsideView(ev.getRawX(), ev.getRawY(), binding.bottomBar))
                    || (binding.cardAutoScroll.getVisibility() == View.VISIBLE && isPointInsideView(ev.getRawX(), ev.getRawY(), binding.cardAutoScroll))
                    || (binding.cardTtsMiniBar.getVisibility() == View.VISIBLE && isPointInsideView(ev.getRawX(), ev.getRawY(), binding.cardTtsMiniBar))) {
                return;
            }
            swipeTrackingActive = true;
            swipeStartX = ev.getRawX();
            swipeStartY = ev.getRawY();
            swipeStartTimeMs = System.currentTimeMillis();
            if (styleConfig.paginatedMode) {
                swipeStartPage = binding.viewPagerPages.getCurrentItem();
            } else {
                swipeWasAtTopOnDown = !binding.recyclerViewParagraphs.canScrollVertically(-1);
                swipeWasAtBottomOnDown = !binding.recyclerViewParagraphs.canScrollVertically(1);
            }
        } else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
            swipeTrackingActive = false;
        } else if (action == MotionEvent.ACTION_UP && swipeTrackingActive) {
            swipeTrackingActive = false;
            long now = System.currentTimeMillis();
            if (now - lastSwipeChapterSwitchAtMs < 350L) return;

            float dx = ev.getRawX() - swipeStartX;
            float dy = ev.getRawY() - swipeStartY;
            long dt = now - swipeStartTimeMs;

            if (styleConfig.paginatedMode) {
                int count = pageAdapter.getItemCount();
                int cur = binding.viewPagerPages.getCurrentItem();
                if (dt < 800L && Math.abs(dx) > dp(48) && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                    if (dx < 0 && count > 0 && swipeStartPage == count - 1 && cur == count - 1) {
                        lastSwipeChapterSwitchAtMs = now;
                        changeChapter(1, false);
                    } else if (dx > 0 && swipeStartPage == 0 && cur == 0) {
                        lastSwipeChapterSwitchAtMs = now;
                        changeChapter(-1, true);
                    }
                }
            } else {
                if (dt < 800L && Math.abs(dx) > dp(60) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                    lastSwipeChapterSwitchAtMs = now;
                    changeChapter(dx < 0 ? 1 : -1, false);
                } else if (dt < 900L && Math.abs(dy) > dp(72) && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                    if (dy < 0 && swipeWasAtBottomOnDown && !binding.recyclerViewParagraphs.canScrollVertically(1)) {
                        lastSwipeChapterSwitchAtMs = now;
                        changeChapter(1, false);
                    } else if (dy > 0 && swipeWasAtTopOnDown && !binding.recyclerViewParagraphs.canScrollVertically(-1)) {
                        lastSwipeChapterSwitchAtMs = now;
                        changeChapter(-1, true);
                    }
                }
            }
        }
    }

    private boolean isPointInsideView(float rawX, float rawY, View view) {
        if (view == null || view.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + view.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + view.getHeight();
    }

    @Override
    protected void onPause() {
        super.onPause();
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (isTtsForCurrentBook(ttsService)) {
            ttsService.setExternalSessionTracking(false);
        }
        pauseAutoScroll();
        clockHandler.removeCallbacks(clockTickRunnable);
        pauseReadingTimeTracking();
        if (hasReachedMinReadingThreshold()) {
            saveProgressNow(currentChapterIndex, currentParagraphIndex, currentSentenceIndex);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (isTtsForCurrentBook(ttsService)) {
            ttsService.setExternalSessionTracking(true);
            ttsCurrentlyPlaying = ttsService.isCurrentlyPlaying();
        } else {
            ttsCurrentlyPlaying = false;
            ttsMiniBarActive = false;
        }
        updateTtsMiniBar();
        resumeReadingTimeTracking();
        clockHandler.removeCallbacks(clockTickRunnable);
        clockHandler.post(clockTickRunnable);
        applyWindowBehavior();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void applyFont(String fontKey) {
        if (binding == null) return;
        styleConfig.fontKey = fontKey != null ? fontKey : "serif";
        styleConfig.save(this);

        if (paragraphAdapter != null) {
            paragraphAdapter.applyStyleConfig(styleConfig);
        }
        if (styleConfig.paginatedMode) {
            rebuildPagesForCurrentChapter(currentParagraphIndex);
        }
        Fragment f = getSupportFragmentManager().findFragmentByTag("ReaderSettings");
        if (f instanceof ReaderSettingsBottomSheet) {
            ((ReaderSettingsBottomSheet) f).refreshCustomFonts(customFonts, styleConfig.fontKey);
        }
    }

    private void applyTheme(String themeKey) {
        if (binding == null) return;
        styleConfig.themeKey = themeKey != null ? themeKey : "sepia";
        styleConfig.save(this);
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(this);

        binding.readerRootContainer.setBackgroundColor(p.bgColor);
        binding.topBar.setBackgroundColor(p.chromeBgColor);
        binding.topBarDivider.setBackgroundColor(p.chromeDividerColor);
        binding.bottomBar.setBackgroundColor(p.chromeBgColor);
        binding.bottomBarDivider.setBackgroundColor(p.chromeDividerColor);
        binding.layoutPageInfoBar.setBackgroundColor(p.bgColor);

        ColorStateList primaryIconTint = ColorStateList.valueOf(p.primaryTextColor);
        ColorStateList secondaryIconTint = ColorStateList.valueOf(p.secondaryTextColor);
        ColorStateList accentTint = ColorStateList.valueOf(p.accentColor);

        binding.btnBack.setImageTintList(primaryIconTint);
        binding.btnTranslateOverlay.setImageTintList(isOverlayEnabled ? accentTint : primaryIconTint);
        binding.btnSearchInBook.setImageTintList(primaryIconTint);
        binding.btnDownloadBook.setImageTintList(accentTint);
        binding.btnMoreOptions.setImageTintList(primaryIconTint);
        updateBookmarkTopIcon();

        binding.txtChapterNumber.setTextColor(p.primaryTextColor);
        binding.txtBookTitle.setTextColor(p.secondaryTextColor);

        binding.txtPageProgress.setTextColor(p.primaryTextColor);
        binding.btnPrevPage.setImageTintList(accentTint);
        binding.btnNextPage.setImageTintList(accentTint);
        binding.seekBarProgress.setProgressTintList(accentTint);
        binding.seekBarProgress.setThumbTintList(accentTint);

        binding.txtPageInfoChapter.setTextColor(p.secondaryTextColor);
        binding.txtPageInfoMetrics.setTextColor(p.secondaryTextColor);
        binding.txtPageInfoClock.setTextColor(p.secondaryTextColor);

        // Theme cac the noi (AutoScroll, TTS Mini Bar, AI Chat, Floating Toolbar)
        binding.cardAutoScroll.setCardBackgroundColor(p.cardBgColor);
        binding.cardAutoScroll.setStrokeColor(p.cardStrokeColor);
        binding.btnAutoScrollPlayPause.setImageTintList(accentTint);
        binding.btnAutoScrollSlower.setImageTintList(primaryIconTint);
        binding.btnAutoScrollFaster.setImageTintList(primaryIconTint);
        binding.txtAutoScrollSpeed.setTextColor(p.primaryTextColor);
        binding.seekAutoScrollSpeed.setProgressTintList(accentTint);
        binding.seekAutoScrollSpeed.setThumbTintList(accentTint);
        binding.btnAutoScrollClose.setImageTintList(secondaryIconTint);

        binding.cardTtsMiniBar.setCardBackgroundColor(p.cardBgColor);
        binding.cardTtsMiniBar.setStrokeColor(p.cardStrokeColor);
        binding.txtTtsMiniStatus.setTextColor(p.primaryTextColor);
        binding.btnTtsPrev.setImageTintList(primaryIconTint);
        binding.btnTtsPlayPause.setImageTintList(accentTint);
        binding.btnTtsNext.setImageTintList(primaryIconTint);
        binding.btnTtsSpeed.setBackgroundTintList(ColorStateList.valueOf(p.chipUnselectedBgColor));
        binding.btnTtsSpeed.setTextColor(p.primaryTextColor);
        binding.btnTtsExpand.setImageTintList(accentTint);
        binding.btnTtsStop.setImageTintList(secondaryIconTint);

        binding.cardTranslateOverlayBar.setCardBackgroundColor(p.cardBgColor);
        binding.cardTranslateOverlayBar.setStrokeColor(p.cardStrokeColor);
        binding.progressOverlayTranslate.setIndeterminateTintList(accentTint);
        binding.txtOverlayStatus.setTextColor(p.primaryTextColor);
        binding.btnOverlayTargetLang.setBackgroundTintList(ColorStateList.valueOf(p.chipUnselectedBgColor));
        binding.btnOverlayTargetLang.setTextColor(p.primaryTextColor);
        binding.btnOverlayToggleMode.setBackgroundTintList(ColorStateList.valueOf(p.chipSelectedBgColor));
        binding.btnOverlayToggleMode.setTextColor(p.accentColor);
        binding.btnOverlayClose.setImageTintList(secondaryIconTint);

        binding.cardFloatingToolbar.setCardBackgroundColor(p.cardBgColor);
        binding.cardFloatingToolbar.setStrokeColor(p.cardStrokeColor);

        aiChatBinding.getRoot().setCardBackgroundColor(p.cardBgColor);
        aiChatBinding.getRoot().setStrokeColor(p.cardStrokeColor);
        aiChatBinding.txtAiChatTitle.setTextColor(p.primaryTextColor);
        aiChatBinding.btnCloseAiChat.setImageTintList(secondaryIconTint);
        aiChatBinding.edtAiMessage.setBackgroundTintList(ColorStateList.valueOf(p.chipUnselectedBgColor));
        aiChatBinding.edtAiMessage.setTextColor(p.primaryTextColor);
        aiChatBinding.edtAiMessage.setHintTextColor(p.secondaryTextColor);
        aiChatBinding.btnSendAi.setBackgroundTintList(accentTint);

        binding.layoutReaderState.setBackgroundColor(p.bgColor);
        binding.progressReaderLoading.setIndeterminateTintList(accentTint);
        binding.txtReaderStateTitle.setTextColor(p.primaryTextColor);
        binding.txtReaderStateMessage.setTextColor(p.secondaryTextColor);
        binding.btnRetryLoad.setBackgroundTintList(accentTint);
        double accentLum = androidx.core.graphics.ColorUtils.calculateLuminance(p.accentColor);
        binding.btnRetryLoad.setTextColor(accentLum > 0.45 ? android.graphics.Color.parseColor("#111827") : android.graphics.Color.WHITE);
        binding.btnErrorBack.setTextColor(p.primaryTextColor);
        binding.btnErrorBack.setStrokeColor(ColorStateList.valueOf(p.cardStrokeColor));

        refreshQuickActionsTint();
        applyWindowBehavior();

        if (paragraphAdapter != null) {
            paragraphAdapter.applyStyleConfig(styleConfig);
        }
        if (styleConfig.paginatedMode) {
            rebuildPagesForCurrentChapter(currentParagraphIndex);
        }
    }

    private void refreshQuickActionsTint() {
        if (binding == null || styleConfig == null) return;
        ReaderStyleConfig.ThemePalette p = styleConfig.resolveThemePalette(this);
        ColorStateList primaryTint = ColorStateList.valueOf(p.primaryTextColor);
        ColorStateList accentTint = ColorStateList.valueOf(p.accentColor);

        binding.iconToc.setImageTintList(primaryTint);
        binding.txtTocLabel.setTextColor(p.secondaryTextColor);

        binding.iconQuickTheme.setImageTintList(primaryTint);
        binding.txtQuickThemeLabel.setTextColor(p.secondaryTextColor);

        binding.txtAaGlyph.setTextColor(p.primaryTextColor);
        binding.txtAaLabel.setTextColor(p.secondaryTextColor);

        binding.iconAutoScroll.setImageTintList(isAutoScrolling ? accentTint : primaryTint);
        binding.txtAutoScrollLabel.setTextColor(isAutoScrolling ? p.accentColor : p.secondaryTextColor);

        binding.btnAudioIcon.setImageTintList(ttsCurrentlyPlaying ? accentTint : primaryTint);
        binding.btnAudioLabel.setTextColor(ttsCurrentlyPlaying ? p.accentColor : p.secondaryTextColor);

        binding.iconAi.setImageTintList(accentTint);
        binding.txtAiLabel.setTextColor(p.accentColor);
    }

    // === Loading / Error State Helpers ===

    private void showLoadingState(String message) {
        if (binding == null) return;
        binding.layoutReaderState.setVisibility(View.VISIBLE);
        binding.progressReaderLoading.setVisibility(View.VISIBLE);
        binding.txtReaderStateTitle.setText(message != null ? message : getString(R.string.reader_loading_book));
        binding.txtReaderStateMessage.setText(intentBookTitle != null && !intentBookTitle.isEmpty() ? intentBookTitle : "");
        binding.layoutReaderErrorActions.setVisibility(View.GONE);
    }

    private void showErrorState(String title, String detail) {
        if (binding == null) return;
        binding.layoutReaderState.setVisibility(View.VISIBLE);
        binding.progressReaderLoading.setVisibility(View.GONE);
        binding.txtReaderStateTitle.setText(title != null ? title : getString(R.string.reader_open_error));
        binding.txtReaderStateMessage.setText(detail != null ? detail : "");
        binding.layoutReaderErrorActions.setVisibility(View.VISIBLE);
        showHeaderAndFooter();
    }

    private void hideReaderState() {
        if (binding == null) return;
        binding.layoutReaderState.setVisibility(View.GONE);
    }

    private static String extractHttpError(Context ctx, Response<?> response) {
        if (response == null) return ctx.getString(R.string.unknown_error);
        String body = "";
        try {
            if (response.errorBody() != null) {
                body = response.errorBody().string();
            }
        } catch (Exception ignored) {
        }
        return BookRepository.extractServerErrorMessage(response.code(), body);
    }

    private static String buildServerReadErrorMessage(Context ctx, String chaptersApiError, String downloadError) {
        StringBuilder sb = new StringBuilder();
        if (chaptersApiError != null && chaptersApiError.contains("Khong the tai file EPUB tu Supabase")) {
            sb.append(ctx.getString(R.string.reader_err_supabase_msg, chaptersApiError));
        } else {
            sb.append(ctx.getString(R.string.book_loading_server_error_prefix));
            if (chaptersApiError != null && !chaptersApiError.isEmpty()) {
                sb.append(ctx.getString(R.string.book_loading_api_chapter_label)).append(chaptersApiError).append("\n");
            }
            if (downloadError != null && !downloadError.isEmpty()) {
                sb.append(ctx.getString(R.string.book_loading_download_epub_label)).append(downloadError);
            }
        }
        return sb.toString().trim();
    }

    // === Fallback REST API Chapter Loader ===

    private void refreshTotalChapters(int bookId) {
        if (bookId <= 0) return;
        ApiClient.getApiService().getBookChapters(bookId).enqueue(new Callback<BookChaptersResponse>() {
            @Override
            public void onResponse(@NonNull Call<BookChaptersResponse> call, @NonNull Response<BookChaptersResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getTotalChapters() > 0) {
                        totalChapters = data.getTotalChapters();
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<BookChaptersResponse> call, @NonNull Throwable t) {
            }
        });
    }

    private void loadBookChaptersFromApi(int bookId) {
        if (bookId <= 0) {
            showErrorState(
                    getString(R.string.book_loading_error_title),
                    lastDownloadError != null ? lastDownloadError : getString(R.string.reader_err_invalid_book_id)
            );
            return;
        }
        showLoadingState(getString(R.string.reader_err_loading_toc));
        ApiClient.getApiService().getBookChapters(bookId).enqueue(new Callback<BookChaptersResponse>() {
            @Override
            public void onResponse(@NonNull Call<BookChaptersResponse> call, @NonNull Response<BookChaptersResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getChapters() != null && !data.getChapters().isEmpty()) {
                        String apiTitle = (data.getBook() != null) ? data.getBook().getTitle() : null;
                        String bookTitle = com.example.group12.parser.EpubContentParser.isUsableTitle(apiTitle)
                                ? apiTitle.trim()
                                : intentBookTitle;
                        if (bookTitle != null && !bookTitle.trim().isEmpty()) {
                            binding.txtBookTitle.setText(bookTitle.trim());
                            intentBookTitle = bookTitle.trim();
                        }

                        // Khoi tao BookContent day du tat ca chuong de Muc luc & Chuyen chuong hoat dong
                        BookContent apiContent = new BookContent();
                        apiContent.setBookId(bookId);
                        apiContent.setTitle(bookTitle != null ? bookTitle : "");
                        List<Chapter> chapterStubs = new ArrayList<>();
                        List<Chapter> serverChapters = data.getChapters();
                        for (int i = 0; i < serverChapters.size(); i++) {
                            Chapter sc = serverChapters.get(i);
                            Chapter stub = new Chapter();
                            stub.setChapterIndex(i);
                            String chTitle = (sc != null && sc.getTitle() != null && !sc.getTitle().trim().isEmpty())
                                    ? sc.getTitle().trim()
                                    : getString(R.string.mini_bar_chapter_format, i + 1);
                            stub.setTitle(chTitle);
                            stub.setParagraphs(new ArrayList<>());
                            chapterStubs.add(stub);
                        }
                        apiContent.setChapters(chapterStubs);
                        currentBookContent = apiContent;
                        totalChapters = Math.max(data.getTotalChapters(), chapterStubs.size());

                        currentChapterIndex = Math.max(0, Math.min(currentChapterIndex, chapterStubs.size() - 1));
                        loadChapterContentFromApi(bookId, currentChapterIndex + 1);
                        return;
                    }
                    showErrorState(
                            getString(R.string.book_loading_empty_title),
                            getString(R.string.book_loading_empty_msg)
                    );
                    return;
                }

                String apiErr = extractHttpError(ReaderActivity.this, response);
                showErrorState(
                        getString(R.string.book_loading_server_read_failed),
                        buildServerReadErrorMessage(ReaderActivity.this, apiErr, lastDownloadError)
                );
            }

            @Override
            public void onFailure(@NonNull Call<BookChaptersResponse> call, @NonNull Throwable t) {
                String netErr = t.getMessage() != null ? t.getMessage() : getString(R.string.network_error);
                showErrorState(
                        getString(R.string.server_connection_error),
                        buildServerReadErrorMessage(ReaderActivity.this, netErr, lastDownloadError)
                );
            }
        });
    }

    private void loadChapterContentFromApi(int bookId, int chapterNumber) {
        if (currentBookContent == null) {
            showLoadingState(getString(R.string.reader_err_loading_chapter, chapterNumber));
        } else {
            int idx = chapterNumber - 1;
            List<Chapter> chaps = currentBookContent.getChapters();
            if (chaps == null || idx < 0 || idx >= chaps.size()
                    || chaps.get(idx).getParagraphs() == null
                    || chaps.get(idx).getParagraphs().isEmpty()) {
                showLoadingState(getString(R.string.reader_err_loading_chapter, chapterNumber));
            }
        }

        ApiClient.getApiService().getChapterContent(bookId, chapterNumber).enqueue(new Callback<ChapterContentResponse>() {
            @Override
            public void onResponse(@NonNull Call<ChapterContentResponse> call, @NonNull Response<ChapterContentResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    ChapterContentResponse.Data data = response.body().getData();
                    if (data != null) {
                        AppExecutors.getInstance().cpu().execute(() -> {
                            final int targetIdx = Math.max(0, chapterNumber - 1);
                            String title = binding.txtBookTitle.getText() != null
                                    ? binding.txtBookTitle.getText().toString() : intentBookTitle;
                            BookContent parsedSingle = ApiChapterParser.parseChapter(
                                    ReaderActivity.this, currentBookId, title, targetIdx, data);
                            Chapter parsedChapter = (parsedSingle.getChapters() != null && !parsedSingle.getChapters().isEmpty())
                                    ? parsedSingle.getChapters().get(0) : null;

                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                if (parsedChapter == null) {
                                    showErrorState(
                                            getString(R.string.book_loading_no_content_title),
                                            getString(R.string.book_loading_chapter_parse_failed, chapterNumber)
                                    );
                                    return;
                                }

                                final int resolvedIdx;
                                if (currentBookContent == null || currentBookContent.getChapters() == null) {
                                    currentBookContent = parsedSingle;
                                    resolvedIdx = 0;
                                } else {
                                    List<Chapter> list = currentBookContent.getChapters();
                                    while (list.size() <= targetIdx) {
                                        Chapter empty = new Chapter();
                                        empty.setChapterIndex(list.size());
                                        empty.setTitle(getString(R.string.mini_bar_chapter_format, list.size() + 1));
                                        list.add(empty);
                                    }
                                    parsedChapter.setChapterIndex(targetIdx);
                                    list.set(targetIdx, parsedChapter);
                                    resolvedIdx = targetIdx;
                                }

                                currentChapterIndex = resolvedIdx;
                                hideReaderState();
                                TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
                                if (isTtsForCurrentBook(ttsService) && ttsService.isCurrentlyPlaying()
                                        && ttsService.getCurrentChapterIdx() == resolvedIdx) {
                                    displayChapterAt(resolvedIdx, ttsService.getCurrentParaIdx(), ttsService.getCurrentSentIdx());
                                } else {
                                    displayChapter(resolvedIdx);
                                }
                                applyIntentOrPendingProgressIfReady();

                                if (ttsService != null && (!ttsService.hasActiveSession() || isTtsForCurrentBook(ttsService))) {
                                    ttsService.setBookContent(currentBookContent);
                                }
                            });
                        });
                        return;
                    }
                }

                String apiErr = extractHttpError(ReaderActivity.this, response);
                if (currentBookContent == null || currentBookContent.getChapters() == null
                        || currentChapterIndex >= currentBookContent.getChapters().size()
                        || currentBookContent.getChapters().get(currentChapterIndex).getParagraphs() == null
                        || currentBookContent.getChapters().get(currentChapterIndex).getParagraphs().isEmpty()) {
                    showErrorState(
                            getString(R.string.book_loading_chapter_load_failed, chapterNumber),
                            buildServerReadErrorMessage(ReaderActivity.this, apiErr, lastDownloadError)
                    );
                } else {
                    hideReaderState();
                    Toast.makeText(
                            ReaderActivity.this,
                            getString(R.string.reader_err_load_chapter_detail, chapterNumber, apiErr),
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ChapterContentResponse> call, @NonNull Throwable t) {
                String netErr = t.getMessage() != null ? t.getMessage() : getString(R.string.network_error);
                if (currentBookContent == null || currentBookContent.getChapters() == null
                        || currentChapterIndex >= currentBookContent.getChapters().size()
                        || currentBookContent.getChapters().get(currentChapterIndex).getParagraphs() == null
                        || currentBookContent.getChapters().get(currentChapterIndex).getParagraphs().isEmpty()) {
                    showErrorState(getString(R.string.book_loading_chapter_load_failed, chapterNumber), netErr);
                } else {
                    hideReaderState();
                    Toast.makeText(
                            ReaderActivity.this,
                            getString(R.string.reader_err_load_chapter_short, netErr),
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("saved_book_id", currentBookId);
        outState.putInt("saved_chapter_idx", currentChapterIndex);
        outState.putInt("saved_para_idx", currentParagraphIndex);
        outState.putInt("saved_sent_idx", currentSentenceIndex);
        outState.putInt("saved_total_chapters", totalChapters);
        outState.putString("saved_theme_key", styleConfig != null ? styleConfig.themeKey : "sepia");
        outState.putBoolean("saved_overlay_enabled", isOverlayEnabled);
        outState.putBoolean("saved_overlay_showing_original", isOverlayShowingOriginal);
    }

    private abstract static class SimpleSeekBarListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }
}
