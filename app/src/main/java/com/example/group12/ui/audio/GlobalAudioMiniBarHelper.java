package com.example.group12.ui.audio;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.group12.AudioPlayerActivity;
import com.example.group12.R;
import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.service.AudiobookPlaybackService;
import com.example.group12.service.TtsMediaSessionService;
import com.example.group12.util.LanguageManager;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Dong bo thanh Mini Audio Bar toan cuc tren DashboardActivity va LibraryActivity
 * cho ca 2 che do: Sach noi TTS va File Audio ExoPlayer.
 */
public final class GlobalAudioMiniBarHelper {

    private final AppCompatActivity activity;
    private final View cardMiniBar;
    private final ProgressBar progressMiniAudio;
    private final TextView tvMiniInitial;
    private final ImageView ivMiniCover;
    private final TextView tvMiniTitle;
    private final TextView tvMiniSubtitle;
    private final ImageButton btnMiniPrev;
    private final ImageButton btnMiniPlayPause;
    private final ImageButton btnMiniNext;
    private final ImageButton btnMiniClose;

    private AudiobookPlaybackService.AudioState latestAudioState;
    private TtsMediaSessionService.TtsPosition latestTtsPos;
    private boolean latestTtsPlaying = false;
    private boolean preferAudioFile = false;
    private long lastAudioIdSeen = -1L;
    private String lastRenderedCover = null;

    private GlobalAudioMiniBarHelper(AppCompatActivity activity, View rootView) {
        this.activity = activity;
        this.cardMiniBar = rootView.findViewById(R.id.cardGlobalAudioMiniBar);
        this.progressMiniAudio = rootView.findViewById(R.id.progressMiniAudio);
        this.tvMiniInitial = rootView.findViewById(R.id.tvMiniInitial);
        this.ivMiniCover = rootView.findViewById(R.id.ivMiniCover);
        this.tvMiniTitle = rootView.findViewById(R.id.tvMiniTitle);
        this.tvMiniSubtitle = rootView.findViewById(R.id.tvMiniSubtitle);
        this.btnMiniPrev = rootView.findViewById(R.id.btnMiniPrev);
        this.btnMiniPlayPause = rootView.findViewById(R.id.btnMiniPlayPause);
        this.btnMiniNext = rootView.findViewById(R.id.btnMiniNext);
        this.btnMiniClose = rootView.findViewById(R.id.btnMiniClose);
    }

    public static void attach(AppCompatActivity activity, View rootView) {
        if (activity == null || rootView == null) return;
        View card = rootView.findViewById(R.id.cardGlobalAudioMiniBar);
        if (card == null) return;
        GlobalAudioMiniBarHelper helper = new GlobalAudioMiniBarHelper(activity, rootView);
        helper.bind();
    }

