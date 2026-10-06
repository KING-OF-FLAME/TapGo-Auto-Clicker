package io.github.kingofflame.tapgo.core.chain

import io.github.kingofflame.tapgo.core.engine.RunEnvironment
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.engine.StartResult
import io.github.kingofflame.tapgo.core.engine.WorkflowEngine
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.stop.RunSnapshot
import io.github.kingofflame.tapgo.core.stop.StopConditions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

sealed interface ChainState {
    data object Idle : ChainState

    data class Active(
        val chainName: String,
        val cycle: Int,
        val totalCycles: Int?,
        /** 0-based index of the item running or about to run. */
        val itemIndex: Int,
        val itemCount: Int,
        val workflowName: String,
        val paused: Boolean,
        /** True during the delay after an item. */
        val waiting: Boolean,
        val gesturesPerformed: Long,
    ) : ChainState

    data class Finished(
        val chainName: String,
        val outcome: RunOutcome,
        val cyclesCompleted: Int,
        val gesturesPerformed: Long,
        /** Workflows that failed but were skipped (Skip & continue), or the one that stopped the chain. */
        val failures: List<ChainFailure>,
    ) : ChainState
}

data class ChainFailure(val itemIndex: Int, val workflowName: String, val reason: String)

/**
 * Runs a [Chain] by starting each workflow on the shared [WorkflowEngine] and waiting for it to
 * finish. All gestures, pauses and per-workflow stop rules therefore behave exactly as in a single
 * run; this class only adds ordering, delays, repeats, failure policy and chain-level stop rules.
 *
 * Must be used from the engine's thread (the main thread on Android).
 */
