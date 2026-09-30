package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.codec.WorkflowCodec
import io.github.kingofflame.tapgo.core.engine.GestureMapper
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.ScreenSize
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.ScrollDirection
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.validation.ValidationIssue
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrollTest {
    private val size = ScreenSize(1001, 2001)

    @Test
    fun `scroll down moves the finger upwards`() {
        val g = GestureMapper.toPixels(Action.Scroll(ScrollDirection.Down, 0.5f), size) as PixelGesture.Stroke
        assertEquals(500f, g.startX)
        assertEquals(1500f, g.startY)
        assertEquals(500f, g.endY)
    }

    @Test
    fun `scroll up and sideways`() {
        val up = GestureMapper.toPixels(Action.Scroll(ScrollDirection.Up, 0.4f), size) as PixelGesture.Stroke
        assertTrue(up.endY > up.startY)
        val right = GestureMapper.toPixels(Action.Scroll(ScrollDirection.Right, 0.4f), size) as PixelGesture.Stroke
        assertTrue(right.endX < right.startX)
        val left = GestureMapper.toPixels(Action.Scroll(ScrollDirection.Left, 0.4f), size) as PixelGesture.Stroke
        assertTrue(left.endX > left.startX)
    }

    @Test
    fun `scroll path is clamped to the screen`() {
        val (start, end) = Action.Scroll(ScrollDirection.Down, 0.9f, anchor = NormalizedPoint(0.5f, 0.95f)).path()
        assertTrue(start.isInBounds && end.isInBounds)
    }

    @Test
    fun `scroll is validated and round-trips through JSON`() {
        val ok = workflow(Step(action = Action.Scroll(ScrollDirection.Left)))
        assertTrue(WorkflowValidator.validate(ok).isEmpty())
        val bad = workflow(Step(action = Action.Scroll(distance = 2f)))
        assertTrue(WorkflowValidator.validate(bad).any { it.code == ValidationIssue.Code.DURATION_OUT_OF_RANGE })
        val text = WorkflowCodec.encodeSteps(ok.steps)
        assertTrue(text.contains("\"type\":\"scroll\"") && text.contains("\"left\""))
        assertEquals(ok.steps, WorkflowCodec.decodeSteps(text))
    }

    @Test
    fun `new steps are enabled by default`() {
        assertTrue(Step(action = Action.Scroll()).enabled)
        val decoded = WorkflowCodec.decodeSteps("""[{"id":"a","action":{"type":"tap","point":{"x":0.5,"y":0.5}}}]""")
        assertTrue(decoded.single().enabled)
    }
}