    private void bind() {
        AudiobookPlaybackService.getAudioStateLive().observe(activity, state -> {
            latestAudioState = state;
            if (state != null && state.isActive) {
                if (state.isPlaying || state.audiobookId != lastAudioIdSeen) {
                    preferAudioFile = true;
                }
                lastAudioIdSeen = state.audiobookId;
            } else {
                lastAudioIdSeen = -1L;
                preferAudioFile = false;
            }
            render();
        });

        TtsMediaSessionService.getPlayingStateLive().observe(activity, isPlaying -> {
            latestTtsPlaying = Boolean.TRUE.equals(isPlaying);
            if (latestTtsPlaying) {
                preferAudioFile = false;
            }
            render();
        });

        TtsMediaSessionService.getCurrentPositionLive().observe(activity, pos -> {
            latestTtsPos = pos;
            if (pos != null && latestTtsPlaying) {
                preferAudioFile = false;
            }
            render();
        });

        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onResume(@NonNull LifecycleOwner owner) {
                render();
            }
        });

        render();
    }

    private void render() {
        if (activity.isFinishing() || activity.isDestroyed() || cardMiniBar == null) return;

        AudiobookPlaybackService audioSvc = AudiobookPlaybackService.getInstance();
        TtsMediaSessionService ttsSvc = TtsMediaSessionService.getInstance();

        boolean audioActive = (latestAudioState != null && latestAudioState.isActive)
                || (audioSvc != null && audioSvc.hasActiveMedia());
        boolean audioPlaying = (latestAudioState != null && latestAudioState.isPlaying)
                || (audioSvc != null && audioSvc.isCurrentlyPlaying());

        boolean ttsActive = (ttsSvc != null && ttsSvc.hasActiveSession())
                || (latestTtsPos != null && latestTtsPos.bookId != 0);
        boolean ttsPlaying = latestTtsPlaying || (ttsSvc != null && ttsSvc.isCurrentlyPlaying());

        if (!audioActive && !ttsActive) {
            cardMiniBar.setVisibility(View.GONE);
            return;
        }

        boolean useAudioFile;
        if (audioPlaying && !ttsPlaying) {
            useAudioFile = true;
        } else if (ttsPlaying && !audioPlaying) {
            useAudioFile = false;
        } else if (audioActive && !ttsActive) {
            useAudioFile = true;
        } else if (ttsActive && !audioActive) {
            useAudioFile = false;
        } else {
            useAudioFile = preferAudioFile;
        }

        if (useAudioFile) {
            renderAudioFileMode(audioSvc);
        } else {
            renderTtsMode(ttsSvc);
        }
    }

    private void renderAudioFileMode(@Nullable AudiobookPlaybackService audioSvc) {
        AudiobookPlaybackService.AudioState state = latestAudioState;
        if ((state == null || !state.isActive) && audioSvc != null && audioSvc.getCurrentEntity() != null) {
            state = AudiobookPlaybackService.getAudioStateLive().getValue();
        }
        if (state == null || !state.isActive) {
            cardMiniBar.setVisibility(View.GONE);
            return;
        }

        final AudiobookPlaybackService.AudioState activeState = state;
        cardMiniBar.setVisibility(View.VISIBLE);

        android.content.Context loc = LanguageManager.getLocalizedContext(activity);
        String title = !activeState.title.isEmpty()
                ? activeState.title
                : loc.getString(R.string.mini_bar_audio_title_fallback);
        tvMiniTitle.setText(title);
        String statusText = loc.getString(activeState.isPlaying
                ? R.string.mini_bar_audio_playing
                : R.string.mini_bar_audio_paused);
        tvMiniSubtitle.setText(String.format(
                Locale.US,
                "%s • %s / %s",
                statusText,
                formatDurationMs(activeState.positionMs),
                formatDurationMs(activeState.durationMs)
        ));

        int progress = activeState.durationMs > 0
                ? (int) Math.min(1000L, Math.max(0L, (activeState.positionMs * 1000L) / activeState.durationMs))
                : 0;
        progressMiniAudio.setProgress(progress);

        bindCover(activeState.coverPath, title);

        btnMiniPrev.setImageResource(R.drawable.ic_replay_15);
        btnMiniNext.setImageResource(R.drawable.ic_forward_15);
        btnMiniPlayPause.setImageResource(activeState.isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);

        btnMiniPrev.setOnClickListener(v -> {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc != null) svc.seekByMs(-15_000L);
        });
        btnMiniPlayPause.setOnClickListener(v -> {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc != null) svc.togglePlayPause();
        });
        btnMiniNext.setOnClickListener(v -> {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc != null) svc.seekByMs(30_000L);
        });
        btnMiniClose.setOnClickListener(v -> {
            AudiobookPlaybackService svc = AudiobookPlaybackService.getInstance();
            if (svc != null) svc.stopAndClear();
            cardMiniBar.setVisibility(View.GONE);
        });

        cardMiniBar.setOnClickListener(v -> {
            Intent intent = new Intent(activity, AudioPlayerActivity.class);
            intent.putExtra(AudioPlayerActivity.EXTRA_AUDIOBOOK_ID, activeState.audiobookId);
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_TITLE, title);
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_AUTHOR, activeState.author);
            activity.startActivity(intent);
        });
    }

    private void renderTtsMode(@Nullable TtsMediaSessionService ttsSvc) {
        BookContent book = ttsSvc != null ? ttsSvc.getCurrentBookContent() : null;
        TtsMediaSessionService.TtsPosition pos = latestTtsPos;

        int bookId = book != null ? book.getBookId() : (pos != null ? pos.bookId : 0);
        if (bookId == 0 && book == null) {
            cardMiniBar.setVisibility(View.GONE);
            return;
        }

        android.content.Context loc = LanguageManager.getLocalizedContext(activity);
        String title = "";
        if (book != null && book.getTitle() != null && !book.getTitle().trim().isEmpty()) {
            title = book.getTitle().trim();
        } else if (pos != null && !pos.bookTitle.isEmpty()) {
            title = pos.bookTitle;
        } else {
            title = loc.getString(R.string.mini_bar_tts_title_fallback);
        }

        String author = book != null && book.getAuthor() != null ? book.getAuthor() : "";
        String coverPath = book != null ? book.getCoverImagePath() : null;

        int chapIdx = ttsSvc != null ? ttsSvc.getCurrentChapterIdx() : (pos != null ? pos.chapterIndex : 0);
        int paraIdx = ttsSvc != null ? ttsSvc.getCurrentParaIdx() : (pos != null ? pos.paragraphIndex : 0);
        int sentIdx = ttsSvc != null ? ttsSvc.getCurrentSentIdx() : (pos != null ? pos.sentenceIndex : 0);
        int totalParas = pos != null ? Math.max(1, pos.totalParagraphs) : 1;
        String chapTitle = (pos != null && !pos.chapterTitle.isEmpty())
                ? pos.chapterTitle
                : loc.getString(R.string.mini_bar_chapter_format, chapIdx + 1);

        if (book != null && book.getChapters() != null && chapIdx >= 0 && chapIdx < book.getChapters().size()) {
            Chapter ch = book.getChapters().get(chapIdx);
            if (ch.getTitle() != null && !ch.getTitle().trim().isEmpty()) {
                chapTitle = ch.getTitle().trim();
            }
            List<?> paras = ch.getParagraphs();
            if (paras != null && !paras.isEmpty()) {
                totalParas = paras.size();
            }
        }

        boolean playing = latestTtsPlaying || (ttsSvc != null && ttsSvc.isCurrentlyPlaying());
        String statusText = loc.getString(playing
                ? R.string.mini_bar_tts_playing
                : R.string.mini_bar_tts_paused);
        tvMiniTitle.setText(title);
        tvMiniSubtitle.setText(String.format(
                Locale.US,
                "%s • %s (%d/%d)",
                statusText,
                chapTitle,
                Math.min(paraIdx + 1, totalParas),
                totalParas
        ));

        int progress = Math.min(1000, Math.max(0, Math.round(((paraIdx + 1) * 1000f) / Math.max(1, totalParas))));
        progressMiniAudio.setProgress(progress);

        bindCover(coverPath, title);

        btnMiniPrev.setImageResource(R.drawable.ic_skip_previous);
        btnMiniNext.setImageResource(R.drawable.ic_skip_next);
        btnMiniPlayPause.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);

        btnMiniPrev.setOnClickListener(v -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc != null) svc.skipParagraph(-1);
        });
        btnMiniPlayPause.setOnClickListener(v -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc == null) return;
            if (svc.isCurrentlyPlaying()) {
                svc.pauseReading();
            } else {
                svc.resumeReading();
            }
        });
        btnMiniNext.setOnClickListener(v -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc != null) svc.skipParagraph(1);
        });
        btnMiniClose.setOnClickListener(v -> {
            TtsMediaSessionService svc = TtsMediaSessionService.getInstance();
            if (svc != null) svc.stopAndClearSession();
            cardMiniBar.setVisibility(View.GONE);
        });

        final int fBookId = bookId;
        final String fTitle = title;
        final String fAuthor = author;
        final int fChapIdx = chapIdx;
        final int fParaIdx = paraIdx;
        final int fSentIdx = sentIdx;
        cardMiniBar.setOnClickListener(v -> {
            Intent intent = new Intent(activity, AudioPlayerActivity.class);
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_ID, fBookId);
            intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_TITLE, fTitle);
            if (!fAuthor.isEmpty()) {
                intent.putExtra(AudioPlayerActivity.EXTRA_BOOK_AUTHOR, fAuthor);
            }
            intent.putExtra(AudioPlayerActivity.EXTRA_CHAPTER_NUMBER, fChapIdx + 1);
            intent.putExtra(AudioPlayerActivity.EXTRA_PARAGRAPH_INDEX, fParaIdx);
            intent.putExtra(AudioPlayerActivity.EXTRA_SENTENCE_INDEX, fSentIdx);
            activity.startActivity(intent);
        });

        cardMiniBar.setVisibility(View.VISIBLE);
    }

    private void bindCover(String coverPath, String title) {
        String trimmed = title != null ? title.trim() : "";
        tvMiniInitial.setText(trimmed.isEmpty()
                ? "AU"
                : trimmed.substring(0, Math.min(2, trimmed.length())).toUpperCase(Locale.getDefault()));

        if (coverPath == null || coverPath.trim().isEmpty()) {
            lastRenderedCover = null;
            ivMiniCover.setVisibility(View.GONE);
            tvMiniInitial.setVisibility(View.VISIBLE);
            return;
        }
        if (coverPath.equals(lastRenderedCover) && ivMiniCover.getVisibility() == View.VISIBLE) {
            return;
        }
        lastRenderedCover = coverPath;
        Object model = coverPath.startsWith("http") ? coverPath : new File(coverPath);
        ivMiniCover.setVisibility(View.VISIBLE);
        Glide.with(ivMiniCover)
                .load(model)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object m, Target<Drawable> t, boolean isFirst) {
                        ivMiniCover.setVisibility(View.GONE);
                        tvMiniInitial.setVisibility(View.VISIBLE);
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable r, Object m, Target<Drawable> t, DataSource ds, boolean isFirst) {
                        ivMiniCover.setVisibility(View.VISIBLE);
                        tvMiniInitial.setVisibility(View.GONE);
                        return false;
                    }
                })
                .into(ivMiniCover);
    }

    private static String formatDurationMs(long ms) {
        if (ms <= 0L) return "0:00";
        long totalSec = ms / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%d:%02d", m, s);
    }
}
