package com.example.group12.service;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

import com.example.group12.R;
import com.example.group12.db.AppDatabase;
import com.example.group12.db.entity.LocalAudiobookEntity;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.LanguageManager;

import java.io.File;

/**
 * Media3 ExoPlayer service cho file sach noi audio thuc te (.mp3, .m4a, .m4b, .ogg).
 * Ho tro phat nen, man hinh khoa, AudioFocus, BecomingNoisy, tua -15s/+30s, toc do, hen gio tat va luu vi tri Room.
 */
public class AudiobookPlaybackService extends MediaSessionService {

    private static final String TAG = "AudiobookPlaybackSvc";
    private static final long SMART_REWIND_MS = 10_000L;
    private static final long SAVE_INTERVAL_MS = 5_000L;
    private static final long MIN_SESSION_MS = 30_000L;

    private static AudiobookPlaybackService instance;
    private static final MutableLiveData<AudioState> audioStateLive = new MutableLiveData<>(new AudioState());
    private static final MutableLiveData<String> errorEventLive = new MutableLiveData<>();

    public static class AudioState {
        public final boolean isActive;
        public final long audiobookId;
        public final String title;
        public final String author;
        public final String coverPath;
        public final String format;
        public final boolean isPlaying;
        public final long positionMs;
        public final long durationMs;
        public final float speed;
        public final long sleepTimerEndMs;

        public AudioState() {
            this(false, -1L, "", "", null, "", false, 0L, 0L, 1.0f, 0L);
        }

        public AudioState(
                boolean isActive,
                long audiobookId,
                String title,
                String author,
                String coverPath,
                String format,
                boolean isPlaying,
                long positionMs,
                long durationMs,
                float speed,
                long sleepTimerEndMs
        ) {
            this.isActive = isActive;
            this.audiobookId = audiobookId;
            this.title = title != null ? title : "";
            this.author = author != null ? author : "";
            this.coverPath = coverPath;
            this.format = format != null ? format : "";
            this.isPlaying = isPlaying;
            this.positionMs = Math.max(0L, positionMs);
            this.durationMs = Math.max(0L, durationMs);
            this.speed = speed > 0f ? speed : 1.0f;
            this.sleepTimerEndMs = sleepTimerEndMs;
        }
    }

    private ExoPlayer player;
    private MediaSession mediaSession;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LocalAudiobookEntity currentEntity;
    private float currentSpeed = 1.0f;
    private long sleepTimerEndMs = 0L;
    private Runnable sleepTimerRunnable;
    private long lastSavedDbAtMs = 0L;

    // Theo doi thoi gian nghe >= 30s
    private long listeningSegmentStartMs = 0L;
    private long listeningAccumulatedMs = 0L;

