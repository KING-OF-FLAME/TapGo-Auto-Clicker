package io.github.kingofflame.tapgo.core.model

import kotlin.math.hypot

/**
 * Watch Me: turns touches the user made while recording into workflow steps, keeping the pauses
 * between them as Wait steps so the replay has the same rhythm.
 */
class Recording {
    private val _steps = mutableListOf<Step>()
    val steps: List<Step> get() = _steps.toList()

    private var lastUpAtMs: Long? = null

    /** Number of gesture steps recorded (waits not counted). */
    val gestureCount: Int get() = _steps.count { it.action.isGesture }

    val isFull: Boolean get() = _steps.size + 2 > Limits.MAX_STEPS

    /**
     * Adds one finger touch. Points are normalized; times are uptime milliseconds.
     * [moved] is the largest distance (normalized, screen diagonal = ~1.4) the finger strayed from
     * where it went down. Returns the recorded action, or null when the recording is full.
     */
    fun add(down: NormalizedPoint, up: NormalizedPoint, downAtMs: Long, upAtMs: Long, moved: Float): Action? {
        if (isFull) return null
        val action = classify(down.clamped(), up.clamped(), (upAtMs - downAtMs).coerceAtLeast(0), moved)
        lastUpAtMs?.let { previous ->
            val gap = (downAtMs - previous).coerceIn(Limits.MIN_WAIT_MS, Limits.MAX_WAIT_MS)
            _steps += Step(action = Action.Wait(gap))
        }
        _steps += Step(action = action)
        lastUpAtMs = upAtMs
        return action
    }

    /** Removes the last gesture and the wait before it. */
    fun undo() {
        if (_steps.isEmpty()) return
        _steps.removeAt(_steps.lastIndex)
        if (_steps.lastOrNull()?.action is Action.Wait) _steps.removeAt(_steps.lastIndex)
        if (_steps.isEmpty()) lastUpAtMs = null
    }

    fun toWorkflow(name: String, nowMs: Long): Workflow =
        Workflow(name = name.take(Limits.MAX_NAME_LENGTH), steps = steps, repeat = Repeat.Times(1), createdAtMs = nowMs, updatedAtMs = nowMs)

    companion object {
        /** Movement below this (fraction of the screen) still counts as a tap or hold. */
        const val MOVE_THRESHOLD = 0.03f

        /** Presses at least this long become holds. */
        const val HOLD_THRESHOLD_MS = 450L

        fun classify(down: NormalizedPoint, up: NormalizedPoint, durationMs: Long, moved: Float): Action {
            val travel = hypot(up.x - down.x, up.y - down.y)
            return when {
                maxOf(moved, travel) >= MOVE_THRESHOLD -> Action.Swipe(
                    down, up, durationMs.coerceIn(Limits.MIN_SWIPE_DURATION_MS, Limits.MAX_SWIPE_DURATION_MS),
                )
                durationMs >= HOLD_THRESHOLD_MS -> Action.LongPress(
                    down, durationMs.coerceIn(Limits.MIN_LONG_PRESS_MS, Limits.MAX_LONG_PRESS_MS),
                )
                else -> Action.Tap(down, durationMs.coerceIn(Limits.MIN_TAP_DURATION_MS, Limits.MAX_TAP_DURATION_MS))
            }
        }
    }
}
