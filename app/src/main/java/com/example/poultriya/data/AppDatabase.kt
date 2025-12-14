package com.example.poultriya.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [AnalysisEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    //#region DAO
    // The DAO for accessing the analysis data
    abstract fun analysisDao(): AnalysisDao
    //#endregion DAO

    //#region Singleton Pattern
    // Companion object for Singleton Pattern (often used for database initialization)
    // companion object {
    //     @Volatile
    //     private var INSTANCE: AppDatabase? = null
    //
    //     fun getDatabase(context: Context): AppDatabase {
    //         return INSTANCE ?: synchronized(this) {
    //             val instance = Room.databaseBuilder(
    //                 context.applicationContext,
    //                 AppDatabase::class.java,
    //                 "poultry_analysis_db"
    //             ).build()
    //             INSTANCE = instance
    //             instance
    //         }
    //     }
    // }
    //#endregion Singleton Pattern
}