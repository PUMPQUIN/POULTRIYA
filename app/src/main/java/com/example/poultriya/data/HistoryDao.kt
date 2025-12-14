package com.example.poultriya.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

//#region DAO Definition
// 🧠 Handles database operations like insert and fetch history.
@Dao
interface HistoryDao {
    //#region Insert Operation
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(history: HistoryEntity)
    //#endregion Insert Operation

    //#region Query Operation
    @Query("SELECT * FROM analysis_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<HistoryEntity>>
    //#endregion Query Operation
}
//#endregion DAO Definition