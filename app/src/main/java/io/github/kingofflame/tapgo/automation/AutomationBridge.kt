package io.github.kingofflame.tapgo.automation

import androidx.annotation.VisibleForTesting
import io.github.kingofflame.tapgo.core.chain.Chain
import io.github.kingofflame.tapgo.core.engine.RunOutcome
import io.github.kingofflame.tapgo.core.engine.RunState
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.QuickSettings
import io.github.kingofflame.tapgo.core.model.QuickTarget
import io.github.kingofflame.tapgo.core.model.Workflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class RunOptions(val maxRunMinutes: Int, val stopOnScreenOff: Boolean)

/** [Multi]: one marker per point, any number of points (multi-finger tap). */
enum class PickKind { Point, Swipe, Multi }

/** What the user asked the floating controls to do. Every session is started explicitly by the user. */
sealed interface SessionRequest {
    data class Quick(
        val settings: QuickSettings,
        val targets: List<QuickTarget>,
        val options: RunOptions,
    ) : SessionRequest

    data class RunWorkflow(val workflow: Workflow, val options: RunOptions) : SessionRequest

    /** A chain plus the saved workflows it uses, keyed by id (resolved when the session opens). */
    data class RunChain(val chain: Chain, val workflows: Map<String, Workflow>, val options: RunOptions) : SessionRequest

    data class Pick(val requestId: String, val kind: PickKind, val points: List<NormalizedPoint>) : SessionRequest

    /** Watch Me: record the user's own touches into a new workflow. */
    data object Record : SessionRequest
}

data class PickResult(val requestId: String, val points: List<NormalizedPoint>)

sealed interface BridgeEvent {
    data class RunFinished(
        val workflowId: String?,
        val outcome: RunOutcome,
        val workflowName: String = "",
        val startedAtMs: Long = 0,
        val gestures: Long = 0,
        val cycles: Int = 0,
        val scheduled: Boolean = false,
        val chain: Boolean = false,
        /** Where it failed, e.g. "Step 3 · Tap", if it failed on a step. */
        val failedStep: String? = null,
        /** Chains with "Skip & continue": how many workflows failed but were skipped. */
        val skippedFailures: Int = 0,
    ) : BridgeEvent
    data class SaveQuickRequested(val targets: List<QuickTarget>, val settings: QuickSettings) : BridgeEvent

    /** Watch Me finished; [workflow] is the recording, opened in the editor for review (not saved). */
    data class RecordingFinished(val workflow: Workflow) : BridgeEvent

    /** The user dragged a workflow's markers on the overlay; [workflow] carries the new positions. */
    data class WorkflowPositionsChanged(val workflow: Workflow) : BridgeEvent
}

/** Implemented by the accessibility service while it is connected. */
interface OverlayHost {
    fun open(request: SessionRequest): Boolean
    fun stopAutomation()
    fun closeOverlay()
    fun showMessage(message: String)

    /** Presses Play on the open session, as the user would. [scheduled] marks it in run history. */
    fun startRun(scheduled: Boolean): Boolean
}

/**
 * In-process link between the UI and the accessibility service. Holds no automation logic itself.
 * All calls happen on the main thread.
 */
class AutomationBridge {
    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    private val _runState = MutableStateFlow<RunState>(RunState.Idle)
    val runState: StateFlow<RunState> = _runState.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _pickResult = MutableStateFlow<PickResult?>(null)
    val pickResult: StateFlow<PickResult?> = _pickResult.asStateFlow()

    private val _events = MutableSharedFlow<BridgeEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<BridgeEvent> = _events.asSharedFlow()

    private var host: OverlayHost? = null

    /** Instrumented end-to-end tests use this to press Play without UI automation of overlay windows. */
    @VisibleForTesting
    internal val hostForTest: OverlayHost? get() = host

    fun attach(host: OverlayHost) {
        this.host = host
        _serviceConnected.value = true
    }

    fun detach(host: OverlayHost) {
        if (this.host === host) {
            this.host = null
            _serviceConnected.value = false
            _overlayVisible.value = false
            if (_runState.value.isActive) _runState.value = RunState.Idle
        }
    }

    /** Returns false when the accessibility service is not connected. */
    fun open(request: SessionRequest): Boolean = host?.open(request) ?: false

    /** Emergency stop: halts automation and removes every floating control. */
    fun stopEverything() {
        host?.stopAutomation()
        host?.closeOverlay()
    }

    fun showMessage(message: String) {
        host?.showMessage(message)
    }

    /** Opens [request] and starts it right away (used by Scheduled start). False if not possible. */
    fun openAndStart(request: SessionRequest, scheduled: Boolean): Boolean {
        val h = host ?: return false
        return h.open(request) && h.startRun(scheduled)
    }

    fun consumePickResult(requestId: String): PickResult? {
        val result = _pickResult.value?.takeIf { it.requestId == requestId } ?: return null
        _pickResult.value = null
        return result
    }

    // ---- called by the service ---------------------------------------------------------------

    internal fun publishRunState(state: RunState) {
        _runState.value = state
    }

    internal fun publishOverlayVisible(visible: Boolean) {
        _overlayVisible.value = visible
    }

    internal fun publishPickResult(result: PickResult) {
        _pickResult.value = result
    }

    internal fun emit(event: BridgeEvent) {
        _events.tryEmit(event)
    }
}
