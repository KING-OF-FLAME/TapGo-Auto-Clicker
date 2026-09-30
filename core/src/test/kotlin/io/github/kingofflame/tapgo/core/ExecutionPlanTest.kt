package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.engine.ExecutionPlan
import io.github.kingofflame.tapgo.core.engine.Node
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ExecutionPlanTest {

    @Test
    fun `loop folds preceding steps into a section`() {
        val plan = ExecutionPlan.compile(listOf(tap(), tap(), swipe(), loop(4, 2), tap()))
        assertEquals(3, plan.size)
        val section = assertIs<Node.Section>(plan[1])
        assertEquals(4, section.times)
        assertEquals(listOf(1, 2), section.children.map { (it as Node.Leaf).index })
        assertEquals(4L, (plan[2] as Node.Leaf).index.toLong())
    }

    @Test
    fun `disabled loop runs its section once`() {
        val plan = ExecutionPlan.compile(listOf(tap(), loop(5, 1).copy(enabled = false)))
        assertEquals(1, plan.size)
        assertIs<Node.Leaf>(plan[0])
    }

    @Test
    fun `sequential loops stay independent`() {
        val plan = ExecutionPlan.compile(listOf(tap(), loop(2, 1), tap(), swipe(), loop(3, 2)))
        assertEquals(2, plan.size)
        assertEquals(2 + 6L, ExecutionPlan.gesturesPerCycle(plan))
    }

    @Test
    fun `huge loops do not overflow the gesture count`() {
        val plan = ExecutionPlan.compile(listOf(tap(), loop(10_000, 1)))
        assertEquals(10_000L, ExecutionPlan.gesturesPerCycle(plan))
    }

    @Test
    fun `cycle estimate includes waits, durations and gaps`() {
        // tap 60 + gap 50, wait 1000, swipe 300 + gap 50
        val plan = ExecutionPlan.compile(listOf(tap(duration = 60), waitStep(1_000), swipe()))
        assertEquals(60 + 50 + 1_000 + 300 + 50L, ExecutionPlan.estimateCycleMs(plan))
        val looped = ExecutionPlan.compile(listOf(tap(duration = 60), loop(3, 1)))
        assertEquals(3 * 110L, ExecutionPlan.estimateCycleMs(looped))
    }
}
