package io.github.kingofflame.tapgo.core.engine

import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.stop.RunSnapshot
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.core.stop.StopConditions
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

data class EngineConfig(
    /** Watchdog: a run is stopped once it has been going for this long (including pauses). */
    val maxRunDurationMs: Long = 60 * 60_000L,
    /** Stop after this many gestures in a row were cancelled by the system. */
    val maxConsecutiveCancellations: Int = 5,
    /** Extra time allowed for the system to confirm a gesture before it is treated as cancelled. */
    val dispatchTimeoutPaddingMs: Long = 3_000L,
    val minGapBetweenGesturesMs: Long = Limits.MIN_GAP_BETWEEN_GESTURES_MS,
    /** How often time and battery stop rules are checked while a run is going. */
    val stopRulePollMs: Long = 1_000L,
) {
    init {
        require(maxRunDurationMs > 0)
        require(maxConsecutiveCancellations > 0)
        require(stopRulePollMs > 0)
        require(minGapBetweenGesturesMs >= Limits.MIN_GAP_BETWEEN_GESTURES_MS) {
            "The minimum gap protects against runaway automation and cannot be lowered."
        }
    }
}

/**
 * Executes one user-defined workflow at a time. Deterministic: it only replays the configured
 * actions, never inspects screen content and never decides on its own what to press.
 *
 * All public methods must be called from the same thread as [scope]'s dispatcher (the main thread
 * on Android).
 */
class WorkflowEngine(
    private val dispatcher: GestureDispatcher,
    private val scope: CoroutineScope,
    private val config: EngineConfig = EngineConfig(),
    private val environment: RunEnvironment = RunEnvironment.System,
) {
    private val _state = MutableStateFlow<RunState>(RunState.Idle)
    val state: StateFlow<RunState> = _state.asStateFlow()

    private val paused = MutableStateFlow(false)
    private var job: Job? = null
    private var stopOutcome: RunOutcome? = null

    val isRunning: Boolean get() = job?.isActive == true

    /**
     * Starts [workflow]. [maxRunDurationMs] overrides the configured watchdog for this run only.
     */
    fun start(workflow: Workflow, maxRunDurationMs: Long = config.maxRunDurationMs): StartResult {
        require(maxRunDurationMs > 0)
        if (isRunning) return StartResult.AlreadyRunning
        val issues = WorkflowValidator.validate(workflow)
        if (issues.isNotEmpty()) return StartResult.Invalid(issues.map { it.message })
        if (!dispatcher.screenSize().isValid) return StartResult.ScreenUnavailable

        val plan = ExecutionPlan.compile(workflow.steps)
        paused.value = false
        stopOutcome = null
        val totalCycles = (workflow.repeat as? Repeat.Times)?.count
        _state.value = RunState.Active(
            workflowName = workflow.name,
            paused = false,
            cycle = 1,
            totalCycles = totalCycles,
            stepIndex = -1,
            gesturesPerformed = 0,
        )
        job = scope.launch { Run(workflow, plan, totalCycles, maxRunDurationMs).execute() }
        return StartResult.Started
    }

    fun pause() {
        if (!isRunning) return
        paused.value = true
        _state.update { if (it is RunState.Active) it.copy(paused = true) else it }
    }

    fun resume() {
        if (!isRunning) return
        paused.value = false
        _state.update { if (it is RunState.Active) it.copy(paused = false) else it }
    }

    fun togglePause() = if (paused.value) resume() else pause()

    /** Hard stop. Cancels the in-flight gesture wait immediately; safe to call at any time. */
    fun stop(outcome: RunOutcome = RunOutcome.StoppedByUser) {
        val current = job ?: return
        if (!current.isActive) return
        if (stopOutcome == null) stopOutcome = outcome
        paused.value = false
        current.cancel()
    }

    /** Forget the last finished run so the UI returns to its idle state. */
    fun clearFinished() {
        if (!isRunning) _state.value = RunState.Idle
    }

    private class GestureFailure(val outcome: RunOutcome) : Exception()

    private inner class Run(
        private val workflow: Workflow,
        private val plan: List<Node>,
        private val totalCycles: Int?,
        private val maxRunDurationMs: Long,
    ) {
        private var cyclesCompleted = 0
        private var gestures = 0L
        private var pendingGapMs = 0L
        private var consecutiveCancellations = 0
        private val startedAtMs = environment.nowMs()
        private var failedStepIndex: Int? = null

        suspend fun execute() {
            val outcome: RunOutcome = try {
                withTimeout(maxRunDurationMs) { runCycles() }
                RunOutcome.Completed
            } catch (e: TimeoutCancellationException) {
                RunOutcome.TimeLimitReached
            } catch (e: GestureFailure) {
                // Thrown from inside withTimeout (e.g. a cycle rule); must be caught before the
                // generic cancellation branch below.
                e.outcome
            } catch (e: CancellationException) {
                finish(stopOutcome ?: RunOutcome.StoppedByUser)
                throw e
            }
            finish(outcome)
        }

        private fun finish(outcome: RunOutcome) {
            _state.value = RunState.Finished(
                workflowName = workflow.name,
                outcome = outcome,
                cyclesCompleted = cyclesCompleted,
                gesturesPerformed = gestures,
                failedStepIndex = failedStepIndex.takeIf { outcome is RunOutcome.Failed || outcome is RunOutcome.ServiceDisconnected },
            )
        }

        private fun snapshot() = RunSnapshot(
            nowMs = environment.nowMs(),
            startedAtMs = startedAtMs,
            cyclesCompleted = cyclesCompleted,
            batteryPercent = environment.batteryPercent(),
            charging = environment.isCharging(),
        )

        private fun metRule(): StopCondition? =
            StopConditions.firstMet(workflow.stopRules, snapshot(), environment.zone())

        private suspend fun runCycles() = coroutineScope {
            // Time and battery rules are polled independently of the steps, so a long Wait step
            // cannot delay a stop. The hard maxRunDuration limit wraps all of this.
            val watchdog = if (workflow.stopRules.isEmpty()) {
                null
            } else {
                launch {
                    while (true) {
                        delay(config.stopRulePollMs)
                        metRule()?.let { throw GestureFailure(RunOutcome.ConditionMet(StopConditions.reason(it))) }
                    }
                }
            }
            try {
                runCyclesInner()
            } finally {
                watchdog?.cancel()
            }
        }

        private suspend fun runCyclesInner() {
            var cycle = 1
            while (true) {
                metRule()?.let { throw GestureFailure(RunOutcome.ConditionMet(StopConditions.reason(it))) }
                updateActive { it.copy(cycle = cycle, stepIndex = -1) }
                runNodes(plan)
                cyclesCompleted = cycle
                if (totalCycles != null && cycle >= totalCycles) return
                metRule()?.let { throw GestureFailure(RunOutcome.ConditionMet(StopConditions.reason(it))) }
                if (workflow.cycleDelayMs > 0) {
                    awaitNotPaused()
                    delay(maxOf(workflow.cycleDelayMs, pendingGapMs))
                    pendingGapMs = 0
                }
                cycle++
            }
        }

        private suspend fun runNodes(nodes: List<Node>) {
            for (node in nodes) {
                when (node) {
                    is Node.Leaf -> runLeaf(node)
                    is Node.Section -> repeat(node.times) { runNodes(node.children) }
                }
            }
        }

        private suspend fun runLeaf(leaf: Node.Leaf) {
            awaitNotPaused()
            failedStepIndex = leaf.index
            updateActive { it.copy(stepIndex = leaf.index) }
            val action = leaf.action
            if (action is Action.Wait) {
                delay(maxOf(action.durationMs, pendingGapMs))
                pendingGapMs = 0
                return
            }
            if (!action.isGesture) return

            if (pendingGapMs > 0) {
                delay(pendingGapMs)
                pendingGapMs = 0
            }
            val size = dispatcher.screenSize()
            if (!size.isValid) throw GestureFailure(RunOutcome.ServiceDisconnected)
            val gesture = GestureMapper.toPixels(action, size)
                ?: throw GestureFailure(RunOutcome.Failed("Unsupported step"))

            val result = withTimeoutOrNull(gesture.totalDurationMs + config.dispatchTimeoutPaddingMs) {
                dispatcher.dispatch(gesture)
            } ?: DispatchResult.Cancelled

            when (result) {
                DispatchResult.Completed -> {
                    consecutiveCancellations = 0
                    gestures++
                    updateActive { it.copy(gesturesPerformed = gestures) }
                }
                DispatchResult.Cancelled -> {
                    consecutiveCancellations++
                    if (consecutiveCancellations >= config.maxConsecutiveCancellations) {
                        throw GestureFailure(
                            RunOutcome.Failed(
                                "Android cancelled $consecutiveCancellations gestures in a row. " +
                                    "Automation was stopped for safety.",
                            ),
                        )
                    }
                }
                DispatchResult.Rejected -> throw GestureFailure(RunOutcome.ServiceDisconnected)
                DispatchResult.Unsupported -> throw GestureFailure(
                    RunOutcome.Failed("This phone can't perform this gesture (too many fingers at once). Use fewer fingers."),
                )
            }
            pendingGapMs = config.minGapBetweenGesturesMs
        }

        private suspend fun awaitNotPaused() {
            if (paused.value) paused.first { !it }
        }

        private inline fun updateActive(crossinline transform: (RunState.Active) -> RunState.Active) {
            _state.update { if (it is RunState.Active) transform(it) else it }
        }
    }
}

