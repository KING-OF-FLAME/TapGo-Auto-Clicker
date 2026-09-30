package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.validation.ValidationIssue.Code
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkflowValidatorTest {

    private fun codes(vararg steps: Step, repeat: Repeat = Repeat.Times(1), name: String = "Ok", cycleDelay: Long = 0) =
        WorkflowValidator.validate(workflow(*steps, repeat = repeat, cycleDelayMs = cycleDelay).copy(name = name))
            .map { it.code }.toSet()

    @Test
    fun `valid workflow has no issues`() {
        assertEquals(emptySet(), codes(tap(), waitStep(100), swipe(), loop(3, 2)))
    }

    @Test
    fun `empty and blank are rejected`() {
        assertTrue(Code.NO_STEPS in codes())
        assertTrue(Code.NAME_BLANK in codes(tap(), name = "   "))
        assertTrue(Code.NAME_TOO_LONG in codes(tap(), name = "x".repeat(61)))
    }

    @Test
    fun `workflow needs an enabled gesture`() {
        assertTrue(Code.NO_ENABLED_GESTURE in codes(waitStep(10)))
        assertTrue(Code.NO_ENABLED_GESTURE in codes(tap().copy(enabled = false)))
    }

    @Test
    fun `points must be on screen`() {
        assertTrue(Code.POINT_OUT_OF_BOUNDS in codes(Step(action = Action.Tap(NormalizedPoint(1.2f, 0.5f)))))
        assertTrue(Code.POINT_OUT_OF_BOUNDS in codes(Step(action = Action.Tap(NormalizedPoint(Float.NaN, 0.5f)))))
    }

    @Test
    fun `durations are bounded`() {
        assertTrue(Code.DURATION_OUT_OF_RANGE in codes(tap(duration = 0)))
        assertTrue(Code.DURATION_OUT_OF_RANGE in codes(tap(duration = 5_000)))
        assertTrue(Code.DURATION_OUT_OF_RANGE in codes(tap(), waitStep(-1)))
        assertTrue(Code.DURATION_OUT_OF_RANGE in codes(Step(action = Action.LongPress(NormalizedPoint.Center, 100))))
        assertTrue(
            Code.DURATION_OUT_OF_RANGE in
                codes(Step(action = Action.Swipe(NormalizedPoint.Center, NormalizedPoint.Center, 10))),
        )
    }

    @Test
    fun `loop rules`() {
        assertTrue(Code.LOOP_SPAN_OUT_OF_RANGE in codes(tap(), loop(3, 2)))
        assertTrue(Code.LOOP_TIMES_OUT_OF_RANGE in codes(tap(), loop(1, 1)))
        assertTrue(Code.LOOP_SPAN_OUT_OF_RANGE in codes(tap(), loop(3, 0)))
        assertTrue(Code.LOOP_NESTED in codes(tap(), loop(2, 1), tap(), loop(2, 3)))
    }

    @Test
    fun `repeat and cycle delay bounds`() {
        assertTrue(Code.REPEAT_OUT_OF_RANGE in codes(tap(), repeat = Repeat.Times(0)))
        assertTrue(Code.CYCLE_DELAY_OUT_OF_RANGE in codes(tap(), cycleDelay = -5))
        assertEquals(emptySet(), codes(tap(), repeat = Repeat.UntilStopped))
    }

    @Test
    fun `duplicate step ids are rejected`() {
        val step = tap()
        assertTrue(Code.DUPLICATE_STEP_ID in codes(step, step))
    }

    @Test
    fun `issues carry step index`() {
        val issues = WorkflowValidator.validate(workflow(tap(), tap(duration = 0)))
        assertEquals(1, issues.single().stepIndex)
    }
}
