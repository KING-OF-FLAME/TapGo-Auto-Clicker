package io.github.kingofflame.tapgo.core.model

/**
 * Hard bounds for every user-configurable value. They keep automation predictable,
 * prevent zero-delay runaway loops and stay within Android's gesture limits
 * (GestureDescription allows at most 60 s per gesture).
 */
object Limits {
    const val MAX_NAME_LENGTH = 60
    const val MAX_STEPS = 200

    const val DEFAULT_TAP_DURATION_MS = 60L
    const val MIN_TAP_DURATION_MS = 10L
    const val MAX_TAP_DURATION_MS = 1_000L

    const val DEFAULT_DOUBLE_TAP_GAP_MS = 120L
    const val MIN_DOUBLE_TAP_GAP_MS = 40L
    const val MAX_DOUBLE_TAP_GAP_MS = 500L

    const val DEFAULT_SWIPE_DURATION_MS = 300L
    const val MIN_SWIPE_DURATION_MS = 50L
    const val MAX_SWIPE_DURATION_MS = 5_000L

    /** Fingers in one multi-finger tap. Android allows up to 10 strokes; 5 keeps it practical. */
    const val MIN_MULTI_TAP_POINTS = 2
    const val MAX_MULTI_TAP_POINTS = 5

    const val DEFAULT_LONG_PRESS_MS = 800L
    const val MIN_LONG_PRESS_MS = 300L
    const val MAX_LONG_PRESS_MS = 10_000L

    const val DEFAULT_SCROLL_DISTANCE = 0.5f
    const val MIN_SCROLL_DISTANCE = 0.1f
    const val MAX_SCROLL_DISTANCE = 0.9f
    const val DEFAULT_SCROLL_DURATION_MS = 350L

    const val MIN_WAIT_MS = 0L
    const val MAX_WAIT_MS = 3_600_000L

    const val MIN_LOOP_TIMES = 2
    const val MAX_LOOP_TIMES = 10_000
    const val MIN_LOOP_SPAN = 1
    const val MAX_LOOP_SPAN = 50

    const val MIN_REPEAT_COUNT = 1
    const val MAX_REPEAT_COUNT = 1_000_000

    const val MIN_CYCLE_DELAY_MS = 0L
    const val MAX_CYCLE_DELAY_MS = 3_600_000L

    /**
     * Minimum spacing the engine always leaves between two gestures, even if the user
     * configured no wait. Caps throughput at 20 gestures per second.
     */
    const val MIN_GAP_BETWEEN_GESTURES_MS = 50L

    /** Quick Auto Click interval bounds. */
    const val MIN_QUICK_INTERVAL_MS = 50L
    const val MAX_QUICK_INTERVAL_MS = 600_000L
    const val DEFAULT_QUICK_INTERVAL_MS = 500L
}
