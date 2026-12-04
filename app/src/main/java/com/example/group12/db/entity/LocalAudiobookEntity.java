package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

// Entity luu thong tin file sach noi audio that (.mp3, .m4a, .m4b, .ogg) nhap tu thiet bi
@Entity(tableName = "audiobooks",
        indices = {@Index(value = "uriString")})
public class LocalAudiobookEntity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String title;
    private String author;
    private String uriString;
    private String filePath;
    private String format;
    private long durationMs;
    private long positionMs;
    private float playbackSpeed;
    private String coverPath;
    private long addedAt;
    private long lastListenedAt;
    private boolean isFavorite;

    public LocalAudiobookEntity() {
        this.playbackSpeed = 1.0f;
        this.addedAt = System.currentTimeMillis();
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getUriString() { return uriString; }
    public void setUriString(String uriString) { this.uriString = uriString; }

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }

    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }

    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }

    public long getPositionMs() { return positionMs; }
    public void setPositionMs(long positionMs) { this.positionMs = positionMs; }

    public float getPlaybackSpeed() { return playbackSpeed; }
    public void setPlaybackSpeed(float playbackSpeed) { this.playbackSpeed = playbackSpeed; }

    public String getCoverPath() { return coverPath; }
    public void setCoverPath(String coverPath) { this.coverPath = coverPath; }

    public long getAddedAt() { return addedAt; }
    public void setAddedAt(long addedAt) { this.addedAt = addedAt; }

    public long getLastListenedAt() { return lastListenedAt; }
    public void setLastListenedAt(long lastListenedAt) { this.lastListenedAt = lastListenedAt; }

    public boolean isFavorite() { return isFavorite; }
    public void setFavorite(boolean favorite) { isFavorite = favorite; }
}
