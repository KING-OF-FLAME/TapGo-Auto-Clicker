@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** On-device list of past runs. Viewing it needs TapGo Plus or higher. */
@Composable
fun HistoryScreen(onBack: () -> Unit, onPlans: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val history by remember(container) { container?.runHistory?.history ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    var confirmClear by remember { mutableStateOf(false) }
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
            !unlocked -> EmptyState(
                icon = Icons.Rounded.History,
                title = "Run history is a Plus feature",
                message = "See every run: when it started, how long it took, how many taps it made and how it ended. " +
                    "TapGo already keeps this on your device — unlock Plus to view it.",
                actionLabel = "See plans",
                onAction = onPlans,
                modifier = Modifier.padding(padding),
            )
            history.isEmpty() -> EmptyState(
                icon = Icons.Rounded.History,
                title = "No runs yet",
                message = "Finished runs appear here, newest first. Nothing leaves your device.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item { TotalsCard(RunHistory.totals(history)) }
                items(history, key = { "${it.startedAtMs}-${it.endedAtMs}-${it.workflowName}" }) { RecordCard(it) }
            }
        }
    }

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
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RecordCard(record: RunRecord) {
    TapGoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(record.workflowName.ifBlank { "Workflow" }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(record.startedAtMs)) +
                        if (record.scheduled) " · scheduled" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = label(record.result),
                tone = when (record.result) {
                    RunResult.Completed -> StatusTone.Positive
                    RunResult.Stopped, RunResult.TimeLimit -> StatusTone.Neutral
                    else -> StatusTone.Warning
                },
                modifier = Modifier.heightIn(min = Spacing.lg),
            )
        }
        if (record.result != RunResult.Skipped) {
            Text(
                "${ActionText.plural(record.gestures.toInt(), "gesture")} · " +
                    "${ActionText.plural(record.cycles, "cycle")} · ${duration(record.durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        record.detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun label(result: RunResult): String = when (result) {
    RunResult.Completed -> "Finished"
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
