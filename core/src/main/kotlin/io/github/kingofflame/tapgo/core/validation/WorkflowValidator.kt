package io.github.kingofflame.tapgo.core.validation

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.stop.StopConditions

/** A problem that prevents a workflow from being saved or run. [stepIndex] is null for workflow-level issues. */
data class ValidationIssue(val stepIndex: Int?, val code: Code, val message: String) {
    enum class Code {
        NAME_BLANK,
        NAME_TOO_LONG,
        NO_STEPS,
        TOO_MANY_STEPS,
        NO_ENABLED_GESTURE,
        POINT_OUT_OF_BOUNDS,
        DURATION_OUT_OF_RANGE,
        LOOP_TIMES_OUT_OF_RANGE,
        LOOP_SPAN_OUT_OF_RANGE,
        LOOP_NESTED,
        REPEAT_OUT_OF_RANGE,
        CYCLE_DELAY_OUT_OF_RANGE,
        DUPLICATE_STEP_ID,
        MULTI_TAP_POINTS,
        STOP_RULE_INVALID,
    }
}

object WorkflowValidator {

    fun validate(workflow: Workflow): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        val name = workflow.name.trim()
        if (name.isEmpty()) {
            issues += ValidationIssue(null, ValidationIssue.Code.NAME_BLANK, "Give the workflow a name.")
        } else if (name.length > Limits.MAX_NAME_LENGTH) {
            issues += ValidationIssue(
                null, ValidationIssue.Code.NAME_TOO_LONG,
                "Name must be ${Limits.MAX_NAME_LENGTH} characters or fewer.",
            )
        }

        if (workflow.steps.isEmpty()) {
            issues += ValidationIssue(null, ValidationIssue.Code.NO_STEPS, "Add at least one step.")
        }
        if (workflow.steps.size > Limits.MAX_STEPS) {
            issues += ValidationIssue(
                null, ValidationIssue.Code.TOO_MANY_STEPS,
                "A workflow can have at most ${Limits.MAX_STEPS} steps.",
            )
        }
        if (workflow.steps.isNotEmpty() && workflow.enabledGestureCount == 0) {
            issues += ValidationIssue(
                null, ValidationIssue.Code.NO_ENABLED_GESTURE,
                "Enable at least one tap, swipe or hold step.",
            )
        }
        if (workflow.steps.map { it.id }.toSet().size != workflow.steps.size) {
            issues += ValidationIssue(null, ValidationIssue.Code.DUPLICATE_STEP_ID, "Steps must have unique ids.")
        }

        when (val repeat = workflow.repeat) {
            is Repeat.Times -> if (repeat.count !in Limits.MIN_REPEAT_COUNT..Limits.MAX_REPEAT_COUNT) {
                issues += ValidationIssue(
                    null, ValidationIssue.Code.REPEAT_OUT_OF_RANGE,
                    "Repeat count must be between ${Limits.MIN_REPEAT_COUNT} and ${Limits.MAX_REPEAT_COUNT}.",
                )
            }
            Repeat.UntilStopped -> Unit
        }
        if (workflow.cycleDelayMs !in Limits.MIN_CYCLE_DELAY_MS..Limits.MAX_CYCLE_DELAY_MS) {
            issues += ValidationIssue(
                null, ValidationIssue.Code.CYCLE_DELAY_OUT_OF_RANGE,
                "Delay between repeats must be between 0 ms and 1 hour.",
            )
        }

        StopConditions.validate(workflow.stopRules).forEach {
            issues += ValidationIssue(null, ValidationIssue.Code.STOP_RULE_INVALID, it)
        }

