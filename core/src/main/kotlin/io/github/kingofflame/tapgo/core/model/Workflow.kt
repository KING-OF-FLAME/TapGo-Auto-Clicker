package io.github.kingofflame.tapgo.core.model

import io.github.kingofflame.tapgo.core.stop.StopCondition
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * A point expressed as a fraction of the full display size (0.0 – 1.0 on each axis).
 *
 * Storing fractions instead of pixels keeps saved workflows stable across density changes,
 * display-size settings and devices. The engine converts to pixels right before dispatch.
 */
@Serializable
data class NormalizedPoint(val x: Float, val y: Float) {
    val isInBounds: Boolean get() = x in 0f..1f && y in 0f..1f && !x.isNaN() && !y.isNaN()

    fun clamped(): NormalizedPoint = NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))

    companion object {
        val Center = NormalizedPoint(0.5f, 0.5f)
    }
}

/** One deterministic, user-defined action. Nothing here observes or interprets the screen. */
@Serializable
sealed interface Action {

    @Serializable
    @SerialName("tap")
    data class Tap(
        val point: NormalizedPoint,
        val durationMs: Long = Limits.DEFAULT_TAP_DURATION_MS,
    ) : Action

    @Serializable
    @SerialName("double_tap")
    data class DoubleTap(
        val point: NormalizedPoint,
        val durationMs: Long = Limits.DEFAULT_TAP_DURATION_MS,
        val gapMs: Long = Limits.DEFAULT_DOUBLE_TAP_GAP_MS,
    ) : Action

    @Serializable
    @SerialName("swipe")
    data class Swipe(
        val start: NormalizedPoint,
        val end: NormalizedPoint,
        val durationMs: Long = Limits.DEFAULT_SWIPE_DURATION_MS,
    ) : Action

    /** Several fingers touch down together, e.g. for games that need two buttons at once. */
    @Serializable
    @SerialName("multi_tap")
    data class MultiTap(
        val points: List<NormalizedPoint>,
        val durationMs: Long = Limits.DEFAULT_TAP_DURATION_MS,
    ) : Action

    @Serializable
    @SerialName("long_press")
    data class LongPress(
        val point: NormalizedPoint,
        val durationMs: Long = Limits.DEFAULT_LONG_PRESS_MS,
    ) : Action

    /**
     * Scrolls the content in [direction] by moving a finger across [distance] (fraction of the screen
     * along that axis), centred on [anchor]. "Down" reveals content further down (finger moves up).
     */
    @Serializable
    @SerialName("scroll")
    data class Scroll(
        val direction: ScrollDirection = ScrollDirection.Down,
        val distance: Float = Limits.DEFAULT_SCROLL_DISTANCE,
        val durationMs: Long = Limits.DEFAULT_SCROLL_DURATION_MS,
        val anchor: NormalizedPoint = NormalizedPoint.Center,
    ) : Action {
        /** Start and end of the finger path, clamped to the screen. */
        fun path(): Pair<NormalizedPoint, NormalizedPoint> {
            val half = distance / 2f
            val (sx, sy, ex, ey) = when (direction) {
                ScrollDirection.Down -> listOf(anchor.x, anchor.y + half, anchor.x, anchor.y - half)
                ScrollDirection.Up -> listOf(anchor.x, anchor.y - half, anchor.x, anchor.y + half)
                ScrollDirection.Right -> listOf(anchor.x + half, anchor.y, anchor.x - half, anchor.y)
                ScrollDirection.Left -> listOf(anchor.x - half, anchor.y, anchor.x + half, anchor.y)
            }
            return NormalizedPoint(sx, sy).clamped() to NormalizedPoint(ex, ey).clamped()
        }
    }

    @Serializable
    @SerialName("wait")
    data class Wait(val durationMs: Long) : Action

    /**
     * Repeats the [span] steps directly above this one so that section runs [times] times in total.
     * Sections cannot contain another loop.
     */
    @Serializable
    @SerialName("loop")
    data class Loop(val times: Int, val span: Int) : Action

    val isGesture: Boolean
        get() = this is Tap || this is DoubleTap || this is Swipe || this is LongPress || this is Scroll ||
            this is MultiTap
}

@Serializable
enum class ScrollDirection {
    @SerialName("down") Down,
    @SerialName("up") Up,
    @SerialName("left") Left,
    @SerialName("right") Right,
}

@Serializable
data class Step(
    val id: String = newId(),
    val action: Action,
    val enabled: Boolean = true,
)

@Serializable
sealed interface Repeat {
    @Serializable
    @SerialName("times")
    data class Times(val count: Int) : Repeat

    @Serializable
    @SerialName("until_stopped")
    data object UntilStopped : Repeat
}

@Serializable
data class Workflow(
    val id: String = newId(),
    val name: String,
    val steps: List<Step>,
    val repeat: Repeat = Repeat.Times(1),
    val cycleDelayMs: Long = 0,
    val createdAtMs: Long = 0,
    val updatedAtMs: Long = 0,
    /** "Run until" rules; the run stops when any of them is met. */
    val stopRules: List<StopCondition> = emptyList(),
) {
    val enabledGestureCount: Int get() = steps.count { it.enabled && it.action.isGesture }
}

fun newId(): String = UUID.randomUUID().toString()
