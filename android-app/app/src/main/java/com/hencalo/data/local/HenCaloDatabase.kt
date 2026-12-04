package com.hencalo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        MealEntryEntity::class,
        MealItemEntity::class,
        WaterLogEntity::class,
        WeightLogEntity::class,
        ActivityLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class HenCaloDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun mealDao(): MealDao
    abstract fun waterDao(): WaterDao
    abstract fun weightDao(): WeightDao
    abstract fun activityDao(): ActivityDao

    companion object {
        @Volatile
        private var INSTANCE: HenCaloDatabase? = null

        fun getInstance(context: Context): HenCaloDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HenCaloDatabase::class.java,
                    "hen_calo.db",
                ).build().also { INSTANCE = it }
            }
    }
}
