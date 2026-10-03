@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.kingofflame.tapgo.feature.schedule

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.gate.Capability
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.core.schedule.Schedule
import io.github.kingofflame.tapgo.core.schedule.Schedules
import io.github.kingofflame.tapgo.schedule.ScheduleAlarms
import io.github.kingofflame.tapgo.schedule.ScheduleNotifier
import io.github.kingofflame.tapgo.ui.components.EmptyState
import io.github.kingofflame.tapgo.ui.components.LockedFeatureScreen
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.ZoneId

/** Start saved workflows automatically at a set time. Needs TapGo Pro or higher. */
@Composable
fun SchedulesScreen(onBack: () -> Unit, onPlans: () -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    val schedules by remember(container) { container?.schedules?.schedules ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    val workflows by remember(container) { container?.workflowRepository?.workflows ?: flowOf(emptyList()) }
        .collectAsStateWithLifecycle(emptyList())
    var adding by remember { mutableStateOf(false) }
    var exactAllowed by remember { mutableStateOf(true) }
    var notificationsAllowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        exactAllowed = ScheduleAlarms.canUseExact(context)
        notificationsAllowed = ScheduleNotifier.canPost(context)
        onPauseOrDispose { }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
    }
    // Workflows deleted since a schedule was made can't run; drop their schedules.
    LaunchedEffect(workflows, schedules) {
        if (workflows.isEmpty()) return@LaunchedEffect
        val ids = workflows.map { it.id }.toSet()
        schedules.filter { it.workflowId !in ids }.forEach { container?.schedules?.remove(it.id) }
    }
    val unlocked = FeatureGate.has(entitlements, Capability.ScheduledStart)

    Scaffold(
        topBar = { TapGoTopBar("Scheduled start", onBack = onBack) },
        floatingActionButton = {
            if (unlocked && workflows.isNotEmpty() && schedules.size < Schedules.MAX_SCHEDULES) {
                ExtendedFloatingActionButton(
                    onClick = { adding = true },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("New schedule") },
                )
            }
        },
    ) { padding ->
        when {
            !unlocked -> LockedFeatureScreen(
                capability = Capability.ScheduledStart,
                icon = Icons.Rounded.Schedule,
                onUpgrade = onPlans,
                modifier = Modifier.padding(padding),
                points = listOf(
                    "Once, every day, weekdays or chosen days",
                    "On time when Android allows exact alarms",
                    "Runs only while your phone is unlocked — skipped runs are logged",
                ),
            )
            workflows.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Schedule,
                title = "Save a workflow first",
                message = "Schedules start saved workflows. Build one, save it, then come back here.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = Spacing.xxxl * 2),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    TapGoCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                        Text("Before it can run", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Keep TapGo's accessibility service on, and keep the phone unlocked with the screen on at the " +
                                "scheduled time — Android can't tap on a locked screen. Skipped runs show up in Run history.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (!exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                                    )
                                }
                            }) { Text("Allow on-time starts (Alarms & reminders)") }
                        } else if (!exactAllowed) {
                            Text(
                                "Android may start schedules a few minutes late on this phone.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (!notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            TextButton(onClick = { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Notify me when a scheduled run is skipped")
                            }
                        }
                    }
                }
                if (schedules.isEmpty()) {
                    item {
                        Text(
                            "No schedules yet. Tap “New schedule” to add one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(schedules, key = { it.id }) { s ->
                    ScheduleCard(
                        schedule = s,
                        onToggle = { on -> scope.launch { container?.schedules?.setEnabled(s.id, on) } },
                        onDelete = { scope.launch { container?.schedules?.remove(s.id) } },
                    )
                }
            }
        }
    }

    if (adding) {
        NewScheduleDialog(
            workflows = workflows,
            onDismiss = { adding = false },
            onSave = { schedule ->
                adding = false
                scope.launch { container?.schedules?.upsert(schedule) }
            },
        )
    }
}

@Composable
private fun ScheduleCard(schedule: Schedule, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    val next = Schedules.nextFireMs(schedule, System.currentTimeMillis(), ZoneId.systemDefault())
    TapGoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("%02d:%02d".format(schedule.hour, schedule.minute), style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${schedule.workflowName} · ${Schedules.describeDays(schedule.days)}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                Text(
                    if (next == null) {
                        "Off"
                    } else {
                        "Next: " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                            .format(java.util.Date(next))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = schedule.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Delete schedule") }
        }
    }
}

@Composable
private fun NewScheduleDialog(workflows: List<Workflow>, onDismiss: () -> Unit, onSave: (Schedule) -> Unit) {
    val time = rememberTimePickerState(initialHour = 9, initialMinute = 0)
    var workflow by remember { mutableStateOf(workflows.first()) }
    var days by remember { mutableStateOf(emptySet<Int>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New schedule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TimeInput(state = time)
                Text("Repeat", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    FilterChip(selected = days.isEmpty(), onClick = { days = emptySet() }, label = { Text("Once") })
                    FilterChip(selected = days.size == 7, onClick = { days = (1..7).toSet() }, label = { Text("Daily") })
                    DayOfWeek.entries.forEach { d ->
                        FilterChip(
                            selected = d.value in days,
                            onClick = { days = if (d.value in days) days - d.value else days + d.value },
                            label = { Text(d.name.take(3).lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                Text("Workflow", style = MaterialTheme.typography.titleSmall)
                workflows.take(30).forEach { wf ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = workflow.id == wf.id, onClick = { workflow = wf })
                        Text(wf.name, maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    Schedule(
                        workflowId = workflow.id,
                        workflowName = workflow.name,
                        hour = time.hour,
                        minute = time.minute,
                        days = days,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
