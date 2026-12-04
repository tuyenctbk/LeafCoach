package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlantEntity::class,
        CareLogEntity::class,
        DiagnosisEntity::class,
        PendingTriageDraftEntity::class,
        AppEventEntity::class,
        RoomMicroclimateEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class LeafCoachDatabase : RoomDatabase() {
    abstract fun dao(): LeafCoachDao

    companion object {
        @Volatile
        private var INSTANCE: LeafCoachDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_triage_drafts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `plantId` INTEGER,
                        `plantName` TEXT NOT NULL,
                        `leafPhotoUri` TEXT NOT NULL,
                        `potPhotoUri` TEXT,
                        `soilState` TEXT NOT NULL,
                        `hasDrainage` INTEGER NOT NULL,
                        `potMaterial` TEXT NOT NULL,
                        `soilMix` TEXT NOT NULL,
                        `daysSinceLastWater` INTEGER NOT NULL,
                        `symptomsCsv` TEXT NOT NULL,
                        `customNote` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `eventName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `metadata` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `appVersionCode` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `plants` ADD COLUMN `lastFertilizedAt` INTEGER")
                db.execSQL("ALTER TABLE `plants` ADD COLUMN `fertilizeIntervalDays` INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE `plants` ADD COLUMN `lastRepottedAt` INTEGER")
                db.execSQL("ALTER TABLE `plants` ADD COLUMN `repotIntervalMonths` INTEGER NOT NULL DEFAULT 18")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `room_microclimates` (
                        `roomName` TEXT NOT NULL PRIMARY KEY,
                        `measuredLux` INTEGER,
                        `luxZoneLabel` TEXT,
                        `hasRadiatorOrDryHeat` INTEGER NOT NULL,
                        `hasHumidifier` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): LeafCoachDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LeafCoachDatabase::class.java,
                    "leafcoach_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
