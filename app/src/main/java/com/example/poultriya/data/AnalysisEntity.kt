// In com.example.poultriya.data.AnalysisEntity

package com.example.poultriya.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analysis_table")
data class AnalysisEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val prediction: String,
    val confidence: Float, // <-- CHANGED from Int to Float
    val timestamp: Long,
    val imageBase64: String,
    val aiJson: String // <-- ADDED for AI report storage
)