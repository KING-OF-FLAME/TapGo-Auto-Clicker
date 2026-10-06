package io.github.kingofflame.tapgo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.billing.Tier
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.data.db.TapGoDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkflowRepositoryTest {
    private lateinit var context: Context
    private lateinit var db: TapGoDatabase
    private lateinit var repo: WorkflowRepository
    private var now = 1_000L

    private fun wf(name: String = "Test") = Workflow(
        name = name,
        steps = listOf(
            Step(action = Action.Tap(NormalizedPoint(0.3f, 0.4f))),
            Step(action = Action.Wait(250)),
            Step(action = Action.Swipe(NormalizedPoint(0.5f, 0.9f), NormalizedPoint(0.5f, 0.1f))),
        ),
        repeat = Repeat.Times(3),
        cycleDelayMs = 100,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TapGoDatabase::class.java).allowMainThreadQueries().build()
        repo = WorkflowRepository(db.workflowDao()) { now }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun createReadUpdateDelete() = runTest {
        val saved = assertIs<SaveResult.Saved>(repo.save(wf(), Entitlements.Free)).workflow
        val loaded = assertNotNull(repo.get(saved.id))
        assertEquals(saved.steps, loaded.steps)
        assertEquals(Repeat.Times(3), loaded.repeat)
        assertEquals(1_000L, loaded.createdAtMs)

        now = 2_000L
        repo.save(loaded.copy(name = "Renamed"), Entitlements.Free)
        val updated = assertNotNull(repo.get(saved.id))
        assertEquals("Renamed", updated.name)
        assertEquals(1_000L, updated.createdAtMs)
        assertEquals(2_000L, updated.updatedAtMs)

        repo.delete(saved.id)
        assertNull(repo.get(saved.id))
        assertEquals(0, repo.count.first())
    }

    @Test
    fun freeTierLimitAppliesToNewWorkflowsOnly() = runTest {
        repeat(3) { assertIs<SaveResult.Saved>(repo.save(wf("W$it"), Entitlements.Free)) }
        assertEquals(SaveResult.LimitReached, repo.save(wf("Fourth"), Entitlements.Free))
        val existing = repo.getAll().first()
        assertIs<SaveResult.Saved>(repo.save(existing.copy(name = "Edited"), Entitlements.Free))
        assertIs<SaveResult.Saved>(repo.save(wf("Pro"), Entitlements.lifetime(Tier.Pro)))
        assertEquals(SaveResult.LimitReached, repo.duplicate(existing.id, Entitlements.Free))
    }

    @Test
    fun invalidWorkflowsAreNotSaved() = runTest {
        val result = repo.save(wf().copy(name = " "), Entitlements.Free)
        assertIs<SaveResult.Invalid>(result)
        assertEquals(0, repo.getAll().size)
    }

    @Test
    fun exportImportRoundTrip() = runTest {
        repo.save(wf("One"), Entitlements.lifetime(Tier.Pro))
        val json = repo.exportJson(repo.getAll())
        val summary = repo.import(json, Entitlements.lifetime(Tier.Pro)).getOrThrow()
        assertEquals(1, summary.imported)
        assertEquals(2, repo.getAll().size)
        assertTrue(repo.import("nonsense", Entitlements.lifetime(Tier.Pro)).isFailure)
    }

    @Test
    fun dataSurvivesDatabaseReopen() = runTest {
        val name = "persist-test.db"
        context.deleteDatabase(name)
        val first = Room.databaseBuilder(context, TapGoDatabase::class.java, name).allowMainThreadQueries().build()
        val id = assertIs<SaveResult.Saved>(WorkflowRepository(first.workflowDao()).save(wf("Kept"), Entitlements.Free)).workflow.id
        first.close()
        val second = Room.databaseBuilder(context, TapGoDatabase::class.java, name).allowMainThreadQueries().build()
        assertEquals("Kept", WorkflowRepository(second.workflowDao()).get(id)?.name)
        second.close()
        context.deleteDatabase(name)
    }
}
