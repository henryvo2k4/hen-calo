package com.hencalo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        MealEntryEntity::class,
        MealItemEntity::class,
        WaterLogEntity::class,
        WeightLogEntity::class,
        ActivityLogEntity::class,
        FoodMemoryEntity::class,
        AiUserMemoryEntity::class,
        StepLogEntity::class,
        RunSessionEntity::class,
        AppliedFamilyEventEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class HenCaloDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun mealDao(): MealDao
    abstract fun waterDao(): WaterDao
    abstract fun weightDao(): WeightDao
    abstract fun activityDao(): ActivityDao
    abstract fun aiMemoryDao(): AiMemoryDao
    abstract fun stepDao(): StepDao
    abstract fun runSessionDao(): RunSessionDao
    abstract fun familyEventDao(): FamilyEventDao

    companion object {
        @Volatile
        private var INSTANCE: HenCaloDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_food_memory` (
                        `normalizedName` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `preferredGrams` INTEGER NOT NULL,
                        `preferredCalories` INTEGER NOT NULL,
                        `preferredProteinG` REAL NOT NULL,
                        `preferredCarbsG` REAL NOT NULL,
                        `preferredFatG` REAL NOT NULL,
                        `avgMultiplier` REAL NOT NULL,
                        `frequencyCount` INTEGER NOT NULL,
                        `lastEatenMs` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedName`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_user_memory` (
                        `id` INTEGER NOT NULL,
                        `dietaryNotes` TEXT NOT NULL,
                        `learnedSummary` TEXT NOT NULL,
                        `scanBiasRatio` REAL NOT NULL,
                        `scanFeedbackCount` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `step_logs` (
                        `dateKey` TEXT NOT NULL,
                        `steps` INTEGER NOT NULL,
                        `caloriesBurned` INTEGER NOT NULL,
                        `lastHardwareCounter` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`dateKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `run_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `distanceKm` REAL NOT NULL,
                        `movingDurationSec` INTEGER NOT NULL,
                        `avgPaceSecPerKm` INTEGER NOT NULL,
                        `avgSpeedKmh` REAL NOT NULL,
                        `elevationGainM` REAL NOT NULL,
                        `caloriesBurned` INTEGER NOT NULL,
                        `routeJson` TEXT NOT NULL,
                        `splitsJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_run_sessions_dateKey` ON `run_sessions` (`dateKey`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `meal_entries` ADD COLUMN `photoPath` TEXT")
                db.execSQL("ALTER TABLE `meal_entries` ADD COLUMN `photoRemoteUrl` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `meal_entries` ADD COLUMN `sharedByName` TEXT")
                db.execSQL("ALTER TABLE `activity_logs` ADD COLUMN `sharedByName` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `applied_family_events` (
                        `eventId` TEXT NOT NULL,
                        `appliedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`eventId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): HenCaloDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HenCaloDatabase::class.java,
                    "hen_calo.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build().also { INSTANCE = it }
            }
    }
}
