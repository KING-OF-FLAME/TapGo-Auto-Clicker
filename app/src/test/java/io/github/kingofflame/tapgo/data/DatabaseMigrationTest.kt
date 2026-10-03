package io.github.kingofflame.tapgo.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.kingofflame.tapgo.core.codec.WorkflowCodec
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.data.db.TapGoDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** A database written by TapGo 1.0.x (schema version 1) must open with every workflow intact. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {
    @Test
    fun `version 1 workflows survive the upgrade and gain empty stop rules`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migration-test.db")
        file.parentFile?.mkdirs()
        file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `workflows` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`steps_json` TEXT NOT NULL, `repeat_json` TEXT NOT NULL, `cycle_delay_ms` INTEGER NOT NULL, " +
                    "`schema_version` INTEGER NOT NULL, `created_at_ms` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, " +
                    "`last_run_at_ms` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
            )
            val steps = WorkflowCodec.encodeSteps(listOf(Step(action = Action.Tap(NormalizedPoint(0.2f, 0.3f)))))
            val repeat = WorkflowCodec.encodeRepeat(Repeat.Times(4))
            db.execSQL(
                "INSERT INTO workflows VALUES ('w1', 'Old one', ?, ?, 0, 1, 10, 20, 0)",
                arrayOf(steps, repeat),
            )
            db.version = 1
        }

        val room = Room.databaseBuilder(context, TapGoDatabase::class.java, "migration-test.db")
            .addMigrations(*TapGoDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val repo = WorkflowRepository(room.workflowDao())
        val migrated = assertNotNull(repo.get("w1"))
        assertEquals("Old one", migrated.name)
        assertEquals(Repeat.Times(4), migrated.repeat)
        assertEquals(emptyList(), migrated.stopRules)

        // New column round-trips.
        repo.save(migrated.copy(stopRules = listOf(StopCondition.Cycles(5))), io.github.kingofflame.tapgo.core.billing.Entitlements.Free)
        assertEquals(listOf<StopCondition>(StopCondition.Cycles(5)), repo.get("w1")?.stopRules)
        room.close()
    }
}
