package com.example.group12.service;

import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.media3.common.SimpleBasePlayer;

// Player toi thieu (khong phat audio truc tiep) dung de cap MediaSession hop le
// cho TtsMediaSessionService. Âm thanh TTS do TextToSpeech xu ly rieng; player nay
// luon o trang thai IDLE de he thong media session co session de dieu khien.
public class TtsMediaPlayer extends SimpleBasePlayer {

    public TtsMediaPlayer() {
        super(Looper.getMainLooper());
    }

    @NonNull
    @Override
    protected State getState() {
        // State.Builder() mac dinh da la IDLE, playlist rong, Timeline.EMPTY.
        return new State.Builder().build();
    }
}