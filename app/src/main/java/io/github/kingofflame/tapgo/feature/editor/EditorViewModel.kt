package io.github.kingofflame.tapgo.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kingofflame.tapgo.AppContainer
import io.github.kingofflame.tapgo.automation.BridgeEvent
import io.github.kingofflame.tapgo.automation.PickKind
import io.github.kingofflame.tapgo.automation.SessionRequest
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.codec.WorkflowCodec
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.core.validation.ValidationIssue
import io.github.kingofflame.tapgo.core.validation.WorkflowValidator
import io.github.kingofflame.tapgo.data.SaveResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val draft: Workflow = EditorViewModel.newDraft(),
    val dirty: Boolean = false,
    val issues: List<ValidationIssue> = emptyList(),
    val entitlements: Entitlements = Entitlements.Free,
    /** The draft came from Watch Me and hasn't been saved yet. */
    val fromRecording: Boolean = false,
)

sealed interface EditorEvent {
    data object Saved : EditorEvent
    data object LimitReached : EditorEvent
    data class Message(val text: String) : EditorEvent
}

/**
 * Timeline editor state. The draft is mirrored into [SavedStateHandle] as JSON so edits survive
 * process death; nothing depends on network connectivity.
 */
class EditorViewModel(
    private val savedState: SavedStateHandle,
    private val container: AppContainer,
) : ViewModel() {

    private val workflowId: String? = savedState.get<String>("id")
    private val fromRecording: Boolean = savedState.get<Boolean>("recording") == true
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _events = MutableStateFlow<EditorEvent?>(null)
    val events: StateFlow<EditorEvent?> = _events.asStateFlow()

    private var pendingPick: String? = savedState.get<String>(KEY_PICK)

    init {
        viewModelScope.launch {
            val restored = savedState.get<String>(KEY_DRAFT)?.let(WorkflowCodec::decodeWorkflowOrNull)
            val recorded = if (fromRecording && restored == null) container.takePendingRecording() else null
            val stored = workflowId?.let { container.workflowRepository.get(it) }
            val draft = restored ?: recorded ?: stored ?: newDraft()
            if (recorded != null) savedState[KEY_DRAFT] = WorkflowCodec.encodeWorkflow(recorded)
            _state.value = EditorState(
                loaded = true,
                isNew = stored == null,
                draft = draft,
                dirty = recorded != null || (restored != null && restored != stored),
                fromRecording = fromRecording,
                issues = WorkflowValidator.validate(draft),
                entitlements = container.billing.entitlements.value,
            )
        }
        viewModelScope.launch {
            container.billing.entitlements.collect { e -> _state.update { it.copy(entitlements = e) } }
        }
        viewModelScope.launch {
            // Positions dragged on the floating overlay flow back into the open draft.
            container.automationBridge.events.collect { event ->
                if (event is BridgeEvent.WorkflowPositionsChanged && event.workflow.id == _state.value.draft.id) {
                    val positions = WorkflowEditing.positionsOf(event.workflow)
                    _state.update { s ->
                        val draft = WorkflowEditing.applyPositions(s.draft, positions)
                        savedState[KEY_DRAFT] = WorkflowCodec.encodeWorkflow(draft)
                        s.copy(draft = draft, issues = WorkflowValidator.validate(draft))
                    }
                }
            }
        }
        viewModelScope.launch {
            container.automationBridge.pickResult.collect { result ->
                val id = pendingPick ?: return@collect
                val picked = container.automationBridge.consumePickResult(id) ?: return@collect
                applyPick(id, picked.points)
            }
        }
    }

    fun consumeEvent() {
        _events.value = null
    }

    private fun edit(transform: (Workflow) -> Workflow) {
        _state.update { s ->
            val draft = transform(s.draft)
            savedState[KEY_DRAFT] = WorkflowCodec.encodeWorkflow(draft)
            s.copy(draft = draft, dirty = true, issues = WorkflowValidator.validate(draft))
        }
    }

    fun rename(name: String) = edit { it.copy(name = name.take(60)) }
    fun setRepeat(repeat: Repeat) = edit { it.copy(repeat = repeat) }
    fun setCycleDelay(ms: Long) = edit { it.copy(cycleDelayMs = ms) }
    fun setStopRules(rules: List<StopCondition>) = edit { it.copy(stopRules = rules) }
    fun moveUp(index: Int) = edit { it.copy(steps = WorkflowEditing.moveUp(it.steps, index)) }
    fun moveDown(index: Int) = edit { it.copy(steps = WorkflowEditing.moveDown(it.steps, index)) }
    fun duplicate(index: Int) = edit { it.copy(steps = WorkflowEditing.duplicate(it.steps, index)) }
    fun delete(index: Int) = edit { it.copy(steps = WorkflowEditing.remove(it.steps, index)) }
    fun enableAll() = edit { wf -> wf.copy(steps = wf.steps.map { it.copy(enabled = true) }) }
    fun toggle(index: Int) = edit { it.copy(steps = WorkflowEditing.toggle(it.steps, index)) }
    fun update(index: Int, action: Action) = edit { it.copy(steps = WorkflowEditing.replace(it.steps, index, action)) }

    /** Returns false when the action requires Pro. */
    fun add(action: Action): Boolean {
        if (!FeatureGate.canUseAction(container.billing.entitlements.value, action)) return false
        edit { it.copy(steps = WorkflowEditing.insert(it.steps, action)) }
        return true
    }

    fun defaultLoop(): Action.Loop {
        val preceding = _state.value.draft.steps.size
        return Action.Loop(times = 3, span = preceding.coerceIn(1, 2))
    }

    fun save() {
        val s = _state.value
        viewModelScope.launch {
            when (val result = container.workflowRepository.save(s.draft, container.billing.entitlements.value)) {
                is SaveResult.Saved -> {
                    savedState.remove<String>(KEY_DRAFT)
                    _state.update { it.copy(draft = result.workflow, dirty = false, isNew = false) }
                    _events.value = EditorEvent.Saved
                }
                SaveResult.LimitReached -> _events.value = EditorEvent.LimitReached
                is SaveResult.Invalid -> _events.value = EditorEvent.Message(result.reasons.first())
            }
        }
    }

    /** Builds a pick request for step [index]; the UI hands it to the automation launcher. */
    fun pickRequest(index: Int): SessionRequest.Pick? {
        val step = _state.value.draft.steps.getOrNull(index) ?: return null
        val (kind, points) = when (val a = step.action) {
            is Action.Tap -> PickKind.Point to listOf(a.point)
            is Action.DoubleTap -> PickKind.Point to listOf(a.point)
            is Action.LongPress -> PickKind.Point to listOf(a.point)
            is Action.MultiTap -> PickKind.Multi to a.points
            is Action.Swipe -> PickKind.Swipe to listOf(a.start, a.end)
            is Action.Scroll -> PickKind.Point to listOf(a.anchor)
            else -> return null
        }
        val id = step.id
        pendingPick = id
        savedState[KEY_PICK] = id
        return SessionRequest.Pick(id, kind, points)
    }

    private fun applyPick(stepId: String, points: List<NormalizedPoint>) {
        pendingPick = null
        savedState.remove<String>(KEY_PICK)
        val index = _state.value.draft.steps.indexOfFirst { it.id == stepId }
        if (index < 0 || points.isEmpty()) return
        val updated = when (val a = _state.value.draft.steps[index].action) {
            is Action.Tap -> a.copy(point = points[0].clamped())
            is Action.DoubleTap -> a.copy(point = points[0].clamped())
            is Action.LongPress -> a.copy(point = points[0].clamped())
            is Action.MultiTap -> if (points.size == a.points.size) a.copy(points = points.map { it.clamped() }) else a
            is Action.Swipe -> if (points.size >= 2) a.copy(start = points[0].clamped(), end = points[1].clamped()) else a
            is Action.Scroll -> a.copy(anchor = points[0].clamped())
            else -> a
        }
        update(index, updated)
        _events.value = EditorEvent.Message("Position updated.")
    }

    companion object {
        private const val KEY_DRAFT = "editor_draft"
        private const val KEY_PICK = "editor_pick"

        fun newDraft(): Workflow = Workflow(
            name = "My workflow",
            steps = listOf(
                Step(action = Action.Tap(NormalizedPoint(0.5f, 0.5f))),
                Step(action = Action.Wait(500)),
            ),
            repeat = Repeat.Times(1),
        )
    }
}