        workflow.steps.forEachIndexed { index, step ->
            validateAction(index, step.action, issues)
            val action = step.action
            if (action is Action.Loop) {
                if (action.span in Limits.MIN_LOOP_SPAN..Limits.MAX_LOOP_SPAN && action.span > index) {
                    issues += ValidationIssue(
                        index, ValidationIssue.Code.LOOP_SPAN_OUT_OF_RANGE,
                        "This loop repeats ${action.span} steps but only $index step(s) come before it.",
                    )
                } else if (action.span <= index) {
                    val section = workflow.steps.subList(index - action.span, index)
                    if (section.any { it.action is Action.Loop }) {
                        issues += ValidationIssue(
                            index, ValidationIssue.Code.LOOP_NESTED,
                            "A loop section cannot contain another loop.",
                        )
                    }
                }
            }
        }
        return issues
    }

    private fun validateAction(index: Int, action: Action, issues: MutableList<ValidationIssue>) {
        fun point(ok: Boolean) {
            if (!ok) {
                issues += ValidationIssue(
                    index, ValidationIssue.Code.POINT_OUT_OF_BOUNDS,
                    "Target position must be on the screen.",
                )
            }
        }

        fun duration(value: Long, range: LongRange, what: String) {
            if (value !in range) {
                issues += ValidationIssue(
                    index, ValidationIssue.Code.DURATION_OUT_OF_RANGE,
                    "$what must be between ${range.first} ms and ${range.last} ms.",
                )
            }
        }

        when (action) {
            is Action.Tap -> {
                point(action.point.isInBounds)
                duration(action.durationMs, Limits.MIN_TAP_DURATION_MS..Limits.MAX_TAP_DURATION_MS, "Tap duration")
            }
            is Action.DoubleTap -> {
                point(action.point.isInBounds)
                duration(action.durationMs, Limits.MIN_TAP_DURATION_MS..Limits.MAX_TAP_DURATION_MS, "Tap duration")
                duration(action.gapMs, Limits.MIN_DOUBLE_TAP_GAP_MS..Limits.MAX_DOUBLE_TAP_GAP_MS, "Double-tap gap")
            }
            is Action.Swipe -> {
                point(action.start.isInBounds && action.end.isInBounds)
                duration(
                    action.durationMs,
                    Limits.MIN_SWIPE_DURATION_MS..Limits.MAX_SWIPE_DURATION_MS,
                    "Swipe duration",
                )
            }
            is Action.MultiTap -> {
                if (action.points.size !in Limits.MIN_MULTI_TAP_POINTS..Limits.MAX_MULTI_TAP_POINTS) {
                    issues += ValidationIssue(
                        index, ValidationIssue.Code.MULTI_TAP_POINTS,
                        "A multi-finger tap uses ${Limits.MIN_MULTI_TAP_POINTS}–${Limits.MAX_MULTI_TAP_POINTS} fingers.",
                    )
                }
                point(action.points.all { it.isInBounds })
                duration(action.durationMs, Limits.MIN_TAP_DURATION_MS..Limits.MAX_TAP_DURATION_MS, "Tap duration")
            }
            is Action.LongPress -> {
                point(action.point.isInBounds)
                duration(action.durationMs, Limits.MIN_LONG_PRESS_MS..Limits.MAX_LONG_PRESS_MS, "Hold duration")
            }
            is Action.Scroll -> {
                point(action.anchor.isInBounds)
                duration(
                    action.durationMs,
                    Limits.MIN_SWIPE_DURATION_MS..Limits.MAX_SWIPE_DURATION_MS,
                    "Scroll duration",
                )
                if (action.distance.isNaN() ||
                    action.distance !in Limits.MIN_SCROLL_DISTANCE..Limits.MAX_SCROLL_DISTANCE
                ) {
                    issues += ValidationIssue(
                        index, ValidationIssue.Code.DURATION_OUT_OF_RANGE,
                        "Scroll distance must be between 10% and 90% of the screen.",
                    )
                }
            }
            is Action.Wait -> duration(action.durationMs, Limits.MIN_WAIT_MS..Limits.MAX_WAIT_MS, "Wait")
            is Action.Loop -> {
                if (action.times !in Limits.MIN_LOOP_TIMES..Limits.MAX_LOOP_TIMES) {
                    issues += ValidationIssue(
                        index, ValidationIssue.Code.LOOP_TIMES_OUT_OF_RANGE,
                        "Loop count must be between ${Limits.MIN_LOOP_TIMES} and ${Limits.MAX_LOOP_TIMES}.",
                    )
                }
                if (action.span !in Limits.MIN_LOOP_SPAN..Limits.MAX_LOOP_SPAN) {
                    issues += ValidationIssue(
                        index, ValidationIssue.Code.LOOP_SPAN_OUT_OF_RANGE,
                        "A loop can cover ${Limits.MIN_LOOP_SPAN}–${Limits.MAX_LOOP_SPAN} steps.",
                    )
                }
            }
        }
    }
}
