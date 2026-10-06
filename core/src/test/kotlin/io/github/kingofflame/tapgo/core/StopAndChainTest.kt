package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.chain.Chain
import io.github.kingofflame.tapgo.core.chain.ChainItem
import io.github.kingofflame.tapgo.core.chain.ChainRunner
import io.github.kingofflame.tapgo.core.chain.ChainState
import io.github.kingofflame.tapgo.core.chain.Chains
import io.github.kingofflame.tapgo.core.chain.OnFailure
import io.github.kingofflame.tapgo.core.engine.DispatchResult
import io.github.kingofflame.tapgo.core.engine.EngineConfig
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.RunEnvironment
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.engine.StartResult
import io.github.kingofflame.tapgo.core.engine.WorkflowEngine
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.stop.RunSnapshot
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.core.stop.StopConditions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StopAndChainTest {
    private val utc = ZoneId.of("UTC")

    private class TestEnv(val clock: () -> Long) : RunEnvironment {
        var battery: Int? = 80
        var charging = false
        override fun nowMs() = clock()
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun batteryPercent() = battery
        override fun isCharging() = charging
    }

    private fun TestScope.setup(result: (PixelGesture) -> DispatchResult = { DispatchResult.Completed }): Triple<WorkflowEngine, FakeDispatcher, TestEnv> {
        val env = TestEnv { testScheduler.currentTime }
        val dispatcher = FakeDispatcher(result = result, clock = { testScheduler.currentTime })
        return Triple(WorkflowEngine(dispatcher, backgroundScope, EngineConfig(), env), dispatcher, env)
    }

    private fun TestScope.settle(ms: Long = 10 * 60_000L) {
        advanceTimeBy(ms)
        runCurrent()
    }

    // ---- rules ---------------------------------------------------------------------------------

    @Test
    fun `rules evaluate the snapshot`() {
        val s = RunSnapshot(nowMs = 120_000, startedAtMs = 0, cyclesCompleted = 3, batteryPercent = 15, charging = false)
        assertTrue(StopConditions.isMet(StopCondition.Cycles(3), s, utc))
        assertFalse(StopConditions.isMet(StopCondition.Cycles(4), s, utc))
        assertTrue(StopConditions.isMet(StopCondition.Elapsed(2), s, utc))
        assertTrue(StopConditions.isMet(StopCondition.BatteryBelow(20), s, utc))
        assertFalse(StopConditions.isMet(StopCondition.BatteryBelow(20), s.copy(charging = true), utc))
        assertFalse(StopConditions.isMet(StopCondition.BatteryBelow(20), s.copy(batteryPercent = null), utc))
    }

    @Test
    fun `clock rule fires at the next occurrence after the start`() {
        val start = ZonedDateTime.of(2026, 10, 3, 22, 0, 0, 0, utc).toInstant().toEpochMilli()
        val rule = StopCondition.AtClockTime(6, 30)
        assertEquals(ZonedDateTime.of(2026, 10, 4, 6, 30, 0, 0, utc).toInstant().toEpochMilli(), StopConditions.deadline(rule, start, utc))
        assertEquals("06:30", StopConditions.describe(rule))
    }

    @Test
    fun `invalid rules are reported`() {
        assertTrue(StopConditions.validate(listOf(StopCondition.Cycles(0))).isNotEmpty())
        assertTrue(StopConditions.validate(listOf(StopCondition.BatteryBelow(1))).isNotEmpty())
        assertTrue(StopConditions.validate(listOf(StopCondition.Cycles(2), StopCondition.Cycles(3))).isNotEmpty())
        assertTrue(StopConditions.validate(listOf(StopCondition.Cycles(2), StopCondition.Elapsed(5))).isEmpty())
    }

    // ---- engine --------------------------------------------------------------------------------

    @Test
    fun `cycle rule stops an endless workflow`() = runTest {
        val (engine, dispatcher) = setup()
        engine.start(workflow(tap(), repeat = Repeat.UntilStopped).copy(stopRules = listOf(StopCondition.Cycles(4))))
        settle()
        val finished = assertIs<RunState.Finished>(engine.state.value)
        assertIs<RunOutcome.ConditionMet>(finished.outcome)
        assertEquals(4, finished.cyclesCompleted)
        assertEquals(4, dispatcher.dispatched.size)
    }

    @Test
    fun `battery rule stops even during a long wait`() = runTest {
        val (engine, _, env) = setup()
        engine.start(workflow(tap(), waitStep(3_600_000), repeat = Repeat.UntilStopped).copy(stopRules = listOf(StopCondition.BatteryBelow(20))))
        settle(5_000)
        assertTrue(engine.isRunning)
        env.battery = 10
        settle(2_000)
        val finished = assertIs<RunState.Finished>(engine.state.value)
        assertEquals(RunOutcome.ConditionMet("Battery dropped below 20%"), finished.outcome)
    }

    @Test
    fun `any of several rules ends the run and the hard limit still applies`() = runTest {
        val (engine, _) = setup()
        engine.start(
            workflow(tap(), waitStep(1_000), repeat = Repeat.UntilStopped)
                .copy(stopRules = listOf(StopCondition.Cycles(1_000_000), StopCondition.Elapsed(1))),
        )
        settle()
        assertEquals(RunOutcome.ConditionMet("Ran for 1 min"), (engine.state.value as RunState.Finished).outcome)

        // A rule that is never met cannot outlive maxRunDuration.
        engine.start(workflow(tap(), waitStep(1_000), repeat = Repeat.UntilStopped).copy(stopRules = listOf(StopCondition.BatteryBelow(5))), maxRunDurationMs = 30_000)
        settle()
        assertEquals(RunOutcome.TimeLimitReached, (engine.state.value as RunState.Finished).outcome)
    }

    @Test
    fun `failed step index is reported`() = runTest {
        val (engine, _) = setup(result = { DispatchResult.Rejected })
        engine.start(workflow(waitStep(10), tap()))
        settle()
        val finished = assertIs<RunState.Finished>(engine.state.value)
        assertEquals(RunOutcome.ServiceDisconnected, finished.outcome)
        assertEquals(1, finished.failedStepIndex)
    }

    @Test
    fun `multi-finger tap dispatches all points at once`() = runTest {
        val (engine, dispatcher) = setup()
        val points = listOf(NormalizedPoint(0.25f, 0.5f), NormalizedPoint(0.75f, 0.5f), NormalizedPoint(0.5f, 0.25f))
        engine.start(Workflow(name = "Multi", steps = listOf(Step(action = Action.MultiTap(points, 200)))))
        settle()
        val press = assertIs<PixelGesture.MultiPress>(dispatcher.dispatched.single())
        assertEquals(3, press.points.size)
        assertEquals(200, press.durationMs)
    }

    // ---- chains --------------------------------------------------------------------------------

    private val a = Workflow(id = "a", name = "A", steps = listOf(tap(0.1f)))
    private val b = Workflow(id = "b", name = "B", steps = listOf(tap(0.2f), tap(0.3f)))
    private val endless = Workflow(id = "e", name = "Endless", steps = listOf(tap(0.4f)), repeat = Repeat.UntilStopped)
    private val all = listOf(a, b, endless).associateBy { it.id }

    @Test
    fun `chain validation catches deleted, endless and empty chains`() {
        assertTrue(Chains.validate(Chain(name = "Empty", items = emptyList()), all).isNotEmpty())
        assertTrue(Chains.validate(Chain(name = "Gone", items = listOf(ChainItem(workflowId = "deleted"))), all).any { "deleted" in it })
        assertTrue(Chains.validate(Chain(name = "Loop", items = listOf(ChainItem(workflowId = "e"))), all).any { "never move on" in it })
        assertTrue(Chains.validate(Chain(name = "Ok", items = listOf(ChainItem(workflowId = "e", repeatTimes = 2))), all).isEmpty())
        assertEquals(Repeat.Times(2), Chains.resolve(Chain(name = "Ok", items = listOf(ChainItem(workflowId = "e", repeatTimes = 2))), all).single().repeat)
    }

    @Test
    fun `chain runs workflows in order with delays and repeats`() = runTest {
        val (engine, dispatcher, env) = setup()
        val runner = ChainRunner(engine, backgroundScope, env)
        val chain = Chain(
            name = "Morning",
            items = listOf(ChainItem(workflowId = "a", delayAfterMs = 5_000), ChainItem(workflowId = "b", repeatTimes = 2)),
            repeat = Repeat.Times(2),
        )
        assertEquals(StartResult.Started, runner.start(chain, all, 60 * 60_000L))
        settle()
        val finished = assertIs<ChainState.Finished>(runner.state.value)
        assertEquals(RunOutcome.Completed, finished.outcome)
        assertEquals(2, finished.cyclesCompleted)
        // per cycle: A (1 tap) + B twice (2 taps each) = 5
        assertEquals(10, dispatcher.dispatched.size)
        assertEquals(10, finished.gesturesPerformed)
        // The 5 s delay separates A from B.
        assertTrue(dispatcher.timestamps[1] - dispatcher.timestamps[0] >= 5_000)
    }

    @Test
    fun `failure policy stops or skips`() = runTest {
        var calls = 0
        val (engine, dispatcher, env) = setup(result = { calls++; if (calls <= 5) DispatchResult.Cancelled else DispatchResult.Completed })
        val runner = ChainRunner(engine, backgroundScope, env)
        val failing = Workflow(id = "f", name = "Fails", steps = listOf(tap(), tap(), tap(), tap(), tap()))
        val workflows = all + (failing.id to failing)

        runner.start(Chain(name = "Stop", items = listOf(ChainItem(workflowId = "f"), ChainItem(workflowId = "a"))), workflows, 3_600_000)
        settle()
        val stopped = assertIs<ChainState.Finished>(runner.state.value)
        assertIs<RunOutcome.Failed>(stopped.outcome)
        assertEquals(1, stopped.failures.size)

        calls = 0
        dispatcher.dispatched.clear()
        runner.start(
            Chain(name = "Skip", items = listOf(ChainItem(workflowId = "f"), ChainItem(workflowId = "a")), onFailure = OnFailure.SkipAndContinue),
            workflows,
            3_600_000,
        )
        settle()
        val skipped = assertIs<ChainState.Finished>(runner.state.value)
        assertEquals(RunOutcome.Completed, skipped.outcome)
        assertEquals("Fails", skipped.failures.single().workflowName)
    }

    @Test
    fun `chain stop rules and manual stop end the whole chain`() = runTest {
        val (engine, _, env) = setup()
        val runner = ChainRunner(engine, backgroundScope, env)
        val forever = Chain(name = "Forever", items = listOf(ChainItem(workflowId = "a", delayAfterMs = 1_000)), repeat = Repeat.UntilStopped, stopRules = listOf(StopCondition.Cycles(3)))
        runner.start(forever, all, 3_600_000)
        settle()
        val byRule = assertIs<ChainState.Finished>(runner.state.value)
        assertIs<RunOutcome.ConditionMet>(byRule.outcome)
        assertEquals(3, byRule.cyclesCompleted)

        runner.start(forever.copy(stopRules = emptyList()), all, 3_600_000)
        settle(10_000)
        runner.pause()
        assertTrue((runner.state.value as ChainState.Active).paused)
        runner.stop()
        runCurrent()
        assertEquals(RunOutcome.StoppedByUser, (runner.state.value as ChainState.Finished).outcome)
        assertFalse(engine.isRunning)
    }
}
