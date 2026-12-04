package com.example.group12.db.entity;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Metadata for user-imported local TTF/OTF reader fonts copied into app-private storage.
 */
@Entity(tableName = "custom_fonts")
public class CustomFontEntity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String displayName;
    private String filePath;
    private long addedAt;

    public CustomFontEntity() {
        this.addedAt = System.currentTimeMillis();
    }

    @Ignore
    public CustomFontEntity(String displayName, String filePath) {
        this.displayName = displayName;
        this.filePath = filePath;
        this.addedAt = System.currentTimeMillis();
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }

    public long getAddedAt() { return addedAt; }
    public void setAddedAt(long addedAt) { this.addedAt = addedAt; }
}
