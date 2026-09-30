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
        GestureTestActivity.clicks.set(0)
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
}
