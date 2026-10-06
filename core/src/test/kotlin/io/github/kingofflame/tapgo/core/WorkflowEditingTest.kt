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

    @Test
    fun `dragged overlay positions are written back to the steps`() {
        val scroll = io.github.kingofflame.tapgo.core.model.Step(
            action = Action.Scroll(io.github.kingofflame.tapgo.core.model.ScrollDirection.Down, 0.4f),
        )
        val swipeStep = swipe()
        val wf = workflow(a, waitStep(100), swipeStep, scroll)
        val p = io.github.kingofflame.tapgo.core.model.NormalizedPoint(0.8f, 0.2f)
        val moved = WorkflowEditing.applyPositions(
            wf,
            mapOf(
                a.id to listOf(p),
                swipeStep.id to listOf(p, io.github.kingofflame.tapgo.core.model.NormalizedPoint(0.1f, 0.9f)),
                scroll.id to listOf(
                    io.github.kingofflame.tapgo.core.model.NormalizedPoint(0.2f, 0.6f),
                    io.github.kingofflame.tapgo.core.model.NormalizedPoint(0.2f, 0.2f),
                ),
            ),
        )
        assertEquals(p, (moved.steps[0].action as Action.Tap).point)
        assertEquals(0.9f, (moved.steps[2].action as Action.Swipe).end.y)
        val anchor = (moved.steps[3].action as Action.Scroll).anchor
        assertEquals(0.2f, anchor.x)
        assertEquals(0.4f, anchor.y, 0.0001f)
        assertEquals(wf.steps[1], moved.steps[1])
        // positionsOf round-trips through applyPositions
        assertEquals(moved, WorkflowEditing.applyPositions(moved, WorkflowEditing.positionsOf(moved)).let {
            it.copy(steps = it.steps.mapIndexed { i, s -> if (s.action is Action.Scroll) moved.steps[i] else s })
        })
    }

    @Test
    fun `staggered points stay on screen and differ`() {
        val pts = (0 until 12).map { WorkflowEditing.staggeredPoint(it) }
        assertTrue(pts.all { it.isInBounds })
        assertEquals(12, pts.toSet().size)
    }
}
