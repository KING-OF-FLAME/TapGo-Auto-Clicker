package io.github.kingofflame.tapgo.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LooksTwo
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.ScrollDirection
import io.github.kingofflame.tapgo.core.model.Workflow
import kotlin.math.roundToInt

object ActionText {
    fun title(action: Action): String = when (action) {
        is Action.Tap -> "Tap"
        is Action.DoubleTap -> "Double tap"
        is Action.Swipe -> "Swipe"
        is Action.Scroll -> "Scroll"
        is Action.LongPress -> "Hold"
        is Action.MultiTap -> "Multi-finger tap"
        is Action.Wait -> "Wait"
        is Action.Loop -> "Loop section"
    }

    fun icon(action: Action): ImageVector = when (action) {
        is Action.Tap -> Icons.Rounded.TouchApp
        is Action.DoubleTap -> Icons.Rounded.LooksTwo
        is Action.Swipe -> Icons.Rounded.Swipe
        is Action.Scroll -> Icons.Rounded.SwapVert
        is Action.LongPress -> Icons.Rounded.PanTool
        is Action.MultiTap -> Icons.Rounded.BackHand
        is Action.Wait -> Icons.Rounded.HourglassTop
        is Action.Loop -> Icons.Rounded.Repeat
    }

    fun summary(action: Action): String = when (action) {
        is Action.Tap -> "${point(action.point)} · ${ms(action.durationMs)}"
        is Action.DoubleTap -> "${point(action.point)} · gap ${ms(action.gapMs)}"
        is Action.Swipe -> "${point(action.start)} → ${point(action.end)} · ${ms(action.durationMs)}"
        is Action.LongPress -> "${point(action.point)} · hold ${ms(action.durationMs)}"
        is Action.MultiTap -> "${plural(action.points.size, "finger")} together · ${ms(action.durationMs)}"
        is Action.Scroll -> "${direction(action.direction)} · ${(action.distance * 100).roundToInt()}% of screen · ${ms(action.durationMs)}"
        is Action.Wait -> ms(action.durationMs)
        is Action.Loop -> "Repeat the ${plural(action.span, "step")} above × ${action.times}"
    }

    fun direction(d: ScrollDirection): String = when (d) {
        ScrollDirection.Down -> "Scroll down"
        ScrollDirection.Up -> "Scroll up"
        ScrollDirection.Left -> "Scroll left"
        ScrollDirection.Right -> "Scroll right"
    }

    fun point(p: NormalizedPoint): String = "${(p.x * 100).roundToInt()}%, ${(p.y * 100).roundToInt()}%"

    fun ms(value: Long): String = when {
        value < 1_000 -> "$value ms"
        value < 60_000 -> {
            val s = value / 1_000.0
            if (s == s.toLong().toDouble()) "${s.toLong()} s" else String.format(java.util.Locale.US, "%.1f s", s)
        }
        else -> "${value / 60_000} min ${(value % 60_000) / 1_000} s"
    }

    fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}

object WorkflowText {
    fun summary(workflow: Workflow): String {
        val enabled = workflow.steps.filter { it.enabled }
        val gestures = enabled.count { it.action.isGesture }
        val parts = mutableListOf(ActionText.plural(gestures, "action"))
        if (enabled.any { it.action is Action.Loop }) parts += "loops"
        parts += repeat(workflow.repeat)
        return parts.joinToString(" · ")
    }

    fun repeat(repeat: Repeat): String = when (repeat) {
        Repeat.UntilStopped -> "until stopped"
        is Repeat.Times -> if (repeat.count == 1) "runs once" else "× ${repeat.count}"
    }

    fun outcome(outcome: RunOutcome): String = when (outcome) {
        RunOutcome.Completed -> "Finished"
        RunOutcome.StoppedByUser -> "Stopped"
        RunOutcome.TimeLimitReached -> "Stopped at max run time"
        RunOutcome.ScreenTurnedOff -> "Stopped: screen turned off"
        RunOutcome.ServiceDisconnected -> "Stopped: service turned off"
        is RunOutcome.Failed -> outcome.message
        is RunOutcome.ConditionMet -> outcome.reason
    }
}