    private final Runnable progressPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && currentEntity != null) {
                emitState();
                long now = System.currentTimeMillis();
                if (player.isPlaying() && (now - lastSavedDbAtMs >= SAVE_INTERVAL_MS)) {
                    persistPositionToDb();
                    lastSavedDbAtMs = now;
                }
                if (player.isPlaying()) {
                    mainHandler.postDelayed(this, 500L);
                }
            }
        }
    };

    public static AudiobookPlaybackService getInstance() {
        return instance;
    }

    public static LiveData<AudioState> getAudioStateLive() {
        return audioStateLive;
    }

    public static LiveData<String> getErrorEventLive() {
        return errorEventLive;
    }

    public static void pauseIfActive() {
        AudiobookPlaybackService svc = instance;
        if (svc != null && svc.isCurrentlyPlaying()) {
            svc.pause();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build();

        player = new ExoPlayer.Builder(this)
                .setAudioAttributes(attrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build();

        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (isPlaying) {
                    TtsMediaSessionService.pauseIfActive();
                    if (listeningSegmentStartMs == 0L) {
                        listeningSegmentStartMs = System.currentTimeMillis();
                    }
                    startPolling();
                } else {
                    flushListeningSegment();
                    persistPositionToDb();
                    stopPolling();
                }
                emitState();
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_ENDED && currentEntity != null) {
                    flushListeningSegment();
                    saveAccumulatedListeningSession(currentEntity.getId());
                    persistPositionToDb();
                }
                emitState();
            }

            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                Log.e(TAG, "ExoPlayer error: " + error.getMessage(), error);
                flushListeningSegment();
                Context loc = LanguageManager.getLocalizedContext(AudiobookPlaybackService.this);
                errorEventLive.postValue(loc.getString(R.string.svc_audio_play_error, error.getMessage()));
                emitState();
            }
        });

        mediaSession = new MediaSession.Builder(this, player)
                .setId("AudiobookMediaSession")
                .build();
    }

    public void playAudiobook(LocalAudiobookEntity entity) {
        if (entity == null) return;

        // Luu phien truoc neu doi sach
        if (currentEntity != null && currentEntity.getId() != entity.getId()) {
            flushListeningSegment();
            saveAccumulatedListeningSession(currentEntity.getId());
            persistPositionToDb();
        }

        // Neu dang phat chinh file nay thi chi resume
        if (currentEntity != null && currentEntity.getId() == entity.getId() && player.getMediaItemCount() > 0) {
            resume();
            return;
        }

        TtsMediaSessionService.pauseIfActive();

        this.currentEntity = entity;
        this.currentSpeed = entity.getPlaybackSpeed() > 0f ? entity.getPlaybackSpeed() : 1.0f;

        Context loc = LanguageManager.getLocalizedContext(this);
        Uri uri = resolvePlayableUri(entity);
        if (uri == null) {
            errorEventLive.postValue(loc.getString(R.string.svc_audio_invalid_uri));
            return;
        }

        MediaMetadata.Builder metaBuilder = new MediaMetadata.Builder()
                .setTitle(entity.getTitle() != null ? entity.getTitle() : loc.getString(R.string.svc_audio_default_title))
                .setArtist(entity.getAuthor() != null ? entity.getAuthor() : "Audio")
                .setDisplayTitle(entity.getTitle());
        if (entity.getCoverPath() != null && !entity.getCoverPath().isEmpty()) {
            File coverFile = new File(entity.getCoverPath());
            if (coverFile.exists()) {
                metaBuilder.setArtworkUri(Uri.fromFile(coverFile));
            }
        }

        MediaItem mediaItem = new MediaItem.Builder()
                .setUri(uri)
                .setMediaId("audiobook_" + entity.getId())
                .setMediaMetadata(metaBuilder.build())
                .build();

        long targetStartMs = entity.getPositionMs();
        if (targetStartMs > SMART_REWIND_MS) {
            targetStartMs = targetStartMs - SMART_REWIND_MS;
        }

        player.setMediaItem(mediaItem);
        player.setPlaybackSpeed(currentSpeed);
        if (targetStartMs > 0L) {
            player.seekTo(targetStartMs);
        }
        player.prepare();
        player.play();
        emitState();
    }

    private Uri resolvePlayableUri(LocalAudiobookEntity entity) {
        if (entity.getFilePath() != null && !entity.getFilePath().trim().isEmpty()) {
            File f = new File(entity.getFilePath().trim());
            if (f.exists() && f.length() > 0) {
                return Uri.fromFile(f);
            }
        }
        if (entity.getUriString() != null && !entity.getUriString().trim().isEmpty()) {
            return Uri.parse(entity.getUriString().trim());
        }
        return null;
    }

    public void togglePlayPause() {
        if (player == null) return;
        if (player.isPlaying()) {
            pause();
        } else {
            resume();
        }
    }

    public void pause() {
        if (player != null) {
            player.pause();
        }
    }

    public void resume() {
        if (player == null) return;
        TtsMediaSessionService.pauseIfActive();
        if (player.getPlaybackState() == Player.STATE_ENDED) {
            player.seekTo(0L);
        }
        player.play();
    }

    public void seekToMs(long positionMs) {
        if (player == null) return;
        long duration = Math.max(0L, player.getDuration());
        long clamped = Math.max(0L, duration > 0 ? Math.min(positionMs, duration) : positionMs);
        player.seekTo(clamped);
        persistPositionToDb();
        emitState();
    }

    public void seekByMs(long deltaMs) {
        if (player == null) return;
        long current = Math.max(0L, player.getCurrentPosition());
        seekToMs(current + deltaMs);
    }

    public void setSpeed(float speed) {
        float clamped = Math.max(0.5f, Math.min(2.5f, speed));
        this.currentSpeed = clamped;
        if (player != null) {
            player.setPlaybackSpeed(clamped);
        }
        if (currentEntity != null) {
            currentEntity.setPlaybackSpeed(clamped);
            long id = currentEntity.getId();
            AppExecutors.getInstance().io().execute(() ->
                    AppDatabase.getInstance(getApplicationContext()).audiobookDao().updateSpeed(id, clamped));
        }
        emitState();
    }

    public void setSleepTimerMinutes(int minutes) {
        cancelSleepTimer();
        if (minutes <= 0) return;
        long delayMs = minutes * 60_000L;
        sleepTimerEndMs = System.currentTimeMillis() + delayMs;
        sleepTimerRunnable = () -> {
            pause();
            sleepTimerEndMs = 0L;
            emitState();
        };
        mainHandler.postDelayed(sleepTimerRunnable, delayMs);
        emitState();
    }

    public void cancelSleepTimer() {
        if (sleepTimerRunnable != null) {
            mainHandler.removeCallbacks(sleepTimerRunnable);
            sleepTimerRunnable = null;
        }
        sleepTimerEndMs = 0L;
        emitState();
    }

    public void stopAndClear() {
        cancelSleepTimer();
        flushListeningSegment();
        if (currentEntity != null) {
            saveAccumulatedListeningSession(currentEntity.getId());
            persistPositionToDb();
        }
        stopPolling();
        if (player != null) {
            player.stop();
            player.clearMediaItems();
        }
        currentEntity = null;
        audioStateLive.postValue(new AudioState());
    }

    public boolean isCurrentlyPlaying() {
        return player != null && player.isPlaying();
    }

    public boolean hasActiveMedia() {
        return currentEntity != null && player != null && player.getMediaItemCount() > 0;
    }

    public LocalAudiobookEntity getCurrentEntity() {
        return currentEntity;
    }

    private void startPolling() {
        mainHandler.removeCallbacks(progressPollRunnable);
        mainHandler.post(progressPollRunnable);
    }

    private void stopPolling() {
        mainHandler.removeCallbacks(progressPollRunnable);
    }

    private void emitState() {
        if (currentEntity == null || player == null) {
            audioStateLive.postValue(new AudioState());
            return;
        }
        long pos = Math.max(0L, player.getCurrentPosition());
        long rawDur = player.getDuration();
        long dur = (rawDur != C.TIME_UNSET && rawDur > 0L) ? rawDur : Math.max(0L, currentEntity.getDurationMs());
        audioStateLive.postValue(new AudioState(
                true,
                currentEntity.getId(),
                currentEntity.getTitle(),
                currentEntity.getAuthor(),
                currentEntity.getCoverPath(),
                currentEntity.getFormat(),
                player.isPlaying(),
                pos,
                dur,
                currentSpeed,
                sleepTimerEndMs
        ));
    }

    private void persistPositionToDb() {
        if (currentEntity == null || player == null) return;
        final long id = currentEntity.getId();
        final long pos = Math.max(0L, player.getCurrentPosition());
        long rawDur = player.getDuration();
        final long dur = (rawDur != C.TIME_UNSET && rawDur > 0L) ? rawDur : currentEntity.getDurationMs();
        final long now = System.currentTimeMillis();

        currentEntity.setPositionMs(pos);
        currentEntity.setDurationMs(dur);
        currentEntity.setLastListenedAt(now);

        AppExecutors.getInstance().io().execute(() ->
                AppDatabase.getInstance(getApplicationContext())
                        .audiobookDao()
                        .updatePlaybackPosition(id, pos, dur, now));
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

    private void saveAccumulatedListeningSession(long audiobookId) {
        if (listeningAccumulatedMs >= MIN_SESSION_MS) {
            // Dung ID am rieng biet de thong ke thoi gian nghe trong ngay ma khong lan vao lich su doc sach chu
            int syntheticId = -(100000 + (int) Math.abs(audiobookId));
            BookRepository.getInstance(this).saveReadingSession(syntheticId, 0, 1, listeningAccumulatedMs);
        }
        listeningAccumulatedMs = 0L;
    }

    @Nullable
    @Override
    public MediaSession onGetSession(@NonNull MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onDestroy() {
        cancelSleepTimer();
        flushListeningSegment();
        if (currentEntity != null) {
            saveAccumulatedListeningSession(currentEntity.getId());
            persistPositionToDb();
        }
        stopPolling();
        if (mediaSession != null) {
            mediaSession.release();
        }
        if (player != null) {
            player.release();
        }
        instance = null;
        audioStateLive.postValue(new AudioState());
        super.onDestroy();
    }
}
