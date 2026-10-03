@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.chain

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.chain.Chain
import io.github.kingofflame.tapgo.core.chain.ChainItem
import io.github.kingofflame.tapgo.core.chain.Chains
import io.github.kingofflame.tapgo.core.chain.OnFailure
import io.github.kingofflame.tapgo.core.codec.ChainCodec
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.model.Limits
import io.github.kingofflame.tapgo.core.model.Repeat
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.feature.editor.LabeledSlider
import io.github.kingofflame.tapgo.feature.editor.Stepper
import io.github.kingofflame.tapgo.ui.ActionText
import io.github.kingofflame.tapgo.ui.WorkflowText
import io.github.kingofflame.tapgo.ui.components.RunUntilCard
import io.github.kingofflame.tapgo.ui.components.SectionHeader
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.components.UpgradeDialog
import io.github.kingofflame.tapgo.ui.navigation.Routes
import io.github.kingofflame.tapgo.ui.rememberChainRunner
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Builds a chain: ordered workflows, delays, per-item repeats, chain repeat, failure policy and stop rules. */
@Composable
fun ChainEditorScreen(nav: NavController, chainId: String?) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val workflows by remember(container) { container?.workflowRepository?.workflows ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    // The draft survives rotation and process death as JSON.
    var draftJson by rememberSaveable { mutableStateOf<String?>(null) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var dirty by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var upgrade by remember { mutableStateOf<Capability?>(null) }
    val runChain = rememberChainRunner(nav) { upgrade = it.maxByOrNull { c -> c.tier } }

    LaunchedEffect(chainId) {
        if (loaded) return@LaunchedEffect
        val existing = chainId?.let { container?.chains?.get(it) }
        draftJson = ChainCodec.encode(existing ?: Chain(name = "My chain", items = emptyList()))
        loaded = true
    }
    val chain = draftJson?.let(ChainCodec::decodeOrNull) ?: return
    fun edit(transform: (Chain) -> Chain) {
        draftJson = ChainCodec.encode(transform(chain))
        dirty = true
    }
    val byId = workflows.associateBy { it.id }
    val issues = if (workflows.isEmpty()) emptyList() else Chains.validate(chain, byId)

    fun save(then: () -> Unit = {}) {
        scope.launch {
            val ok = container?.chains?.save(chain) == true
            if (ok) {
                dirty = false
                snackbar.showSnackbar("Chain saved.")
                then()
            } else {
                snackbar.showSnackbar("You can keep up to ${Chains.MAX_CHAINS} chains. Delete one first.")
            }
        }
    }

    BackHandler(enabled = dirty) { confirmDiscard = true }

    Scaffold(
        topBar = {
            TapGoTopBar(if (chainId == null) "New chain" else "Edit chain", onBack = { if (dirty) confirmDiscard = true else nav.popBackStack() }) {
                if (chainId != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Delete chain") }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.gutter, vertical = Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    OutlinedButton(
                        onClick = { save() },
                        enabled = issues.isEmpty() && chain.items.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = Spacing.touchTarget),
                    ) { Text(if (dirty) "Save" else "Saved") }
                    Button(
                        onClick = { save { runChain(chain) } },
                        enabled = issues.isEmpty() && chain.items.isNotEmpty(),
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
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item {
                OutlinedTextField(
                    value = chain.name,
                    onValueChange = { v -> edit { it.copy(name = v.take(Limits.MAX_NAME_LENGTH)) } },
                    label = { Text("Chain name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (issues.isNotEmpty() && chain.items.isNotEmpty()) {
                item {
                    TapGoCard(container = MaterialTheme.colorScheme.errorContainer) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.width(Spacing.sm))
                            Text("Fix before running", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                        issues.take(4).forEach {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
            item { SectionHeader("Sequence") }
            if (chain.items.isEmpty()) {
                item {
                    Text(
                        "Add the workflows to run, in order. You can add the same workflow more than once.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(chain.items, key = { _, item -> item.id }) { index, item ->
                ItemCard(
                    index = index,
                    count = chain.items.size,
                    item = item,
                    workflow = byId[item.workflowId],
                    isLast = index == chain.items.lastIndex,
                    onChange = { new -> edit { c -> c.copy(items = c.items.map { if (it.id == item.id) new else it }) } },
                    onMove = { delta ->
                        edit { c ->
                            val list = c.items.toMutableList()
                            val to = (index + delta).coerceIn(0, list.lastIndex)
                            list.add(to, list.removeAt(index))
                            c.copy(items = list)
                        }
                    },
                    onRemove = { edit { c -> c.copy(items = c.items.filterNot { it.id == item.id }) } },
                )
            }
            item {
                OutlinedButton(
                    onClick = { picking = true },
                    enabled = chain.items.size < Chains.MAX_ITEMS,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.touchTarget),
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Add workflow")
                }
            }
            item {
                SectionHeader("Repeat the whole chain")
                TapGoCard {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val times = chain.repeat as? Repeat.Times
                        SegmentedButton(
                            selected = times != null,
                            onClick = { if (times == null) edit { it.copy(repeat = Repeat.Times(1)) } },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Fixed rounds") }
                        SegmentedButton(
                            selected = times == null,
                            onClick = { edit { it.copy(repeat = Repeat.UntilStopped) } },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Until I stop") }
                    }
                    (chain.repeat as? Repeat.Times)?.let { times ->
                        Spacer(Modifier.height(Spacing.md))
                        Stepper("Rounds", times.count, Limits.MIN_REPEAT_COUNT..Limits.MAX_REPEAT_COUNT) { n -> edit { it.copy(repeat = Repeat.Times(n)) } }
                    }
                }
            }
            item {
                SectionHeader("If a workflow fails")
                TapGoCard {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = chain.onFailure == OnFailure.StopChain,
                            onClick = { edit { it.copy(onFailure = OnFailure.StopChain) } },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Stop chain") }
                        SegmentedButton(
                            selected = chain.onFailure == OnFailure.SkipAndContinue,
                            onClick = { edit { it.copy(onFailure = OnFailure.SkipAndContinue) } },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Skip & continue") }
                    }
                    Text(
                        "Stopping by you, the max run time or the screen turning off always ends the whole chain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                RunUntilCard(chain.stopRules, entitlements, { rules -> edit { it.copy(stopRules = rules) } }, { upgrade = it }, cycleWord = "rounds")
            }
            item { Spacer(Modifier.height(Spacing.xxl)) }
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Add a workflow") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    itemsIndexed(workflows, key = { _, wf -> wf.id }) { _, wf ->
                        TextButton(
                            onClick = {
                                picking = false
                                edit { it.copy(items = it.items + ChainItem(workflowId = wf.id, repeatTimes = if (wf.repeat == Repeat.UntilStopped) 1 else null)) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(wf.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(WorkflowText.summary(wf), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Close") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved edits to this chain will be lost.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; nav.popBackStack() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
    if (confirmDelete && chainId != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${chain.name}”?") },
            text = { Text("The chain is removed. Its workflows are not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        container?.chains?.delete(chainId)
                        nav.popBackStack()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    upgrade?.let { UpgradeDialog(it, onDismiss = { upgrade = null }, onSeePlans = { upgrade = null; nav.navigate(Routes.PRO) }) }
}

@Composable
private fun ItemCard(
    index: Int,
    count: Int,
    item: ChainItem,
    workflow: Workflow?,
    isLast: Boolean,
    onChange: (ChainItem) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TapGoCard(container = if (workflow == null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${index + 1}.", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(workflow?.name ?: "Deleted workflow", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    workflow?.let { WorkflowText.summary(it) } ?: "Remove this item — its workflow no longer exists.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Item ${index + 1} options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Move up") }, enabled = index > 0, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) }, onClick = { menu = false; onMove(-1) })
                    DropdownMenuItem(text = { Text("Move down") }, enabled = index < count - 1, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) }, onClick = { menu = false; onMove(1) })
                    DropdownMenuItem(text = { Text("Remove") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; onRemove() })
                }
            }
        }
        if (workflow != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Own repeat count for this chain",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = item.repeatTimes != null,
                    onCheckedChange = { on -> onChange(item.copy(repeatTimes = if (on) 1 else null)) },
                )
            }
            val ownRepeat = item.repeatTimes
            if (ownRepeat != null) {
                Stepper("Run it", ownRepeat, 1..Chains.MAX_ITEM_REPEAT, suffix = "×") { onChange(item.copy(repeatTimes = it)) }
            } else {
                Text(
                    "Uses its own setting: ${WorkflowText.repeat(workflow.repeat)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LabeledSlider(
                label = if (isLast) "Wait before the next round" else "Wait before the next workflow",
                valueMs = item.delayAfterMs,
                rangeMs = 0L..600_000L,
            ) { onChange(item.copy(delayAfterMs = it)) }
        }
        if (workflow != null && item.delayAfterMs > 0) {
            Text("↓ ${ActionText.ms(item.delayAfterMs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}
