package io.github.kingofflame.tapgo.automation

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import io.github.kingofflame.tapgo.MainActivity
import io.github.kingofflame.tapgo.R
import io.github.kingofflame.tapgo.TapGoApplication
import io.github.kingofflame.tapgo.automation.overlay.OverlayAwareDispatcher
import io.github.kingofflame.tapgo.automation.overlay.OverlayController
import io.github.kingofflame.tapgo.core.engine.GestureDispatcher
import io.github.kingofflame.tapgo.core.engine.GestureMapper
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.engine.StartResult
import io.github.kingofflame.tapgo.core.engine.WorkflowEngine
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.QuickSessionBuilder
import io.github.kingofflame.tapgo.core.model.QuickTarget
import io.github.kingofflame.tapgo.core.model.Recording
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.DateFormat
import java.util.Date

/**
 * TapGo's AccessibilityService.
 *
 * Scope (must match the in-app disclosure, privacy policy and Play declaration):
 * - performs only gestures the user configured and explicitly started;
 * - shows TapGo's floating controls;
 * - does not read window content, receives no accessibility events and sends nothing off-device.
 *
 * Nothing runs automatically when the service connects; after process death the user starts again.
 */
class TapGoAccessibilityService : AccessibilityService(), OverlayHost, OverlayController.Listener {

    private var scope: CoroutineScope? = null
    private var engine: WorkflowEngine? = null
    private var dispatcher: GestureDispatcher? = null

    /** Watch Me replays one recorded touch at a time; a new gesture would cancel one in flight. */
    private val replayLock = Mutex()
    private var overlay: OverlayController? = null
    private var screenReceiverRegistered = false

    private var currentRequest: SessionRequest? = null
    private var currentWorkflowId: String? = null

    /** When the current run started (for run history), 0 while idle. */
    private var runStartedAtMs = 0L
    private var runIsScheduled = false

