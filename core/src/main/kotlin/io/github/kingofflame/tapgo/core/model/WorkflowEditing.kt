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
}
