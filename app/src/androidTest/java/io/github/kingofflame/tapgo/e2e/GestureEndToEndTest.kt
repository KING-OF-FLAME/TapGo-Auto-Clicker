package io.github.kingofflame.tapgo.e2e

import android.app.UiAutomation
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.kingofflame.tapgo.TapGoApplication
import io.github.kingofflame.tapgo.automation.AutomationBridge
import io.github.kingofflame.tapgo.automation.RunOptions
import io.github.kingofflame.tapgo.automation.ScreenMetrics
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.automation.TapGoAccessibilityService
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.ScrollDirection
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real device/emulator test: enables TapGo's accessibility service through shell settings, runs
 * workflows through the actual service + dispatchGesture, and checks the gestures land.
 */
@RunWith(AndroidJUnit4::class)
class GestureEndToEndTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var bridge: AutomationBridge
    private lateinit var scenario: ActivityScenario<GestureTestActivity>

    companion object {
        // The default UiAutomation suppresses other accessibility services, which would switch TapGo off.
        private fun shell(cmd: String) {
            InstrumentationRegistry.getInstrumentation()
                .getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
                .executeShellCommand(cmd).close()
        }

        /** Enabled once for the whole class so tests never race a service disconnect/reconnect. */
        @BeforeClass
        @JvmStatic
        fun enableService() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val component = "${context.packageName}/${TapGoAccessibilityService::class.java.name}"
            shell("settings put secure enabled_accessibility_services $component")
            shell("settings put secure accessibility_enabled 1")
            // Scheduled runs only start on an unlocked, awake screen.
            shell("svc power stayon true")
            shell("wm dismiss-keyguard")
        }

        @AfterClass
        @JvmStatic
        fun disableService() {
            shell("settings delete secure enabled_accessibility_services")
        }
    }

    private fun waitUntil(timeoutMs: Long, message: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        throw AssertionError("Timed out: $message")
    }

    @Before
    fun setUp() {
        bridge = (context.applicationContext as TapGoApplication).container.automationBridge
        waitUntil(30_000, "accessibility service connects") { bridge.serviceConnected.value }
        GestureTestActivity.reset()
        scenario = ActivityScenario.launch(GestureTestActivity::class.java)
        SystemClock.sleep(1_000)
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync { bridge.stopEverything() }
        scenario.close()
    }

    private fun centerOf(view: android.view.View): NormalizedPoint {
        var point = NormalizedPoint.Center
        instrumentation.runOnMainSync {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            val size = ScreenMetrics.current(context)
            point = size.toNormalized(loc[0] + view.width / 2f, loc[1] + view.height / 2f)
        }
        return point
    }

    /** Opens the floating controls for [workflow] and presses Play, exactly like the user would. */
    private fun run(workflow: Workflow) {
        instrumentation.runOnMainSync {
            assertTrue(bridge.open(SessionRequest.RunWorkflow(workflow, RunOptions(maxRunMinutes = 5, stopOnScreenOff = false))))
            (bridge.hostForTest as TapGoAccessibilityService).onPlayPause()
        }
    }

    @Test
    fun tapsLandOnTheTarget() {
        lateinit var activity: GestureTestActivity
        scenario.onActivity { activity = it }
        val target = centerOf(activity.button)
        run(Workflow(name = "E2E taps", steps = listOf(Step(action = Action.Tap(target)), Step(action = Action.Wait(200))), repeat = Repeat.Times(3)))
        waitUntil(15_000, "3 taps registered") { GestureTestActivity.clicks.get() >= 3 }
        waitUntil(5_000, "run finishes") { bridge.runState.value is RunState.Finished }
        assertEquals(RunOutcome.Completed, (bridge.runState.value as RunState.Finished).outcome)
        assertEquals(3, GestureTestActivity.clicks.get())
    }

    @Test
    fun scrollMovesTheList() {
        lateinit var activity: GestureTestActivity
        scenario.onActivity { activity = it }
        val area = centerOf(activity.scrollView)
        run(Workflow(name = "E2E scroll", steps = listOf(Step(action = Action.Scroll(ScrollDirection.Down, 0.3f, 400, area)))))
        waitUntil(15_000, "list scrolled") {
            var y = 0
            instrumentation.runOnMainSync { y = activity.scrollView.scrollY }
            y > 0
        }
    }

    @Test
    fun stopHaltsAnEndlessRun() {
        lateinit var activity: GestureTestActivity
        scenario.onActivity { activity = it }
        val target = centerOf(activity.button)
        run(Workflow(name = "E2E endless", steps = listOf(Step(action = Action.Tap(target)), Step(action = Action.Wait(300))), repeat = Repeat.UntilStopped))
        waitUntil(15_000, "a few taps") { GestureTestActivity.clicks.get() >= 2 }
        instrumentation.runOnMainSync { bridge.stopEverything() }
        waitUntil(5_000, "run stops") { bridge.runState.value is RunState.Finished }
        val after = GestureTestActivity.clicks.get()
        SystemClock.sleep(1_500)
        assertEquals("no taps after Stop", after, GestureTestActivity.clicks.get())
        assertEquals(RunOutcome.StoppedByUser, (bridge.runState.value as RunState.Finished).outcome)
    }

    // ---- new features ----------------------------------------------------------------------------

    private val container get() = (context.applicationContext as TapGoApplication).container
    private val service get() = bridge.hostForTest as TapGoAccessibilityService

    private fun activity(): GestureTestActivity {
        lateinit var activity: GestureTestActivity
        scenario.onActivity { activity = it }
        return activity
    }

    private fun pointIn(view: android.view.View, fx: Float, fy: Float): NormalizedPoint {
        var point = NormalizedPoint.Center
        instrumentation.runOnMainSync {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            point = ScreenMetrics.current(context).toNormalized(loc[0] + view.width * fx, loc[1] + view.height * fy)
        }
        return point
    }

    /** Waits for [name]'s run to finish; ignores a stale result left by an earlier test. */
    private fun finished(name: String): RunState.Finished {
        waitUntil(30_000, "$name finishes") {
            val state = bridge.runState.value
            state is RunState.Finished && state.workflowName == name
        }
        return bridge.runState.value as RunState.Finished
    }

    private fun latestHistory(): io.github.kingofflame.tapgo.core.history.RunRecord? = kotlinx.coroutines.runBlocking {
        container.runHistory.history.first().firstOrNull()
    }

    @Test
    fun multiFingerTapTouchesWithAllFingersAtOnce() {
        val pad = activity().multiPad
        val points = listOf(pointIn(pad, 0.2f, 0.3f), pointIn(pad, 0.8f, 0.3f), pointIn(pad, 0.5f, 0.8f))
        run(Workflow(name = "E2E multi", steps = listOf(Step(action = Action.MultiTap(points, 150)))))
        assertEquals(RunOutcome.Completed, finished("E2E multi").outcome)
        waitUntil(5_000, "three fingers seen together") { GestureTestActivity.maxPointers.get() >= 3 }
    }

    @Test
    fun longPressTriggersALongClick() {
        val target = centerOf(activity().holdButton)
        run(Workflow(name = "E2E hold", steps = listOf(Step(action = Action.LongPress(target, 900)))))
        assertEquals(RunOutcome.Completed, finished("E2E hold").outcome)
        waitUntil(5_000, "long click") { GestureTestActivity.longClicks.get() == 1 }
    }

    @Test
    fun stopRuleEndsAnEndlessRunAndIsLogged() {
        val target = centerOf(activity().button)
        val wf = Workflow(
            name = "E2E rule",
            steps = listOf(Step(action = Action.Tap(target)), Step(action = Action.Wait(250))),
            repeat = Repeat.UntilStopped,
            stopRules = listOf(io.github.kingofflame.tapgo.core.stop.StopCondition.Cycles(3)),
        )
        run(wf)
        val result = finished("E2E rule")
        assertTrue("stopped by rule: ${result.outcome}", result.outcome is RunOutcome.ConditionMet)
        assertEquals(3, result.cyclesCompleted)
        assertEquals(3, GestureTestActivity.clicks.get())
        waitUntil(5_000, "history entry") { latestHistory()?.workflowName == "E2E rule" }
        val record = latestHistory()!!
        assertEquals(io.github.kingofflame.tapgo.core.history.RunResult.ConditionMet, record.result)
        assertEquals(3, record.cycles)
    }

    @Test
    fun pauseHoldsTapsAndResumeContinues() {
        val target = centerOf(activity().button)
        run(Workflow(name = "E2E pause", steps = listOf(Step(action = Action.Tap(target)), Step(action = Action.Wait(300))), repeat = Repeat.UntilStopped))
        waitUntil(15_000, "a few taps") { GestureTestActivity.clicks.get() >= 2 }
        instrumentation.runOnMainSync { service.onPlayPause() }
        SystemClock.sleep(800)
        val paused = GestureTestActivity.clicks.get()
        SystemClock.sleep(1_500)
        assertEquals("no taps while paused", paused, GestureTestActivity.clicks.get())
        instrumentation.runOnMainSync { service.onPlayPause() }
        waitUntil(10_000, "taps after resume") { GestureTestActivity.clicks.get() >= paused + 2 }
        instrumentation.runOnMainSync { bridge.stopEverything() }
        assertEquals(RunOutcome.StoppedByUser, finished("E2E pause").outcome)
    }

    @Test
    fun chainRunsWorkflowsInOrderAndLogsOneEntry() {
        val act = activity()
        val tapTwice = Workflow(name = "E2E chain taps", steps = listOf(Step(action = Action.Tap(centerOf(act.button)))), repeat = Repeat.Times(2))
        val scroll = Workflow(name = "E2E chain scroll", steps = listOf(Step(action = Action.Scroll(ScrollDirection.Down, 0.3f, 400, centerOf(act.scrollView)))))
        val chain = io.github.kingofflame.tapgo.core.chain.Chain(
            name = "E2E chain",
            items = listOf(
                io.github.kingofflame.tapgo.core.chain.ChainItem(workflowId = tapTwice.id, delayAfterMs = 500),
                io.github.kingofflame.tapgo.core.chain.ChainItem(workflowId = scroll.id),
            ),
        )
        instrumentation.runOnMainSync {
            assertTrue(
                bridge.open(
                    SessionRequest.RunChain(chain, listOf(tapTwice, scroll).associateBy { it.id }, RunOptions(maxRunMinutes = 5, stopOnScreenOff = false)),
                ),
            )
            service.onPlayPause()
        }
        waitUntil(30_000, "chain finished") {
            val s = bridge.runState.value
            s is RunState.Finished && s.workflowName == "E2E chain"
        }
        assertEquals(RunOutcome.Completed, (bridge.runState.value as RunState.Finished).outcome)
        assertEquals(2, GestureTestActivity.clicks.get())
        var y = 0
        instrumentation.runOnMainSync { y = act.scrollView.scrollY }
        assertTrue("scrolled after the taps", y > 0)
        waitUntil(5_000, "chain history entry") { latestHistory()?.workflowName == "E2E chain" }
        assertTrue(latestHistory()!!.chain)
    }

    @Test
    fun watchMeRecordsReplaysAndHandsTheStepsToReview() {
        val act = activity()
        instrumentation.runOnMainSync { assertTrue(bridge.open(SessionRequest.Record)) }
        SystemClock.sleep(1_000)
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        // Real touches on the screen, as the user would make them: they land on Watch Me's layer…
        fun touch(view: android.view.View) {
            var x = 0f
            var y = 0f
            instrumentation.runOnMainSync {
                val loc = IntArray(2)
                view.getLocationOnScreen(loc)
                x = loc[0] + view.width / 2f
                y = loc[1] + view.height / 2f
            }
            val down = SystemClock.uptimeMillis()
            fun event(action: Int, t: Long) = android.view.MotionEvent.obtain(down, t, action, x, y, 0).apply {
                source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            }
            assertTrue(automation.injectInputEvent(event(android.view.MotionEvent.ACTION_DOWN, down), true))
            assertTrue(automation.injectInputEvent(event(android.view.MotionEvent.ACTION_UP, down + 80), true))
        }
        touch(act.button)
        // A quick second touch elsewhere, while the first replay may still be finishing.
        SystemClock.sleep(400)
        touch(act.multiPad)
        // …and the first is replayed so the app underneath still reacts.
        waitUntil(10_000, "recorded tap replayed onto the app") { GestureTestActivity.clicks.get() == 1 }
        SystemClock.sleep(500)

        var done = false
        instrumentation.runOnMainSync { done = service.finishRecordingForTest() }
        assertTrue(done)
        var recording: Workflow? = null
        waitUntil(5_000, "recording handed to the editor") {
            if (recording == null) instrumentation.runOnMainSync { recording = container.takePendingRecording() }
            recording != null
        }
        val reviewed = recording!!
        // Both touches, nothing else (no replay echoes), each where the finger actually touched.
        assertEquals("steps: ${reviewed.steps.map { it.action }}", 2, reviewed.enabledGestureCount)
        val taps = reviewed.steps.mapNotNull { it.action as? Action.Tap }.map { it.point }
        fun near(a: NormalizedPoint, b: NormalizedPoint) = kotlin.math.abs(a.x - b.x) < 0.02f && kotlin.math.abs(a.y - b.y) < 0.02f
        assertTrue("first tap at ${taps[0]}", near(taps[0], centerOf(act.button)))
        assertTrue("second tap at ${taps[1]}", near(taps[1], centerOf(act.multiPad)))

        // Replaying the reviewed recording performs the button tap again, twice.
        run(reviewed.copy(repeat = Repeat.Times(2)))
        assertEquals(RunOutcome.Completed, finished(reviewed.name).outcome)
        waitUntil(10_000, "replayed twice") { GestureTestActivity.clicks.get() == 3 }
    }


    @Test
    fun scheduledStartRunsTheWorkflowAndMarksItInHistory() {
        val target = centerOf(activity().button)
        val wf = Workflow(name = "E2E scheduled", steps = listOf(Step(action = Action.Tap(target))))
        kotlinx.coroutines.runBlocking {
            assertTrue(container.workflowRepository.save(wf, container.billing.entitlements.value) is io.github.kingofflame.tapgo.data.SaveResult.Saved)
            val schedule = io.github.kingofflame.tapgo.core.schedule.Schedule(workflowId = wf.id, workflowName = wf.name, hour = 7, minute = 0)
            container.schedules.upsert(schedule)
            // What the alarm receiver does when the time comes.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { container.runScheduled(schedule.id) }
            container.schedules.remove(schedule.id)
        }
        waitUntil(15_000, "scheduled tap") { GestureTestActivity.clicks.get() == 1 }
        waitUntil(10_000, "scheduled history entry") { latestHistory()?.workflowName == "E2E scheduled" }
        val record = latestHistory()!!
        assertTrue("marked as scheduled: $record", record.scheduled)
        assertEquals(io.github.kingofflame.tapgo.core.history.RunResult.Completed, record.result)
        kotlinx.coroutines.runBlocking { container.deleteWorkflow(wf.id) }
    }
}
