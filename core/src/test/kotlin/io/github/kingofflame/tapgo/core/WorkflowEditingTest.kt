package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WorkflowEditingTest {
    private val a = tap(0.1f)
    private val b = tap(0.2f)
    private val c = tap(0.3f)
    private val steps = listOf(a, b, c)

    @Test
    fun `move reorders`() {
        assertEquals(listOf(b, c, a), WorkflowEditing.move(steps, 0, 2))
        assertEquals(listOf(c, a, b), WorkflowEditing.move(steps, 2, 0))
        assertEquals(listOf(b, a, c), WorkflowEditing.moveUp(steps, 1))
        assertEquals(listOf(a, c, b), WorkflowEditing.moveDown(steps, 1))
    }

    @Test
    fun `out of range moves are no-ops`() {
        assertEquals(steps, WorkflowEditing.moveUp(steps, 0))
        assertEquals(steps, WorkflowEditing.moveDown(steps, 2))
        assertEquals(steps, WorkflowEditing.move(steps, -1, 1))
    }

    @Test
    fun `duplicate inserts a copy with a new id after the original`() {
        val result = WorkflowEditing.duplicate(steps, 1)
        assertEquals(4, result.size)
        assertEquals(b.action, result[2].action)
        assertNotEquals(b.id, result[2].id)
    }

    @Test
    fun `toggle remove replace insert`() {
        assertEquals(false, WorkflowEditing.toggle(steps, 0)[0].enabled)
        assertEquals(listOf(a, c), WorkflowEditing.remove(steps, 1))
        val wait = Action.Wait(10)
        assertEquals(wait, WorkflowEditing.replace(steps, 2, wait)[2].action)
        assertEquals(wait, WorkflowEditing.insert(steps, wait, 0)[0].action)
        assertEquals(wait, WorkflowEditing.insert(steps, wait)[3].action)
    }

    @Test
    fun `clone assigns new ids everywhere`() {
        val wf = workflow(a, b)
        val clone = WorkflowEditing.cloneWithNewIds(wf, "x", 5)
        assertNotEquals(wf.id, clone.id)
        assertTrue(clone.steps.zip(wf.steps).all { (x, y) -> x.id != y.id && x.action == y.action })
        assertEquals(5, clone.createdAtMs)
    }

    @Test
    fun `copy name stays within limit`() {
        assertEquals("Farm (copy)", WorkflowEditing.copyName("Farm"))
        assertTrue(WorkflowEditing.copyName("y".repeat(60)).length <= Limits.MAX_NAME_LENGTH)
    }
}