    private val bridge: AutomationBridge
        get() = (application as TapGoApplication).container.automationBridge

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && stopOnScreenOff()) {
                engine?.stop(RunOutcome.ScreenTurnedOff)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val serviceScope = MainScope()
        scope = serviceScope
        val gestureDispatcher = OverlayAwareDispatcher(AccessibilityGestureDispatcher(this)) { overlay }
        dispatcher = gestureDispatcher
        val newEngine = WorkflowEngine(gestureDispatcher, serviceScope)
        engine = newEngine
        overlay = OverlayController(this, this)
        serviceScope.launch {
            newEngine.state.collect { state ->
                bridge.publishRunState(state)
                overlay?.setRunState(state)
                if (state is RunState.Active && runStartedAtMs == 0L) runStartedAtMs = System.currentTimeMillis()
                if (state is RunState.Finished) {
                    bridge.emit(
                        BridgeEvent.RunFinished(
                            workflowId = currentWorkflowId,
                            outcome = state.outcome,
                            workflowName = state.workflowName,
                            startedAtMs = runStartedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis(),
                            gestures = state.gesturesPerformed,
                            cycles = state.cyclesCompleted,
                            scheduled = runIsScheduled,
                        ),
                    )
                    runStartedAtMs = 0L
                    runIsScheduled = false
                    if (state.outcome is RunOutcome.Failed) showMessage((state.outcome as RunOutcome.Failed).message)
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        screenReceiverRegistered = true
        bridge.attach(this)
    }

    // TapGo does not observe the screen: no event types are requested in the service config.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.onConfigurationChanged()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        engine?.stop(RunOutcome.ServiceDisconnected)
        overlay?.dismiss()
        bridge.publishOverlayVisible(false)
        bridge.detach(this)
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenReceiverRegistered = false
        }
        scope?.cancel()
        scope = null
        engine = null
        dispatcher = null
        overlay = null
    }

    // ---- OverlayHost ----------------------------------------------------------------------------

    override fun open(request: SessionRequest): Boolean {
        val controller = overlay ?: return false
        val engine = engine ?: return false
        if (engine.isRunning) engine.stop()
        engine.clearFinished()
        currentRequest = request
        currentWorkflowId = null
        when (request) {
            is SessionRequest.Quick -> {
                controller.showQuick(request.targets)
                controller.intervalLabel = intervalLabel(request.settings.intervalMs)
            }
            is SessionRequest.RunWorkflow -> {
                currentWorkflowId = request.workflow.id
                controller.showRun(request.workflow)
            }
            is SessionRequest.Pick -> controller.showPick(request.kind, request.points)
            SessionRequest.Record -> controller.showRecord()
        }
        controller.setRunState(RunState.Idle)
        bridge.publishOverlayVisible(controller.isShowing)
        return controller.isShowing
    }

    override fun stopAutomation() {
        engine?.stop(RunOutcome.StoppedByUser)
    }

    override fun closeOverlay() {
        overlay?.dismiss()
        currentRequest = null
        bridge.publishOverlayVisible(false)
    }

    override fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun startRun(scheduled: Boolean): Boolean {
        val engine = engine ?: return false
        if (engine.isRunning || workflowForCurrentRequest() == null) return false
        runIsScheduled = scheduled
        onPlayPause()
        return true
    }

    // ---- OverlayController.Listener -----------------------------------------------------------

    override fun onPlayPause() {
        val engine = engine ?: return
        if (engine.isRunning) {
            engine.togglePause()
            return
        }
        val workflow = workflowForCurrentRequest() ?: run {
            showMessage(getString(R.string.overlay_add_target_first))
            return
        }
        // The chosen max run time, capped by the plan (24 h needs Max).
        val container = (application as TapGoApplication).container
        val minutes = minOf(
            options()?.maxRunMinutes ?: 60,
            FeatureGate.maxRunMinutes(container.billing.entitlements.value),
        )
        // Let target markers become pass-through before the first gesture, or it would land on them.
        overlay?.lockMarkersForRun()
        scope?.launch {
            delay(MARKER_UNLOCK_SETTLE_MS)
            when (val result = engine.start(workflow, maxRunDurationMs = minutes * 60_000L)) {
                StartResult.Started, StartResult.AlreadyRunning -> Unit
                is StartResult.Invalid -> {
                    overlay?.setRunState(RunState.Idle)
                    showMessage(result.reasons.firstOrNull() ?: getString(R.string.overlay_add_target_first))
                }
                StartResult.ScreenUnavailable -> {
                    overlay?.setRunState(RunState.Idle)
                    showMessage("The screen size could not be read. Try again.")
                }
            }
        }
    }

    override fun onStop() {
        engine?.stop(RunOutcome.StoppedByUser)
    }

    override fun onClose() {
        engine?.stop(RunOutcome.StoppedByUser)
        if (currentRequest is SessionRequest.Pick) {
            onPickCancelled()
            return
        }
        closeOverlay()
    }

    override fun onSaveQuick(targets: List<QuickTarget>) {
        val request = currentRequest as? SessionRequest.Quick ?: return
        bridge.emit(BridgeEvent.SaveQuickRequested(targets, request.settings))
    }

    override fun onPickDone(points: List<NormalizedPoint>) {
        val request = currentRequest as? SessionRequest.Pick ?: return
        bridge.publishPickResult(PickResult(request.requestId, points))
        closeOverlay()
        returnToApp()
    }

    override fun onPickCancelled() {
        closeOverlay()
        returnToApp()
    }

    override fun onMessage(text: String) = showMessage(text)

    override fun onTargetsMoved(positions: Map<String, List<NormalizedPoint>>) {
        val request = currentRequest as? SessionRequest.RunWorkflow ?: return
        val updated = WorkflowEditing.applyPositions(request.workflow, positions)
        currentRequest = request.copy(workflow = updated)
        bridge.emit(BridgeEvent.WorkflowPositionsChanged(updated))
    }

    override fun onCycleInterval() {
        val request = currentRequest as? SessionRequest.Quick ?: return
        val current = request.settings.intervalMs
        val next = INTERVAL_PRESETS.firstOrNull { it > current } ?: INTERVAL_PRESETS.first()
        val settings = request.settings.copy(intervalMs = next)
        currentRequest = request.copy(settings = settings)
        overlay?.intervalLabel = intervalLabel(next)
        val container = (application as TapGoApplication).container
        container.appScope.launch { container.settingsRepository.setQuickSettings(settings) }
    }

    override fun onRecordedGesture(action: Action) {
        val d = dispatcher ?: return
        scope?.launch {
            replayLock.withLock {
                val gesture = GestureMapper.toPixels(action, d.screenSize()) ?: return@withLock
                d.dispatch(gesture)
            }
        }
    }

    override fun onSaveRecording(recording: Recording) {
        if (recording.gestureCount == 0) {
            showMessage("Nothing recorded yet. Tap or swipe on the screen first.")
            return
        }
        val now = System.currentTimeMillis()
        val name = "Recording " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(now))
        bridge.emit(BridgeEvent.SaveRecordingRequested(recording.toWorkflow(name, now)))
        closeOverlay()
        returnToApp()
    }

    private fun intervalLabel(ms: Long): String = when {
        ms < 1_000 -> "${ms}ms"
        ms % 1_000 == 0L -> "${ms / 1_000}s"
        else -> "${ms / 1_000.0}s"
    }

    private fun options(): RunOptions? = when (val r = currentRequest) {
        is SessionRequest.Quick -> r.options
        is SessionRequest.RunWorkflow -> r.options
        else -> null
    }

    private fun stopOnScreenOff(): Boolean = options()?.stopOnScreenOff ?: true

    private fun workflowForCurrentRequest(): Workflow? = when (val r = currentRequest) {
        is SessionRequest.RunWorkflow -> r.workflow
        is SessionRequest.Quick -> {
            val targets = overlay?.currentQuickTargets().orEmpty()
            if (targets.none { it.enabled }) null else QuickSessionBuilder.build(QUICK_NAME, targets, r.settings)
        }
        else -> null
    }

    /** Accessibility services may start activities; used only to return after picking a position. */
    private fun returnToApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { startActivity(intent) }
    }

    private companion object {
        const val QUICK_NAME = "Quick Auto Click"
        const val MARKER_UNLOCK_SETTLE_MS = 250L
        val INTERVAL_PRESETS = listOf(50L, 100L, 250L, 500L, 1_000L, 2_000L, 5_000L)
    }
}
