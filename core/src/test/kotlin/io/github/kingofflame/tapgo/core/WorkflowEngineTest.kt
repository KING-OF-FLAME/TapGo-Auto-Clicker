package io.github.kingofflame.tapgo.core

import io.github.kingofflame.tapgo.core.engine.DispatchResult
import io.github.kingofflame.tapgo.core.engine.EngineConfig
import io.github.kingofflame.tapgo.core.engine.PixelGesture
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.engine.ScreenSize
import io.github.kingofflame.tapgo.core.engine.StartResult
import io.github.kingofflame.tapgo.core.engine.WorkflowEngine
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.Repeat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy

import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WorkflowEngineTest {

    private fun TestScope.engine(
        dispatcher: FakeDispatcher = FakeDispatcher(clock = { testScheduler.currentTime }),
        config: EngineConfig = EngineConfig(),
    ) = WorkflowEngine(dispatcher, backgroundScope, config) to dispatcher

    @Test
    fun `runs steps in order and completes`() = runTest {
        val (engine, dispatcher) = engine()
        val wf = workflow(tap(0.1f, 0.1f), waitStep(100), swipe(), tap(0.9f, 0.9f))
        assertEquals(StartResult.Started, engine.start(wf))
        settle()
        assertEquals(3, dispatcher.dispatched.size)
        assertIs<PixelGesture.Press>(dispatcher.dispatched[0])
        assertIs<PixelGesture.Stroke>(dispatcher.dispatched[1])
        val finished = assertIs<RunState.Finished>(engine.state.value)
        assertEquals(RunOutcome.Completed, finished.outcome)
        assertEquals(3, finished.gesturesPerformed)
        assertEquals(1, finished.cyclesCompleted)
    }

    @Test
    fun `converts normalized points to pixels`() = runTest {
        val (engine, dispatcher) = engine()
        dispatcher.size = ScreenSize(1001, 2001)
        engine.start(workflow(tap(0.5f, 0.25f)))
        settle()
        val press = dispatcher.dispatched.single() as PixelGesture.Press
        assertEquals(500f, press.x)
        assertEquals(500f, press.y)
    }

    @Test
    fun `repeats the requested number of cycles`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap(), tap(), repeat = Repeat.Times(5)))
        settle()
        assertEquals(10, dispatcher.dispatched.size)
        assertEquals(5, (engine.state.value as RunState.Finished).cyclesCompleted)
    }

    @Test
    fun `section loop repeats only the covered steps`() = runTest {
        val (engine, dispatcher) = engine()
        // tap A, then (tap B, swipe) x3, then tap C
        engine.start(workflow(tap(0.1f), tap(0.2f), swipe(), loop(times = 3, span = 2), tap(0.3f)))
        settle()
        assertEquals(1 + 3 * 2 + 1, dispatcher.dispatched.size)
    }

    @Test
    fun `disabled steps are skipped`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap(), tap().copy(enabled = false), tap()))
        settle()
        assertEquals(2, dispatcher.dispatched.size)
    }

    @Test
    fun `enforces minimum gap between gestures even without waits`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap(duration = 10), tap(duration = 10), tap(duration = 10)))
        settle()
        val t = dispatcher.timestamps
        for (i in 1 until t.size) {
            assertTrue(t[i] - t[i - 1] >= 10 + Limits.MIN_GAP_BETWEEN_GESTURES_MS, "gap was ${t[i] - t[i - 1]}")
        }
    }

    @Test
    fun `explicit wait longer than the gap is honoured exactly`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap(duration = 10), waitStep(1_000), tap(duration = 10)))
        settle()
        assertEquals(1_010, dispatcher.timestamps[1] - dispatcher.timestamps[0])
    }

    @Test
    fun `stop cancels an endless run`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap(), waitStep(100), repeat = Repeat.UntilStopped))
        advanceTimeBy(5_000)
        assertTrue(engine.isRunning)
        val before = dispatcher.dispatched.size
        engine.stop()
        runCurrent()
        advanceTimeBy(5_000)
        assertEquals(before, dispatcher.dispatched.size)
        assertEquals(RunOutcome.StoppedByUser, (engine.state.value as RunState.Finished).outcome)
    }

    @Test
    fun `pause holds execution and resume continues`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap(), waitStep(100), repeat = Repeat.UntilStopped))
        advanceTimeBy(1_000)
        engine.pause()
        assertTrue((engine.state.value as RunState.Active).paused)
        runCurrent()
        advanceTimeBy(500) // let the in-flight step finish
        val frozen = dispatcher.dispatched.size
        advanceTimeBy(10_000)
        assertEquals(frozen, dispatcher.dispatched.size)
        engine.resume()
        advanceTimeBy(1_000)
        assertTrue(dispatcher.dispatched.size > frozen)
        assertTrue(!(engine.state.value as RunState.Active).paused)
        engine.stop()
    }

    @Test
    fun `second start while running is rejected`() = runTest {
        val (engine, _) = engine()
        engine.start(workflow(tap(), repeat = Repeat.UntilStopped))
        assertEquals(StartResult.AlreadyRunning, engine.start(workflow(tap())))
        engine.stop()
    }

    @Test
    fun `invalid workflow is rejected with reasons`() = runTest {
        val (engine, _) = engine()
        val result = engine.start(workflow())
        assertIs<StartResult.Invalid>(result)
        assertEquals(RunState.Idle, engine.state.value)
    }

    @Test
    fun `invalid screen size refuses to start`() = runTest {
        val (engine, dispatcher) = engine()
        dispatcher.size = ScreenSize(0, 0)
        assertEquals(StartResult.ScreenUnavailable, engine.start(workflow(tap())))
    }

    @Test
    fun `watchdog stops long runs`() = runTest {
        val (engine, _) = engine(config = EngineConfig(maxRunDurationMs = 60_000))
        engine.start(workflow(tap(), waitStep(1_000), repeat = Repeat.UntilStopped))
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(RunOutcome.TimeLimitReached, (engine.state.value as RunState.Finished).outcome)
    }

    @Test
    fun `repeated system cancellations stop the run`() = runTest {
        val (engine, dispatcher) = engine()
        dispatcher.result = { DispatchResult.Cancelled }
        engine.start(workflow(tap(), repeat = Repeat.UntilStopped))
        settle()
        assertIs<RunOutcome.Failed>((engine.state.value as RunState.Finished).outcome)
        assertEquals(5, dispatcher.dispatched.size)
    }

    @Test
    fun `rejected dispatch means the service disconnected`() = runTest {
        val (engine, dispatcher) = engine()
        dispatcher.result = { DispatchResult.Rejected }
        engine.start(workflow(tap(), tap()))
        settle()
        assertEquals(RunOutcome.ServiceDisconnected, (engine.state.value as RunState.Finished).outcome)
        assertEquals(1, dispatcher.dispatched.size)
    }

    @Test
    fun `state transitions idle - active - finished - idle`() = runTest {
        val (engine, _) = engine()
        assertEquals(RunState.Idle, engine.state.value)
        engine.start(workflow(tap()))
        assertIs<RunState.Active>(engine.state.value)
        settle()
        assertIs<RunState.Finished>(engine.state.value)
        engine.clearFinished()
        assertEquals(RunState.Idle, engine.state.value)
    }

    @Test
    fun `stop with a custom outcome is reported`() = runTest {
        val (engine, _) = engine()
        engine.start(workflow(tap(), repeat = Repeat.UntilStopped))
        advanceTimeBy(500)
        engine.stop(RunOutcome.ScreenTurnedOff)
        runCurrent()
        assertEquals(RunOutcome.ScreenTurnedOff, (engine.state.value as RunState.Finished).outcome)
    }

    @Test
    fun `engine can run again after finishing`() = runTest {
        val (engine, dispatcher) = engine()
        engine.start(workflow(tap()))
        settle()
        assertEquals(StartResult.Started, engine.start(workflow(tap(), tap())))
        settle()
        assertEquals(3, dispatcher.dispatched.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `minimum gap cannot be lowered`() {
        EngineConfig(minGapBetweenGesturesMs = 0)
    }
}

/** The engine runs in backgroundScope, which advanceUntilIdle ignores; advance virtual time instead. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.settle() {
    advanceTimeBy(10 * 60_000L)
    runCurrent()
}
