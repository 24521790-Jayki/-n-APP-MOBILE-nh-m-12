package com.example.group12.service;

import android.net.Uri;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.SimpleBasePlayer;
import androidx.media3.common.util.UnstableApi;

import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.Collections;

/**
 * Media3 SimpleBasePlayer bridging Android lock-screen / Bluetooth media controls
 * (Play/Pause, Next/Previous paragraph) to TtsMediaSessionService.
 */
@OptIn(markerClass = UnstableApi.class)
public class TtsMediaPlayer extends SimpleBasePlayer {

    public interface ControlCallback {
        void onPlayRequested();
        void onPauseRequested();
        void onSkipNextRequested();
        void onSkipPreviousRequested();
        void onStopRequested();
    }

    private final ControlCallback callback;
    private boolean playing = false;
    private String defaultTitle = "Trạm Đọc TTS";
    private String currentTitle = "Trạm Đọc TTS";
    private String currentSubtitle = "";
    private Uri artworkUri = null;

    public TtsMediaPlayer(ControlCallback callback) {
        super(Looper.getMainLooper());
        this.callback = callback;
    }

    public void updateDefaultTitle(String defaultTitle) {
        if (defaultTitle != null && !defaultTitle.trim().isEmpty()) {
            boolean wasDefault = this.currentTitle.equals(this.defaultTitle);
            this.defaultTitle = defaultTitle.trim();
            if (wasDefault) {
                this.currentTitle = this.defaultTitle;
                invalidateState();
            }
        }
    }

    public void updatePlayingState(boolean isPlaying) {
        this.playing = isPlaying;
        invalidateState();
    }

    public void updateMetadata(String title, String subtitle) {
        updateMetadata(title, subtitle, null);
    }

    public void updateMetadata(String title, String subtitle, String coverImagePath) {
        this.currentTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : defaultTitle;
        this.currentSubtitle = subtitle != null ? subtitle.trim() : "";
        if (coverImagePath != null && !coverImagePath.trim().isEmpty()) {
            String trimmed = coverImagePath.trim();
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("content://") || trimmed.startsWith("file://")) {
                this.artworkUri = Uri.parse(trimmed);
            } else {
                File f = new File(trimmed);
                this.artworkUri = f.exists() ? Uri.fromFile(f) : null;
            }
        } else {
            this.artworkUri = null;
        }
        invalidateState();
    }

    @NonNull
    @Override
    protected State getState() {
        Commands commands = new Commands.Builder()
                .add(COMMAND_PLAY_PAUSE)
                .add(COMMAND_STOP)
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build();
        MediaMetadata.Builder metaBuilder = new MediaMetadata.Builder()
                .setTitle(currentTitle)
                .setArtist(currentSubtitle)
                .setDisplayTitle(currentTitle)
                .setSubtitle(currentSubtitle);
        if (artworkUri != null) {
            metaBuilder.setArtworkUri(artworkUri);
        }
        MediaMetadata metadata = metaBuilder.build();
        MediaItemData mediaItemData = new MediaItemData.Builder("tts_playback")
                .setMediaItem(new MediaItem.Builder()
                        .setMediaId("tts_playback")
                        .setMediaMetadata(metadata)
                        .build())
                .setMediaMetadata(metadata)
                .build();
        return new State.Builder()
                .setAvailableCommands(commands)
                .setPlaylist(Collections.singletonList(mediaItemData))
                .setCurrentMediaItemIndex(0)
                .setPlayWhenReady(playing, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(playing ? STATE_READY : STATE_IDLE)
                .build();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleSetPlayWhenReady(boolean playWhenReady) {
        this.playing = playWhenReady;
        if (callback != null) {
            if (playWhenReady) {
                callback.onPlayRequested();
            } else {
                callback.onPauseRequested();
            }
        }
        invalidateState();
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleStop() {
        this.playing = false;
        if (callback != null) {
            callback.onStopRequested();
        }
        invalidateState();
        return Futures.immediateVoidFuture();
    }

    @NonNull
    @Override
    protected ListenableFuture<?> handleSeek(int mediaItemIndex, long positionMs, @Player.Command int seekCommand) {
        if (callback != null) {
            if (seekCommand == COMMAND_SEEK_TO_NEXT || seekCommand == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM) {
                callback.onSkipNextRequested();
            } else if (seekCommand == COMMAND_SEEK_TO_PREVIOUS || seekCommand == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM) {
                callback.onSkipPreviousRequested();
            }
        }
        return Futures.immediateVoidFuture();
    }
}
