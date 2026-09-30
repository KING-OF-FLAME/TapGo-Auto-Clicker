package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.codec.WorkflowCodec
import io.github.kingofflame.tapgo.core.codec.WorkflowCodec.ImportResult
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WorkflowCodecTest {

    private val sample = workflow(
        tap(),
        Step(action = Action.DoubleTap(NormalizedPoint(0.2f, 0.3f))),
        swipe(),
        Step(action = Action.LongPress(NormalizedPoint(0.4f, 0.4f), 900)),
        waitStep(250),
        loop(3, 2),
        repeat = Repeat.UntilStopped,
        cycleDelayMs = 1_000,
    )

    @Test
    fun `steps round trip`() {
        val text = WorkflowCodec.encodeSteps(sample.steps)
        assertEquals(sample.steps, WorkflowCodec.decodeSteps(text))
        assertTrue(text.contains("\"type\":\"double_tap\""))
    }

    @Test
    fun `repeat round trip`() {
        assertEquals(Repeat.UntilStopped, WorkflowCodec.decodeRepeat(WorkflowCodec.encodeRepeat(Repeat.UntilStopped)))
        assertEquals(Repeat.Times(7), WorkflowCodec.decodeRepeat(WorkflowCodec.encodeRepeat(Repeat.Times(7))))
    }

    @Test
    fun `export then import yields equivalent workflows with fresh ids`() {
        val text = WorkflowCodec.export(listOf(sample), nowMs = 1)
        val result = assertIs<ImportResult.Success>(WorkflowCodec.import(text, nowMs = 2))
        val imported = result.accepted.single()
        assertNotEquals(sample.id, imported.id)
        assertEquals(sample.steps.map { it.action }, imported.steps.map { it.action })
        assertEquals(sample.repeat, imported.repeat)
        assertEquals(2, imported.createdAtMs)
    }

    @Test
    fun `rejects malformed input`() {
        assertIs<ImportResult.Failure>(WorkflowCodec.import("not json", 0))
        assertIs<ImportResult.Failure>(WorkflowCodec.import("[]", 0))
        assertIs<ImportResult.Failure>(WorkflowCodec.import("""{"format":"other","schemaVersion":1}""", 0))
        assertIs<ImportResult.Failure>(
            WorkflowCodec.import("""{"format":"tapgo.workflows","schemaVersion":99,"exportedAtMs":0,"workflows":[]}""", 0),
        )
        assertIs<ImportResult.Failure>(
            WorkflowCodec.import("""{"format":"tapgo.workflows","schemaVersion":1,"exportedAtMs":0,"workflows":[{"name":"x","steps":[{"id":"a","action":{"type":"launch_rocket"}}]}]}""", 0),
        )
        assertIs<ImportResult.Failure>(WorkflowCodec.import("x".repeat(WorkflowCodec.MAX_IMPORT_BYTES + 1), 0))
    }

    @Test
    fun `rejects unknown keys`() {
        val text = """{"format":"tapgo.workflows","schemaVersion":1,"exportedAtMs":0,"workflows":[],"autorun":true}"""
        assertIs<ImportResult.Failure>(WorkflowCodec.import(text, 0))
    }

    @Test
    fun `invalid workflows are reported, valid ones accepted`() {
        val bad = workflow(tap(x = 3f)).copy(name = "Bad")
        val text = WorkflowCodec.export(listOf(sample, bad), 0)
        val result = assertIs<ImportResult.Success>(WorkflowCodec.import(text, 0))
        assertEquals(1, result.accepted.size)
        assertEquals("Bad", result.rejected.single().name)
    }

    @Test
    fun `schema version 1 documents decode (migration baseline)`() {
        val v1 = """
            {"format":"tapgo.workflows","schemaVersion":1,"exportedAtMs":0,"workflows":[
              {"id":"w","name":"Legacy","steps":[{"id":"s1","action":{"type":"tap","point":{"x":0.5,"y":0.5},"durationMs":60},"enabled":true}],
               "repeat":{"type":"times","count":2},"cycleDelayMs":0,"createdAtMs":0,"updatedAtMs":0}
            ]}
        """.trimIndent()
        val result = assertIs<ImportResult.Success>(WorkflowCodec.import(v1, 0))
        assertEquals("Legacy", result.accepted.single().name)
    }

    @Test
    fun `editor draft survives serialization (state restoration)`() {
        val restored = WorkflowCodec.decodeWorkflowOrNull(WorkflowCodec.encodeWorkflow(sample))
        assertEquals(sample, restored)
        assertEquals(null, WorkflowCodec.decodeWorkflowOrNull("{broken"))
    }
}
