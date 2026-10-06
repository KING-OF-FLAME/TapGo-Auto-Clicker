@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.history.RunHistory
import io.github.kingofflame.tapgo.core.history.RunRecord
import io.github.kingofflame.tapgo.core.history.RunResult
import io.github.kingofflame.tapgo.ui.ActionText
import io.github.kingofflame.tapgo.ui.components.EmptyState
import io.github.kingofflame.tapgo.ui.components.LockedFeatureScreen
import io.github.kingofflame.tapgo.ui.components.StatusPill
import io.github.kingofflame.tapgo.ui.components.StatusTone
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** History filters. */
enum class HistoryFilter(val label: String) {
    All("All"), Finished("Finished"), Stopped("Stopped"), Problems("Failed & skipped"), Scheduled("Scheduled"), Chains("Chains");

    fun matches(r: RunRecord): Boolean = when (this) {
        All -> true
        Finished -> r.result == RunResult.Completed || r.result == RunResult.ConditionMet
        Stopped -> r.result in setOf(RunResult.Stopped, RunResult.TimeLimit, RunResult.ScreenOff)
        Problems -> r.result in setOf(RunResult.Failed, RunResult.ServiceOff, RunResult.Skipped) || r.skippedFailures > 0
        Scheduled -> r.scheduled
        Chains -> r.chain
    }
}

/** On-device list of past runs. Viewing it needs TapGo Plus or higher; recording is always local. */
@Composable
fun HistoryScreen(onBack: () -> Unit, onPlans: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val history by remember(container) { container?.runHistory?.history ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    var confirmClear by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.All) }
    var details by remember { mutableStateOf<RunRecord?>(null) }
    val unlocked = FeatureGate.has(entitlements, Capability.ExecutionHistory)

    Scaffold(
        topBar = {
            TapGoTopBar("Run history", onBack = onBack) {
                if (unlocked && history.isNotEmpty()) {
                    IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.DeleteSweep, "Clear history") }
                }
            }
        },
    ) { padding ->
        when {
            !unlocked -> LockedFeatureScreen(
                capability = Capability.ExecutionHistory,
                icon = Icons.Rounded.History,
                onUpgrade = onPlans,
                modifier = Modifier.padding(padding),
                points = listOf(
                    "When each run started and ended, and how long it took",
                    "Cycles and gestures completed",
                    "Why it stopped — and which step failed",
                    "Filter by finished, stopped, failed, scheduled or chains",
                    "Stays on your device",
                ),
            )
            history.isEmpty() -> EmptyState(
                icon = Icons.Rounded.History,
                title = "No runs yet",
                message = "Finished runs appear here, newest first. Nothing leaves your device.",
                modifier = Modifier.padding(padding),
            )
            else -> {
                val shown = history.filter(filter::matches)
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    item { TotalsCard(RunHistory.totals(history)) }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            HistoryFilter.entries.forEach { f ->
                                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                            }
                        }
                    }
                    if (shown.isEmpty()) {
                        item {
                            Text(
                                "No runs match this filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(shown, key = { "${it.startedAtMs}-${it.endedAtMs}-${it.workflowName}" }) { RecordCard(it) { details = it } }
                }
            }
        }
    }

    details?.let { record -> DetailsSheet(record) { details = null } }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear run history?") },
            text = { Text("This removes every entry. Your workflows are not affected.") },
            confirmButton = {
                Button(onClick = {
                    confirmClear = false
                    scope.launch { container?.runHistory?.clear() }
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TotalsCard(totals: RunHistory.Totals) {
    TapGoCard(container = MaterialTheme.colorScheme.primaryContainer) {
        Row {
            Stat("Runs", totals.runs.toString(), Modifier.weight(1f))
            Stat("Gestures", totals.gestures.toString(), Modifier.weight(1f))
            Stat("Time", duration(totals.durationMs), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RecordCard(record: RunRecord, onClick: () -> Unit) {
    TapGoCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (record.chain) {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = "Chain",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = Spacing.xs),
                        )
                    }
                    Text(
                        record.workflowName.ifBlank { "Workflow" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(record.startedAtMs)) +
                        if (record.scheduled) " · scheduled" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.padding(start = Spacing.sm))
            StatusPill(text = label(record.result), tone = tone(record.result))
        }
        if (record.result != RunResult.Skipped) {
            Text(
                "${ActionText.plural(record.gestures.toInt(), "gesture")} · ${ActionText.plural(record.cycles, "cycle")} · ${duration(record.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        record.detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DetailsSheet(record: RunRecord, onDismiss: () -> Unit) {
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(record.workflowName.ifBlank { "Workflow" }, style = MaterialTheme.typography.titleLarge)
            StatusPill(text = label(record.result), tone = tone(record.result))
            Spacer(Modifier.height(Spacing.xs))
            DetailRow("Type", buildString {
                append(if (record.chain) "Workflow chain" else "Workflow")
                if (record.scheduled) append(" · started by a schedule")
            })
            DetailRow("Started", format.format(Date(record.startedAtMs)))
            if (record.result != RunResult.Skipped) {
                DetailRow("Ended", format.format(Date(record.endedAtMs)))
                DetailRow("Duration", duration(record.durationMs))
                DetailRow(if (record.chain) "Chain cycles completed" else "Cycles completed", record.cycles.toString())
                DetailRow("Gestures performed", record.gestures.toString())
            }
            record.detail?.let { DetailRow(if (record.result == RunResult.Skipped) "Why it was skipped" else "Why it stopped", it) }
            record.failedStep?.let { DetailRow("Failed at", it) }
            if (record.skippedFailures > 0) DetailRow("Skipped after failing", ActionText.plural(record.skippedFailures, "workflow"))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun tone(result: RunResult): StatusTone = when (result) {
    RunResult.Completed, RunResult.ConditionMet -> StatusTone.Positive
    RunResult.Stopped, RunResult.TimeLimit -> StatusTone.Neutral
    else -> StatusTone.Warning
}

private fun label(result: RunResult): String = when (result) {
    RunResult.Completed -> "Finished"
    RunResult.ConditionMet -> "Rule met"
    RunResult.Stopped -> "Stopped"
    RunResult.TimeLimit -> "Time limit"
    RunResult.ScreenOff -> "Screen off"
    RunResult.ServiceOff -> "Service off"
    RunResult.Failed -> "Failed"
    RunResult.Skipped -> "Skipped"
}

private fun duration(ms: Long): String {
    val s = ms / 1_000
    return when {
        s < 60 -> "${s}s"
        s < 3_600 -> "${s / 60}m ${s % 60}s"
        else -> "${s / 3_600}h ${(s % 3_600) / 60}m"
    }
}
