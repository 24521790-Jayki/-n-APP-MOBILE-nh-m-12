package com.example.group12.service;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.util.TtsEngineHelper;
import com.example.group12.util.TtsPronunciationStore;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

// Media3 Service boc Android TextToSpeech
// Quan ly phat giong noi chay nen, MediaSession lock-screen/headset controls, Sleep Timer va Pronunciation rules
public class TtsMediaSessionService extends MediaSessionService
        implements TextToSpeech.OnInitListener {

    private static final String TAG = "TtsMediaService";

    private static TtsMediaSessionService instance;

    private MediaSession mediaSession;
    private TtsMediaPlayer ttsMediaPlayer;
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;

    private final ExecutorService ttsExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private BookContent currentBook;
    private int currentChapterIdx = 0;
    private int currentParaIdx = 0;
    private int currentSentIdx = 0;
    private float currentSpeed = 1.0f;
    private volatile boolean isPlaying = false;

    // Sleep timer state
    private Runnable sleepTimerRunnable;
    private static final MutableLiveData<Long> sleepTimerEndMs = new MutableLiveData<>(0L);

    private static final MutableLiveData<TtsPosition> currentPosition = new MutableLiveData<>();
    private static final MutableLiveData<Boolean> playingState = new MutableLiveData<>(false);

    public static class TtsPosition {
        public final int chapterIndex;
        public final int paragraphIndex;
        public final int sentenceIndex;
        public final String utteranceId;

        public TtsPosition(int chapterIndex, int paragraphIndex,
                           int sentenceIndex, String utteranceId) {
            this.chapterIndex = chapterIndex;
            this.paragraphIndex = paragraphIndex;
            this.sentenceIndex = sentenceIndex;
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

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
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
        });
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
        runOnTtsExecutor(() -> tts = new TextToSpeech(TtsMediaSessionService.this, TtsMediaSessionService.this));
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

        TtsEngineHelper.setVietnameseLanguage(tts);
        tts.setSpeechRate(currentSpeed);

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
                playingState.postValue(false);
                syncMediaPlayerState(false);
            }
        });

        ttsReady = true;

        if (isPlaying && currentBook != null) {
            speakCurrentSentenceInternal();
        }
    }

    public void setBookContent(BookContent book) {
        if (book == null) return;
        if (this.currentBook == null || this.currentBook.getBookId() != book.getBookId()) {
            this.currentBook = book;
            this.currentChapterIdx = 0;
            this.currentParaIdx = 0;
            this.currentSentIdx = 0;
        } else {
            this.currentBook = book;
        }
    }

    public void startReading() {
        isPlaying = true;
        playingState.postValue(true);
        syncMediaPlayerState(true);

        runOnTtsExecutor(() -> {
            if (tts == null || !ttsReady) {
                initTtsEngine();
                return;
            }
            if (currentBook == null) return;
            speakCurrentSentenceInternal();
        });
    }

    public void pauseReading() {
        isPlaying = false;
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

    public void skipParagraph(int delta) {
        if (currentBook == null || currentBook.getChapters() == null || currentChapterIdx >= currentBook.getChapters().size()) {
            return;
        }
        List<Paragraph> paras = currentBook.getChapters().get(currentChapterIdx).getParagraphs();
        if (paras == null || paras.isEmpty()) return;
        int nextPara = Math.max(0, Math.min(paras.size() - 1, currentParaIdx + delta));
        seekTo(currentChapterIdx, nextPara, 0);
    }

    public void seekTo(int chapterIdx, int paraIdx, int sentIdx) {
        this.currentChapterIdx = chapterIdx;
        this.currentParaIdx = paraIdx;
        this.currentSentIdx = sentIdx;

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
        this.currentSpeed = speed;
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

    public void setVoice(Voice voice) {
        if (voice == null) return;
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

    private String prepareTextForSpeech(String rawText) {
        List<TtsPronunciationStore.Rule> rules = TtsPronunciationStore.loadRules(this);
        return TtsPronunciationStore.applyRules(rawText, rules);
    }

    private void speakCurrentSentenceInternal() {
        if (currentBook == null || tts == null || !ttsReady) return;

        List<Chapter> chapters = currentBook.getChapters();
        if (chapters == null || chapters.isEmpty() || currentChapterIdx >= chapters.size()) {
            isPlaying = false;
            playingState.postValue(false);
            syncMediaPlayerState(false);
            return;
        }

        Chapter chapter = chapters.get(currentChapterIdx);
        List<Paragraph> paragraphs = chapter.getParagraphs();
        if (paragraphs == null || paragraphs.isEmpty() || currentParaIdx >= paragraphs.size()) {
            currentChapterIdx++;
            currentParaIdx = 0;
            currentSentIdx = 0;
            speakCurrentSentenceInternal();
            return;
        }

        Paragraph para = paragraphs.get(currentParaIdx);
        // Skip non-text blocks (images, scene dividers) automatically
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
                    targetSentences = paras.get(nextPara).getSentences();
                } else {
                    nextChap++;
                    nextPara = 0;
                    if (nextChap < chapters.size()) {
                        List<Paragraph> nextChapParas = chapters.get(nextChap).getParagraphs();
                        if (nextChapParas != null && !nextChapParas.isEmpty()) {
                            targetSentences = nextChapParas.get(0).getSentences();
                        }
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
        speakCurrentSentenceInternal();
    }

    private void parseAndUpdatePosition(String utteranceId) {
        try {
            String[] parts = utteranceId.split("_");
            if (parts.length >= 6) {
                int chapIdx = Integer.parseInt(parts[1]);
                int paraIdx = Integer.parseInt(parts[3]);
                int sentIdx = Integer.parseInt(parts[5]);
                this.currentChapterIdx = chapIdx;
                this.currentParaIdx = paraIdx;
                this.currentSentIdx = sentIdx;
                currentPosition.postValue(
                        new TtsPosition(chapIdx, paraIdx, sentIdx, utteranceId));
            }
        } catch (NumberFormatException e) {
            Log.w(TAG, "Khong the parse utteranceId: " + utteranceId);
        }
    }

    public int getCurrentChapterIdx() { return currentChapterIdx; }
    public int getCurrentParaIdx() { return currentParaIdx; }
    public int getCurrentSentIdx() { return currentSentIdx; }
    public float getCurrentSpeed() { return currentSpeed; }
    public boolean isCurrentlyPlaying() { return isPlaying; }

    @Nullable
    @Override
    public MediaSession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onDestroy() {
        cancelSleepTimer();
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
