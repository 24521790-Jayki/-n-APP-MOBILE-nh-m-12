package com.example.group12.db.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.group12.db.entity.CustomFontEntity;

import java.util.List;

@Dao
public interface CustomFontDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertFont(CustomFontEntity font);

    @Query("DELETE FROM custom_fonts WHERE id = :id")
    void deleteFontById(long id);

    @Query("SELECT * FROM custom_fonts ORDER BY addedAt DESC")
    LiveData<List<CustomFontEntity>> getAllFontsLive();

    @Query("SELECT * FROM custom_fonts ORDER BY addedAt DESC")
    List<CustomFontEntity> getAllFontsSync();
}