class ChainRunner(
    private val engine: WorkflowEngine,
    private val scope: CoroutineScope,
    private val environment: RunEnvironment = RunEnvironment.System,
    private val stopRulePollMs: Long = 1_000L,
) {
    private val _state = MutableStateFlow<ChainState>(ChainState.Idle)
    val state: StateFlow<ChainState> = _state.asStateFlow()

    private val paused = MutableStateFlow(false)
    private var job: Job? = null
    private var stopOutcome: RunOutcome? = null

    val isRunning: Boolean get() = job?.isActive == true

    private class ChainEnd(val outcome: RunOutcome) : Exception()

    fun start(chain: Chain, workflows: Map<String, Workflow>, maxRunDurationMs: Long): StartResult {
        require(maxRunDurationMs > 0)
        if (isRunning || engine.isRunning) return StartResult.AlreadyRunning
        val issues = Chains.validate(chain, workflows)
        if (issues.isNotEmpty()) return StartResult.Invalid(issues)
        val resolved = Chains.resolve(chain, workflows)
        val totalCycles = (chain.repeat as? Repeat.Times)?.count
        paused.value = false
        stopOutcome = null
        _state.value = ChainState.Active(chain.name, 1, totalCycles, 0, resolved.size, resolved.first().name, false, false, 0)
        job = scope.launch { execute(chain, resolved, totalCycles, maxRunDurationMs) }
        return StartResult.Started
    }

    fun pause() {
        if (!isRunning) return
        paused.value = true
        engine.pause()
        _state.update { if (it is ChainState.Active) it.copy(paused = true) else it }
    }

    fun resume() {
        if (!isRunning) return
        paused.value = false
        engine.resume()
        _state.update { if (it is ChainState.Active) it.copy(paused = false) else it }
    }

    fun togglePause() = if (paused.value) resume() else pause()

    /** Stops the chain and the workflow currently running. Safe to call at any time. */
    fun stop(outcome: RunOutcome = RunOutcome.StoppedByUser) {
        val current = job ?: return
        if (!current.isActive) return
        if (stopOutcome == null) stopOutcome = outcome
        paused.value = false
        engine.stop(outcome)
        current.cancel()
    }

    fun clearFinished() {
        if (!isRunning) _state.value = ChainState.Idle
    }

    private suspend fun execute(chain: Chain, items: List<Workflow>, totalCycles: Int?, maxMs: Long) {
        val startedAt = environment.nowMs()
        var cycles = 0
        var gestures = 0L
        val failures = mutableListOf<ChainFailure>()

        fun finish(outcome: RunOutcome) {
            _state.value = ChainState.Finished(chain.name, outcome, cycles, gestures, failures.toList())
        }

        fun ruleMet() = StopConditions.firstMet(
            chain.stopRules,
            RunSnapshot(environment.nowMs(), startedAt, cycles, environment.batteryPercent(), environment.isCharging()),
            environment.zone(),
        )

        suspend fun awaitNotPaused() {
            if (paused.value) paused.first { !it }
        }

        val outcome: RunOutcome = try {
            withTimeout(maxMs) {
                coroutineScope {
                    val watchdog = if (chain.stopRules.isEmpty()) {
                        null
                    } else {
                        launch {
                            while (true) {
                                delay(stopRulePollMs)
                                ruleMet()?.let { throw ChainEnd(RunOutcome.ConditionMet(StopConditions.reason(it))) }
                            }
                        }
                    }
                    try {
                        var cycle = 1
                        while (true) {
                            ruleMet()?.let { throw ChainEnd(RunOutcome.ConditionMet(StopConditions.reason(it))) }
                            items.forEachIndexed { index, wf ->
                                awaitNotPaused()
                                _state.update {
                                    if (it is ChainState.Active) {
                                        it.copy(cycle = cycle, itemIndex = index, workflowName = wf.name, waiting = false, gesturesPerformed = gestures)
                                    } else {
                                        it
                                    }
                                }
                                // The previous workflow's coroutine may still be unwinding.
                                while (engine.isRunning) delay(10)
                                val remaining = (maxMs - (environment.nowMs() - startedAt)).coerceAtLeast(1)
                                val finished = when (val r = engine.start(wf, remaining)) {
                                    StartResult.Started ->
                                        engine.state.first { it is RunState.Finished } as RunState.Finished
                                    is StartResult.Invalid -> RunState.Finished(wf.name, RunOutcome.Failed(r.reasons.first()), 0, 0)
                                    StartResult.AlreadyRunning -> RunState.Finished(wf.name, RunOutcome.Failed("Another run is active."), 0, 0)
                                    StartResult.ScreenUnavailable -> throw ChainEnd(RunOutcome.ServiceDisconnected)
                                }
                                gestures += finished.gesturesPerformed
                                when (val o = finished.outcome) {
                                    RunOutcome.Completed, is RunOutcome.ConditionMet -> Unit
                                    is RunOutcome.Failed -> {
                                        failures += ChainFailure(index, wf.name, o.message)
                                        if (chain.onFailure == OnFailure.StopChain) {
                                            throw ChainEnd(RunOutcome.Failed("“${wf.name}” failed: ${o.message}"))
                                        }
                                    }
                                    // The user or the system ended the run: the whole chain ends the same way.
                                    else -> throw ChainEnd(o)
                                }
                                val pause = chain.items[index].delayAfterMs
                                val last = index == items.lastIndex
                                if (pause > 0 && !(last && totalCycles != null && cycle >= totalCycles)) {
                                    _state.update { if (it is ChainState.Active) it.copy(waiting = true, gesturesPerformed = gestures) else it }
                                    awaitNotPaused()
                                    delay(pause)
                                }
                            }
                            cycles = cycle
                            if (totalCycles != null && cycle >= totalCycles) break
                            cycle++
                        }
                    } finally {
                        watchdog?.cancel()
                    }
                }
            }
            RunOutcome.Completed
        } catch (e: TimeoutCancellationException) {
            engine.stop(RunOutcome.TimeLimitReached)
            RunOutcome.TimeLimitReached
        } catch (e: ChainEnd) {
            engine.stop(e.outcome)
            e.outcome
        } catch (e: CancellationException) {
            finish(stopOutcome ?: RunOutcome.StoppedByUser)
            throw e
        }
        finish(outcome)
    }
}