/** Converts normalized actions to pixel gestures. Returns null for non-gesture actions. */
object GestureMapper {
    fun toPixels(action: Action, size: ScreenSize): PixelGesture? = when (action) {
        is Action.Tap -> PixelGesture.Press(
            size.toPixelX(action.point.x), size.toPixelY(action.point.y), action.durationMs,
        )
        is Action.LongPress -> PixelGesture.Press(
            size.toPixelX(action.point.x), size.toPixelY(action.point.y), action.durationMs,
        )
        is Action.MultiTap -> PixelGesture.MultiPress(
            action.points.map { size.toPixelX(it.x) to size.toPixelY(it.y) },
            action.durationMs,
        )
        is Action.DoubleTap -> PixelGesture.DoublePress(
            size.toPixelX(action.point.x), size.toPixelY(action.point.y), action.durationMs, action.gapMs,
        )
        is Action.Swipe -> PixelGesture.Stroke(
            size.toPixelX(action.start.x), size.toPixelY(action.start.y),
            size.toPixelX(action.end.x), size.toPixelY(action.end.y),
            action.durationMs,
        )
        is Action.Scroll -> action.path().let { (start, end) ->
            PixelGesture.Stroke(
                size.toPixelX(start.x), size.toPixelY(start.y),
                size.toPixelX(end.x), size.toPixelY(end.y),
                action.durationMs,
            )
        }
        is Action.Wait, is Action.Loop -> null
    }
}
