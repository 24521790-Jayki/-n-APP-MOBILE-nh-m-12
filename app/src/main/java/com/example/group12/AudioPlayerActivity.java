package com.example.group12;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.group12.adapter.AudioChapterAdapter;
import com.example.group12.adapter.AudioTranscriptAdapter;
import com.example.group12.api.ApiClient;
import com.example.group12.databinding.ActivityAudioPlayerBinding;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.BookEntity;
import com.example.group12.db.entity.LocalAudiobookEntity;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.model.BookChaptersResponse;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.parser.ApiChapterParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.service.AudiobookPlaybackService;
import com.example.group12.service.TtsMediaSessionService;
import com.example.group12.ui.tts.TtsSettingsBottomSheet;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.example.group12.util.TtsEngineHelper;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AudioPlayerActivity extends BaseActivity
        implements TtsSettingsBottomSheet.TtsSettingsListener {

    public static final String EXTRA_AUDIOBOOK_ID = "audiobook_id";
    public static final String EXTRA_BOOK_ID = "bookId";
    public static final String EXTRA_BOOK_TITLE = "book_title";
    public static final String EXTRA_BOOK_AUTHOR = "book_author";
    public static final String EXTRA_CHAPTER_NUMBER = "chapter_number";
    public static final String EXTRA_PARAGRAPH_INDEX = "paragraph_index";
    public static final String EXTRA_SENTENCE_INDEX = "sentence_index";

    private static final String TAG = "AudioPlayerActivity";
    private static final int TAB_COVER = 0;
    private static final int TAB_CHAPTERS = 1;
    private static final int TAB_TRANSCRIPT = 2;

    private ActivityAudioPlayerBinding binding;
    private BookRepository repository;
    private SharedPreferences favPrefs;

    // Che do phat: false = TTS sach chu, true = File Audio that (ExoPlayer)
    private boolean isAudioFileMode = false;
    private long audiobookId = -1L;
    private LocalAudiobookEntity audiobookEntity;
    private boolean isUserSeekingAudio = false;

    // Trang thai TTS sach
    private int currentBookId = 1;
    private int currentChapterIndex = 0;
    private int currentParaIndex = 0;
    private int currentSentIndex = 0;
    private int totalChapters = 0;
    private boolean hasExplicitTargetPosition = false;
    private boolean autoPlayOnReady = false;
    private BookContent bookContent;
    private boolean isFavorite = false;
    private int currentTab = TAB_COVER;

    private AudioChapterAdapter chapterAdapter;
    private AudioTranscriptAdapter transcriptAdapter;
    private LinearLayoutManager transcriptLayoutManager;

    // Live Sleep timer countdown
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private long latestSleepTimerEndMs = 0L;
    private final Runnable timerCountdownRunnable = new Runnable() {
        @Override
        public void run() {
            updateTimerDockLabel();
            if (latestSleepTimerEndMs > System.currentTimeMillis()) {
                timerHandler.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAudioPlayerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // layout-land: thanh dieu khien nam trong cot phai cua contentPane -> contentPane nhan
        // inset trai/phai/duoi; layout doc: contentPane = null, bottomControlsContainer nhan inset duoi.
        boolean twoPane = binding.contentPane != null;
        applyStandardInsets(
                binding.getRoot(),
                binding.topBar,
                binding.contentPane,
                twoPane ? null : binding.bottomControlsContainer,
                false
        );

        repository = BookRepository.getInstance(this);
        favPrefs = getSharedPreferences("favorite_books_prefs", Context.MODE_PRIVATE);

        resolveIntentAndMode(savedInstanceState);
        setupAdapters();
        setupListeners();

        if (isAudioFileMode) {
            setupAudioFileMode();
        } else {
            setupTtsBookMode();
        }
    }

    private void resolveIntentAndMode(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            isAudioFileMode = savedInstanceState.getBoolean("state_audio_file_mode", false);
            audiobookId = savedInstanceState.getLong("state_audiobook_id", -1L);
            currentBookId = savedInstanceState.getInt("state_book_id", 1);
            currentChapterIndex = savedInstanceState.getInt("state_chapter_index", 0);
            currentParaIndex = savedInstanceState.getInt("state_para_index", 0);
            currentSentIndex = savedInstanceState.getInt("state_sent_index", 0);
            currentTab = savedInstanceState.getInt("state_tab", TAB_COVER);
            isFavorite = savedInstanceState.getBoolean("state_is_favorite", false);
        } else {
            audiobookId = getIntent().getLongExtra(EXTRA_AUDIOBOOK_ID, -1L);
            int intentBookId = getIntent().getIntExtra(EXTRA_BOOK_ID, getIntent().getIntExtra("book_id", -1));
            if (audiobookId > 0) {
                isAudioFileMode = true;
            } else if (intentBookId != -1) {
                isAudioFileMode = false;
                currentBookId = intentBookId;
            } else {
                // Neu mo truc tiep ma khong co extra -> uu tien session dang chay
                AudiobookPlaybackService audioSvc = AudiobookPlaybackService.getInstance();
                TtsMediaSessionService ttsSvc = TtsMediaSessionService.getInstance();
                if (audioSvc != null && audioSvc.hasActiveMedia() && (ttsSvc == null || !ttsSvc.isCurrentlyPlaying())) {
                    isAudioFileMode = true;
                    audiobookId = audioSvc.getCurrentEntity().getId();
                } else if (ttsSvc != null && ttsSvc.hasActiveSession() && ttsSvc.getCurrentBookContent() != null) {
                    isAudioFileMode = false;
                    currentBookId = ttsSvc.getCurrentBookContent().getBookId();
                } else {
                    isAudioFileMode = false;
                    currentBookId = 1;
                }
            }

            if (getIntent().hasExtra(EXTRA_CHAPTER_NUMBER)) {
                int targetChap = getIntent().getIntExtra(EXTRA_CHAPTER_NUMBER, 1);
                currentChapterIndex = Math.max(0, targetChap - 1);
                hasExplicitTargetPosition = true;
            }
            if (getIntent().hasExtra(EXTRA_PARAGRAPH_INDEX)) {
                currentParaIndex = Math.max(0, getIntent().getIntExtra(EXTRA_PARAGRAPH_INDEX, 0));
                currentSentIndex = Math.max(0, getIntent().getIntExtra(EXTRA_SENTENCE_INDEX, 0));
                hasExplicitTargetPosition = true;
            }
            autoPlayOnReady = getIntent().getBooleanExtra("auto_play", false);
        }

        String incomingTitle = getIntent().getStringExtra(EXTRA_BOOK_TITLE);
        String incomingAuthor = getIntent().getStringExtra(EXTRA_BOOK_AUTHOR);
        if (incomingTitle != null && !incomingTitle.trim().isEmpty()) {
            binding.tvAudioBookTitle.setText(incomingTitle.trim());
            binding.tvCoverFallbackTitle.setText(incomingTitle.trim());
        }
        if (incomingAuthor != null && !incomingAuthor.trim().isEmpty()) {
            binding.tvAudioBookAuthor.setText(incomingAuthor.trim());
        }
    }

    private void setupAdapters() {
        chapterAdapter = new AudioChapterAdapter();
        binding.rvChapters.setLayoutManager(new LinearLayoutManager(this));
        binding.rvChapters.setAdapter(chapterAdapter);
        chapterAdapter.setOnChapterClickListener(chapterIdx -> {
            switchToTtsChapter(chapterIdx, 0, true);
            selectCenterTab(TAB_TRANSCRIPT);
        });

        transcriptAdapter = new AudioTranscriptAdapter();
        transcriptLayoutManager = new LinearLayoutManager(this);
        binding.rvTranscript.setLayoutManager(transcriptLayoutManager);
        binding.rvTranscript.setAdapter(transcriptAdapter);
        transcriptAdapter.setOnParagraphTapListener(originalParaIndex -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc == null) {
                startService(new Intent(this, TtsMediaSessionService.class));
                Toast.makeText(this, getString(R.string.audio_player_starting_player), Toast.LENGTH_SHORT).show();
                return;
            }
            if (bookContent != null) {
                svc.setBookContent(bookContent);
            }
            currentParaIndex = originalParaIndex;
            currentSentIndex = 0;
            svc.seekTo(currentChapterIndex, originalParaIndex, 0);
            svc.startReading();
        });
    }

    private void setupListeners() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnFavorite.setOnClickListener(v -> toggleFavorite());
        binding.btnMoreOptions.setOnClickListener(this::showMoreOptionsMenu);

        binding.tabCover.setOnClickListener(v -> selectCenterTab(TAB_COVER));
        binding.tabChapters.setOnClickListener(v -> selectCenterTab(TAB_CHAPTERS));
        binding.tabTranscript.setOnClickListener(v -> selectCenterTab(TAB_TRANSCRIPT));

        binding.tvVoiceName.setOnClickListener(v -> {
            if (!isAudioFileMode) {
                openTtsSettingsBottomSheet();
            }
        });

        binding.btnPlayPause.setOnClickListener(v -> togglePlayPause());
        binding.btnPrevChapter.setOnClickListener(v -> {
            if (isAudioFileMode) {
                AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                if (svc != null) svc.seekToMs(0L);
            } else {
                changeChapter(-1);
            }
        });
        binding.btnNextChapter.setOnClickListener(v -> {
            if (isAudioFileMode) {
                AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                if (svc != null) svc.seekByMs(30_000L);
            } else {
                changeChapter(1);
            }
        });
        binding.btnRewindPara.setOnClickListener(v -> {
            if (isAudioFileMode) {
                AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                if (svc != null) svc.seekByMs(-15_000L);
            } else {
                TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                if (svc != null) svc.skipParagraph(-1);
            }
        });
        binding.btnForwardPara.setOnClickListener(v -> {
            if (isAudioFileMode) {
                AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                if (svc != null) svc.seekByMs(30_000L);
            } else {
                TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                if (svc != null) svc.skipParagraph(1);
            }
        });

        binding.dockSpeed.setOnClickListener(v -> showQuickSpeedDialog());
        binding.dockChapters.setOnClickListener(v -> {
            if (!isAudioFileMode) {
                selectCenterTab(currentTab == TAB_CHAPTERS ? TAB_COVER : TAB_CHAPTERS);
            }
        });
        binding.dockTranscript.setOnClickListener(v -> {
            if (!isAudioFileMode) {
                selectCenterTab(currentTab == TAB_TRANSCRIPT ? TAB_COVER : TAB_TRANSCRIPT);
            }
        });
        binding.dockTimer.setOnClickListener(v -> showTimerMenu());

        binding.btnSwitchToText.setOnClickListener(v -> switchToReaderActivity());
    }

    // =========================================================================
    // MODE A: REAL AUDIO FILE (ExoPlayer)
    // =========================================================================

    private void setupAudioFileMode() {
        binding.tabSwitcher.setVisibility(View.GONE);
        binding.btnSwitchToText.setVisibility(View.GONE);
        binding.dockChapters.setVisibility(View.GONE);
        binding.dockTranscript.setVisibility(View.GONE);
        binding.progressTts.setVisibility(View.GONE);
        binding.seekBarAudio.setVisibility(View.VISIBLE);
        binding.tvHeaderSubtitle.setText(getString(R.string.audio_player_header_offline));
        selectCenterTab(TAB_COVER);

        startService(new Intent(this, AudiobookPlaybackService.class));

        AppExecutors.getInstance().io().execute(() -> {
            LocalAudiobookEntity entity = AppDatabase.getInstance(getApplicationContext())
                    .audiobookDao()
                    .getByIdSync(audiobookId);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (entity == null) {
                    Toast.makeText(this, getString(R.string.audio_player_not_found), Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                audiobookEntity = entity;
                isFavorite = entity.isFavorite();
                updateFavoriteIcon();
                bindCoverImage(entity.getCoverPath(), entity.getTitle());

                binding.tvAudioBookTitle.setText(entity.getTitle());
                binding.tvAudioBookAuthor.setText(
                        entity.getAuthor() != null && !entity.getAuthor().trim().isEmpty()
                                ? entity.getAuthor()
                                : getString(R.string.audio_lib_audio_file_author)
                );
                String fmt = entity.getFormat() != null && !entity.getFormat().isEmpty()
                        ? entity.getFormat().toUpperCase(Locale.ROOT)
                        : "AUDIO";
                binding.tvVoiceName.setText(getString(R.string.audio_player_format_prefix, fmt));
                binding.tvHeaderChapter.setText(entity.getTitle());
                binding.tvChapterTitle.setText(getString(R.string.audio_player_device_file));
                binding.tvDockSpeed.setText(String.format(Locale.US, "%.2gx", entity.getPlaybackSpeed()));

                AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                if (svc != null) {
                    if (!svc.hasActiveMedia() || svc.getCurrentEntity() == null
                            || svc.getCurrentEntity().getId() != entity.getId()) {
                        svc.playAudiobook(entity);
                    }
                } else {
                    binding.getRoot().postDelayed(() -> {
                        AudiobookPlaybackService delayedSvc = AudiobookPlaybackService.getInstance();
                        if (delayedSvc != null && audiobookEntity != null) {
                            delayedSvc.playAudiobook(audiobookEntity);
                        }
                    }, 350L);
                }
            });
        });

        binding.seekBarAudio.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    binding.tvTimeElapsed.setText(formatDurationMs(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserSeekingAudio = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserSeekingAudio = false;
                AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                if (svc != null) {
                    svc.seekToMs(seekBar.getProgress());
                }
            }
        });

        AudiobookPlaybackService.getAudioStateLive().observe(this, state -> {
            if (state == null || !isAudioFileMode) return;
            if (!state.isActive && audiobookEntity == null) return;

            binding.btnPlayPause.setImageResource(state.isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
            binding.tvAudioStatus.setText(getString(state.isPlaying
                    ? R.string.audio_player_playing_audio
                    : R.string.audio_player_paused_audio));
            binding.tvDockSpeed.setText(String.format(Locale.US, "%.2gx", state.speed));

            long duration = Math.max(1L, state.durationMs);
            if (!isUserSeekingAudio) {
                binding.seekBarAudio.setMax((int) Math.min(Integer.MAX_VALUE, duration));
                binding.seekBarAudio.setProgress((int) Math.min(Integer.MAX_VALUE, state.positionMs));
                binding.tvTimeElapsed.setText(formatDurationMs(state.positionMs));
            }
            long remaining = Math.max(0L, state.durationMs - state.positionMs);
            binding.tvTimeRemaining.setText("-" + formatDurationMs(remaining));

            latestSleepTimerEndMs = state.sleepTimerEndMs;
            timerHandler.removeCallbacks(timerCountdownRunnable);
            updateTimerDockLabel();
            if (latestSleepTimerEndMs > System.currentTimeMillis()) {
                timerHandler.postDelayed(timerCountdownRunnable, 1000L);
            }
        });

        AudiobookPlaybackService.getErrorEventLive().observe(this, msg -> {
            if (msg != null && !msg.isEmpty() && isAudioFileMode) {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    // =========================================================================
    // MODE B: TTS BOOK MODE (EPUB / Server API)
    // =========================================================================

    private void setupTtsBookMode() {
        binding.tabSwitcher.setVisibility(View.VISIBLE);
        binding.btnSwitchToText.setVisibility(View.VISIBLE);
        binding.dockChapters.setVisibility(View.VISIBLE);
        binding.dockTranscript.setVisibility(View.VISIBLE);
        binding.progressTts.setVisibility(View.VISIBLE);
        binding.seekBarAudio.setVisibility(View.GONE);
        binding.tvHeaderSubtitle.setText(getString(R.string.audio_player_header_tts));
        selectCenterTab(currentTab);

        startService(new Intent(this, TtsMediaSessionService.class));

        isFavorite = favPrefs.getBoolean("fav_" + currentBookId, false);
        updateFavoriteIcon();

        float savedSpeed = TtsEngineHelper.getSavedSpeed(this);
        binding.tvDockSpeed.setText(String.format(Locale.US, "%.2gx", savedSpeed));
        refreshVoiceChipLabel();
        binding.getRoot().postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                refreshVoiceChipLabel();
            }
        }, 500L);

        loadTtsBookData();
        setupTtsObservers();
    }

    private void loadTtsBookData() {
        // Kiem tra xem TtsMediaSessionService da giu san BookContent cho sach nay chua
        TtsMediaSessionService activeSvc = TtsMediaSessionService.getInstance();
        if (activeSvc != null && activeSvc.getCurrentBookContent() != null
                && activeSvc.getCurrentBookContent().getBookId() == currentBookId) {
            bookContent = activeSvc.getCurrentBookContent();
            if (!hasExplicitTargetPosition) {
                currentChapterIndex = activeSvc.getCurrentChapterIdx();
                currentParaIndex = activeSvc.getCurrentParaIdx();
                currentSentIndex = activeSvc.getCurrentSentIdx();
            }
            onBookContentLoaded(false);
            return;
        }

        // Tai metadata + cover tu Room truoc neu co
        AppExecutors.getInstance().io().execute(() -> {
            BookEntity entity = AppDatabase.getInstance(getApplicationContext()).bookDao().getBookSync(currentBookId);
            if (entity != null) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (entity.getTitle() != null && !entity.getTitle().isEmpty()) {
                        binding.tvAudioBookTitle.setText(entity.getTitle());
                    }
                    if (entity.getAuthor() != null && !entity.getAuthor().isEmpty()) {
                        binding.tvAudioBookAuthor.setText(entity.getAuthor());
                    }
                    bindCoverImage(entity.getCoverImagePath(), entity.getTitle());
                });
            }
        });

        if (repository.isEpubDownloaded(currentBookId)) {
            AppExecutors.getInstance().io().execute(() -> {
                BookContent content = repository.parseEpub(currentBookId);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (content != null && content.getChapters() != null && !content.getChapters().isEmpty()) {
                        bookContent = content;
                        onBookContentLoaded(true);
                    } else {
                        fetchChaptersFromApi();
                    }
                });
            });
        } else {
            fetchChaptersFromApi();
        }
    }

    private void onBookContentLoaded(boolean restoreFromDbIfNeeded) {
        if (bookContent == null || bookContent.getChapters() == null) return;
        totalChapters = bookContent.getTotalChapters();
        if (bookContent.getTitle() != null && !bookContent.getTitle().isEmpty()) {
            binding.tvAudioBookTitle.setText(bookContent.getTitle());
        }
        if (bookContent.getAuthor() != null && !bookContent.getAuthor().isEmpty()) {
            binding.tvAudioBookAuthor.setText(bookContent.getAuthor());
        }
        bindCoverImage(bookContent.getCoverImagePath(), bookContent.getTitle());
        chapterAdapter.setChapters(bookContent.getChapters());

        if (restoreFromDbIfNeeded && !hasExplicitTargetPosition) {
            AppExecutors.getInstance().io().execute(() -> {
                ReadingProgress saved = AppDatabase.getInstance(getApplicationContext())
                        .readingProgressDao().getProgress(currentBookId);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (saved != null && bookContent.getChapters() != null && !bookContent.getChapters().isEmpty()) {
                        currentChapterIndex = Math.max(0, Math.min(saved.getChapterIndex(), bookContent.getChapters().size() - 1));
                        currentParaIndex = Math.max(0, saved.getParagraphIndex());
                        currentSentIndex = Math.max(0, saved.getSentenceIndex());
                        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                        if (svc != null) {
                            svc.setBookContent(bookContent);
                            svc.restorePosition(currentChapterIndex, currentParaIndex, currentSentIndex, true);
                            currentParaIndex = svc.getCurrentParaIdx();
                            currentSentIndex = svc.getCurrentSentIdx();
                        }
                    } else {
                        syncServiceBookAndPosition(false);
                    }
                    displayCurrentTtsChapter(autoPlayOnReady);
                });
            });
        } else {
            syncServiceBookAndPosition(hasExplicitTargetPosition);
            displayCurrentTtsChapter(autoPlayOnReady);
        }
    }

    private void syncServiceBookAndPosition(boolean seekExplicit) {
        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        if (svc == null || bookContent == null) return;
        boolean sameBook = svc.getCurrentBookContent() != null
                && svc.getCurrentBookContent().getBookId() == bookContent.getBookId();
        svc.setBookContent(bookContent);
        if (seekExplicit) {
            boolean alreadyAtPosition = sameBook
                    && svc.isCurrentlyPlaying()
                    && svc.getCurrentChapterIdx() == currentChapterIndex
                    && svc.getCurrentParaIdx() == currentParaIndex;
            if (!alreadyAtPosition) {
                svc.seekTo(currentChapterIndex, currentParaIndex, currentSentIndex);
            }
        }
    }

    private void fetchChaptersFromApi() {
        binding.tvTranscriptLoading.setVisibility(View.VISIBLE);
        ApiClient.getApiService().getBookChapters(currentBookId).enqueue(new Callback<BookChaptersResponse>() {
            @Override
            public void onResponse(@NonNull Call<BookChaptersResponse> call, @NonNull Response<BookChaptersResponse> response) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    BookChaptersResponse.Data data = response.body().getData();
                    if (data != null && data.getChapters() != null) {
                        totalChapters = data.getTotalChapters();
                        initBookContentFromApiList(data);
                        chapterAdapter.setChapters(bookContent.getChapters());
                        onBookContentLoaded(true);
                        return;
                    }
                }
                binding.tvTranscriptLoading.setVisibility(View.GONE);
                Toast.makeText(AudioPlayerActivity.this, getString(R.string.audio_player_load_chaps_err), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<BookChaptersResponse> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                binding.tvTranscriptLoading.setVisibility(View.GONE);
                Toast.makeText(AudioPlayerActivity.this, getString(R.string.audio_player_conn_err, t.getMessage()), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void initBookContentFromApiList(BookChaptersResponse.Data data) {
        if (bookContent == null) {
            bookContent = new BookContent();
            bookContent.setBookId(currentBookId);
        }
        if (data.getBook() != null && data.getBook().getTitle() != null) {
            bookContent.setTitle(data.getBook().getTitle());
        }
        String incomingAuthor = getIntent().getStringExtra(EXTRA_BOOK_AUTHOR);
        if ((bookContent.getAuthor() == null || bookContent.getAuthor().trim().isEmpty())
                && incomingAuthor != null && !incomingAuthor.trim().isEmpty()) {
            bookContent.setAuthor(incomingAuthor.trim());
        }
        List<Chapter> chapters = new ArrayList<>();
        List<Chapter> raw = data.getChapters();
        if (raw != null) {
            for (int i = 0; i < raw.size(); i++) {
                Chapter src = raw.get(i);
                Chapter chap = new Chapter();
                chap.setChapterIndex(i);
                String t = (src != null && src.getTitle() != null && !src.getTitle().trim().isEmpty())
                        ? src.getTitle().trim() : getString(R.string.audio_chapter_format, i + 1);
                chap.setTitle(t);
                chapters.add(chap);
            }
        }
        bookContent.setChapters(chapters);
    }

    private void displayCurrentTtsChapter(boolean startPlayingAfterLoad) {
        if (bookContent == null || bookContent.getChapters() == null || bookContent.getChapters().isEmpty()) {
            return;
        }
        currentChapterIndex = Math.max(0, Math.min(currentChapterIndex, bookContent.getChapters().size() - 1));
        Chapter chapter = bookContent.getChapters().get(currentChapterIndex);
        updateChapterUi(currentChapterIndex);
        chapterAdapter.setActiveChapterIndex(currentChapterIndex);

        if (chapter.getParagraphs() != null && !chapter.getParagraphs().isEmpty()) {
            binding.tvTranscriptLoading.setVisibility(View.GONE);
            transcriptAdapter.setParagraphs(chapter.getParagraphs());
            int adapterPos = transcriptAdapter.setActiveParagraphIndex(currentParaIndex);
            if (adapterPos >= 0) {
                binding.rvTranscript.scrollToPosition(adapterPos);
            }
            updateTtsProgressBar(currentParaIndex, chapter.getParagraphs().size());
            if (startPlayingAfterLoad) {
                startTtsAtCurrentPosition();
            }
        } else {
            loadApiChapterContent(currentChapterIndex + 1, startPlayingAfterLoad);
        }
    }

    private void loadApiChapterContent(int chapterNumber, boolean startPlayingAfterLoad) {
        binding.tvTranscriptLoading.setVisibility(View.VISIBLE);
        binding.tvAudioStatus.setText(getString(R.string.audio_player_loading_chap_num, chapterNumber));
        ApiClient.getApiService().getChapterContent(currentBookId, chapterNumber).enqueue(new Callback<ChapterContentResponse>() {
            @Override
            public void onResponse(@NonNull Call<ChapterContentResponse> call, @NonNull Response<ChapterContentResponse> response) {
                if (isFinishing() || isDestroyed()) return;
                if (response.isSuccessful() && response.body() != null && response.body().isSuccess() && response.body().getData() != null) {
                    ChapterContentResponse.Data data = response.body().getData();
                    AppExecutors.getInstance().cpu().execute(() -> {
                        int targetIdx = Math.max(0, chapterNumber - 1);
                        String title = binding.tvAudioBookTitle.getText() != null
                                ? binding.tvAudioBookTitle.getText().toString() : "";
                        BookContent parsed = ApiChapterParser.parseChapter(AudioPlayerActivity.this, currentBookId, title, targetIdx, data);
                        Chapter parsedChapter = (parsed.getChapters() != null && !parsed.getChapters().isEmpty())
                                ? parsed.getChapters().get(0) : null;
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            binding.tvTranscriptLoading.setVisibility(View.GONE);
                            if (parsedChapter != null && bookContent != null && bookContent.getChapters() != null) {
                                while (bookContent.getChapters().size() <= targetIdx) {
                                    Chapter empty = new Chapter();
                                    empty.setChapterIndex(bookContent.getChapters().size());
                                    empty.setTitle(getString(R.string.audio_chapter_format, bookContent.getChapters().size() + 1));
                                    bookContent.getChapters().add(empty);
                                }
                                parsedChapter.setChapterIndex(targetIdx);
                                bookContent.getChapters().set(targetIdx, parsedChapter);
                                chapterAdapter.setChapters(bookContent.getChapters());
                                if (targetIdx == currentChapterIndex) {
                                    updateChapterUi(currentChapterIndex);
                                    transcriptAdapter.setParagraphs(parsedChapter.getParagraphs());
                                    int adapterPos = transcriptAdapter.setActiveParagraphIndex(currentParaIndex);
                                    if (adapterPos >= 0) binding.rvTranscript.scrollToPosition(adapterPos);
                                    updateTtsProgressBar(currentParaIndex,
                                            parsedChapter.getParagraphs() != null ? parsedChapter.getParagraphs().size() : 1);

                                    TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                                    if (svc != null) {
                                        svc.setBookContent(bookContent);
                                    }
                                    if (startPlayingAfterLoad) {
                                        startTtsAtCurrentPosition();
                                    }
                                }
                            }
                        });
                    });
                } else {
                    binding.tvTranscriptLoading.setVisibility(View.GONE);
                    binding.tvAudioStatus.setText(getString(R.string.audio_player_no_chap_content));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ChapterContentResponse> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                binding.tvTranscriptLoading.setVisibility(View.GONE);
                Log.e(TAG, "Loi tai noi dung chuong: " + t.getMessage());
                Toast.makeText(AudioPlayerActivity.this, getString(R.string.audio_player_load_chap_err), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void switchToTtsChapter(int targetChapterIndex, int targetParaIndex, boolean autoPlay) {
        if (bookContent == null || bookContent.getChapters() == null) return;
        if (targetChapterIndex < 0) {
            Toast.makeText(this, getString(R.string.reader_first_chapter_toast), Toast.LENGTH_SHORT).show();
            return;
        }
        if (targetChapterIndex >= bookContent.getChapters().size()) {
            Toast.makeText(this, getString(R.string.reader_last_chapter_toast), Toast.LENGTH_SHORT).show();
            return;
        }
        currentChapterIndex = targetChapterIndex;
        currentParaIndex = Math.max(0, targetParaIndex);
        currentSentIndex = 0;

        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        if (svc != null) {
            svc.setBookContent(bookContent);
            svc.seekTo(currentChapterIndex, currentParaIndex, 0);
        }
        displayCurrentTtsChapter(autoPlay || (svc != null && svc.isCurrentlyPlaying()));
    }

    private void startTtsAtCurrentPosition() {
        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        if (svc != null && bookContent != null) {
            svc.setBookContent(bookContent);
            svc.seekTo(currentChapterIndex, currentParaIndex, currentSentIndex);
            svc.startReading();
        } else {
            startService(new Intent(this, TtsMediaSessionService.class));
            binding.getRoot().postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                TtsMediaSessionService delayed = TtsMediaSessionService.getInstance();
                if (delayed != null && bookContent != null) {
                    delayed.setBookContent(bookContent);
                    delayed.seekTo(currentChapterIndex, currentParaIndex, currentSentIndex);
                    delayed.startReading();
                }
            }, 350L);
        }
    }

    private void setupTtsObservers() {
        TtsMediaSessionService.getCurrentPositionLive().observe(this, pos -> {
            if (isAudioFileMode || pos == null) return;
            if (pos.bookId != 0 && pos.bookId != currentBookId) return;

            boolean chapterChanged = (pos.chapterIndex != currentChapterIndex);
            currentChapterIndex = pos.chapterIndex;
            currentParaIndex = pos.paragraphIndex;
            currentSentIndex = pos.sentenceIndex;

            if (chapterChanged) {
                displayCurrentTtsChapter(false);
            }

            int totalParas = Math.max(1, pos.totalParagraphs);
            updateTtsProgressBar(pos.paragraphIndex, totalParas);
            binding.tvAudioStatus.setText(getString(R.string.audio_player_playing_para_total, pos.paragraphIndex + 1, totalParas));

            int adapterPos = transcriptAdapter.setActiveParagraphIndex(pos.paragraphIndex);
            if (adapterPos >= 0 && currentTab == TAB_TRANSCRIPT) {
                int centerOffset = Math.max(0, binding.rvTranscript.getHeight() / 3);
                transcriptLayoutManager.scrollToPositionWithOffset(adapterPos, centerOffset);
            }
        });

        TtsMediaSessionService.getPlayingStateLive().observe(this, isPlaying -> {
            if (isAudioFileMode) return;
            boolean playing = Boolean.TRUE.equals(isPlaying);
            binding.btnPlayPause.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
            if (playing) {
                binding.tvAudioStatus.setText(getString(R.string.audio_player_playing_para, currentParaIndex + 1));
            } else {
                binding.tvAudioStatus.setText(getString(R.string.audio_player_paused_para, currentParaIndex + 1));
            }
        });

        TtsMediaSessionService.getLoadingChapterStateLive().observe(this, loading -> {
            if (isAudioFileMode) return;
            if (Boolean.TRUE.equals(loading)) {
                binding.tvAudioStatus.setText(getString(R.string.audio_player_loading_next_chap));
            }
        });

        TtsMediaSessionService.getSleepTimerEndMsLive().observe(this, endMs -> {
            if (isAudioFileMode) return;
            latestSleepTimerEndMs = endMs != null ? endMs : 0L;
            timerHandler.removeCallbacks(timerCountdownRunnable);
            updateTimerDockLabel();
            if (latestSleepTimerEndMs > System.currentTimeMillis()) {
                timerHandler.postDelayed(timerCountdownRunnable, 1000L);
            }
        });
    }

    private void updateTtsProgressBar(int paraIdx, int totalParas) {
        int safeTotal = Math.max(1, totalParas);
        int percent = safeTotal > 1
                ? Math.min(100, Math.max(0, Math.round(((float) paraIdx / (safeTotal - 1)) * 100f)))
                : 100;
        binding.progressTts.setProgress(percent);
        binding.tvTimeElapsed.setText(getString(R.string.audio_player_para_progress, paraIdx + 1, safeTotal));
        binding.tvTimeRemaining.setText(percent + "%");
    }

    // =========================================================================
    // SHARED UI ACTIONS
    // =========================================================================

    private void togglePlayPause() {
        if (isAudioFileMode) {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc == null) {
                startService(new Intent(this, AudiobookPlaybackService.class));
                Toast.makeText(this, getString(R.string.audio_player_init_player), Toast.LENGTH_SHORT).show();
                return;
            }
            if (svc.hasActiveMedia()) {
                svc.togglePlayPause();
            } else if (audiobookEntity != null) {
                svc.playAudiobook(audiobookEntity);
            }
            return;
        }

        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        if (svc == null) {
            startTtsAtCurrentPosition();
            return;
        }
        if (svc.isCurrentlyPlaying()) {
            svc.pauseReading();
        } else {
            if (bookContent != null) {
                svc.setBookContent(bookContent);
                Chapter ch = (bookContent.getChapters() != null && currentChapterIndex < bookContent.getChapters().size())
                        ? bookContent.getChapters().get(currentChapterIndex) : null;
                if (ch != null && (ch.getParagraphs() == null || ch.getParagraphs().isEmpty())) {
                    loadApiChapterContent(currentChapterIndex + 1, true);
                } else {
                    // Giu nguyen vi tri hien tai (khong reset ve 0)
                    if (svc.getCurrentChapterIdx() != currentChapterIndex || svc.getCurrentParaIdx() != currentParaIndex) {
                        svc.seekTo(currentChapterIndex, currentParaIndex, currentSentIndex);
                    }
                    svc.startReading();
                }
            } else {
                Toast.makeText(this, getString(R.string.audio_player_transcript_loading_short), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void changeChapter(int direction) {
        if (bookContent == null || bookContent.getChapters() == null) return;
        int nextChapter = currentChapterIndex + direction;
        switchToTtsChapter(nextChapter, 0, true);
    }

    private void selectCenterTab(int tab) {
        currentTab = tab;
        binding.panelCover.setVisibility(tab == TAB_COVER ? View.VISIBLE : View.GONE);
        binding.panelChapters.setVisibility(tab == TAB_CHAPTERS ? View.VISIBLE : View.GONE);
        binding.panelTranscript.setVisibility(tab == TAB_TRANSCRIPT ? View.VISIBLE : View.GONE);

        styleTabPill(binding.tabCover, tab == TAB_COVER);
        styleTabPill(binding.tabChapters, tab == TAB_CHAPTERS);
        styleTabPill(binding.tabTranscript, tab == TAB_TRANSCRIPT);

        if (tab == TAB_TRANSCRIPT && !isAudioFileMode) {
            int pos = transcriptAdapter.findAdapterPosition(currentParaIndex);
            if (pos >= 0) {
                binding.rvTranscript.post(() -> {
                    int offset = Math.max(0, binding.rvTranscript.getHeight() / 3);
                    transcriptLayoutManager.scrollToPositionWithOffset(pos, offset);
                });
            }
        } else if (tab == TAB_CHAPTERS && !isAudioFileMode) {
            binding.rvChapters.post(() -> binding.rvChapters.scrollToPosition(Math.max(0, currentChapterIndex)));
        }
    }

    private void styleTabPill(View view, boolean active) {
        if (!(view instanceof android.widget.TextView)) return;
        android.widget.TextView tv = (android.widget.TextView) view;
        if (active) {
            tv.setBackgroundResource(R.drawable.bg_home_indicator);
            tv.setBackgroundTintList(ColorStateList.valueOf(MaterialColors.getColor(
                    tv, com.google.android.material.R.attr.colorSecondary, Color.parseColor("#7C3AED"))));
            tv.setTextColor(MaterialColors.getColor(
                    tv, com.google.android.material.R.attr.colorOnSecondary, Color.WHITE));
        } else {
            tv.setBackground(null);
            tv.setTextColor(MaterialColors.getColor(
                    tv, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.parseColor("#6D28D9")));
        }
    }

    private void bindCoverImage(String coverPath, String fallbackTitle) {
        if (fallbackTitle != null && !fallbackTitle.trim().isEmpty()) {
            binding.tvCoverFallbackTitle.setText(fallbackTitle.trim());
        }
        if (coverPath == null || coverPath.trim().isEmpty()) {
            binding.layoutCoverFallback.setVisibility(View.VISIBLE);
            binding.imgBookCover.setImageDrawable(null);
            return;
        }
        String trimmed = coverPath.trim();
        Object model = (trimmed.startsWith("http://") || trimmed.startsWith("https://")
                || trimmed.startsWith("content://") || trimmed.startsWith("file://"))
                ? trimmed
                : new File(trimmed);

        Glide.with(this)
                .load(model)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object m, @NonNull Target<Drawable> t, boolean isFirst) {
                        binding.layoutCoverFallback.setVisibility(View.VISIBLE);
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m, Target<Drawable> t, @NonNull DataSource ds, boolean isFirst) {
                        binding.layoutCoverFallback.setVisibility(View.GONE);
                        return false;
                    }
                })
                .into(binding.imgBookCover);
    }

    private void toggleFavorite() {
        isFavorite = !isFavorite;
        updateFavoriteIcon();
        if (isAudioFileMode && audiobookEntity != null) {
            audiobookEntity.setFavorite(isFavorite);
            final long id = audiobookEntity.getId();
            final boolean next = isFavorite;
            AppExecutors.getInstance().io().execute(() ->
                    AppDatabase.getInstance(getApplicationContext()).audiobookDao().updateFavorite(id, next));
        } else {
            favPrefs.edit().putBoolean("fav_" + currentBookId, isFavorite).apply();
        }
        Toast.makeText(this, getString(isFavorite ? R.string.audio_player_fav_added : R.string.audio_player_fav_removed), Toast.LENGTH_SHORT).show();
    }

    private void updateFavoriteIcon() {
        if (isFavorite) {
            binding.btnFavorite.setImageResource(R.drawable.ic_favorite);
            binding.btnFavorite.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(
                    binding.btnFavorite, androidx.appcompat.R.attr.colorError, Color.parseColor("#EF4444"))));
        } else {
            binding.btnFavorite.setImageResource(R.drawable.ic_favorite_border);
            binding.btnFavorite.setImageTintList(ColorStateList.valueOf(MaterialColors.getColor(
                    binding.btnFavorite, com.google.android.material.R.attr.colorSecondary, Color.parseColor("#7C3AED"))));
        }
    }

    private void showMoreOptionsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        if (!isAudioFileMode) {
            menu.getMenu().add(0, 1, 0, getString(R.string.audio_player_menu_voice));
            menu.getMenu().add(0, 2, 1, getString(R.string.audio_player_switch_text));
        }
        menu.getMenu().add(0, 3, 2, getString(R.string.audio_player_menu_stop));
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                openTtsSettingsBottomSheet();
                return true;
            } else if (id == 2) {
                switchToReaderActivity();
                return true;
            } else if (id == 3) {
                if (isAudioFileMode) {
                    AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
                    if (svc != null) svc.stopAndClear();
                } else {
                    TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
                    if (svc != null) svc.stopAndClearSession();
                }
                Toast.makeText(this, getString(R.string.audio_player_stopped), Toast.LENGTH_SHORT).show();
                finish();
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void showQuickSpeedDialog() {
        final String[] labels = {"0.75x", getString(R.string.audio_player_speed_normal), "1.25x", "1.5x", "1.75x", "2.0x"};
        final float[] values = {0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.audio_player_speed_title))
                .setItems(labels, (d, which) -> applyPlaybackSpeed(values[which]))
                .show();
    }

    private void applyPlaybackSpeed(float speed) {
        binding.tvDockSpeed.setText(String.format(Locale.US, "%.2gx", speed));
        if (isAudioFileMode) {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc != null) svc.setSpeed(speed);
        } else {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc != null) svc.setSpeed(speed);
        }
    }

    private void showTimerMenu() {
        String[] options = {
                getString(R.string.sleep_timer_off),
                getString(R.string.audio_player_timer_15m),
                getString(R.string.audio_player_timer_30m),
                getString(R.string.audio_player_timer_45m),
                getString(R.string.audio_player_timer_60m),
                getString(R.string.audio_player_timer_custom)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.audio_player_timer_title))
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            applySleepTimer(0);
                            break;
                        case 1:
                            applySleepTimer(15);
                            break;
                        case 2:
                            applySleepTimer(30);
                            break;
                        case 3:
                            applySleepTimer(45);
                            break;
                        case 4:
                            applySleepTimer(60);
                            break;
                        case 5:
                            showCustomTimerInputDialog();
                            break;
                        default:
                            break;
                    }
                }).show();
    }

    private void showCustomTimerInputDialog() {
        EditText edt = new EditText(this);
        edt.setInputType(InputType.TYPE_CLASS_NUMBER);
        edt.setHint(getString(R.string.audio_player_timer_custom_hint));
        int pad = Math.round(18 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(edt, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.tts_timer_custom_title))
                .setView(box)
                .setPositiveButton(getString(R.string.audio_player_timer_set_btn), (d, w) -> {
                    try {
                        int mins = Integer.parseInt(edt.getText().toString().trim());
                        if (mins > 0 && mins <= 480) {
                            applySleepTimer(mins);
                        } else {
                            Toast.makeText(this, getString(R.string.tts_timer_range_err), Toast.LENGTH_SHORT).show();
                        }
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, getString(R.string.tts_timer_invalid_err), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void applySleepTimer(int minutes) {
        if (isAudioFileMode) {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc != null) {
                if (minutes <= 0) svc.cancelSleepTimer();
                else svc.setSleepTimerMinutes(minutes);
            }
        } else {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc != null) {
                if (minutes <= 0) svc.cancelSleepTimer();
                else svc.setSleepTimerMinutes(minutes);
            }
        }
        Toast.makeText(
                this,
                minutes <= 0
                        ? getString(R.string.tts_timer_off_toast)
                        : getString(R.string.audio_player_timer_set_toast, minutes),
                Toast.LENGTH_SHORT
        ).show();
    }

    private void updateTimerDockLabel() {
        long remainingMs = latestSleepTimerEndMs - System.currentTimeMillis();
        if (remainingMs > 0) {
            long totalSec = remainingMs / 1000L;
            long mins = totalSec / 60L;
            long secs = totalSec % 60L;
            binding.tvDockTimer.setText(String.format(Locale.US, "%02d:%02d", mins, secs));
            binding.tvDockTimer.setTextColor(MaterialColors.getColor(
                    binding.tvDockTimer, com.google.android.material.R.attr.colorSecondary, Color.parseColor("#7C3AED")));
        } else {
            binding.tvDockTimer.setText(getString(R.string.audio_player_dock_timer));
            binding.tvDockTimer.setTextColor(MaterialColors.getColor(
                    binding.tvDockTimer, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#1E293B")));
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
        }
        bottomSheet.setListener(this);
        bottomSheet.show(getSupportFragmentManager(), "TtsSettings");
    }

    @Override
    public void onSpeedChanged(float speed) {
        applyPlaybackSpeed(speed);
    }

    @Override
    public void onPitchChanged(float pitch) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            ttsService.setPitch(pitch);
        }
    }

    @Override
    public void onVoiceChanged(Voice voice) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            ttsService.setVoice(voice);
        }
        if (voice != null) {
            binding.tvVoiceName.setText(getString(R.string.audio_player_voice_prefix, TtsEngineHelper.formatVoiceDisplayName(this, voice, 0)));
        }
    }

    @Override
    public void onEngineChanged(String enginePackage) {
        TtsMediaSessionService ttsService = TtsMediaSessionService.getInstance();
        if (ttsService != null) {
            ttsService.setEngine(enginePackage);
        }
        binding.getRoot().postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                refreshVoiceChipLabel();
            }
        }, 600L);
        Toast.makeText(this, getString(R.string.audio_player_tts_engine_switched), Toast.LENGTH_SHORT).show();
    }

    private void refreshVoiceChipLabel() {
        if (isAudioFileMode || binding == null) return;
        TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
        TextToSpeech tts = svc != null ? svc.getTtsInstance() : null;
        if (tts != null) {
            List<Voice> voices = TtsEngineHelper.getVietnameseVoices(this, tts);
            String savedVoice = TtsEngineHelper.getSavedVoice(this);
            Voice active = null;
            try {
                active = tts.getVoice();
            } catch (Exception ignored) {
            }
            String targetName = (active != null && active.getName() != null) ? active.getName() : savedVoice;
            if (targetName != null) {
                for (int i = 0; i < voices.size(); i++) {
                    if (targetName.equals(voices.get(i).getName())) {
                        binding.tvVoiceName.setText(getString(R.string.audio_player_voice_prefix, TtsEngineHelper.formatVoiceDisplayName(this, voices.get(i), i)));
                        return;
                    }
                }
            }
        }
        binding.tvVoiceName.setText(getString(R.string.audio_player_voice_default));
    }

    private void updateChapterUi(int chapterIdx) {
        String chapterTitleStr = getString(R.string.audio_chapter_format, chapterIdx + 1);
        if (bookContent != null && bookContent.getChapters() != null && chapterIdx < bookContent.getChapters().size()) {
            Chapter chap = bookContent.getChapters().get(chapterIdx);
            if (chap.getTitle() != null && !chap.getTitle().trim().isEmpty()) {
                chapterTitleStr = chap.getTitle().trim();
            }
        }
        binding.tvHeaderChapter.setText(totalChapters > 0
                ? getString(R.string.audio_chapter_header_total, chapterIdx + 1, totalChapters)
                : getString(R.string.audio_chapter_format, chapterIdx + 1));
        binding.tvChapterTitle.setText(chapterTitleStr);
    }

    private void switchToReaderActivity() {
        Intent intent = new Intent(AudioPlayerActivity.this, BookLoadingActivity.class);
        intent.putExtra("book_id", currentBookId);
        if (bookContent != null) {
            if (bookContent.getTitle() != null) {
                intent.putExtra("book_title", bookContent.getTitle());
            }
            if (bookContent.getAuthor() != null) {
                intent.putExtra("book_author", bookContent.getAuthor());
            }
            if (bookContent.getCoverImagePath() != null) {
                intent.putExtra("book_cover_path", bookContent.getCoverImagePath());
            }
            com.example.group12.ui.reader.ReaderContentCache.getInstance(this)
                    .putInMemory(currentBookId, bookContent);
        }
        intent.putExtra("chapter_number", currentChapterIndex + 1);
        intent.putExtra("paragraph_index", currentParaIndex);
        intent.putExtra("sentence_index", currentSentIndex);
        startActivity(intent);
        finish();
    }

    private String formatDurationMs(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs);
        }
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("state_audio_file_mode", isAudioFileMode);
        outState.putLong("state_audiobook_id", audiobookId);
        outState.putInt("state_book_id", currentBookId);
        outState.putInt("state_chapter_index", currentChapterIndex);
        outState.putInt("state_para_index", currentParaIndex);
        outState.putInt("state_sent_index", currentSentIndex);
        outState.putInt("state_tab", currentTab);
        outState.putBoolean("state_is_favorite", isFavorite);
    }

    @Override
    protected void onDestroy() {
        timerHandler.removeCallbacks(timerCountdownRunnable);
        super.onDestroy();
    }
}
