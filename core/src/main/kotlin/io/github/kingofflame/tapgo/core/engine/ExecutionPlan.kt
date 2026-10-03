package io.github.kingofflame.tapgo.core.engine

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.Step

/**
 * Tree form of a workflow's steps. Loop steps are folded into [Node.Section] nodes so that
 * large loop counts never expand into large in-memory lists.
 */
sealed interface Node {
    /** [index] is the position of the step in the workflow, used for progress reporting. */
    data class Leaf(val index: Int, val action: Action) : Node
    data class Section(val times: Int, val children: List<Node>) : Node
}

object ExecutionPlan {

    /**
     * Builds the execution tree. Assumes the workflow passed validation; disabled steps are dropped.
     * A disabled loop step leaves its section to run once.
     */
    fun compile(steps: List<Step>): List<Node> {
        // Each entry in the working list corresponds to exactly one original step (possibly null when
        // the step is disabled), so loop spans can be resolved by position.
        val working = mutableListOf<Node?>()
        steps.forEachIndexed { index, step ->
            val action = step.action
            if (action is Action.Loop) {
                if (step.enabled && action.span in 1..working.size) {
                    val from = working.size - action.span
                    val children = working.subList(from, working.size).filterNotNull()
                    repeat(action.span) { working.removeAt(working.size - 1) }
                    // Keep positional alignment: the section occupies the first slot, the rest become null.
                    working += Node.Section(action.times, children)
                    repeat(action.span - 1) { working += null }
                }
                working += null // the loop step itself
            } else {
                working += if (step.enabled) Node.Leaf(index, action) else null
            }
        }
        return working.filterNotNull()
    }

    /** Number of gestures one pass over [nodes] performs, saturating at Long.MAX_VALUE. */
    fun gesturesPerCycle(nodes: List<Node>): Long = nodes.fold(0L) { acc, node ->
        val add = when (node) {
            is Node.Leaf -> if (node.action.isGesture) 1L else 0L
            is Node.Section -> {
                val inner = gesturesPerCycle(node.children)
                if (inner != 0L && node.times > Long.MAX_VALUE / inner) Long.MAX_VALUE else inner * node.times
            }
        }
        if (Long.MAX_VALUE - acc < add) Long.MAX_VALUE else acc + add
    }

    /**
     * Approximate duration of one pass over [nodes] in milliseconds, including the enforced
     * minimum gap after each gesture. Saturates at Long.MAX_VALUE.
     */
    fun estimateCycleMs(nodes: List<Node>, minGapMs: Long = Limits.MIN_GAP_BETWEEN_GESTURES_MS): Long =
        nodes.fold(0L) { acc, node ->
            val add = when (node) {
                is Node.Leaf -> when (val a = node.action) {
                    is Action.Wait -> a.durationMs
                    is Action.Tap -> a.durationMs + minGapMs
                    is Action.LongPress -> a.durationMs + minGapMs
                    is Action.MultiTap -> a.durationMs + minGapMs
                    is Action.DoubleTap -> a.durationMs * 2 + a.gapMs + minGapMs
                    is Action.Swipe -> a.durationMs + minGapMs
                    is Action.Scroll -> a.durationMs + minGapMs
                    is Action.Loop -> 0L
                }
                is Node.Section -> {
                    val inner = estimateCycleMs(node.children, minGapMs)
                    if (inner != 0L && node.times > Long.MAX_VALUE / inner) Long.MAX_VALUE else inner * node.times
                }
            }
            if (Long.MAX_VALUE - acc < add) Long.MAX_VALUE else acc + add
        }
}
