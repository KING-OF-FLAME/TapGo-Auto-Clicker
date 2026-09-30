package io.github.kingofflame.tapgo.core.model

/** A target placed on screen from the floating controller. */
sealed interface QuickTarget {
    val id: String
    val enabled: Boolean

    data class TapTarget(
        override val id: String = newId(),
        val point: NormalizedPoint,
        override val enabled: Boolean = true,
    ) : QuickTarget

    data class SwipeTarget(
        override val id: String = newId(),
        val start: NormalizedPoint,
        val end: NormalizedPoint,
        override val enabled: Boolean = true,
    ) : QuickTarget
}

/** Settings chosen on the Quick Auto Click screen. */
data class QuickSettings(
    val intervalMs: Long = Limits.DEFAULT_QUICK_INTERVAL_MS,
    val tapDurationMs: Long = Limits.DEFAULT_TAP_DURATION_MS,
    val swipeDurationMs: Long = Limits.DEFAULT_SWIPE_DURATION_MS,
    val repeat: Repeat = Repeat.UntilStopped,
) {
    fun sanitized(): QuickSettings = copy(
        intervalMs = intervalMs.coerceIn(Limits.MIN_QUICK_INTERVAL_MS, Limits.MAX_QUICK_INTERVAL_MS),
        tapDurationMs = tapDurationMs.coerceIn(Limits.MIN_TAP_DURATION_MS, Limits.MAX_TAP_DURATION_MS),
        swipeDurationMs = swipeDurationMs.coerceIn(Limits.MIN_SWIPE_DURATION_MS, Limits.MAX_SWIPE_DURATION_MS),
        repeat = when (repeat) {
            is Repeat.Times -> Repeat.Times(repeat.count.coerceIn(Limits.MIN_REPEAT_COUNT, Limits.MAX_REPEAT_COUNT))
            Repeat.UntilStopped -> repeat
        },
    )
}

object QuickSessionBuilder {
    /**
     * Turns targets into a workflow: each enabled target in order, followed by the chosen interval.
     * Disabled targets are kept as disabled steps so they survive "Save as workflow".
     */
    fun build(name: String, targets: List<QuickTarget>, settings: QuickSettings): Workflow {
        val s = settings.sanitized()
        val steps = buildList {
            targets.forEach { target ->
                val action = when (target) {
                    is QuickTarget.TapTarget -> Action.Tap(target.point.clamped(), s.tapDurationMs)
                    is QuickTarget.SwipeTarget ->
                        Action.Swipe(target.start.clamped(), target.end.clamped(), s.swipeDurationMs)
                }
                add(Step(action = action, enabled = target.enabled))
                add(Step(action = Action.Wait(s.intervalMs), enabled = target.enabled))
            }
        }
        return Workflow(name = name, steps = steps, repeat = s.repeat)
    }
}
