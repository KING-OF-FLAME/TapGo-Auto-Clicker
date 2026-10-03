package io.github.kingofflame.tapgo.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local-only database. Schema JSON is exported to app/schemas for migration testing.
 * When bumping [version], add a Migration to [MIGRATIONS] and a MigrationTestHelper test.
 */
@Database(entities = [WorkflowEntity::class], version = 2, exportSchema = true)
abstract class TapGoDatabase : RoomDatabase() {
    abstract fun workflowDao(): WorkflowDao

    companion object {
        const val NAME = "tapgo.db"

        /** Explicit migrations only: user workflows are never dropped by a destructive fallback. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workflows ADD COLUMN stop_rules_json TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATIONS = arrayOf<Migration>(MIGRATION_1_2)

        fun create(context: Context): TapGoDatabase =
            Room.databaseBuilder(context, TapGoDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
