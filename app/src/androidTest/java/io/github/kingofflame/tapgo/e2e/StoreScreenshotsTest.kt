package io.github.kingofflame.tapgo.e2e

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import io.github.kingofflame.tapgo.MainActivity
import io.github.kingofflame.tapgo.TapGoApplication
import io.github.kingofflame.tapgo.automation.RunOptions
import io.github.kingofflame.tapgo.automation.ScreenMetrics
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.automation.TapGoAccessibilityService
import io.github.kingofflame.tapgo.core.chain.Chain
import io.github.kingofflame.tapgo.core.chain.ChainItem
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.ScrollDirection
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.schedule.Schedule
import io.github.kingofflame.tapgo.core.stop.StopCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Captures the Play Store screenshots from the real app on an emulator (1080×1920). Every screen
 * is genuine: the overlay runs real gestures on a clearly labelled sample app, history comes from
 * runs performed here, and the debug build's plan unlock shows every feature. Saved to the app's
 * external files dir and pulled by the store-screenshots workflow.
 */
@StoreScreenshot
@RunWith(AndroidJUnit4::class)
class StoreScreenshotsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    // UiAutomator's default UiAutomation suppresses other accessibility services, which would switch
    // TapGo off mid-run; both must use the non-suppressing flag before first use.
    private val automation: UiAutomation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private val device: UiDevice = run {
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        UiDevice.getInstance(instrumentation)
    }
    private val container get() = (context.applicationContext as TapGoApplication).container
    private val bridge get() = container.automationBridge
    private val service get() = bridge.hostForTest as TapGoAccessibilityService
    private val out = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }

    private fun shell(cmd: String) = automation.executeShellCommand(cmd).close()

    private fun waitUntil(timeoutMs: Long, what: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        throw AssertionError("Timed out: $what")
    }

    private fun shot(name: String) {
        device.waitForIdle()
        SystemClock.sleep(900)
        val bitmap = automation.takeScreenshot() ?: throw AssertionError("No screenshot for $name")
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun point(view: View, fx: Float = 0.5f, fy: Float = 0.5f): NormalizedPoint {
        var p = NormalizedPoint.Center
        instrumentation.runOnMainSync {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            p = ScreenMetrics.current(context).toNormalized(loc[0] + view.width * fx, loc[1] + view.height * fy)
        }
        return p
    }

    private fun tapScreen(view: View) {
        var x = 0f
        var y = 0f
        instrumentation.runOnMainSync {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            x = loc[0] + view.width / 2f
            y = loc[1] + view.height / 2f
        }
        val down = SystemClock.uptimeMillis()
        fun ev(action: Int, t: Long) = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        automation.injectInputEvent(ev(MotionEvent.ACTION_DOWN, down), true)
        automation.injectInputEvent(ev(MotionEvent.ACTION_UP, down + 70), true)
        SystemClock.sleep(700)
    }

    private fun openApp() {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        assertTrue(device.wait(Until.hasObject(By.text("POWER TOOLS")), 15_000))
    }

    private fun click(text: String) {
        val node = device.wait(Until.findObject(By.text(text)), 10_000) ?: run {
            UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView(text)
            device.findObject(By.text(text))
        }
        node.click()
        device.waitForIdle()
    }

    /** Scrolls until the section header [text] sits near the top of the screen. */
    private fun bringToTop(text: String) {
        UiScrollable(UiSelector().scrollable(true)).scrollTextIntoView(text)
        val header = device.wait(Until.findObject(By.text(text)), 5_000) ?: throw AssertionError("No $text")
        val x = device.displayWidth / 2
        val target = (device.displayHeight * 0.14f).toInt()
        val y = header.visibleBounds.top
        if (y > target) device.swipe(x, y, x, target, 60)
        device.waitForIdle()
    }

    private fun finishRun(name: String) {
        try {
            waitUntil(60_000, "$name finished") {
                val s = bridge.runState.value
                s is RunState.Finished && s.workflowName == name
            }
        } catch (e: AssertionError) {
            throw AssertionError("${e.message}; last state ${bridge.runState.value}", e)
        }
    }

    private fun start(request: SessionRequest) {
        instrumentation.runOnMainSync {
            assertTrue(bridge.open(request))
            service.onPlayPause()
        }
    }

    @Test
    fun captureStoreScreenshots() {
        // Clean, consistent status bar.
        shell("settings put secure enabled_accessibility_services ${context.packageName}/${TapGoAccessibilityService::class.java.name}")
        shell("settings put secure accessibility_enabled 1")
        shell("svc power stayon true")
        shell("wm dismiss-keyguard")
        shell("settings put global sysui_demo_allowed 1")
        shell("am broadcast -a com.android.systemui.demo -e command enter")
        shell("am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930")
        shell("am broadcast -a com.android.systemui.demo -e command battery -e level 86 -e plugged false")
        shell("am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e mobile show -e datatype none -e level 4")
        shell("am broadcast -a com.android.systemui.demo -e command notifications -e visible false")
        waitUntil(30_000, "accessibility service") { bridge.serviceConnected.value }

        runBlocking {
            container.settingsRepository.setOnboardingComplete()
            container.settingsRepository.setDisclosureAccepted(true)
            container.runHistory.clear()
        }

        // ---- the sample app and workflows positioned on it ------------------------------------
        val demo = ActivityScenario.launch(DemoAppActivity::class.java)
        SystemClock.sleep(1_500)
        lateinit var app: DemoAppActivity
        demo.onActivity { app = it }
        val entitlements = container.billing.entitlements.value
        val daily = Workflow(
            name = "Daily rewards",
            steps = listOf(
                Step(action = Action.Tap(point(app.collect))),
                Step(action = Action.Wait(600)),
                Step(action = Action.Tap(point(app.buttonA))),
                Step(action = Action.Wait(300)),
                Step(action = Action.Tap(point(app.buttonB))),
                Step(action = Action.Wait(3_000)),
                Step(action = Action.Scroll(ScrollDirection.Down, 0.3f, 400, point(app.feed))),
                Step(action = Action.Wait(800)),
            ),
            repeat = Repeat.UntilStopped,
            stopRules = listOf(StopCondition.Cycles(50), StopCondition.BatteryBelow(20)),
        )
        val combo = Workflow(
            name = "A + B combo",
            steps = listOf(
                Step(action = Action.MultiTap(listOf(point(app.buttonA), point(app.buttonB)), 120)),
                Step(action = Action.Wait(400)),
            ),
            repeat = Repeat.Times(20),
        )
        val feed = Workflow(
            name = "Scroll the feed",
            steps = listOf(Step(action = Action.Scroll(ScrollDirection.Down, 0.35f, 450, point(app.feed))), Step(action = Action.Wait(1_500))),
            repeat = Repeat.UntilStopped,
            stopRules = listOf(StopCondition.Elapsed(30)),
        )
        val collect = Workflow(name = "Collect reward", steps = listOf(Step(action = Action.Tap(point(app.collect))), Step(action = Action.Wait(500))), repeat = Repeat.Times(2))
        val morning = Chain(
            name = "Morning routine",
            items = listOf(
                ChainItem(workflowId = collect.id, delayAfterMs = 5_000),
                ChainItem(workflowId = combo.id, repeatTimes = 1, delayAfterMs = 2_000),
                ChainItem(workflowId = feed.id, repeatTimes = 2),
            ),
            repeat = Repeat.Times(1),
        )
        runBlocking {
            listOf(collect, feed, combo, daily).forEach { container.workflowRepository.save(it, entitlements) }
            container.chains.save(morning)
            container.schedules.upsert(Schedule(workflowId = daily.id, workflowName = daily.name, hour = 8, minute = 30, days = setOf(1, 2, 3, 4, 5)))
            container.schedules.upsert(Schedule(workflowId = feed.id, workflowName = feed.name, hour = 21, minute = 0, days = (1..7).toSet()))
        }

        // ---- real runs, which also fill Run history -----------------------------------------------
        start(SessionRequest.RunWorkflow(collect, RunOptions(30, false)))
        finishRun(collect.name)
        start(SessionRequest.RunChain(morning, listOf(collect, combo, feed).associateBy { it.id }, RunOptions(30, false)))
        finishRun(morning.name)
        start(SessionRequest.RunWorkflow(daily.copy(stopRules = listOf(StopCondition.Cycles(2))), RunOptions(30, false)))
        finishRun(daily.name)
        runBlocking {
            val once = Schedule(workflowId = collect.id, workflowName = collect.name, hour = 7, minute = 0)
            container.schedules.upsert(once)
            withContext(Dispatchers.Main) { container.runScheduled(once.id) }
            container.schedules.remove(once.id)
        }
        finishRun(collect.name)

        // 2 — multi-point automation running on the sample app (live step highlight).
        start(SessionRequest.RunWorkflow(daily, RunOptions(30, false)))
        // Step 6 is a 3 s wait right after tapping B: the overlay is steady and B is highlighted.
        waitUntil(15_000, "waiting after step 5") { (bridge.runState.value as? RunState.Active)?.stepIndex == 5 }
        SystemClock.sleep(300)
        shot("2-multi-point-automation")
        instrumentation.runOnMainSync { bridge.stopEverything() }
        finishRun(daily.name)
        instrumentation.runOnMainSync { bridge.stopEverything() }

        // 3 — Watch Me recording on the sample app.
        instrumentation.runOnMainSync { assertTrue(bridge.open(SessionRequest.Record)) }
        SystemClock.sleep(1_200)
        tapScreen(app.collect)
        tapScreen(app.buttonA)
        tapScreen(app.buttonB)
        shot("3-watch-me")
        // ✓ opens the app on the review screen.
        instrumentation.runOnMainSync { assertTrue(service.finishRecordingForTest(openApp = true)) }
        assertTrue(device.wait(Until.hasObject(By.text("Do it once. TapGo does the repetition.")), 15_000))
        shot("4-watch-me-review")
        demo.close()

        // 1 — Home.
        openApp()
        shot("1-home")

        // 5 — Workflow chain.
        click("Chains")
        click("Morning routine")
        assertTrue(device.wait(Until.hasObject(By.text("SEQUENCE")), 10_000))
        shot("5-workflow-chain")

        // 6 — Scheduled start.
        openApp()
        click("Schedule")
        assertTrue(device.wait(Until.hasObject(By.textContains("Weekdays")), 10_000))
        shot("6-scheduled-start")

        // 7 — Run until (smart stop) in the workflow editor.
        openApp()
        click("Workflows")
        click("Daily rewards")
        bringToTop("REPEAT")
        shot("7-run-until")

        // 8 — Run history.
        openApp()
        click("History")
        assertTrue(device.wait(Until.hasObject(By.textContains("Morning routine")), 10_000))
        shot("8-run-history")

        // 9 — Plans comparison.
        openApp()
        click("Plans")
        bringToTop("COMPARE PLANS")
        shot("9-plans")

        shell("am broadcast -a com.android.systemui.demo -e command exit")
    }
}
