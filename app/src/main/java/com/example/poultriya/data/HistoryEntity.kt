package com.example.poultriya.data

import androidx.room.Entity
import androidx.room.PrimaryKey

//#region Entity Definition
// 🧩 Defines a table for storing each analysis result.
@Entity(tableName = "analysis_history")
data class HistoryEntity(
    //#region Fields
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val imagePath: String,
    val prediction: String,
    val confidence: Int,
    val timestamp: Long
    //#endregion Fields
)
//#endregion Entity Definition