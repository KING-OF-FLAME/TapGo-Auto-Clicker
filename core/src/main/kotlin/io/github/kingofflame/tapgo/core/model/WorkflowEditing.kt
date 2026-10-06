package io.github.kingofflame.tapgo.core.model

/** Pure list operations used by the timeline editor. Every function returns a new list. */
object WorkflowEditing {

    fun move(steps: List<Step>, from: Int, to: Int): List<Step> {
        if (from !in steps.indices || to !in steps.indices || from == to) return steps
        return steps.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun moveUp(steps: List<Step>, index: Int): List<Step> = move(steps, index, index - 1)

    fun moveDown(steps: List<Step>, index: Int): List<Step> = move(steps, index, index + 1)

    fun duplicate(steps: List<Step>, index: Int): List<Step> {
        if (index !in steps.indices) return steps
        return steps.toMutableList().apply { add(index + 1, steps[index].copy(id = newId())) }
    }

    fun remove(steps: List<Step>, index: Int): List<Step> {
        if (index !in steps.indices) return steps
        return steps.toMutableList().apply { removeAt(index) }
    }

    fun toggle(steps: List<Step>, index: Int): List<Step> {
        if (index !in steps.indices) return steps
        return steps.toMutableList().apply { this[index] = this[index].copy(enabled = !this[index].enabled) }
    }

    fun replace(steps: List<Step>, index: Int, action: Action): List<Step> {
        if (index !in steps.indices) return steps
        return steps.toMutableList().apply { this[index] = this[index].copy(action = action) }
    }

    fun insert(steps: List<Step>, action: Action, at: Int = steps.size): List<Step> =
        steps.toMutableList().apply { add(at.coerceIn(0, steps.size), Step(action = action)) }

    /** Copy of a workflow with fresh ids, suitable for "Duplicate workflow" and imports. */
    fun cloneWithNewIds(workflow: Workflow, name: String = workflow.name, nowMs: Long = 0): Workflow =
        workflow.copy(
            id = newId(),
            name = name,
            steps = workflow.steps.map { it.copy(id = newId()) },
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )

    fun copyName(original: String): String {
        val suffix = " (copy)"
        return original.trim().take(Limits.MAX_NAME_LENGTH - suffix.length).trimEnd() + suffix
    }

    /**
     * On-screen marker positions of each gesture step, keyed by step id. Tap-like steps have one point,
     * swipes have start + end, scrolls have their start + end finger path.
     */
    fun positionsOf(workflow: Workflow): Map<String, List<NormalizedPoint>> =
        workflow.steps.mapNotNull { step ->
            when (val a = step.action) {
                is Action.Tap -> step.id to listOf(a.point)
                is Action.DoubleTap -> step.id to listOf(a.point)
                is Action.LongPress -> step.id to listOf(a.point)
                is Action.MultiTap -> step.id to a.points
                is Action.Swipe -> step.id to listOf(a.start, a.end)
                is Action.Scroll -> a.path().let { (start, end) -> step.id to listOf(start, end) }
                is Action.Wait, is Action.Loop -> null
            }
        }.toMap()

    /**
     * Applies marker positions (e.g. after the user dragged them on the floating overlay) back to the
     * matching steps. For scrolls, the midpoint of the two handles becomes the new scroll anchor.
     */
    fun applyPositions(workflow: Workflow, positions: Map<String, List<NormalizedPoint>>): Workflow =
        workflow.copy(
            steps = workflow.steps.map { step ->
                val p = positions[step.id]?.map { it.clamped() } ?: return@map step
                if (p.isEmpty()) return@map step
                val action = when (val a = step.action) {
                    is Action.Tap -> a.copy(point = p[0])
                    is Action.DoubleTap -> a.copy(point = p[0])
                    is Action.LongPress -> a.copy(point = p[0])
                    is Action.MultiTap -> if (p.size == a.points.size) a.copy(points = p) else a
                    is Action.Swipe -> if (p.size >= 2) a.copy(start = p[0], end = p[1]) else a
                    is Action.Scroll -> a.copy(
                        anchor = if (p.size >= 2) {
                            NormalizedPoint((p[0].x + p[1].x) / 2f, (p[0].y + p[1].y) / 2f)
                        } else {
                            p[0]
                        },
                    )
                    is Action.Wait, is Action.Loop -> a
                }
                step.copy(action = action)
            },
        )

    /** Keeps the first [count] points and adds staggered new ones when growing. */
    fun resizePoints(points: List<NormalizedPoint>, count: Int): List<NormalizedPoint> =
        if (count <= points.size) points.take(count) else points + (points.size until count).map(::staggeredPoint)

    /** Spread-out default position for the [n]th new step so markers don't pile up in the centre. */
    fun staggeredPoint(n: Int): NormalizedPoint =
        NormalizedPoint(0.3f + 0.2f * (n % 3), 0.3f + 0.12f * ((n / 3) % 4))
}
