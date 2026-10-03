@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ToggleOff
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.AppContainer
import io.github.kingofflame.tapgo.core.engine.ExecutionPlan
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Action
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.NormalizedPoint
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Step
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.model.WorkflowEditing
import io.github.kingofflame.tapgo.core.stop.StopCondition
import io.github.kingofflame.tapgo.ui.ActionText
import io.github.kingofflame.tapgo.ui.components.RunUntilCard
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.components.UpgradeDialog
import io.github.kingofflame.tapgo.ui.navigation.Routes
import io.github.kingofflame.tapgo.ui.rememberAutomationLauncher
import io.github.kingofflame.tapgo.ui.rememberWorkflowRunner
import io.github.kingofflame.tapgo.ui.theme.Spacing

@Composable
fun EditorScreen(nav: NavController, container: AppContainer) {
    val vm: EditorViewModel = viewModel(
        factory = viewModelFactory { initializer { EditorViewModel(createSavedStateHandle(), container) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val event by vm.events.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var proMessage by remember { mutableStateOf<String?>(null) }
    var upgradeFor by remember { mutableStateOf<Capability?>(null) }
    var preview by remember { mutableStateOf(false) }
    val openSession = rememberAutomationLauncher(nav)
    val runWorkflow = rememberWorkflowRunner(nav) { missing ->
        upgradeFor = missing.maxByOrNull { it.tier }
    }

    LaunchedEffect(event) {
        when (val e = event) {
            EditorEvent.Saved -> snackbar.showSnackbar("Workflow saved.")
            EditorEvent.LimitReached -> upgradeFor = Capability.UnlimitedWorkflows
            is EditorEvent.Message -> snackbar.showSnackbar(e.text)
            null -> Unit
        }
        if (event != null) vm.consumeEvent()
    }

    val back: () -> Unit = {
        if (state.dirty) {
            confirmDiscard = true
        } else {
            nav.popBackStack()
        }
    }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    Scaffold(
        topBar = {
            TapGoTopBar(
                when {
                    state.fromRecording && state.isNew -> "Review recording"
                    state.isNew -> "New workflow"
                    else -> "Edit workflow"
                },
                onBack = { back() },
            ) {
                IconButton(onClick = { preview = true }) { Icon(Icons.Rounded.Visibility, contentDescription = "Preview sequence") }
                IconButton(onClick = vm::save) { Icon(Icons.Rounded.Check, contentDescription = "Save workflow") }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.gutter, vertical = Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    OutlinedButton(onClick = vm::save, modifier = Modifier.weight(1f).heightIn(min = Spacing.touchTarget)) {
                        Text(if (state.dirty) "Save" else "Saved")
                    }
                    Button(
                        onClick = {
                            if (state.issues.isEmpty()) runWorkflow(state.draft) else preview = true
                        },
                        modifier = Modifier.weight(1f).heightIn(min = Spacing.touchTarget),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(Spacing.xs))
                        Text("Run")
                    }
                }
            }
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        EditorContent(
            state = state,
            padding = padding,
            onRename = vm::rename,
            onEdit = { editing = state.draft.steps.getOrNull(it)?.id },
            onToggle = vm::toggle,
            onMoveUp = vm::moveUp,
            onMoveDown = vm::moveDown,
            onDuplicate = vm::duplicate,
            onDelete = vm::delete,
            onAdd = { action ->
                if (!vm.add(action)) upgradeFor = FeatureGate.capabilityFor(action)
            },
            onStopRules = vm::setStopRules,
            onUpgrade = { upgradeFor = it },
            onEnableAll = vm::enableAll,
            defaultLoop = vm::defaultLoop,
            onRepeat = vm::setRepeat,
            onCycleDelay = vm::setCycleDelay,
        )
    }

    val editIndex = state.draft.steps.indexOfFirst { it.id == editing }
    if (editIndex >= 0) {
        StepEditorSheet(
            index = editIndex,
            step = state.draft.steps[editIndex],
            onDismiss = { editing = null },
            onChange = { vm.update(editIndex, it) },
            onPlaceOnScreen = {
                vm.pickRequest(editIndex)?.let {
                    editing = null
                    openSession(it)
                }
            },
        )
    }

    if (preview) PreviewDialog(state.draft, state.issues.map { i -> i.stepIndex?.let { "Step ${it + 1}: ${i.message}" } ?: i.message }) { preview = false }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved edits to this workflow will be lost.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; nav.popBackStack() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
    upgradeFor?.let { capability ->
        UpgradeDialog(capability, onDismiss = { upgradeFor = null }, onSeePlans = { upgradeFor = null; nav.navigate(Routes.PRO) })
    }
    proMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { proMessage = null },
            icon = { Icon(Icons.Rounded.WorkspacePremium, null) },
            title = { Text("TapGo Pro") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { proMessage = null; nav.navigate(Routes.PRO) }) { Text("See Pro") } },
            dismissButton = { TextButton(onClick = { proMessage = null }) { Text("Not now") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorContent(
    state: EditorState,
    padding: PaddingValues,
    onRename: (String) -> Unit,
    onEdit: (Int) -> Unit,
    onToggle: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onDuplicate: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onAdd: (Action) -> Unit,
    onEnableAll: () -> Unit,
    defaultLoop: () -> Action.Loop,
    onRepeat: (Repeat) -> Unit,
    onCycleDelay: (Long) -> Unit,
    onStopRules: (List<StopCondition>) -> Unit,
    onUpgrade: (Capability) -> Unit,
) {
    val steps = state.draft.steps
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (state.fromRecording && state.isNew) {
            item {
                TapGoCard(container = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text("Do it once. TapGo does the repetition.", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Here is what Watch Me captured. Adjust the waits, delete or reorder steps, choose how often it " +
                            "repeats and give it a name — then Save, or Run to try it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = state.draft.name,
                onValueChange = onRename,
                label = { Text("Workflow name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.issues.isNotEmpty()) {
            item {
                TapGoCard(container = MaterialTheme.colorScheme.errorContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(Spacing.sm))
                        Text("Fix before running", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    state.issues.take(3).forEach { issue ->
                        Text(
                            (issue.stepIndex?.let { "Step ${it + 1}: " } ?: "") + issue.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
        item { SectionHeader("Timeline · ${steps.size} steps") }
        val offCount = steps.count { !it.enabled }
        if (offCount > 0) {
            item {
                TapGoCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "$offCount step(s) are turned off and will be skipped.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onEnableAll) { Text("Turn all on") }
                    }
                }
            }
        }
        itemsIndexed(steps, key = { _, s -> s.id }) { index, step ->
            StepCard(
                index = index,
                step = step,
                count = steps.size,
                hasIssue = state.issues.any { it.stepIndex == index },
                locked = !FeatureGate.canUseAction(state.entitlements, step.action),
                onClick = { onEdit(index) },
                onToggle = { onToggle(index) },
                onMoveUp = { onMoveUp(index) },
                onMoveDown = { onMoveDown(index) },
                onDuplicate = { onDuplicate(index) },
                onDelete = { onDelete(index) },
            )
        }
        item {
            SectionHeader("Add step")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                // Each new step starts at a different spot so markers don't stack on top of each other.
                val center = WorkflowEditing.staggeredPoint(steps.size)
                val options: List<Action> = listOf(
                    Action.Tap(center),
                    Action.Swipe(NormalizedPoint(center.x, 0.7f), NormalizedPoint(center.x, 0.3f)),
                    Action.Scroll(anchor = NormalizedPoint(center.x, 0.5f)),
                    Action.LongPress(center),
                    Action.Wait(1_000),
                    Action.DoubleTap(center),
                    Action.MultiTap(listOf(NormalizedPoint(0.35f, center.y), NormalizedPoint(0.65f, center.y))),
                    defaultLoop(),
                )
                options.forEach { action ->
                    val requiredPlan = FeatureGate.capabilityFor(action)
                        ?.takeUnless { FeatureGate.has(state.entitlements, it) }
                        ?.tier?.name
                    AssistChip(
                        onClick = { onAdd(action) },
                        label = { Text(ActionText.title(action)) },
                        leadingIcon = { Icon(ActionText.icon(action), null, Modifier.size(AssistChipDefaults.IconSize)) },
                        trailingIcon = if (requiredPlan != null) {
                            { Icon(Icons.Rounded.WorkspacePremium, requiredPlan, Modifier.size(AssistChipDefaults.IconSize)) }
                        } else {
                            null
                        },
                        modifier = Modifier.heightIn(min = Spacing.touchTarget),
                    )
                }
            }
        }
        item { RepeatCard(state.draft, onRepeat, onCycleDelay) }
        item { RunUntilCard(state.draft.stopRules, state.entitlements, onStopRules, onUpgrade) }
        item { Spacer(Modifier.height(Spacing.xxl)) }
    }
}

@Composable
private fun StepCard(
    index: Int,
    step: Step,
    count: Int,
    hasIssue: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val accent = when {
        hasIssue -> MaterialTheme.colorScheme.error
        step.action is Action.Wait -> MaterialTheme.colorScheme.secondary
        step.action is Action.Loop -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    TapGoCard(
        onClick = onClick,
        modifier = Modifier.animateContentSize().alpha(if (step.enabled) 1f else 0.55f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Icon(ActionText.icon(step.action), contentDescription = null, tint = accent) }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}. ${ActionText.title(step.action)}", style = MaterialTheme.typography.titleSmall)
                    if (locked) {
                        Spacer(Modifier.width(Spacing.xs))
                        Icon(Icons.Rounded.WorkspacePremium, "Pro step", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
                Text(
                    ActionText.summary(step.action),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!step.enabled) {
                Surface(
                    onClick = onToggle,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.semantics { contentDescription = "Step ${index + 1} is off. Tap to turn on" },
                ) {
                    Text(
                        "OFF",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Step ${index + 1} options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (step.enabled) "Turn off (skip this step)" else "Turn on") },
                        leadingIcon = { Icon(if (step.enabled) Icons.Rounded.ToggleOff else Icons.Rounded.ToggleOn, null) },
                        onClick = { menu = false; onToggle() },
                    )
                    DropdownMenuItem(
                        text = { Text("Move up") }, enabled = index > 0,
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                        onClick = { menu = false; onMoveUp() },
                    )
                    DropdownMenuItem(
                        text = { Text("Move down") }, enabled = index < count - 1,
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                        onClick = { menu = false; onMoveDown() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun RepeatCard(workflow: Workflow, onRepeat: (Repeat) -> Unit, onCycleDelay: (Long) -> Unit) {
    SectionHeader("Repeat")
    TapGoCard {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val times = workflow.repeat as? Repeat.Times
            SegmentedButton(
                selected = times != null,
                onClick = { if (times == null) onRepeat(Repeat.Times(10)) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("Fixed rounds") }
            SegmentedButton(
                selected = times == null,
                onClick = { onRepeat(Repeat.UntilStopped) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("Until I stop") }
        }
        (workflow.repeat as? Repeat.Times)?.let { times ->
            Spacer(Modifier.height(Spacing.md))
            Stepper(
                label = "Rounds",
                value = times.count,
                range = Limits.MIN_REPEAT_COUNT..Limits.MAX_REPEAT_COUNT,
                onChange = { onRepeat(Repeat.Times(it)) },
            )
        }
        Spacer(Modifier.height(Spacing.md))
        LabeledSlider(
            label = "Pause between rounds",
            valueMs = workflow.cycleDelayMs,
            rangeMs = 0L..60_000L,
            onChange = onCycleDelay,
        )
    }
}

@Composable
private fun PreviewDialog(workflow: Workflow, problems: List<String>, onDismiss: () -> Unit) {
    val plan = ExecutionPlan.compile(workflow.steps)
    val gestures = ExecutionPlan.gesturesPerCycle(plan)
    val cycleMs = ExecutionPlan.estimateCycleMs(plan)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sequence preview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (problems.isNotEmpty()) {
                    Text("Not ready to run:", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                    problems.take(5).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(Spacing.sm))
                }
                Text("Gestures per round: $gestures", style = MaterialTheme.typography.bodyMedium)
                Text("About ${ActionText.ms(cycleMs)} per round", style = MaterialTheme.typography.bodyMedium)
                Text(
                    when (val r = workflow.repeat) {
                        Repeat.UntilStopped -> "Repeats until you press Stop (or the max run time)."
                        is Repeat.Times -> "Runs ${r.count} round(s)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Spacing.sm))
                workflow.steps.forEachIndexed { i, s ->
                    if (i < 12) {
                        Text(
                            "${i + 1}. ${ActionText.title(s.action)} — ${ActionText.summary(s.action)}" + if (s.enabled) "" else " (off)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (workflow.steps.size > 12) Text("…and ${workflow.steps.size - 12} more", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
