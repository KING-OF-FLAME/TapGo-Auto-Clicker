package io.github.kingofflame.tapgo.core.engine

/** Why a run ended. */
sealed interface RunOutcome {
    data object Completed : RunOutcome
    data object StoppedByUser : RunOutcome
    data object TimeLimitReached : RunOutcome
    data object ScreenTurnedOff : RunOutcome
    data object ServiceDisconnected : RunOutcome
    data class Failed(val message: String) : RunOutcome

    /** A "run until" rule was met; [reason] is human readable, e.g. "Reached 50 cycles". */
    data class ConditionMet(val reason: String) : RunOutcome
}

sealed interface RunState {
    data object Idle : RunState

    data class Active(
        val workflowName: String,
        val paused: Boolean,
        /** 1-based cycle number. */
        val cycle: Int,
        /** Null when repeating until stopped. */
        val totalCycles: Int?,
        /** Index of the step currently executing, or -1 between steps. */
        val stepIndex: Int,
        val gesturesPerformed: Long,
    ) : RunState

    data class Finished(
        val workflowName: String,
        val outcome: RunOutcome,
        val cyclesCompleted: Int,
        val gesturesPerformed: Long,
        /** Index of the step that was running when the run failed, if it failed on a step. */
        val failedStepIndex: Int? = null,
    ) : RunState

    val isActive: Boolean get() = this is Active
}

sealed interface StartResult {
    data object Started : StartResult
    data object AlreadyRunning : StartResult
    data class Invalid(val reasons: List<String>) : StartResult
    data object ScreenUnavailable : StartResult
}
