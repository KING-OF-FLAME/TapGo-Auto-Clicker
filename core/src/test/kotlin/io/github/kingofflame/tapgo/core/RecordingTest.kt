package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Recording
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RecordingTest {
    private val a = NormalizedPoint(0.5f, 0.5f)
    private val b = NormalizedPoint(0.5f, 0.2f)

    @Test
    fun `touches become taps, holds and swipes with waits between`() {
        val r = Recording()
        assertIs<Action.Tap>(r.add(a, a, 1_000, 1_080, 0f))
        assertIs<Action.LongPress>(r.add(a, a, 2_000, 2_900, 0.01f))
        assertIs<Action.Swipe>(r.add(a, b, 4_000, 4_300, 0.3f))
        val steps = r.steps.map { it.action }
        assertEquals(5, steps.size)
        assertEquals(Action.Wait(920), steps[1])
        assertEquals(Action.Wait(1_100), steps[3])
        assertEquals(3, r.gestureCount)
        assertTrue(WorkflowValidator.validate(r.toWorkflow("Rec", 0)).isEmpty())
    }

    @Test
    fun `undo removes the gesture and its wait`() {
        val r = Recording()
        r.add(a, a, 0, 50, 0f)
        r.add(a, a, 500, 550, 0f)
        r.undo()
        assertEquals(1, r.steps.size)
        r.undo()
        assertEquals(0, r.steps.size)
        assertIs<Action.Tap>(r.add(a, a, 9_000, 9_050, 0f))
        assertEquals(1, r.steps.size) // no stale wait after undoing everything
    }

    @Test
    fun `a wobbly tap that comes back is still a swipe only if it strayed far`() {
        assertIs<Action.Tap>(Recording.classify(a, a, 60, 0.02f))
        assertIs<Action.Swipe>(Recording.classify(a, a, 300, 0.2f))
    }
}
