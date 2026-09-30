package io.github.kingofflame.tapgo.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local-only database. Schema JSON is exported to app/schemas for migration testing.
 * When bumping [version], add a Migration to [MIGRATIONS] and a MigrationTestHelper test.
 */
@Database(entities = [WorkflowEntity::class], version = 1, exportSchema = true)
abstract class TapGoDatabase : RoomDatabase() {
    abstract fun workflowDao(): WorkflowDao

    companion object {
        const val NAME = "tapgo.db"

        /** Explicit migrations only: user workflows are never dropped by a destructive fallback. */
        val MIGRATIONS = emptyArray<androidx.room.migration.Migration>()

        fun create(context: Context): TapGoDatabase =
            Room.databaseBuilder(context, TapGoDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
