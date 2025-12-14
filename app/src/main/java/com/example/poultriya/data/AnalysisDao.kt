// In com.example.poultriya.data.AnalysisDao

package com.example.poultriya.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(analysis: AnalysisEntity) // <-- ADDED

    @Query("SELECT * FROM analysis_table ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<AnalysisEntity>>

    @Query("DELETE FROM analysis_table")
    suspend fun deleteAll()

    @Query("DELETE FROM analysis_table WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Int>)
}