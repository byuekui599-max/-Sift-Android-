package com.phonespace.core.impl.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PhotoAnalysisDao {

    @Query("SELECT * FROM photo_analysis_cache WHERE mediaId IN (:mediaIds)")
    suspend fun getByMediaIds(mediaIds: List<Long>): List<PhotoAnalysisEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PhotoAnalysisEntity>)

    @Query("DELETE FROM photo_analysis_cache")
    suspend fun clearAll()
}
