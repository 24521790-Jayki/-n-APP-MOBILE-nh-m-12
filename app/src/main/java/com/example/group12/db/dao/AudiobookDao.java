package com.example.group12.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.group12.db.entity.LocalAudiobookEntity;

import java.util.List;

// DAO truy van file sach noi audio thuc te tu Room
@Dao
public interface AudiobookDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(LocalAudiobookEntity entity);

    @Update
    void update(LocalAudiobookEntity entity);

    @Query("SELECT * FROM audiobooks ORDER BY CASE WHEN lastListenedAt > 0 THEN lastListenedAt ELSE addedAt END DESC")
    LiveData<List<LocalAudiobookEntity>> getAllLive();

    @Query("SELECT * FROM audiobooks ORDER BY CASE WHEN lastListenedAt > 0 THEN lastListenedAt ELSE addedAt END DESC")
    List<LocalAudiobookEntity> getAllSync();

    @Query("SELECT * FROM audiobooks WHERE id = :id LIMIT 1")
    LocalAudiobookEntity getByIdSync(long id);

    @Query("SELECT * FROM audiobooks WHERE id = :id LIMIT 1")
    LiveData<LocalAudiobookEntity> getByIdLive(long id);

    @Query("SELECT * FROM audiobooks WHERE uriString = :uriString LIMIT 1")
    LocalAudiobookEntity findByUriSync(String uriString);

    @Query("UPDATE audiobooks SET positionMs = :positionMs, durationMs = :durationMs, lastListenedAt = :lastListenedAt WHERE id = :id")
    void updatePlaybackPosition(long id, long positionMs, long durationMs, long lastListenedAt);

    @Query("UPDATE audiobooks SET playbackSpeed = :speed WHERE id = :id")
    void updateSpeed(long id, float speed);

    @Query("UPDATE audiobooks SET isFavorite = :favorite WHERE id = :id")
    void updateFavorite(long id, boolean favorite);

    @Query("DELETE FROM audiobooks WHERE id = :id")
    void deleteById(long id);
}
