package com.example.group12.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

import com.example.group12.R;
import com.example.group12.api.ApiClient;
import com.example.group12.db.entity.ReadingProgress;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.parser.ApiChapterParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.LanguageManager;
import com.example.group12.util.TtsEngineHelper;
import com.example.group12.util.TtsPronunciationStore;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import retrofit2.Response;

// Media3 Service boc Android TextToSpeech
// Ho tro AudioFocus, BecomingNoisy, Prefetch chuong API, Pitch, Sleep Timer, Lockscreen Metadata va luu tien do + phien nghe >= 30s
public class TtsMediaSessionService extends MediaSessionService
        implements TextToSpeech.OnInitListener {

    private static final String TAG = "TtsMediaService";
    private static final long SAVE_PROGRESS_INTERVAL_MS = 4_000L;
    private static final long MIN_LISTENING_SESSION_MS = 30_000L;

    private static TtsMediaSessionService instance;

    private MediaSession mediaSession;
    private TtsMediaPlayer ttsMediaPlayer;
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean hasAudioFocus = false;
    private boolean pausedByTransientFocus = false;

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent != null ? intent.getAction() : null)) {
                if (isPlaying) {
                    pauseReading();
                }
            }
        }
    };

    private final ExecutorService ttsExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private BookContent currentBook;
    private int currentChapterIdx = 0;
    private int currentParaIdx = 0;
    private int currentSentIdx = 0;
    private float currentSpeed = 1.0f;
    private float currentPitch = 1.0f;
    private volatile boolean isPlaying = false;

    // Theo doi prefetch chuong API
    private volatile int prefetchingChapterIdx = -1;
    private volatile int waitingForChapterIdx = -1;

    // Theo doi luu tien do va phien nghe >= 30s
    private long lastProgressSavedAtMs = 0L;
    private long listeningSegmentStartMs = 0L;
    private long listeningAccumulatedMs = 0L;
    private int sessionStartChapterIdx = 0;
    private int sessionMaxParaDelta = 0;
    private volatile boolean externalSessionTracking = false;

    // Sleep timer state
    private Runnable sleepTimerRunnable;
    private static final MutableLiveData<Long> sleepTimerEndMs = new MutableLiveData<>(0L);
    private static final MutableLiveData<TtsPosition> currentPosition = new MutableLiveData<>();
    private static final MutableLiveData<Boolean> playingState = new MutableLiveData<>(false);
    private static final MutableLiveData<Boolean> loadingChapterState = new MutableLiveData<>(false);

    public static class TtsPosition {
        public final int bookId;
        public final String bookTitle;
        public final String chapterTitle;
        public final int chapterIndex;
        public final int paragraphIndex;
        public final int sentenceIndex;
        public final int totalParagraphs;
        public final int totalChapters;
        public final String utteranceId;

        public TtsPosition(int chapterIndex, int paragraphIndex, int sentenceIndex, String utteranceId) {
            this(0, "", "", chapterIndex, paragraphIndex, sentenceIndex, 1, 1, utteranceId);
        }

        public TtsPosition(
                int bookId,
                String bookTitle,
                String chapterTitle,
                int chapterIndex,
                int paragraphIndex,
                int sentenceIndex,
                int totalParagraphs,
                int totalChapters,
                String utteranceId
        ) {
            this.bookId = bookId;
            this.bookTitle = bookTitle != null ? bookTitle : "";
            this.chapterTitle = chapterTitle != null ? chapterTitle : "";
            this.chapterIndex = chapterIndex;
            this.paragraphIndex = paragraphIndex;
            this.sentenceIndex = sentenceIndex;
            this.totalParagraphs = Math.max(1, totalParagraphs);
            this.totalChapters = Math.max(1, totalChapters);
            this.utteranceId = utteranceId;
        }
    }

    public static TtsMediaSessionService getInstance() {
        return instance;
    }

    public static LiveData<TtsPosition> getCurrentPositionLive() {
        return currentPosition;
    }

    public static LiveData<Boolean> getPlayingStateLive() {
        return playingState;
    }

    public static LiveData<Long> getSleepTimerEndMsLive() {
        return sleepTimerEndMs;
    }

    public static LiveData<Boolean> getLoadingChapterStateLive() {
        return loadingChapterState;
    }

    public static void pauseIfActive() {
        TtsMediaSessionService svc = instance;
        if (svc != null && svc.isCurrentlyPlaying()) {
            svc.pauseReading();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        currentSpeed = TtsEngineHelper.getSavedSpeed(this);
        currentPitch = TtsEngineHelper.getSavedPitch(this);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes focusAttrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
        audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(focusAttrs)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(focusChange -> {
                    switch (focusChange) {
                        case AudioManager.AUDIOFOCUS_LOSS:
                            pausedByTransientFocus = false;
                            hasAudioFocus = false;
                            if (isPlaying) {
                                pauseReading();
                            }
                            break;
                        case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                        case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                            if (isPlaying) {
                                pausedByTransientFocus = true;
                                pauseInternalOnly();
                            }
                            break;
                        case AudioManager.AUDIOFOCUS_GAIN:
                            hasAudioFocus = true;
                            if (pausedByTransientFocus) {
                                pausedByTransientFocus = false;
                                startReading();
                            }
                            break;
                        default:
                            break;
                    }
                }, mainHandler)
                .build();

        ContextCompat.registerReceiver(
                this,
                noisyReceiver,
                new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
        );

        ttsMediaPlayer = new TtsMediaPlayer(new TtsMediaPlayer.ControlCallback() {
            @Override
            public void onPlayRequested() {
                startReading();
            }

            @Override
            public void onPauseRequested() {
                pauseReading();
            }

            @Override
            public void onSkipNextRequested() {
                skipParagraph(1);
            }

            @Override
            public void onSkipPreviousRequested() {
                skipParagraph(-1);
            }

            @Override
            public void onStopRequested() {
                stopAndClearSession();
            }
        });

        ttsMediaPlayer.updateDefaultTitle(
                LanguageManager.getLocalizedContext(this).getString(R.string.svc_tts_default_title));

        mediaSession = new MediaSession.Builder(this, ttsMediaPlayer)
                .setId("TtsMediaSession")
                .build();
        initTtsEngine();
    }

    private void syncMediaPlayerState(boolean playing) {
        mainHandler.post(() -> {
            if (ttsMediaPlayer != null) {
                ttsMediaPlayer.updatePlayingState(playing);
            }
        });
    }

    private void syncMediaMetadata() {
        if (currentBook == null) return;
        Context loc = LanguageManager.getLocalizedContext(this);
        final String bookTitle = currentBook.getTitle() != null
                ? currentBook.getTitle()
                : loc.getString(R.string.svc_tts_book_fallback);
        String chapTitle = loc.getString(R.string.mini_bar_chapter_format, currentChapterIdx + 1);
        List<Chapter> chapters = currentBook.getChapters();
        if (chapters != null && currentChapterIdx >= 0 && currentChapterIdx < chapters.size()) {
            String rawTitle = chapters.get(currentChapterIdx).getTitle();
            if (rawTitle != null && !rawTitle.trim().isEmpty()) {
                chapTitle = rawTitle.trim();
            }
        }
        final String finalChapTitle = chapTitle;
        final String coverPath = currentBook.getCoverImagePath();
        mainHandler.post(() -> {
            if (ttsMediaPlayer != null) {
                ttsMediaPlayer.updateMetadata(bookTitle, finalChapTitle, coverPath);
            }
        });
    }

    private void runOnTtsExecutor(Runnable r) {
        try {
            if (!ttsExecutor.isShutdown()) {
                ttsExecutor.execute(r);
            }
        } catch (RejectedExecutionException e) {
            Log.w(TAG, "TTS executor da dong, bo qua task: " + e.getMessage());
        }
    }

    private void initTtsEngine() {
        String savedEngine = TtsEngineHelper.getSavedEngine(this);
        runOnTtsExecutor(() -> {
            if (savedEngine != null && !savedEngine.isEmpty()) {
                tts = new TextToSpeech(TtsMediaSessionService.this, TtsMediaSessionService.this, savedEngine);
            } else {
                tts = new TextToSpeech(TtsMediaSessionService.this, TtsMediaSessionService.this);
            }
        });
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            runOnTtsExecutor(this::setupTtsInternal);
        } else {
            Log.e(TAG, "Khoi tao TextToSpeech that bai voi status: " + status);
            ttsReady = false;
        }
    }

    private void setupTtsInternal() {
        if (tts == null) return;

        tts.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build());

        TtsEngineHelper.setVietnameseLanguage(tts);
        tts.setSpeechRate(currentSpeed);
        tts.setPitch(currentPitch);

        // Khoi phuc giong da chon neu co
        String savedVoice = TtsEngineHelper.getSavedVoice(this);
        if (savedVoice != null && !savedVoice.isEmpty()) {
            for (Voice v : TtsEngineHelper.getVietnameseVoices(this, tts)) {
                if (savedVoice.equals(v.getName())) {
                    tts.setVoice(v);
                    break;
                }
            }
        }

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                isPlaying = true;
                playingState.postValue(true);
                syncMediaPlayerState(true);
                parseAndUpdatePosition(utteranceId);
            }

            @Override
            public void onDone(String utteranceId) {
                if (isPlaying) {
                    runOnTtsExecutor(() -> moveToNextSentenceInternal());
                }
            }

            @Deprecated
            @Override
            public void onError(String utteranceId) {
                handleTtsError(utteranceId);
            }

            @Override
            public void onError(String utteranceId, int errorCode) {
                handleTtsError(utteranceId);
            }

            private void handleTtsError(String utteranceId) {
                Log.e(TAG, "Loi khi doc: " + utteranceId);
                isPlaying = false;
                flushListeningSegment();
                playingState.postValue(false);
                syncMediaPlayerState(false);
            }
        });

        ttsReady = true;

        if (isPlaying && currentBook != null) {
            speakCurrentSentenceInternal();
        }
    }

    public void setExternalSessionTracking(boolean active) {
        if (this.externalSessionTracking == active) return;
        this.externalSessionTracking = active;
        if (active) {
            // ReaderActivity dang tu dem thoi gian doc -> xoa tich luy TTS truoc do de tranh tinh trung
            listeningSegmentStartMs = 0L;
            listeningAccumulatedMs = 0L;
            sessionMaxParaDelta = 0;
        } else {
            // Chuyen sang che do nen -> bat dau dem tu thoi diem hien tai neu dang phat
            listeningSegmentStartMs = isPlaying ? System.currentTimeMillis() : 0L;
            sessionStartChapterIdx = currentChapterIdx;
        }
    }

    public void setBookContent(BookContent book) {
        if (book == null) return;
        if (this.currentBook == null || this.currentBook.getBookId() != book.getBookId()) {
            flushListeningSegment();
            saveListeningSessionIfNeeded();
            this.currentBook = book;
            this.currentChapterIdx = 0;
            this.currentParaIdx = 0;
            this.currentSentIdx = 0;
            this.sessionStartChapterIdx = 0;
            this.sessionMaxParaDelta = 0;
        } else {
            // Merge any already-loaded API chapters so we don't lose paragraphs
            if (this.currentBook.getChapters() != null && book.getChapters() != null) {
                List<Chapter> oldList = this.currentBook.getChapters();
                List<Chapter> newList = book.getChapters();
                int minSize = Math.min(oldList.size(), newList.size());
                for (int i = 0; i < minSize; i++) {
                    Chapter newCh = newList.get(i);
                    Chapter oldCh = oldList.get(i);
                    if ((newCh.getParagraphs() == null || newCh.getParagraphs().isEmpty())
                            && oldCh.getParagraphs() != null && !oldCh.getParagraphs().isEmpty()) {
                        newList.set(i, oldCh);
                    }
                }
            }
            this.currentBook = book;
        }
        syncMediaMetadata();
    }

    /**
     * Khoi phuc vi tri da luu co kem Smart Rewind (-1 cau hoac -1 doan) giong Episteme.
     */
    public void restorePosition(int chapterIdx, int paraIdx, int sentIdx, boolean smartRewind) {
        if (currentBook == null || currentBook.getChapters() == null || currentBook.getChapters().isEmpty()) {
            this.currentChapterIdx = Math.max(0, chapterIdx);
            this.currentParaIdx = Math.max(0, paraIdx);
            this.currentSentIdx = Math.max(0, sentIdx);
            return;
        }
        int safeChap = Math.max(0, Math.min(chapterIdx, currentBook.getChapters().size() - 1));
        int safePara = Math.max(0, paraIdx);
        int safeSent = Math.max(0, sentIdx);

        if (smartRewind) {
            if (safeSent > 0) {
                safeSent -= 1;
            } else if (safePara > 0) {
                safePara -= 1;
            }
        }

        List<Paragraph> paras = currentBook.getChapters().get(safeChap).getParagraphs();
        if (paras != null && !paras.isEmpty()) {
            safePara = Math.min(safePara, paras.size() - 1);
        }

        this.currentChapterIdx = safeChap;
        this.currentParaIdx = safePara;
        this.currentSentIdx = safeSent;
        postPositionUpdate(safeChap, safePara, safeSent, "restore");
        syncMediaMetadata();
    }

    public BookContent getCurrentBookContent() {
        return currentBook;
    }

    public boolean hasActiveSession() {
        return currentBook != null;
    }

    public void startReading() {
        if (currentBook == null) return;
        AudiobookPlaybackService.pauseIfActive();

        if (!requestFocus()) {
            Log.w(TAG, "Khong lay duoc AudioFocus khi bat dau TTS");
        }

        pausedByTransientFocus = false;
        isPlaying = true;
        if (listeningSegmentStartMs == 0L) {
            listeningSegmentStartMs = System.currentTimeMillis();
            sessionStartChapterIdx = currentChapterIdx;
        }
        playingState.postValue(true);
        syncMediaPlayerState(true);
        syncMediaMetadata();

        runOnTtsExecutor(() -> {
            if (tts == null) {
                initTtsEngine();
                return;
            }
            if (!ttsReady || currentBook == null) {
                return;
            }
            speakCurrentSentenceInternal();
        });
    }

    public void pauseReading() {
        pausedByTransientFocus = false;
        abandonFocus();
        pauseInternalOnly();
        saveCurrentProgress(true);
        saveListeningSessionIfNeeded();
    }

    private void pauseInternalOnly() {
        isPlaying = false;
        flushListeningSegment();
        playingState.postValue(false);
        syncMediaPlayerState(false);
        runOnTtsExecutor(() -> {
            if (tts != null) {
                tts.stop();
            }
        });
    }

    public void resumeReading() {
        startReading();
    }

    public void stopAndClearSession() {
        cancelSleepTimer();
        pausedByTransientFocus = false;
        abandonFocus();
        isPlaying = false;
        flushListeningSegment();
        saveCurrentProgress(true);
        saveListeningSessionIfNeeded();

        playingState.postValue(false);
        syncMediaPlayerState(false);
        currentPosition.postValue(null);
        currentBook = null;
        currentChapterIdx = 0;
        currentParaIdx = 0;
        currentSentIdx = 0;

        runOnTtsExecutor(() -> {
            if (tts != null) {
                tts.stop();
            }
        });
    }

    public void skipParagraph(int delta) {
        if (currentBook == null || currentBook.getChapters() == null || currentChapterIdx >= currentBook.getChapters().size()) {
            return;
        }
        List<Paragraph> paras = currentBook.getChapters().get(currentChapterIdx).getParagraphs();
        if (paras == null || paras.isEmpty()) return;
        int nextPara = currentParaIdx + delta;
        if (nextPara < 0 && currentChapterIdx > 0) {
            seekTo(currentChapterIdx - 1, 0, 0);
            return;
        }
        if (nextPara >= paras.size() && currentChapterIdx + 1 < currentBook.getChapters().size()) {
            seekTo(currentChapterIdx + 1, 0, 0);
            return;
        }
        nextPara = Math.max(0, Math.min(paras.size() - 1, nextPara));
        seekTo(currentChapterIdx, nextPara, 0);
    }

    public void seekTo(int chapterIdx, int paraIdx, int sentIdx) {
        this.currentChapterIdx = Math.max(0, chapterIdx);
        this.currentParaIdx = Math.max(0, paraIdx);
        this.currentSentIdx = Math.max(0, sentIdx);
        syncMediaMetadata();
        postPositionUpdate(this.currentChapterIdx, this.currentParaIdx, this.currentSentIdx, "seek");
        saveCurrentProgress(true);

        runOnTtsExecutor(() -> {
            if (tts != null) {
                tts.stop();
            }
            if (isPlaying) {
                speakCurrentSentenceInternal();
            }
        });
    }

    public void setSpeed(float speed) {
        this.currentSpeed = Math.max(0.5f, Math.min(2.5f, speed));
        TtsEngineHelper.saveSpeedAndPitch(this, this.currentSpeed, this.currentPitch);
        saveCurrentProgress(true);
        runOnTtsExecutor(() -> {
            if (tts != null && ttsReady) {
                tts.setSpeechRate(currentSpeed);
                if (isPlaying) {
                    tts.stop();
                    speakCurrentSentenceInternal();
                }
            }
        });
    }

    public void setPitch(float pitch) {
        this.currentPitch = Math.max(0.5f, Math.min(2.0f, pitch));
        TtsEngineHelper.saveSpeedAndPitch(this, this.currentSpeed, this.currentPitch);
        saveCurrentProgress(true);
        runOnTtsExecutor(() -> {
            if (tts != null && ttsReady) {
                tts.setPitch(currentPitch);
                if (isPlaying) {
                    tts.stop();
                    speakCurrentSentenceInternal();
                }
            }
        });
    }

    public void setVoice(Voice voice) {
        if (voice == null) return;
        TtsEngineHelper.saveSelectedVoice(this, voice.getName());
        runOnTtsExecutor(() -> {
            if (tts != null && ttsReady) {
                tts.setVoice(voice);
                if (isPlaying) {
                    tts.stop();
                    speakCurrentSentenceInternal();
                }
            }
        });
    }

    public void setEngine(String enginePackage) {
        if (enginePackage == null || enginePackage.isEmpty()) return;
        TtsEngineHelper.saveSelectedEngine(this, enginePackage);

        final int savedChap = currentChapterIdx;
        final int savedPara = currentParaIdx;
        final int savedSent = currentSentIdx;
        final boolean savedPlaying = isPlaying;

        runOnTtsExecutor(() -> {
            if (tts != null) {
                tts.stop();
                tts.shutdown();
            }

            ttsReady = false;
            currentChapterIdx = savedChap;
            currentParaIdx = savedPara;
            currentSentIdx = savedSent;
            isPlaying = savedPlaying;

            tts = new TextToSpeech(TtsMediaSessionService.this, status -> {
                if (status == TextToSpeech.SUCCESS) {
                    runOnTtsExecutor(() -> {
                        setupTtsInternal();
                        if (savedPlaying) {
                            speakCurrentSentenceInternal();
                        }
                    });
                } else {
                    Log.e(TAG, "Loi khoi tao engine moi: " + enginePackage);
                }
            }, enginePackage);
        });
    }

    // === Sleep Timer ===

    public void setSleepTimerMinutes(int minutes) {
        cancelSleepTimer();
        if (minutes <= 0) return;
        long delayMs = minutes * 60_000L;
        long endTime = System.currentTimeMillis() + delayMs;
        sleepTimerEndMs.postValue(endTime);
        sleepTimerRunnable = () -> {
            pauseReading();
            sleepTimerEndMs.postValue(0L);
        };
        mainHandler.postDelayed(sleepTimerRunnable, delayMs);
    }

    public void cancelSleepTimer() {
        if (sleepTimerRunnable != null) {
            mainHandler.removeCallbacks(sleepTimerRunnable);
            sleepTimerRunnable = null;
        }
        sleepTimerEndMs.postValue(0L);
    }

    public TextToSpeech getTtsInstance() {
        return tts;
    }

    private boolean requestFocus() {
        if (audioManager == null || audioFocusRequest == null) return true;
        int res = audioManager.requestAudioFocus(audioFocusRequest);
        hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        return hasAudioFocus;
    }

    private void abandonFocus() {
        if (audioManager != null && audioFocusRequest != null && hasAudioFocus) {
            audioManager.abandonAudioFocusRequest(audioFocusRequest);
            hasAudioFocus = false;
        }
    }

    private String prepareTextForSpeech(String rawText) {
        int bookId = currentBook != null ? currentBook.getBookId() : 0;
        List<TtsPronunciationStore.Rule> rules = TtsPronunciationStore.loadRulesForBook(this, bookId);
        return TtsPronunciationStore.applyRules(rawText, rules);
    }

    private void speakCurrentSentenceInternal() {
        if (currentBook == null || tts == null || !ttsReady) return;

        List<Chapter> chapters = currentBook.getChapters();
        if (chapters == null || chapters.isEmpty() || currentChapterIdx >= chapters.size()) {
            pauseReading();
            return;
        }

        Chapter chapter = chapters.get(currentChapterIdx);
        List<Paragraph> paragraphs = chapter.getParagraphs();

        // Neu chuong API chua co noi dung -> tai dong bo/bat dong bo ngay
        if ((paragraphs == null || paragraphs.isEmpty()) && currentBook.getBookId() > 0) {
            prefetchChapterAsync(currentBook.getBookId(), currentChapterIdx, true);
            return;
        }

        if (paragraphs == null || paragraphs.isEmpty() || currentParaIdx >= paragraphs.size()) {
            if (currentChapterIdx + 1 < chapters.size()) {
                currentChapterIdx++;
                currentParaIdx = 0;
                currentSentIdx = 0;
                syncMediaMetadata();
                speakCurrentSentenceInternal();
            } else {
                pauseReading();
            }
            return;
        }

        // Prefetch chuong ke tiep khi doc qua 75% chuong hien tai (cho sach API)
        if (currentBook.getBookId() > 0
                && currentChapterIdx + 1 < chapters.size()
                && currentParaIdx >= Math.max(0, (paragraphs.size() * 3) / 4)) {
            Chapter nextChap = chapters.get(currentChapterIdx + 1);
            if (nextChap.getParagraphs() == null || nextChap.getParagraphs().isEmpty()) {
                prefetchChapterAsync(currentBook.getBookId(), currentChapterIdx + 1, false);
            }
        }

        Paragraph para = paragraphs.get(currentParaIdx);
        if (para == null || "image".equals(para.getParagraphType()) || "divider".equals(para.getParagraphType())
                || para.getFullText() == null || para.getFullText().trim().isEmpty()) {
            currentParaIdx++;
            currentSentIdx = 0;
            speakCurrentSentenceInternal();
            return;
        }

        List<Sentence> sentences = para.getSentences();
        if (sentences == null || sentences.isEmpty()) {
            sentences = new ArrayList<>();
            String fullText = para.getFullText();
            sentences.add(new Sentence(0, fullText, 0, fullText.length()));
            para.setSentences(sentences);
        }

        if (currentSentIdx >= sentences.size()) {
            currentParaIdx++;
            currentSentIdx = 0;
            speakCurrentSentenceInternal();
            return;
        }

        Sentence sentence = sentences.get(currentSentIdx);
        String utteranceId = "chap_" + currentChapterIdx
                + "_para_" + currentParaIdx
                + "_sent_" + currentSentIdx;

        tts.setSpeechRate(currentSpeed);
        tts.setPitch(currentPitch);
        Bundle params = new Bundle();
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId);

        String spoken = prepareTextForSpeech(sentence.getText());
        int result = tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, params, utteranceId);
        if (result == TextToSpeech.ERROR) {
            Log.e(TAG, "Loi tts.speak voi cau: " + spoken);
        } else {
            preQueueNextSentence(sentences);
        }
    }

    private void prefetchChapterAsync(int bookId, int targetChapterIdx, boolean speakWhenReady) {
        if (speakWhenReady) {
            waitingForChapterIdx = targetChapterIdx;
            loadingChapterState.postValue(true);
        }
        if (prefetchingChapterIdx == targetChapterIdx) {
            return;
        }
        prefetchingChapterIdx = targetChapterIdx;

        AppExecutors.getInstance().io().execute(() -> {
            try {
                Response<ChapterContentResponse> res = ApiClient.getApiService()
                        .getChapterContent(bookId, targetChapterIdx + 1)
                        .execute();
                if (res.isSuccessful() && res.body() != null && res.body().isSuccess() && res.body().getData() != null) {
                    String title = currentBook != null ? currentBook.getTitle() : "";
                    BookContent parsed = ApiChapterParser.parseChapter(
                            TtsMediaSessionService.this, bookId, title, targetChapterIdx, res.body().getData());
                    Chapter parsedChapter = (parsed.getChapters() != null && !parsed.getChapters().isEmpty())
                            ? parsed.getChapters().get(0) : null;
                    if (parsedChapter != null && currentBook != null && currentBook.getBookId() == bookId) {
                        List<Chapter> chapters = currentBook.getChapters();
                        if (chapters != null && targetChapterIdx < chapters.size()) {
                            parsedChapter.setChapterIndex(targetChapterIdx);
                            chapters.set(targetChapterIdx, parsedChapter);
                        }
                        if (speakWhenReady && waitingForChapterIdx == targetChapterIdx && isPlaying) {
                            waitingForChapterIdx = -1;
                            loadingChapterState.postValue(false);
                            runOnTtsExecutor(() -> {
                                currentChapterIdx = targetChapterIdx;
                                currentParaIdx = 0;
                                currentSentIdx = 0;
                                syncMediaMetadata();
                                speakCurrentSentenceInternal();
                            });
                        }
                    }
                } else if (speakWhenReady && waitingForChapterIdx == targetChapterIdx) {
                    loadingChapterState.postValue(false);
                    pauseReading();
                }
            } catch (Exception e) {
                Log.w(TAG, "Loi prefetch chuong " + (targetChapterIdx + 1) + ": " + e.getMessage());
                if (speakWhenReady && waitingForChapterIdx == targetChapterIdx) {
                    loadingChapterState.postValue(false);
                    pauseReading();
                }
            } finally {
                if (prefetchingChapterIdx == targetChapterIdx) {
                    prefetchingChapterIdx = -1;
                }
            }
        });
    }

    private void preQueueNextSentence(List<Sentence> currentSentences) {
        if (tts == null || !ttsReady) return;

        int nextSent = currentSentIdx + 1;
        int nextPara = currentParaIdx;
        int nextChap = currentChapterIdx;
        List<Sentence> targetSentences = currentSentences;

        if (nextSent >= targetSentences.size()) {
            nextPara++;
            nextSent = 0;
            List<Chapter> chapters = currentBook.getChapters();
            if (chapters != null && nextChap < chapters.size()) {
                List<Paragraph> paras = chapters.get(nextChap).getParagraphs();
                if (paras != null && nextPara < paras.size()) {
                    Paragraph nextP = paras.get(nextPara);
                    if (nextP == null || "image".equals(nextP.getParagraphType()) || "divider".equals(nextP.getParagraphType())) {
                        return;
                    }
                    targetSentences = nextP.getSentences();
                } else {
                    nextChap++;
                    nextPara = 0;
                    if (nextChap < chapters.size()) {
                        List<Paragraph> nextChapParas = chapters.get(nextChap).getParagraphs();
                        if (nextChapParas != null && !nextChapParas.isEmpty()) {
                            Paragraph firstP = nextChapParas.get(0);
                            if (firstP != null && !"image".equals(firstP.getParagraphType()) && !"divider".equals(firstP.getParagraphType())) {
                                targetSentences = firstP.getSentences();
                            } else {
                                return;
                            }
                        } else {
                            return;
                        }
                    } else {
                        return;
                    }
                }
            }
        }

        if (targetSentences != null && nextSent < targetSentences.size()) {
            Sentence nextSentence = targetSentences.get(nextSent);
            String nextUtteranceId = "chap_" + nextChap + "_para_" + nextPara + "_sent_" + nextSent;
            Bundle params = new Bundle();
            params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, nextUtteranceId);
            String spoken = prepareTextForSpeech(nextSentence.getText());
            tts.speak(spoken, TextToSpeech.QUEUE_ADD, params, nextUtteranceId);
        }
    }

    private void moveToNextSentenceInternal() {
        if (!isPlaying || currentBook == null) return;
        currentSentIdx++;
        sessionMaxParaDelta++;
        speakCurrentSentenceInternal();
    }

    private void parseAndUpdatePosition(String utteranceId) {
        try {
            String[] parts = utteranceId.split("_");
            if (parts.length >= 6) {
                int chapIdx = Integer.parseInt(parts[1]);
                int paraIdx = Integer.parseInt(parts[3]);
                int sentIdx = Integer.parseInt(parts[5]);
                boolean chapterChanged = (chapIdx != this.currentChapterIdx);
                this.currentChapterIdx = chapIdx;
                this.currentParaIdx = paraIdx;
                this.currentSentIdx = sentIdx;
                if (chapterChanged) {
                    syncMediaMetadata();
                }
                postPositionUpdate(chapIdx, paraIdx, sentIdx, utteranceId);
                saveCurrentProgress(false);
            }
        } catch (NumberFormatException e) {
            Log.w(TAG, "Khong the parse utteranceId: " + utteranceId);
        }
    }

    private void postPositionUpdate(int chapIdx, int paraIdx, int sentIdx, String utteranceId) {
        int bookId = currentBook != null ? currentBook.getBookId() : 0;
        String bookTitle = currentBook != null && currentBook.getTitle() != null ? currentBook.getTitle() : "";
        int totalChapters = currentBook != null ? Math.max(1, currentBook.getTotalChapters()) : 1;
        String chapTitle = LanguageManager.getLocalizedContext(this)
                .getString(R.string.mini_bar_chapter_format, chapIdx + 1);
        int totalParas = 1;
        if (currentBook != null && currentBook.getChapters() != null && chapIdx >= 0 && chapIdx < currentBook.getChapters().size()) {
            Chapter ch = currentBook.getChapters().get(chapIdx);
            if (ch.getTitle() != null && !ch.getTitle().trim().isEmpty()) {
                chapTitle = ch.getTitle().trim();
            }
            if (ch.getParagraphs() != null && !ch.getParagraphs().isEmpty()) {
                totalParas = ch.getParagraphs().size();
            }
        }
        currentPosition.postValue(new TtsPosition(
                bookId,
                bookTitle,
                chapTitle,
                chapIdx,
                paraIdx,
                sentIdx,
                totalParas,
                totalChapters,
                utteranceId
        ));
    }

    private void saveCurrentProgress(boolean force) {
        if (currentBook == null || currentBook.getBookId() == 0) return;
        long now = System.currentTimeMillis();
        if (!force && (now - lastProgressSavedAtMs < SAVE_PROGRESS_INTERVAL_MS)) {
            return;
        }
        lastProgressSavedAtMs = now;
        ReadingProgress progress = new ReadingProgress();
        progress.setBookId(currentBook.getBookId());
        progress.setChapterIndex(currentChapterIdx);
        progress.setParagraphIndex(currentParaIdx);
        progress.setSentenceIndex(currentSentIdx);
        progress.setTtsSpeed(currentSpeed);
        progress.setTtsPitch(currentPitch);
        BookRepository.getInstance(this).saveProgress(progress);
    }

    private void flushListeningSegment() {
        if (listeningSegmentStartMs > 0L) {
            long delta = System.currentTimeMillis() - listeningSegmentStartMs;
            if (delta > 0L) {
                listeningAccumulatedMs += delta;
            }
            listeningSegmentStartMs = 0L;
        }
    }

    private void saveListeningSessionIfNeeded() {
        if (externalSessionTracking || currentBook == null || currentBook.getBookId() == 0) {
            listeningAccumulatedMs = 0L;
            return;
        }
        if (listeningAccumulatedMs >= MIN_LISTENING_SESSION_MS) {
            int chaptersCount = Math.max(1, Math.abs(currentChapterIdx - sessionStartChapterIdx) + 1);
            int parasCount = Math.max(1, sessionMaxParaDelta);
            BookRepository.getInstance(this).saveReadingSession(
                    currentBook.getBookId(),
                    chaptersCount,
                    parasCount,
                    listeningAccumulatedMs
            );
        }
        listeningAccumulatedMs = 0L;
        sessionMaxParaDelta = 0;
    }

    public int getCurrentChapterIdx() { return currentChapterIdx; }
    public int getCurrentParaIdx() { return currentParaIdx; }
    public int getCurrentSentIdx() { return currentSentIdx; }
    public float getCurrentSpeed() { return currentSpeed; }
    public float getCurrentPitch() { return currentPitch; }
    public boolean isCurrentlyPlaying() { return isPlaying; }

    @Nullable
    @Override
    public MediaSession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onDestroy() {
        cancelSleepTimer();
        abandonFocus();
        flushListeningSegment();
        saveCurrentProgress(true);
        saveListeningSessionIfNeeded();
        try {
            unregisterReceiver(noisyReceiver);
        } catch (Exception ignored) {
        }
        runOnTtsExecutor(() -> {
            if (tts != null) {
                tts.stop();
                tts.shutdown();
            }
        });
        ttsExecutor.shutdown();
        if (mediaSession != null) {
            mediaSession.release();
        }
        instance = null;
        super.onDestroy();
    }
}
